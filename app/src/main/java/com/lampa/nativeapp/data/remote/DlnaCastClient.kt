package com.lampa.nativeapp.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.TimeUnit

data class DlnaDevice(
    val friendlyName: String,
    val controlUrl: String,
    val locationUrl: String
)

/**
 * Lightweight UPnP / DLNA MediaRenderer client (SSDP M-SEARCH + AVTransport SOAP)
 * to cast video streams directly to Smart TVs on the local Wi-Fi network.
 */
class DlnaCastClient(baseClient: OkHttpClient) {
    private val client = baseClient.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun discoverDevices(timeoutMs: Int = 1800): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val locations = linkedSetOf<String>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                broadcast = true
                soTimeout = 350
            }
            val msg = buildString {
                append("M-SEARCH * HTTP/1.1\r\n")
                append("HOST: 239.255.255.250:1900\r\n")
                append("MAN: \"ssdp:discover\"\r\n")
                append("MX: 2\r\n")
                append("ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n")
                append("\r\n")
            }.toByteArray(Charsets.UTF_8)
            val addr = InetAddress.getByName("239.255.255.250")
            socket.send(DatagramPacket(msg, msg.size, addr, 1900))

            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                    val locLine = text.lineSequence()
                        .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                        ?.substringAfter(":")?.trim()
                    if (!locLine.isNullOrBlank()) locations += locLine
                } catch (_: SocketTimeoutException) {
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { socket?.close() }
        }

        locations.mapNotNull { fetchDeviceDescription(it) }.distinctBy { it.controlUrl }
    }

    private fun fetchDeviceDescription(locationUrl: String): DlnaDevice? {
        return runCatching {
            val req = Request.Builder().url(locationUrl).get().build()
            val xml = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
            parseDeviceXml(locationUrl, xml)
        }.getOrNull()
    }

    suspend fun castAndPlay(device: DlnaDevice, streamUrl: String, title: String): Boolean = withContext(Dispatchers.IO) {
        val safeUrl = xmlEscape(streamUrl)
        val safeTitle = xmlEscape(title.ifBlank { "Prism Video" })
        val didl = xmlEscape(
            "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
                "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
                "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
                "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
                "<dc:title>$safeTitle</dc:title>" +
                "<upnp:class>object.item.videoItem</upnp:class>" +
                "<res protocolInfo=\"http-get:*:video/mp4:*\">$safeUrl</res>" +
                "</item></DIDL-Lite>"
        )
        val setUriBody = soapEnvelope(
            "SetAVTransportURI",
            "<InstanceID>0</InstanceID><CurrentURI>$safeUrl</CurrentURI><CurrentURIMetaData>$didl</CurrentURIMetaData>"
        )
        if (!sendSoap(device.controlUrl, "SetAVTransportURI", setUriBody)) return@withContext false

        val playBody = soapEnvelope("Play", "<InstanceID>0</InstanceID><Speed>1</Speed>")
        sendSoap(device.controlUrl, "Play", playBody)
    }

    suspend fun pause(device: DlnaDevice): Boolean = withContext(Dispatchers.IO) {
        sendSoap(device.controlUrl, "Pause", soapEnvelope("Pause", "<InstanceID>0</InstanceID>"))
    }

    suspend fun stop(device: DlnaDevice): Boolean = withContext(Dispatchers.IO) {
        sendSoap(device.controlUrl, "Stop", soapEnvelope("Stop", "<InstanceID>0</InstanceID>"))
    }

    private fun sendSoap(controlUrl: String, action: String, envelope: String): Boolean {
        return runCatching {
            val req = Request.Builder()
                .url(controlUrl)
                .header("Content-Type", "text/xml; charset=\"utf-8\"")
                .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
                .post(envelope.toRequestBody("text/xml; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun soapEnvelope(action: String, innerXml: String): String =
        "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body><u:$action xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">$innerXml</u:$action></s:Body>" +
            "</s:Envelope>"

    companion object {
        fun parseDeviceXml(locationUrl: String, xml: String): DlnaDevice? {
            if (xml.isBlank()) return null
            val name = Regex("""<friendlyName>(.*?)</friendlyName>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.trim()?.ifBlank { null } ?: return null
            val avBlock = Regex(
                """<service>.*?AVTransport:1.*?</service>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            ).find(xml)?.value ?: return null
            val ctrlRaw = Regex("""<controlURL>(.*?)</controlURL>""", RegexOption.DOT_MATCHES_ALL)
                .find(avBlock)?.groupValues?.get(1)?.trim() ?: return null
            val resolved = runCatching { URL(URL(locationUrl), ctrlRaw).toString() }.getOrNull() ?: return null
            return DlnaDevice(friendlyName = name, controlUrl = resolved, locationUrl = locationUrl)
        }

        private fun xmlEscape(text: String): String = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }
}
