package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

data class LanPlayPayload(
    val url: String,
    val title: String,
    val cardId: Int = 0,
    val mediaType: MediaType = MediaType.MOVIE,
    val season: Int = 0,
    val episode: Int = 0,
    val torrHash: String = ""
)

interface PrismLanHandler {
    fun getStatus(): LanRemoteStatus
    fun onPlay(payload: LanPlayPayload)
    fun onRemoteCommand(action: String, value: Long)
    suspend fun onSyncExport(): String
    suspend fun onSyncImport(backupJson: String): Triple<Int, Int, Int>
}

/**
 * Lightweight embedded LAN HTTP/1.1 + UDP Discovery receiver (ports 8195/8196)
 * implementing the exact protocol consumed by [LanCastClient].
 */
class PrismLanServer(
    private val deviceName: String,
    private val handler: PrismLanHandler,
    private val httpPort: Int = DEFAULT_HTTP_PORT,
    private val discoveryPort: Int = DEFAULT_DISCOVERY_PORT,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
) {
    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var discoverySocket: DatagramSocket? = null

    @Volatile
    private var scope: CoroutineScope? = null

    private var httpJob: Job? = null
    private var udpJob: Job? = null
    private val clientPool = Executors.newCachedThreadPool()

    var actualHttpPort: Int = httpPort
        private set

    var actualDiscoveryPort: Int = discoveryPort
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    fun start() {
        if (isRunning) return
        val srv = ServerSocket(httpPort)
        serverSocket = srv
        actualHttpPort = srv.localPort

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope

        httpJob = newScope.launch {
            while (isActive && !srv.isClosed) {
                val client = runCatching { srv.accept() }.getOrNull() ?: break
                clientPool.execute { handleHttpClient(client) }
            }
        }

        if (discoveryPort >= 0) {
            runCatching {
                val udp = DatagramSocket(discoveryPort).apply {
                    broadcast = true
                    reuseAddress = true
                }
                discoverySocket = udp
                actualDiscoveryPort = udp.localPort
                udpJob = newScope.launch {
                    val buf = ByteArray(1024)
                    while (isActive && !udp.isClosed) {
                        val packet = DatagramPacket(buf, buf.size)
                        val received = runCatching { udp.receive(packet) }.isSuccess
                        if (!received) break
                        val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                        if (msg == "PRISM_DISCOVER") {
                            val reply = buildJsonObject {
                                put("app", "PrismDesktop")
                                put("name", deviceName)
                                put("port", actualHttpPort)
                                put("platform", "android_tv")
                            }.toString().toByteArray(Charsets.UTF_8)
                            val respPacket = DatagramPacket(
                                reply,
                                reply.size,
                                packet.address,
                                packet.port
                            )
                            runCatching { udp.send(respPacket) }
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        runCatching { discoverySocket?.close() }
        serverSocket = null
        discoverySocket = null
        httpJob?.cancel()
        udpJob?.cancel()
        scope?.cancel()
        scope = null
    }

    private fun handleHttpClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 10_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input) ?: return
            val headerText = headerBytes.toString(Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().trim()
            if (requestLine.isBlank()) return

            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase().orEmpty()
            val rawPath = parts.getOrNull(1).orEmpty()
            val path = rawPath.substringBefore('?')

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val bodyBytes = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val n = input.read(bodyBytes, readTotal, contentLength - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            val body = String(bodyBytes, 0, readTotal, Charsets.UTF_8)

            val (statusCode, contentType, responseBody) = dispatch(method, path, body)
            val respBytes = responseBody.toByteArray(Charsets.UTF_8)
            val statusReason = when (statusCode) {
                200 -> "OK"
                400 -> "Bad Request"
                404 -> "Not Found"
                else -> "Internal Server Error"
            }
            val respHeaders = buildString {
                append("HTTP/1.1 ").append(statusCode).append(' ').append(statusReason).append("\r\n")
                append("Content-Type: ").append(contentType).append("\r\n")
                append("Content-Length: ").append(respBytes.size).append("\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }.toByteArray(Charsets.UTF_8)

            output.write(respHeaders)
            output.write(respBytes)
            output.flush()
        }
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var matched = 0
        while (out.size() < 32_768) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        return out.toByteArray()
    }

    private fun dispatch(method: String, path: String, body: String): Triple<Int, String, String> {
        return runCatching {
            when {
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    Triple(200, CONTENT_TYPE_HTML, renderWebRemoteHtml(deviceName))
                }

                method == "GET" && path == "/ping" -> {
                    Triple(
                        200,
                        CONTENT_TYPE_JSON,
                        buildJsonObject {
                            put("app", "PrismDesktop")
                            put("port", actualHttpPort)
                            put("name", deviceName)
                            put("platform", "android_tv")
                        }.toString()
                    )
                }

                method == "GET" && path == "/status" -> {
                    val s = handler.getStatus()
                    Triple(
                        200,
                        CONTENT_TYPE_JSON,
                        buildJsonObject {
                            put("active", s.active)
                            put("playing", s.playing)
                            put("paused", s.paused)
                            put("title", s.title)
                            put("positionMs", s.positionMs)
                            put("durationMs", s.durationMs)
                            put("volume", s.volume)
                        }.toString()
                    )
                }

                method == "POST" && path == "/play" -> {
                    val obj: JsonObject = json.parseToJsonElement(body).jsonObject
                    val url = obj["url"]?.jsonPrimitive?.content.orEmpty().trim()
                    if (url.isBlank()) {
                        return@runCatching Triple(400, CONTENT_TYPE_JSON, """{"ok":false,"error":"Missing url"}""")
                    }
                    val typeStr = obj["mediaType"]?.jsonPrimitive?.content.orEmpty()
                    val mType = if (typeStr.equals(MediaType.TV.apiValue, ignoreCase = true)) {
                        MediaType.TV
                    } else {
                        MediaType.MOVIE
                    }
                    val payload = LanPlayPayload(
                        url = url,
                        title = obj["title"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Видео" },
                        cardId = obj["cardId"]?.jsonPrimitive?.intOrNull ?: 0,
                        mediaType = mType,
                        season = obj["season"]?.jsonPrimitive?.intOrNull ?: 0,
                        episode = obj["episode"]?.jsonPrimitive?.intOrNull ?: 0,
                        torrHash = obj["torrHash"]?.jsonPrimitive?.content.orEmpty()
                    )
                    handler.onPlay(payload)
                    Triple(200, CONTENT_TYPE_JSON, """{"ok":true}""")
                }

                method == "POST" && path == "/remote" -> {
                    val obj = json.parseToJsonElement(body).jsonObject
                    val action = obj["action"]?.jsonPrimitive?.content.orEmpty().trim()
                    if (action.isBlank()) {
                        return@runCatching Triple(400, CONTENT_TYPE_JSON, """{"ok":false,"error":"Missing action"}""")
                    }
                    val value = obj["value"]?.jsonPrimitive?.longOrNull ?: 0L
                    handler.onRemoteCommand(action, value)
                    Triple(200, CONTENT_TYPE_JSON, """{"ok":true}""")
                }

                method == "GET" && path == "/sync/export" -> {
                    val backup = runBlocking { handler.onSyncExport() }
                    Triple(200, CONTENT_TYPE_JSON, backup)
                }

                method == "POST" && path == "/sync/import" -> {
                    if (body.isBlank()) {
                        return@runCatching Triple(400, CONTENT_TYPE_JSON, """{"ok":false,"error":"Empty backup"}""")
                    }
                    val (b, t, p) = runBlocking { handler.onSyncImport(body) }
                    Triple(
                        200,
                        CONTENT_TYPE_JSON,
                        buildJsonObject {
                            put("ok", true)
                            put("bookmarks", b)
                            put("timelines", t)
                            put("plugins", p)
                        }.toString()
                    )
                }

                else -> Triple(404, CONTENT_TYPE_JSON, """{"ok":false,"error":"Not found"}""")
            }
        }.getOrElse { err ->
            Triple(
                500,
                CONTENT_TYPE_JSON,
                buildJsonObject {
                    put("ok", false)
                    put("error", err.localizedMessage ?: "Server error")
                }.toString()
            )
        }
    }

    companion object {
        const val DEFAULT_HTTP_PORT = 8195
        const val DEFAULT_DISCOVERY_PORT = 8196
        private const val MAX_BODY_BYTES = 8 * 1024 * 1024
        private const val CONTENT_TYPE_JSON = "application/json; charset=utf-8"
        private const val CONTENT_TYPE_HTML = "text/html; charset=utf-8"

        private fun escapeHtml(raw: String): String = buildString(raw.length) {
            for (ch in raw) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }

        private fun renderWebRemoteHtml(deviceName: String): String =
            WEB_REMOTE_HTML.replace("{{DEVICE_NAME}}", escapeHtml(deviceName.ifBlank { "Prism TV" }))

        private const val WEB_REMOTE_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<title>PRISM Web Remote</title>
<style>
  :root {
    --bg: #0b0d14;
    --card: #141824;
    --card-border: rgba(255,255,255,0.08);
    --text: #f3f5f9;
    --muted: #8b95a7;
    --accent: #e50914;
    --accent-hover: #ff2a36;
    --btn: #1e2436;
    --btn-hover: #293148;
    --ok: #22c55e;
    --warn: #f59e0b;
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  body {
    margin: 0;
    min-height: 100vh;
    background: radial-gradient(circle at top, #181e30 0%, var(--bg) 60%);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Inter, sans-serif;
    display: flex;
    justify-content: center;
    padding: 16px;
  }
  .wrap { width: 100%; max-width: 440px; display: flex; flex-direction: column; gap: 14px; }
  .header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 6px 4px;
  }
  .brand { display: flex; align-items: center; gap: 10px; }
  .logo {
    background: var(--accent);
    color: #fff;
    font-weight: 800;
    letter-spacing: 0.08em;
    font-size: 13px;
    padding: 5px 9px;
    border-radius: 8px;
  }
  .device { font-size: 16px; font-weight: 600; }
  .pill {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: var(--muted);
    background: var(--card);
    border: 1px solid var(--card-border);
    padding: 5px 10px;
    border-radius: 999px;
  }
  .dot { width: 8px; height: 8px; border-radius: 50%; background: var(--warn); }
  .dot.online { background: var(--ok); }
  .card {
    background: var(--card);
    border: 1px solid var(--card-border);
    border-radius: 18px;
    padding: 16px;
    box-shadow: 0 10px 30px rgba(0,0,0,0.35);
  }
  .label { font-size: 11px; text-transform: uppercase; letter-spacing: 0.08em; color: var(--muted); margin-bottom: 6px; }
  .title { font-size: 18px; font-weight: 650; line-height: 1.3; min-height: 24px; word-break: break-word; }
  .time-row {
    display: flex;
    justify-content: space-between;
    font-size: 12px;
    color: var(--muted);
    font-variant-numeric: tabular-nums;
    margin-top: 12px;
    margin-bottom: 4px;
  }
  input[type="range"] {
    width: 100%;
    accent-color: var(--accent);
    height: 6px;
    cursor: pointer;
  }
  .controls {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    gap: 8px;
    margin-top: 14px;
    align-items: center;
  }
  button {
    border: 1px solid var(--card-border);
    background: var(--btn);
    color: var(--text);
    border-radius: 14px;
    height: 48px;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    transition: transform 0.08s ease, background 0.15s ease;
  }
  button:active { transform: scale(0.95); }
  button:hover { background: var(--btn-hover); }
  .btn-play {
    background: var(--accent);
    border-color: transparent;
    height: 54px;
    font-size: 16px;
  }
  .btn-play:hover { background: var(--accent-hover); }
  .sub-controls {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-top: 12px;
  }
  .vol-val { font-size: 12px; color: var(--muted); width: 42px; text-align: right; font-variant-numeric: tabular-nums; }
  .btn-stop { padding: 0 14px; height: 40px; font-size: 13px; color: #fca5a5; }
  .field {
    width: 100%;
    background: #0e121d;
    border: 1px solid var(--card-border);
    border-radius: 12px;
    color: var(--text);
    padding: 11px 12px;
    font-size: 14px;
    margin-bottom: 8px;
    outline: none;
  }
  .field:focus { border-color: var(--accent); }
  .btn-send { width: 100%; background: var(--accent); border-color: transparent; height: 44px; }
  .btn-send:hover { background: var(--accent-hover); }
  .msg { font-size: 12px; color: var(--muted); margin-top: 8px; min-height: 16px; }
</style>
</head>
<body>
<div class="wrap">
  <div class="header">
    <div class="brand">
      <span class="logo">PRISM</span>
      <span class="device" id="deviceName">{{DEVICE_NAME}}</span>
    </div>
    <span class="pill"><span class="dot" id="connDot"></span><span id="connText">Connecting</span></span>
  </div>

  <div class="card">
    <div class="label" id="stateLabel">Idle</div>
    <div class="title" id="mediaTitle">Nothing playing</div>

    <div class="time-row">
      <span id="posText">00:00</span>
      <span id="durText">00:00</span>
    </div>
    <input type="range" id="seekSlider" min="0" max="100" value="0">

    <div class="controls">
      <button type="button" onclick="sendCmd('prev',0)" title="Previous">&#9198;</button>
      <button type="button" onclick="sendCmd('seek',-15000)">-15s</button>
      <button type="button" class="btn-play" id="playBtn" onclick="sendCmd('toggle',0)">&#9654;</button>
      <button type="button" onclick="sendCmd('seek',15000)">+15s</button>
      <button type="button" onclick="sendCmd('next',0)" title="Next">&#9197;</button>
    </div>

    <div class="sub-controls">
      <span class="label" style="margin:0;">Vol</span>
      <input type="range" id="volSlider" min="0" max="100" value="100">
      <span class="vol-val" id="volText">100%</span>
      <button type="button" class="btn-stop" onclick="sendCmd('stop',0)">Stop</button>
    </div>
  </div>

  <div class="card">
    <div class="label">Send URL / Magnet</div>
    <input class="field" id="playUrl" type="text" placeholder="https://... or magnet:?xt=urn:btih:...">
    <input class="field" id="playTitle" type="text" placeholder="Title (optional)">
    <button type="button" class="btn-send" onclick="sendPlay()">Play on Device</button>
    <div class="msg" id="playMsg"></div>
  </div>
</div>

<script>
(function() {
  var seeking = false;
  var volChanging = false;
  var seekEl = document.getElementById('seekSlider');
  var volEl = document.getElementById('volSlider');
  var posEl = document.getElementById('posText');
  var durEl = document.getElementById('durText');
  var volTextEl = document.getElementById('volText');

  function fmt(ms) {
    if (!ms || ms < 0) return '00:00';
    var totalSec = Math.floor(ms / 1000);
    var h = Math.floor(totalSec / 3600);
    var m = Math.floor((totalSec % 3600) / 60);
    var s = totalSec % 60;
    var mm = (m < 10 ? '0' : '') + m;
    var ss = (s < 10 ? '0' : '') + s;
    return h > 0 ? (h + ':' + mm + ':' + ss) : (mm + ':' + ss);
  }

  seekEl.addEventListener('pointerdown', function() { seeking = true; });
  seekEl.addEventListener('touchstart', function() { seeking = true; }, { passive: true });
  seekEl.addEventListener('input', function() {
    seeking = true;
    posEl.textContent = fmt(Number(seekEl.value));
  });
  seekEl.addEventListener('change', function() {
    seeking = false;
    sendCmd('seek_abs', Number(seekEl.value));
  });

  volEl.addEventListener('pointerdown', function() { volChanging = true; });
  volEl.addEventListener('touchstart', function() { volChanging = true; }, { passive: true });
  volEl.addEventListener('input', function() {
    volChanging = true;
    volTextEl.textContent = volEl.value + '%';
  });
  volEl.addEventListener('change', function() {
    volChanging = false;
    sendCmd('volume', Number(volEl.value));
  });

  window.sendCmd = function(action, value) {
    fetch('/remote', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: action, value: Math.round(value || 0) })
    }).then(function() {
      setTimeout(pollStatus, 180);
    }).catch(function() {});
  };

  window.sendPlay = function() {
    var url = document.getElementById('playUrl').value.trim();
    var title = document.getElementById('playTitle').value.trim();
    var msgEl = document.getElementById('playMsg');
    if (!url) {
      msgEl.textContent = 'Enter a stream URL or magnet link.';
      return;
    }
    msgEl.textContent = 'Sending...';
    fetch('/play', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ url: url, title: title || 'Stream' })
    }).then(function(r) {
      if (!r.ok) throw new Error('HTTP ' + r.status);
      msgEl.textContent = 'Sent to player.';
      document.getElementById('playUrl').value = '';
      setTimeout(pollStatus, 300);
    }).catch(function(err) {
      msgEl.textContent = 'Failed: ' + err.message;
    });
  };

  function pollStatus() {
    fetch('/status', { cache: 'no-store' })
      .then(function(r) { return r.json(); })
      .then(function(st) {
        document.getElementById('connDot').className = 'dot online';
        document.getElementById('connText').textContent = 'Online';
        document.getElementById('stateLabel').textContent =
          !st.active ? 'Idle' : (st.playing ? 'Playing' : 'Paused');
        document.getElementById('mediaTitle').textContent =
          st.active && st.title ? st.title : 'Nothing playing';
        document.getElementById('playBtn').innerHTML = st.playing ? '&#10074;&#10074;' : '&#9654;';

        var dur = Math.max(0, Number(st.durationMs || 0));
        var pos = Math.max(0, Number(st.positionMs || 0));
        if (!seeking) {
          seekEl.max = dur > 0 ? dur : 100;
          seekEl.value = dur > 0 ? Math.min(pos, dur) : 0;
          posEl.textContent = fmt(pos);
        }
        durEl.textContent = fmt(dur);

        if (!volChanging && typeof st.volume === 'number') {
          volEl.value = st.volume;
          volTextEl.textContent = st.volume + '%';
        }
      })
      .catch(function() {
        document.getElementById('connDot').className = 'dot';
        document.getElementById('connText').textContent = 'Offline';
      });
  }

  fetch('/ping', { cache: 'no-store' })
    .then(function(r) { return r.json(); })
    .then(function(info) {
      if (info && info.name) document.getElementById('deviceName').textContent = info.name;
    })
    .catch(function() {});

  pollStatus();
  setInterval(pollStatus, 1500);
})();
</script>
</body>
</html>"""

        fun localIpv4Addresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { !it.isLoopback && it.isUp }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
                .distinct()
        }.getOrDefault(emptyList())
    }
}
