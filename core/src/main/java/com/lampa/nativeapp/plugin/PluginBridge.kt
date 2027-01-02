package com.lampa.nativeapp.plugin

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Immutable
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.data.model.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

@Immutable
data class PluginActionItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val cardKey: String = ""
)

@Immutable
data class PluginModalOption(
    val index: Int,
    val title: String,
    val subtitle: String = "",
    val selected: Boolean = false,
    val isSeparator: Boolean = false
)

@Immutable
data class PluginUiModal(
    val modalId: String,
    val title: String,
    val options: List<PluginModalOption>,
    val message: String = ""
)

data class PluginPlayRequest(
    val title: String,
    val url: String,
    val playlist: List<PlaybackEpisodeItem> = emptyList()
)

@Immutable
data class PluginSettingParam(
    val name: String,
    val title: String,
    val description: String = "",
    val type: String = "toggle", // toggle | select | input
    val value: String = "",
    val values: Map<String, String> = emptyMap()
)

@Immutable
data class PluginSettingComponent(
    val id: String,
    val name: String,
    val params: List<PluginSettingParam>
)

internal object PluginBridgeParser {
    fun parseActions(cardKey: String, actionsJson: String, json: Json): List<PluginActionItem> {
        return runCatching {
            val arr = json.parseToJsonElement(actionsJson).jsonArray
            arr.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
                val title = obj["title"]?.jsonPrimitive?.content.orEmpty().trim()
                val subtitle = obj["subtitle"]?.jsonPrimitive?.content.orEmpty().trim()
                if (id.isBlank() || title.isBlank()) null
                else PluginActionItem(id = id, title = title, subtitle = subtitle, cardKey = cardKey)
            }.distinctBy { it.title.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun parseModalOptions(optionsJson: String, json: Json): List<PluginModalOption> {
        return runCatching {
            val arr = json.parseToJsonElement(optionsJson).jsonArray
            arr.mapIndexedNotNull { fallbackIdx, elem ->
                val obj = elem.jsonObject
                val idx = obj["index"]?.jsonPrimitive?.intOrNull ?: fallbackIdx
                val title = obj["title"]?.jsonPrimitive?.content.orEmpty().trim()
                val subtitle = obj["subtitle"]?.jsonPrimitive?.content.orEmpty().trim()
                val selected = obj["selected"]?.jsonPrimitive?.booleanOrNull ?: false
                val separator = obj["separator"]?.jsonPrimitive?.booleanOrNull ?: false
                if (title.isBlank() && !separator) null
                else PluginModalOption(
                    index = idx,
                    title = title,
                    subtitle = subtitle,
                    selected = selected,
                    isSeparator = separator
                )
            }
        }.getOrDefault(emptyList())
    }

    fun parsePlaylist(playlistJson: String, json: Json): List<PlaybackEpisodeItem> {
        if (playlistJson.isBlank()) return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(playlistJson).jsonArray
            arr.mapNotNull { elem ->
                val obj = elem.jsonObject
                val url = obj["url"]?.jsonPrimitive?.content.orEmpty().trim()
                if (url.isBlank()) return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Видео" }
                val season = obj["season"]?.jsonPrimitive?.intOrNull ?: 0
                val episode = obj["episode"]?.jsonPrimitive?.intOrNull ?: 0
                PlaybackEpisodeItem(
                    title = title,
                    streamUrl = url,
                    season = season,
                    episode = episode
                )
            }
        }.getOrDefault(emptyList())
    }

    fun parseSettings(settingsJson: String, json: Json): List<PluginSettingComponent> {
        if (settingsJson.isBlank()) return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(settingsJson).jsonArray
            arr.mapNotNull { compEl ->
                val cObj = compEl.jsonObject
                val id = cObj["id"]?.jsonPrimitive?.content.orEmpty().trim()
                val name = cObj["name"]?.jsonPrimitive?.content.orEmpty().trim().ifBlank { id }
                val paramsArr = cObj["params"]?.jsonArray ?: return@mapNotNull null
                val params = paramsArr.mapNotNull { pEl ->
                    val pObj = pEl.jsonObject
                    val pName = pObj["name"]?.jsonPrimitive?.content.orEmpty().trim()
                    if (pName.isBlank()) return@mapNotNull null
                    val pTitle = pObj["title"]?.jsonPrimitive?.content.orEmpty().trim().ifBlank { pName }
                    val pDesc = pObj["description"]?.jsonPrimitive?.content.orEmpty().trim()
                    val pType = pObj["type"]?.jsonPrimitive?.content.orEmpty().trim().ifBlank { "toggle" }
                    val pVal = pObj["value"]?.jsonPrimitive?.content.orEmpty()
                    val valuesMap = runCatching {
                        pObj["values"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty()
                    }.getOrDefault(emptyMap())
                    PluginSettingParam(
                        name = pName,
                        title = pTitle,
                        description = pDesc,
                        type = pType,
                        value = pVal,
                        values = valuesMap
                    )
                }
                if (id.isBlank() || params.isEmpty()) null
                else PluginSettingComponent(id = id, name = name, params = params)
            }
        }.getOrDefault(emptyList())
    }

    fun parseContentRows(rowsJson: String, json: Json): List<com.lampa.nativeapp.data.model.ContentRow> {
        if (rowsJson.isBlank()) return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(rowsJson).jsonArray
            arr.mapNotNull { rowEl ->
                val rObj = rowEl.jsonObject
                val id = rObj["id"]?.jsonPrimitive?.content.orEmpty().trim()
                val title = rObj["title"]?.jsonPrimitive?.content.orEmpty().trim()
                val itemsArr = rObj["items"]?.jsonArray ?: return@mapNotNull null
                val items = itemsArr.mapNotNull { itEl ->
                    val mObj = itEl.jsonObject
                    val cardId = mObj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    val mTitle = mObj["title"]?.jsonPrimitive?.content.orEmpty().ifBlank { return@mapNotNull null }
                    val mType = if (mObj["type"]?.jsonPrimitive?.content == "tv") {
                        com.lampa.nativeapp.data.model.MediaType.TV
                    } else {
                        com.lampa.nativeapp.data.model.MediaType.MOVIE
                    }
                    com.lampa.nativeapp.data.model.MediaItem(
                        id = cardId,
                        title = mTitle,
                        originalTitle = mObj["original_title"]?.jsonPrimitive?.content.orEmpty(),
                        overview = mObj["overview"]?.jsonPrimitive?.content.orEmpty(),
                        posterPath = mObj["poster_path"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                        backdropPath = mObj["backdrop_path"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                        releaseDate = mObj["release_date"]?.jsonPrimitive?.content.orEmpty(),
                        voteAverage = mObj["vote_average"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0,
                        mediaType = mType,
                        source = "plugin"
                    )
                }
                if (id.isBlank() || title.isBlank() || items.isEmpty()) null
                else com.lampa.nativeapp.data.model.ContentRow(
                    id = "plugin_$id",
                    title = title,
                    items = items,
                    source = "plugin",
                    iconType = com.lampa.nativeapp.data.model.RowIconType.STAR,
                    hasMore = false
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Hybrid headless WebView runtime implementing core Lampa JS APIs over real Chromium DOM
 * (`window.Lampa`, `$`, `Lampa.Reguest`, `Lampa.Select`, `Lampa.Modal`, `Lampa.Activity`,
 * `Lampa.SettingsApi`, `Lampa.ContentRows`, `Lampa.Storage`, `Lampa.Player`) and routing
 * JS actions, settings, content rows, selection sheets, and playback playlists to native UI.
 */
class PluginBridge(
    private val context: Context,
    httpClient: OkHttpClient,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val storagePrefs = context.getSharedPreferences("prism_plugin_storage", Context.MODE_PRIVATE)
    private val pluginHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    private var webView: WebView? = null
    private var shimReady: Boolean = false
    private var loadedUrls: List<String> = emptyList()
    private val cachedScripts = mutableMapOf<String, String>()
    private var lastCardItem: MediaItem? = null

    private val _cardActionsByKey = MutableStateFlow<Map<String, List<PluginActionItem>>>(emptyMap())
    val cardActionsByKey: StateFlow<Map<String, List<PluginActionItem>>> = _cardActionsByKey.asStateFlow()

    private val _activeModal = MutableStateFlow<PluginUiModal?>(null)
    val activeModal: StateFlow<PluginUiModal?> = _activeModal.asStateFlow()

    private val _pluginSettings = MutableStateFlow<List<PluginSettingComponent>>(emptyList())
    val pluginSettings: StateFlow<List<PluginSettingComponent>> = _pluginSettings.asStateFlow()

    private val _pluginHomeRows = MutableStateFlow<List<com.lampa.nativeapp.data.model.ContentRow>>(emptyList())
    val pluginHomeRows: StateFlow<List<com.lampa.nativeapp.data.model.ContentRow>> = _pluginHomeRows.asStateFlow()

    private val _playRequests = MutableSharedFlow<PluginPlayRequest>(extraBufferCapacity = 8)
    val playRequests: SharedFlow<PluginPlayRequest> = _playRequests.asSharedFlow()

    private val _notifications = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val notifications: SharedFlow<String> = _notifications.asSharedFlow()

    private val _pluginLogs = MutableStateFlow<List<String>>(emptyList())
    val pluginLogs: StateFlow<List<String>> = _pluginLogs.asStateFlow()

    private val _loadedPluginCount = MutableStateFlow(0)
    val loadedPluginCount: StateFlow<Int> = _loadedPluginCount.asStateFlow()

    fun syncPlugins(urls: List<String>) {
        val cleaned = urls.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned == loadedUrls && webView != null) return
        loadedUrls = cleaned
        _cardActionsByKey.value = emptyMap()
        _activeModal.value = null
        _pluginSettings.value = emptyList()
        _pluginHomeRows.value = emptyList()

        if (cleaned.isEmpty()) {
            _loadedPluginCount.value = 0
            shimReady = false
            mainHandler.post {
                webView?.destroy()
                webView = null
            }
            return
        }

        scope.launch {
            val scripts = cleaned.mapNotNull { url ->
                val script = cachedScripts[url] ?: fetchScript(url)?.also { cachedScripts[url] = it }
                if (script == null) {
                    appendLog("Не удалось загрузить: $url")
                    null
                } else {
                    appendLog("Загружен: $url (${script.length / 1024} KB)")
                    url to script
                }
            }
            _loadedPluginCount.value = scripts.size
            withContext(Dispatchers.Main) {
                initAndRun(scripts)
            }
        }
    }

    fun dispatchCardOpened(item: MediaItem) {
        lastCardItem = item
        if (loadedUrls.isEmpty() || !shimReady) return
        val mediaJson = buildCardJson(item)
        mainHandler.post {
            evalJs("window.__prismDispatchFull && window.__prismDispatchFull($mediaJson);")
        }
    }

    fun triggerAction(actionId: String) {
        val safe = JSONObject.quote(actionId)
        mainHandler.post {
            evalJs("window.__prismTriggerAction && window.__prismTriggerAction($safe);")
        }
    }

    fun selectModalItem(modalId: String, index: Int) {
        _activeModal.value = null
        val safe = JSONObject.quote(modalId)
        mainHandler.post {
            evalJs("window.__prismModalSelect && window.__prismModalSelect($safe, $index);")
        }
    }

    fun dismissModal(modalId: String) {
        if (_activeModal.value?.modalId == modalId) {
            _activeModal.value = null
        }
        val safe = JSONObject.quote(modalId)
        mainHandler.post {
            evalJs("window.__prismModalClose && window.__prismModalClose($safe);")
        }
    }

    fun updatePluginSetting(paramName: String, value: String) {
        val safeName = JSONObject.quote(paramName)
        val safeVal = JSONObject.quote(value)
        mainHandler.post {
            evalJs("window.__prismUpdateSetting && window.__prismUpdateSetting($safeName, $safeVal);")
        }
    }

    fun clearLogs() {
        _pluginLogs.value = emptyList()
    }

    fun destroy() {
        mainHandler.post {
            shimReady = false
            webView?.destroy()
            webView = null
        }
    }

    private fun evalJs(script: String) {
        webView?.evaluateJavascript(script, null)
    }

    private fun appendLog(line: String) {
        val current = _pluginLogs.value
        if (current.lastOrNull() == line) return
        _pluginLogs.value = (current + line).takeLast(40)
    }

    private fun fetchScript(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
            )
            .build()
        pluginHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()

    private fun buildStorageInitJson(): String {
        val obj = JSONObject()
        storagePrefs.all.entries.forEach { (k, v) ->
            if (v != null) obj.put(k, v.toString())
        }
        return obj.toString()
    }

    private fun buildCardJson(item: MediaItem): String {
        val type = item.mediaType.apiValue
        return JSONObject().apply {
            put("id", item.id)
            put("method", type)
            put("type", type)
            put("title", item.title)
            put("name", item.title)
            put("original_title", item.originalTitle)
            put("original_name", item.originalTitle)
            put("release_date", item.releaseDate)
            put("first_air_date", item.releaseDate)
            put("imdb_id", item.imdbId.orEmpty())
            put("poster_path", item.posterPath.orEmpty())
            put("backdrop_path", item.backdropPath.orEmpty())
            put("vote_average", item.voteAverage)
            put("overview", item.overview)
        }.toString()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initAndRun(scripts: List<Pair<String, String>>) {
        shimReady = false
        webView?.destroy()
        val wv = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                    if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        appendLog("[JS] ${msg.message()}")
                    }
                    return true
                }
            }
            addJavascriptInterface(NativeJsBridge(), "NativeBridge")
        }
        webView = wv

        val storageInit = buildStorageInitJson()
        val html = buildString {
            append("<!DOCTYPE html><html><head><meta charset='utf-8'></head><body>")
            append("<div id='prism-full-root'><div class='full-start__buttons full-start-new__buttons full-start__buttons-scroll'></div></div>")
            append("<script>")
            append(buildLampaRuntimeShim(storageInit))
            append("</script></body></html>")
        }

        var booted = false
        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (booted || view !== webView) return
                booted = true
                scripts.forEach { (scriptUrl, body) ->
                    val qUrl = JSONObject.quote(scriptUrl)
                    val qBody = JSONObject.quote(body)
                    view?.evaluateJavascript(
                        "window.__prismRunPlugin && window.__prismRunPlugin($qUrl, $qBody);",
                        null
                    )
                }
                view?.evaluateJavascript(
                    "window.__prismFinishBoot && window.__prismFinishBoot();",
                    null
                )
                shimReady = true
                lastCardItem?.let { dispatchCardOpened(it) }
            }
        }
        wv.loadDataWithBaseURL("https://lampa.mx/", html, "text/html", "UTF-8", null)
    }

    internal fun buildLampaRuntimeShim(storageInitJson: String): String {
        return """
        (function() {
            var _actions = {};
            var _modals = {};
            var _httpCallbacks = {};
            var _seq = 1;
            var _playlist = [];
            var _storageCache = $storageInitJson || {};
            var _currentCardKey = '';
            var _renderButtons = document.querySelector('#prism-full-root .full-start__buttons');
            var _fullRoot = document.getElementById('prism-full-root');

            function nextId(prefix) { return (prefix || 'id_') + (_seq++); }

            function noop() {}
            function makeSafeProxy(target, label) {
                if (typeof Proxy === 'undefined') return target;
                return new Proxy(target, {
                    get: function(obj, prop) {
                        if (prop in obj) return obj[prop];
                        if (typeof prop === 'symbol') return undefined;
                        if (prop === 'toJSON' || prop === 'then') return undefined;
                        return noop;
                    }
                });
            }

            // Minimal real-DOM jQuery-compatible wrapper
            function isElement(n) { return n && n.nodeType === 1; }
            function parseHtmlFragment(htmlStr) {
                var tpl = document.createElement('template');
                tpl.innerHTML = String(htmlStr || '').trim();
                var nodes = [];
                var kids = tpl.content.childNodes;
                for (var i = 0; i < kids.length; i++) {
                    if (kids[i].nodeType === 1) nodes.push(kids[i]);
                }
                if (!nodes.length) {
                    var div = document.createElement('div');
                    if (htmlStr) div.textContent = String(htmlStr);
                    nodes.push(div);
                }
                return nodes;
            }

            function ensureEventStore(el) {
                if (!el.__prismEv) el.__prismEv = {};
                return el.__prismEv;
            }

            function syncCardButtons() {
                if (!_renderButtons || !_currentCardKey || !window.NativeBridge) return;
                var list = [];
                var kids = _renderButtons.children || [];
                for (var i = 0; i < kids.length; i++) {
                    var ch = kids[i];
                    if (ch.classList && ch.classList.contains('hide')) continue;
                    var rawText = (ch.innerText || ch.textContent || '').replace(/\s+/g, ' ').trim();
                    if (!rawText) rawText = ch.getAttribute('data-title') || ch.getAttribute('title') || '';
                    var label = String(rawText || '').trim();
                    if (!label) continue;
                    if (!ch.__prismActionId) ch.__prismActionId = nextId('act_');
                    _actions[ch.__prismActionId] = ch;
                    list.push({ id: ch.__prismActionId, title: label.slice(0, 36), subtitle: '' });
                }
                NativeBridge.onCardActions(_currentCardKey, JSON.stringify(list));
            }

            if (typeof MutationObserver !== 'undefined' && _renderButtons) {
                new MutationObserver(function() { syncCardButtons(); }).observe(_renderButtons, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['class', 'style']
                });
            }

            function makeCollection(nodes) {
                var arr = [];
                (nodes || []).forEach(function(n) { if (n && arr.indexOf(n) === -1) arr.push(n); });
                arr.jquery = '3.7.1';
                arr._isJQuery = true;

                function toNodes(x) {
                    if (!x) return [];
                    if (x._isJQuery) return x.slice();
                    if (x.nodeType) return [x];
                    if (typeof x === 'string') return parseHtmlFragment(x);
                    if (Array.isArray(x)) {
                        var out = [];
                        x.forEach(function(it) { out = out.concat(toNodes(it)); });
                        return out;
                    }
                    return [];
                }

                arr.find = function(sel) {
                    var res = [];
                    arr.forEach(function(n) {
                        if (!n.querySelectorAll) return;
                        try {
                            var found = n.querySelectorAll(sel);
                            for (var i = 0; i < found.length; i++) res.push(found[i]);
                        } catch(e) {}
                    });
                    return makeCollection(res);
                };
                arr.children = function(sel) {
                    var res = [];
                    arr.forEach(function(n) {
                        var ch = n.children || [];
                        for (var i = 0; i < ch.length; i++) {
                            if (!sel || (ch[i].matches && ch[i].matches(sel))) res.push(ch[i]);
                        }
                    });
                    return makeCollection(res);
                };
                arr.parent = function() {
                    var res = [];
                    arr.forEach(function(n) { if (n.parentElement) res.push(n.parentElement); });
                    return makeCollection(res);
                };
                arr.closest = function(sel) {
                    var res = [];
                    arr.forEach(function(n) {
                        if (!n.closest) return;
                        try { var c = n.closest(sel); if (c) res.push(c); } catch(e) {}
                    });
                    return makeCollection(res);
                };
                arr.eq = function(i) { return arr[i] ? makeCollection([arr[i]]) : makeCollection([]); };
                arr.first = function() { return arr.eq(0); };
                arr.last = function() { return arr.length ? arr.eq(arr.length - 1) : makeCollection([]); };
                arr.each = function(fn) {
                    for (var i = 0; i < arr.length; i++) {
                        if (fn.call(arr[i], i, arr[i]) === false) break;
                    }
                    return arr;
                };
                arr.map = function(fn) {
                    var out = [];
                    for (var i = 0; i < arr.length; i++) {
                        var v = fn.call(arr[i], i, arr[i]);
                        if (v !== null && v !== undefined) out.push(v);
                    }
                    return makeCollection(out);
                };
                arr.filter = function(selOrFn) {
                    var out = arr.filter ? Array.prototype.filter.call(arr, function(el, idx) {
                        if (typeof selOrFn === 'function') return selOrFn.call(el, idx, el);
                        if (typeof selOrFn === 'string' && el.matches) try { return el.matches(selOrFn); } catch(e) { return false; }
                        return false;
                    }) : [];
                    return makeCollection(out);
                };
                arr.not = function(sel) {
                    return makeCollection(Array.prototype.filter.call(arr, function(el) {
                        if (typeof sel === 'string' && el.matches) try { return !el.matches(sel); } catch(e) {}
                        return true;
                    }));
                };
                arr.is = function(sel) {
                    if (!arr[0]) return false;
                    if (typeof sel === 'string' && arr[0].matches) try { return arr[0].matches(sel); } catch(e) {}
                    return false;
                };
                arr.append = function() {
                    var args = arguments;
                    arr.forEach(function(p) {
                        if (!p.appendChild) return;
                        for (var a = 0; a < args.length; a++) {
                            toNodes(args[a]).forEach(function(ch) { p.appendChild(ch); });
                        }
                    });
                    return arr;
                };
                arr.prepend = function() {
                    var args = arguments;
                    arr.forEach(function(p) {
                        if (!p.insertBefore) return;
                        for (var a = args.length - 1; a >= 0; a--) {
                            var list = toNodes(args[a]);
                            for (var j = list.length - 1; j >= 0; j--) {
                                p.insertBefore(list[j], p.firstChild);
                            }
                        }
                    });
                    return arr;
                };
                arr.after = function() {
                    var args = arguments;
                    arr.forEach(function(el) {
                        if (!el.parentNode) return;
                        for (var a = 0; a < args.length; a++) {
                            toNodes(args[a]).forEach(function(sib) {
                                el.parentNode.insertBefore(sib, el.nextSibling);
                            });
                        }
                    });
                    return arr;
                };
                arr.before = function() {
                    var args = arguments;
                    arr.forEach(function(el) {
                        if (!el.parentNode) return;
                        for (var a = 0; a < args.length; a++) {
                            toNodes(args[a]).forEach(function(sib) {
                                el.parentNode.insertBefore(sib, el);
                            });
                        }
                    });
                    return arr;
                };
                arr.prependTo = function(t) { $(t).prepend(arr); return arr; };
                arr.appendTo = function(t) { $(t).append(arr); return arr; };
                arr.remove = function() {
                    arr.forEach(function(n) { if (n.parentNode) n.parentNode.removeChild(n); });
                    return arr;
                };
                arr.empty = function() {
                    arr.forEach(function(n) { n.innerHTML = ''; });
                    return arr;
                };
                arr.text = function(val) {
                    if (val === undefined) return arr[0] ? (arr[0].textContent || '') : '';
                    arr.forEach(function(n) { n.textContent = String(val); });
                    return arr;
                };
                arr.html = function(val) {
                    if (val === undefined) return arr[0] ? (arr[0].innerHTML || '') : '';
                    arr.forEach(function(n) {
                        if (typeof val === 'string') n.innerHTML = val;
                        else { n.innerHTML = ''; toNodes(val).forEach(function(c) { n.appendChild(c); }); }
                    });
                    return arr;
                };
                arr.val = function(v) {
                    if (v === undefined) return arr[0] ? (arr[0].value || '') : '';
                    arr.forEach(function(n) { n.value = v; });
                    return arr;
                };
                arr.attr = function(k, v) {
                    if (typeof k === 'object' && k) {
                        Object.keys(k).forEach(function(key) { arr.attr(key, k[key]); });
                        return arr;
                    }
                    if (v === undefined) return arr[0] && arr[0].getAttribute ? arr[0].getAttribute(k) : undefined;
                    arr.forEach(function(n) { if (n.setAttribute) n.setAttribute(k, String(v)); });
                    return arr;
                };
                arr.removeAttr = function(k) {
                    arr.forEach(function(n) { if (n.removeAttribute) n.removeAttribute(k); });
                    return arr;
                };
                arr.prop = function(k, v) {
                    if (v === undefined) return arr[0] ? arr[0][k] : undefined;
                    arr.forEach(function(n) { n[k] = v; });
                    return arr;
                };
                arr.data = function(k, v) {
                    if (v === undefined) {
                        if (!arr[0]) return undefined;
                        if (arr[0].__prismData && k in arr[0].__prismData) return arr[0].__prismData[k];
                        return arr[0].dataset ? arr[0].dataset[k] : undefined;
                    }
                    arr.forEach(function(n) {
                        if (!n.__prismData) n.__prismData = {};
                        n.__prismData[k] = v;
                    });
                    return arr;
                };
                arr.addClass = function(cls) {
                    String(cls || '').split(/\s+/).forEach(function(c) {
                        if (c) arr.forEach(function(n) { if (n.classList) n.classList.add(c); });
                    });
                    return arr;
                };
                arr.removeClass = function(cls) {
                    String(cls || '').split(/\s+/).forEach(function(c) {
                        if (c) arr.forEach(function(n) { if (n.classList) n.classList.remove(c); });
                    });
                    return arr;
                };
                arr.hasClass = function(cls) { return !!(arr[0] && arr[0].classList && arr[0].classList.contains(cls)); };
                arr.toggleClass = function(cls, state) {
                    String(cls || '').split(/\s+/).forEach(function(c) {
                        if (!c) return;
                        arr.forEach(function(n) {
                            if (n.classList) {
                                if (state === undefined) n.classList.toggle(c);
                                else n.classList.toggle(c, !!state);
                            }
                        });
                    });
                    return arr;
                };
                arr.show = function() { return arr.removeClass('hide'); };
                arr.hide = function() { return arr.addClass('hide'); };
                arr.css = function(k, v) {
                    if (typeof k === 'string' && v === undefined) return arr[0] && arr[0].style ? arr[0].style[k] : '';
                    arr.forEach(function(n) {
                        if (!n.style) return;
                        if (typeof k === 'object' && k) Object.keys(k).forEach(function(p) { n.style[p] = k[p]; });
                        else n.style[k] = v;
                    });
                    return arr;
                };
                arr.on = function(evts, selOrFn, maybeFn) {
                    var delSel = typeof selOrFn === 'string' ? selOrFn : null;
                    var fn = typeof selOrFn === 'function' ? selOrFn : maybeFn;
                    if (typeof fn !== 'function') return arr;
                    String(evts || '').split(/\s+/).forEach(function(ev) {
                        if (!ev) return;
                        arr.forEach(function(n) {
                            var store = ensureEventStore(n);
                            if (!store[ev]) store[ev] = [];
                            store[ev].push({ fn: fn, sel: delSel });
                        });
                    });
                    return arr;
                };
                arr.one = function(evts, fn) {
                    var wrapped = function(e, extra) {
                        $(this).off(evts);
                        return fn.call(this, e, extra);
                    };
                    return arr.on(evts, wrapped);
                };
                arr.off = function(evts) {
                    if (!evts) { arr.forEach(function(n) { n.__prismEv = {}; }); return arr; }
                    String(evts).split(/\s+/).forEach(function(ev) {
                        arr.forEach(function(n) { if (n.__prismEv) delete n.__prismEv[ev]; });
                    });
                    return arr;
                };
                arr.trigger = function(ev, extra) {
                    arr.forEach(function(n) {
                        var store = n.__prismEv || {};
                        var handlers = (store[ev] || []).slice();
                        handlers.forEach(function(h) {
                            try {
                                h.fn.call(n, { type: ev, target: n, currentTarget: n, preventDefault: noop, stopPropagation: noop }, extra);
                            } catch(e) {
                                if (window.NativeBridge) NativeBridge.onLog('Handler(' + ev + '): ' + (e && e.message ? e.message : e));
                            }
                        });
                    });
                    return arr;
                };
                arr.click = function(fn) { return fn ? arr.on('click', fn) : arr.trigger('click'); };
                arr.focus = function() { return arr.trigger('hover:focus'); };
                arr.blur = noop;
                arr.scrollTop = function() { return 0; };
                arr.width = function() { return 360; };
                arr.height = function() { return 640; };
                return arr;
            }

            function $(arg, ctx) {
                if (!arg) return makeCollection([]);
                if (arg._isJQuery) return arg;
                if (arg.nodeType || arg === window || arg === document) return makeCollection([arg]);
                if (typeof arg === 'function') { setTimeout(arg, 0); return makeCollection([]); }
                if (typeof arg === 'string') {
                    var s = arg.trim();
                    if (s.charAt(0) === '<') return makeCollection(parseHtmlFragment(s));
                    var scopeEl = ctx ? ($(ctx)[0] || document) : document;
                    try {
                        var nl = scopeEl.querySelectorAll(s);
                        var list = [];
                        for (var i = 0; i < nl.length; i++) list.push(nl[i]);
                        return makeCollection(list);
                    } catch(e) { return makeCollection([]); }
                }
                if (arg.length !== undefined && typeof arg !== 'string') {
                    var res = [];
                    for (var j = 0; j < arg.length; j++) if (arg[j]) res.push(arg[j]);
                    return makeCollection(res);
                }
                return makeCollection([]);
            }

            $.extend = function() {
                var target = arguments[0] || {};
                var deep = false, i = 1;
                if (typeof target === 'boolean') { deep = target; target = arguments[1] || {}; i = 2; }
                for (; i < arguments.length; i++) {
                    var src = arguments[i];
                    if (!src) continue;
                    Object.keys(src).forEach(function(k) {
                        if (deep && src[k] && typeof src[k] === 'object' && !Array.isArray(src[k]) && !src[k].nodeType) {
                            target[k] = $.extend(true, target[k] || {}, src[k]);
                        } else {
                            target[k] = src[k];
                        }
                    });
                }
                return target;
            };
            $.each = function(obj, fn) {
                if (!obj) return obj;
                if (Array.isArray(obj) || obj._isJQuery) {
                    for (var i = 0; i < obj.length; i++) if (fn.call(obj[i], i, obj[i]) === false) break;
                } else {
                    Object.keys(obj).forEach(function(k) { fn.call(obj[k], k, obj[k]); });
                }
                return obj;
            };
            $.isArray = Array.isArray;
            $.isFunction = function(x) { return typeof x === 'function'; };
            $.trim = function(s) { return String(s || '').trim(); };

            function asyncHttp(url, method, headers, body, onSuccess, onError) {
                var reqId = nextId('http_');
                _httpCallbacks[reqId] = { ok: onSuccess, err: onError };
                if (window.NativeBridge) {
                    NativeBridge.httpRequest(
                        reqId,
                        String(url || ''),
                        String(method || 'GET'),
                        JSON.stringify(headers || {}),
                        body ? String(body) : ''
                    );
                } else if (onError) {
                    onError({ status: 0, responseText: 'No bridge' });
                }
            }

            window.__prismHttpResolve = function(reqId, status, text) {
                var cb = _httpCallbacks[reqId];
                delete _httpCallbacks[reqId];
                if (!cb) return;
                if (status >= 200 && status < 400) {
                    if (cb.ok) cb.ok(text, status);
                } else {
                    if (cb.err) cb.err({ status: status, responseText: text || '' });
                }
                setTimeout(syncCardButtons, 60);
            };

            $.ajax = function(opts) {
                var o = typeof opts === 'string' ? { url: opts } : (opts || {});
                var d = { done: function(f){ this._d = f; return this; }, fail: function(f){ this._f = f; return this; }, always: function(f){ this._a = f; return this; } };
                var headers = Object.assign({}, o.headers || {});
                if (o.contentType) headers['Content-Type'] = o.contentType;
                asyncHttp(o.url, o.type || o.method || 'GET', headers, typeof o.data === 'string' ? o.data : (o.data ? JSON.stringify(o.data) : ''),
                    function(txt) {
                        var parsed = txt;
                        if (o.dataType === 'json' || (o.url && o.url.indexOf('.json') !== -1)) {
                            try { parsed = JSON.parse(txt); } catch(e) {}
                        } else {
                            try { var tr = txt.trim(); if (tr.charAt(0) === '{' || tr.charAt(0) === '[') parsed = JSON.parse(txt); } catch(e) {}
                        }
                        if (o.success) o.success(parsed);
                        if (d._d) d._d(parsed);
                        if (o.complete) o.complete(parsed);
                        if (d._a) d._a();
                    },
                    function(err) {
                        if (o.error) o.error(err, 'error', err.status);
                        if (d._f) d._f(err);
                        if (o.complete) o.complete(err);
                        if (d._a) d._a();
                    }
                );
                return d;
            };
            $.get = function(url, data, cb) {
                if (typeof data === 'function') { cb = data; data = null; }
                return $.ajax({ url: url, success: cb });
            };
            $.getJSON = function(url, data, cb) {
                if (typeof data === 'function') { cb = data; data = null; }
                return $.ajax({ url: url, dataType: 'json', success: cb });
            };
            $.post = function(url, data, cb) {
                if (typeof data === 'function') { cb = data; data = null; }
                return $.ajax({ url: url, type: 'POST', data: data, success: cb });
            };

            window.$ = $;
            window.jQuery = $;

            window.fetch = function(input, init) {
                var url = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                var opts = init || {};
                return new Promise(function(resolve, reject) {
                    asyncHttp(url, opts.method || 'GET', opts.headers || {}, opts.body || '',
                        function(txt, status) {
                            resolve({
                                ok: true,
                                status: status,
                                text: function() { return Promise.resolve(txt); },
                                json: function() { return Promise.resolve(JSON.parse(txt)); }
                            });
                        },
                        function(err) { reject(new Error('HTTP ' + (err && err.status ? err.status : 0))); }
                    );
                });
            };

            function NativeXHR() {
                this._headers = {};
                this.readyState = 0;
                this.status = 0;
                this.responseText = '';
            }
            NativeXHR.prototype.open = function(method, url) { this._method = method; this._url = url; this.readyState = 1; };
            NativeXHR.prototype.setRequestHeader = function(k, v) { this._headers[k] = v; };
            NativeXHR.prototype.abort = noop;
            NativeXHR.prototype.send = function(body) {
                var self = this;
                asyncHttp(self._url, self._method || 'GET', self._headers, body || '',
                    function(txt, status) {
                        self.readyState = 4; self.status = status; self.responseText = txt; self.response = txt;
                        if (self.onreadystatechange) self.onreadystatechange();
                        if (self.onload) self.onload();
                    },
                    function(err) {
                        self.readyState = 4; self.status = err.status || 0; self.responseText = err.responseText || '';
                        if (self.onreadystatechange) self.onreadystatechange();
                        if (self.onerror) self.onerror(err);
                    }
                );
            };
            window.XMLHttpRequest = NativeXHR;

            function makeEmitter() {
                var map = {};
                return {
                    follow: function(ev, fn) { if (!map[ev]) map[ev] = []; map[ev].push(fn); },
                    remove: function(ev, fn) { if (map[ev]) map[ev] = map[ev].filter(function(f){ return f !== fn; }); },
                    send: function(ev, data) {
                        (map[ev] || []).forEach(function(fn) {
                            try { fn(data); }
                            catch(e) { if (window.NativeBridge) NativeBridge.onLog('Listener(' + ev + '): ' + (e && e.message ? e.message : e)); }
                        });
                    }
                };
            }
            var appListener = makeEmitter();
            var storageListener = makeEmitter();

            var Storage = makeSafeProxy({
                listener: storageListener,
                get: function(key, fallback) {
                    var raw = _storageCache[key];
                    if (raw === undefined || raw === null || raw === '') return fallback;
                    try { return JSON.parse(raw); } catch(e) { return raw; }
                },
                value: function(key, fallback) { return Storage.get(key, fallback); },
                field: function(key) { return Storage.get(key, ''); },
                set: function(key, val, nolisten) {
                    var str = (typeof val === 'string') ? val : JSON.stringify(val);
                    _storageCache[key] = str;
                    if (window.NativeBridge) NativeBridge.setStorage(String(key), String(str));
                    if (!nolisten) storageListener.send('change', { name: key, value: val });
                },
                add: function(key, val) {
                    var arr = Storage.get(key, []);
                    if (!Array.isArray(arr)) arr = [];
                    arr.push(val);
                    Storage.set(key, arr);
                },
                cache: function(key, max, empty) {
                    var data = Storage.get(key, empty || {});
                    if (data && typeof data === 'object' && !Array.isArray(data)) {
                        var keys = Object.keys(data);
                        if (max && keys.length > max) delete data[keys[0]];
                    }
                    return data || (empty || {});
                },
                remove: function(key) { delete _storageCache[key]; if (window.NativeBridge) NativeBridge.removeStorage(String(key)); }
            });

            function Reguest() { this._queue = []; }
            Reguest.prototype.silent = function(url, ok, err, params, headers) {
                var opts = typeof params === 'object' && params ? params : {};
                var method = opts.data ? 'POST' : 'GET';
                var hdrs = (headers && headers.headers) ? headers.headers : (opts.headers || {});
                asyncHttp(url, method, hdrs, opts.data || '',
                    function(txt) {
                        var res = txt;
                        if (opts.dataType !== 'text') {
                            try { res = JSON.parse(txt); } catch(e) {}
                        }
                        if (ok) ok(res);
                    },
                    function(e) { if (err) err(e); }
                );
            };
            Reguest.prototype.native = function(url, ok, err, params, headers) { this.silent(url, ok, err, params, headers); };
            Reguest.prototype.timeout = function() { return this; };
            Reguest.prototype.clear = noop;

            var Templates = {
                online_folder: '<div class="online-prestige selector"><div class="online-prestige__body"></div></div>',
                online: '<div class="online selector"></div>',
                torrent: '<div class="torrent-item selector"></div>'
            };

            var Components = {};
            var ActiveActivityObj = null;

            function presentModalList(title, items, onChoose, onCancel) {
                var modalId = nextId('modal_');
                var serialized = [];
                for (var i = 0; i < (items || []).length; i++) {
                    var it = items[i] || {};
                    serialized.push({
                        index: i,
                        title: String(it.title || it.name || it.label || '').trim(),
                        subtitle: String(it.subtitle || it.ghost || it.voice || it.quality || '').trim(),
                        selected: !!it.selected,
                        separator: !!it.separator
                    });
                }
                _modals[modalId] = { items: items || [], onSelect: onChoose, onClose: onCancel };
                if (window.NativeBridge) {
                    NativeBridge.onShowModal(modalId, String(title || 'Выбор'), JSON.stringify(serialized), '');
                }
            }

            window.__prismModalSelect = function(modalId, idx) {
                var m = _modals[modalId];
                delete _modals[modalId];
                if (!m) return;
                var item = m.items[idx];
                if (m.onSelect && item !== undefined) {
                    try { m.onSelect(item, idx); }
                    catch(e) { if (window.NativeBridge) NativeBridge.onLog('Select: ' + (e && e.message ? e.message : e)); }
                }
            };
            window.__prismModalClose = function(modalId) {
                var m = _modals[modalId];
                delete _modals[modalId];
                if (m && m.onClose) {
                    try { m.onClose(); } catch(e) {}
                }
            };

            function runCode(label, code) {
                try { (0, eval)(code); }
                catch(e) {
                    if (window.NativeBridge) NativeBridge.onLog('Ошибка [' + label + ']: ' + (e && e.message ? e.message : e));
                }
            }

            window.__prismRunPlugin = function(url, code) {
                runCode(url, code);
            };

            window.__prismFinishBoot = function() {
                window.appready = true;
                appListener.send('app', { type: 'ready' });
            };

            window.Lampa = makeSafeProxy({
                Manifest: makeSafeProxy({
                    app_version: '3.0.0',
                    app_digital: 300,
                    css_version: '3.0.0',
                    cub_domain: 'cub.best',
                    cub_site: 'cub.best',
                    plugins: []
                }),
                Listener: appListener,
                Storage: Storage,
                Reguest: Reguest,
                Network: makeSafeProxy({
                    silent: function(url, ok, err) { new Reguest().silent(url, ok, err); },
                    native: function(url, ok, err) { new Reguest().native(url, ok, err); }
                }),
                Platform: makeSafeProxy({
                    is: function(p) { return p === 'android'; },
                    get: function() { return 'android'; },
                    screen: function() { return 'mobile'; },
                    version: function() { return '1.2.1'; },
                    tv: function() { return false; },
                    desktop: function() { return false; },
                    mouse: function() { return false; }
                }),
                Lang: makeSafeProxy({
                    translate: function(k) { return k; },
                    add: noop
                }),
                Template: makeSafeProxy({
                    add: function(name, html) { Templates[name] = html; },
                    get: function(name, vars, likeHtml) {
                        var h = Templates[name] || '<div class="selector"></div>';
                        return likeHtml ? h : $(h);
                    },
                    js: function(name) {
                        var h = Templates[name] || '<div class="selector"></div>';
                        return $(h)[0];
                    },
                    all: function() { return Templates; }
                }),
                Component: makeSafeProxy({
                    add: function(name, creator) { Components[name] = creator; },
                    get: function(name) { return Components[name]; }
                }),
                Activity: makeSafeProxy({
                    listener: makeEmitter(),
                    active: function() {
                        return ActiveActivityObj || {
                            component: 'full',
                            card: {},
                            activity: { render: function() { return $(_fullRoot); } }
                        };
                    },
                    render: function() { return $(_fullRoot); },
                    push: function(obj) {
                        ActiveActivityObj = obj;
                        var Creator = Components[obj && obj.component];
                        if (!Creator) {
                            if (window.NativeBridge) NativeBridge.onNotify('Открыт компонент: ' + ((obj && obj.title) || 'плагин'));
                            return;
                        }
                        try {
                            var comp = new Creator(obj);
                            var containerEl = document.createElement('div');
                            var fakeActivity = makeSafeProxy({
                                render: function() { return $(containerEl); },
                                loader: noop,
                                empty: noop,
                                toggle: noop,
                                listener: makeEmitter()
                            });
                            comp.activity = comp.activity || fakeActivity;
                            if (comp.create) {
                                var created = comp.create();
                                if (created) $(containerEl).append(created);
                            }
                            if (comp.start) comp.start();
                            setTimeout(function() {
                                var selectors = $(containerEl).find('.selector');
                                if (!selectors.length && comp.render) selectors = $(comp.render()).find('.selector');
                                var items = [];
                                selectors.each(function(i, el) {
                                    var t = $(el).text().replace(/\s+/g, ' ').trim();
                                    if (t) items.push({ title: t, _node: el });
                                });
                                if (items.length) {
                                    presentModalList(obj.title || 'Выбор', items, function(chosen) {
                                        if (chosen._node) $(chosen._node).trigger('hover:enter').trigger('click');
                                    }, function() { if (comp.destroy) comp.destroy(); });
                                }
                            }, 600);
                        } catch(e) {
                            if (window.NativeBridge) NativeBridge.onLog('Activity(' + (obj && obj.component) + '): ' + (e && e.message ? e.message : e));
                        }
                    },
                    back: noop,
                    backward: noop,
                    replace: function(o) { window.Lampa.Activity.push(o); }
                }),
                Select: makeSafeProxy({
                    show: function(params) {
                        var p = params || {};
                        presentModalList(p.title || 'Выбор', p.items || [], p.onSelect, p.onBack || p.onCancel);
                    },
                    close: noop
                }),
                Modal: makeSafeProxy({
                    open: function(params) {
                        var p = params || {};
                        var htmlText = p.html ? $(p.html).text().replace(/\s+/g, ' ').trim() : '';
                        var selectors = p.html ? $(p.html).find('.selector') : [];
                        var items = [];
                        if (selectors && selectors.each) {
                            selectors.each(function(i, el) {
                                var t = $(el).text().replace(/\s+/g, ' ').trim();
                                if (t) items.push({ title: t, _node: el });
                            });
                        }
                        var modalId = nextId('modal_');
                        var serialized = items.map(function(it, i) { return { index: i, title: it.title, subtitle: '', selected: false, separator: false }; });
                        _modals[modalId] = {
                            items: items,
                            onSelect: function(ch) { if (ch._node) $(ch._node).trigger('hover:enter').trigger('click'); },
                            onClose: p.onBack
                        };
                        if (window.NativeBridge) {
                            NativeBridge.onShowModal(modalId, String(p.title || 'Плагин'), JSON.stringify(serialized), htmlText);
                        }
                    },
                    close: noop,
                    update: noop
                }),
                Settings: makeSafeProxy({ listener: makeEmitter(), main: noop }),
                SettingsApi: (function() {
                    var _comps = {};
                    var _compOrder = [];
                    var _onChanges = {};
                    var _syncTimer = null;

                    function ensureComp(id, name) {
                        if (!_comps[id]) {
                            _comps[id] = { id: id, name: name || id, params: [] };
                            _compOrder.push(id);
                        } else if (name) {
                            _comps[id].name = name;
                        }
                        return _comps[id];
                    }

                    function scheduleSync() {
                        if (_syncTimer) clearTimeout(_syncTimer);
                        _syncTimer = setTimeout(function() {
                            if (!window.NativeBridge) return;
                            var payload = _compOrder.map(function(cid) {
                                var c = _comps[cid];
                                return {
                                    id: c.id,
                                    name: c.name,
                                    params: c.params.map(function(p) {
                                        var cur = Storage.get(p.name, p.defaultVal);
                                        return {
                                            name: p.name,
                                            title: p.title,
                                            description: p.description,
                                            type: p.type,
                                            value: String(cur === undefined || cur === null ? '' : cur),
                                            values: p.values || {}
                                        };
                                    })
                                };
                            }).filter(function(c) { return c.params.length > 0; });
                            NativeBridge.onPluginSettings(JSON.stringify(payload));
                        }, 80);
                    }

                    window.__prismUpdateSetting = function(name, strVal) {
                        var foundParam = null;
                        _compOrder.forEach(function(cid) {
                            _comps[cid].params.forEach(function(p) {
                                if (p.name === name) foundParam = p;
                            });
                        });
                        var typedVal = strVal;
                        if (foundParam && foundParam.type === 'toggle') {
                            typedVal = (strVal === 'true' || strVal === '1');
                        }
                        Storage.set(name, typedVal);
                        if (_onChanges[name]) {
                            try { _onChanges[name](typedVal); }
                            catch(e) { if (window.NativeBridge) NativeBridge.onLog('SettingsApi(' + name + '): ' + e.message); }
                        }
                        scheduleSync();
                    };

                    return makeSafeProxy({
                        addComponent: function(cfg) {
                            var c = cfg || {};
                            if (c.component) {
                                ensureComp(String(c.component), String(c.name || c.component));
                                scheduleSync();
                            }
                        },
                        addParam: function(cfg) {
                            var o = cfg || {};
                            var cid = String(o.component || 'plugins');
                            var p = o.param || {};
                            var f = o.field || {};
                            var pName = String(p.name || '');
                            if (!pName) return;
                            var comp = ensureComp(cid, cid);
                            var valuesMap = {};
                            if (p.values && typeof p.values === 'object') {
                                Object.keys(p.values).forEach(function(k) {
                                    valuesMap[String(k)] = String(p.values[k]);
                                });
                            }
                            var pObj = {
                                name: pName,
                                title: String(f.name || pName),
                                description: String(f.description || ''),
                                type: String(p.type || 'toggle'),
                                defaultVal: p.default !== undefined ? p.default : '',
                                values: valuesMap
                            };
                            comp.params = comp.params.filter(function(x) { return x.name !== pName; });
                            comp.params.push(pObj);
                            if (typeof o.onChange === 'function') _onChanges[pName] = o.onChange;
                            scheduleSync();
                        },
                        removeParam: function(cfg) {
                            var o = cfg || {};
                            if (o.component && _comps[o.component] && o.param && o.param.name) {
                                _comps[o.component].params = _comps[o.component].params.filter(function(x) { return x.name !== o.param.name; });
                                scheduleSync();
                            }
                        }
                    });
                })(),
                Params: makeSafeProxy({ listener: makeEmitter(), values: {}, select: noop, trigger: noop }),
                Controller: makeSafeProxy({
                    add: noop, toggle: noop, collectionSet: noop, collectionAppend: noop,
                    collectionFocus: noop, own: noop, clear: noop, enabled: function(){ return {}; }
                }),
                Account: makeSafeProxy({
                    logged: function() { return false; },
                    hasPremium: function() { return 0; },
                    showCubPremium: noop,
                    Api: makeSafeProxy({ plugins: function(ok) { if (ok) ok([]); } })
                }),
                Plugins: makeSafeProxy({
                    get: function() { return []; },
                    save: noop, remove: noop, add: noop
                }),
                TMDB: makeSafeProxy({
                    api: function(u) { return 'https://api.themoviedb.org/3/' + (u || ''); },
                    key: function() { return ''; },
                    image: function(u) { return 'https://image.tmdb.org/t/p/' + (u || ''); }
                }),
                Api: makeSafeProxy({
                    img: function(src, size) {
                        if (!src) return '';
                        if (String(src).indexOf('http') === 0) return src;
                        return 'https://image.tmdb.org/t/p/' + (size || 'w300') + src;
                    },
                    sources: {}
                }),
                Noty: makeSafeProxy({
                    show: function(msg) { if (window.NativeBridge) NativeBridge.onNotify(String(msg || '')); }
                }),
                Player: makeSafeProxy({
                    listener: makeEmitter(),
                    playlist: function(list) {
                        if (Array.isArray(list)) {
                            _playlist = list.map(function(it) {
                                return {
                                    title: String((it && (it.title || it.name)) || 'Видео'),
                                    url: String((it && (it.url || it.file || it.src)) || ''),
                                    season: Number((it && it.season) || 0),
                                    episode: Number((it && it.episode) || 0)
                                };
                            }).filter(function(x){ return !!x.url; });
                        }
                    },
                    play: function(data) {
                        var url = data && (data.url || data.file || data.src);
                        var title = (data && (data.title || data.name)) || 'Видео';
                        if (data && Array.isArray(data.playlist)) window.Lampa.Player.playlist(data.playlist);
                        if (url && window.NativeBridge) {
                            NativeBridge.onPlay(String(title), String(url), JSON.stringify(_playlist));
                        }
                    },
                    iptv: noop, runas: noop, callback: noop, closed: noop, close: noop, programReady: noop
                }),
                Base64: makeSafeProxy({
                    encode: function(s) {
                        try { return btoa(unescape(encodeURIComponent(String(s || '')))); } catch(e) { return ''; }
                    },
                    decode: function(s) {
                        try { return decodeURIComponent(escape(atob(String(s || '')))); } catch(e) { return ''; }
                    }
                }),
                Utils: makeSafeProxy({
                    time: function() { return Date.now(); },
                    hash: function(s) { s = String(s || ''); var h = 0; for(var i=0;i<s.length;i++){ h=((h<<5)-h)+s.charCodeAt(i); h|=0; } return Math.abs(h).toString(36); },
                    capitalizeFirstLetter: function(s) { s = String(s || ''); return s ? s.charAt(0).toUpperCase() + s.slice(1) : ''; },
                    secondsToTime: function(sec) { sec = Math.floor(sec || 0); var m = Math.floor(sec / 60), s = sec % 60; return m + ':' + (s < 10 ? '0' : '') + s; },
                    parseTime: function() { return { full: '', time: '00:00' }; },
                    bigNumberToShort: function(n) { return String(n || 0); },
                    protocol: function() { return 'https://'; },
                    isPWA: function() { return false; },
                    dcma: function() { return false; },
                    copyTextToClipboard: noop,
                    uid: function() { return 'prism_' + Math.random().toString(36).slice(2, 10); },
                    putScript: function(urls, ok, err) {
                        var list = Array.isArray(urls) ? urls : [urls];
                        var done = 0;
                        if (!list.length) { if (ok) ok(); return; }
                        list.forEach(function(u) {
                            asyncHttp(u, 'GET', {}, '',
                                function(txt) { runCode(u, txt); if (++done === list.length && ok) ok(); },
                                function() { if (++done === list.length) { if (err) err(); else if (ok) ok(); } }
                            );
                        });
                    },
                    putScriptAsync: function(urls) {
                        return new Promise(function(resolve) {
                            window.Lampa.Utils.putScript(urls, resolve, resolve);
                        });
                    }
                }),
                Arrays: makeSafeProxy({
                    clone: function(o) { return JSON.parse(JSON.stringify(o || {})); },
                    extend: $.extend,
                    getKeys: Object.keys,
                    insert: function(arr, idx, val) { if (Array.isArray(arr)) arr.splice(idx, 0, val); return arr; },
                    remove: function(arr, item) { if (Array.isArray(arr)) { var i = arr.indexOf(item); if (i !== -1) arr.splice(i, 1); } return arr; }
                }),
                Loading: makeSafeProxy({ start: noop, stop: noop }),
                Keypad: makeSafeProxy({ listener: makeEmitter() }),
                Bell: makeSafeProxy({ push: noop }),
                Layer: makeSafeProxy({ update: noop, visible: noop }),
                Background: makeSafeProxy({ change: noop, immediately: noop }),
                ContentRows: (function() {
                    var _rows = [];
                    function emitRows() {
                        if (!window.NativeBridge) return;
                        var serialized = _rows.filter(function(r) { return r.items && r.items.length > 0; });
                        NativeBridge.onContentRows(JSON.stringify(serialized));
                    }
                    function mapCard(it) {
                        if (!it || !it.id) return null;
                        return {
                            id: Number(it.id),
                            title: String(it.title || it.name || ''),
                            original_title: String(it.original_title || it.original_name || ''),
                            overview: String(it.overview || ''),
                            poster_path: String(it.poster_path || ''),
                            backdrop_path: String(it.backdrop_path || ''),
                            release_date: String(it.release_date || it.first_air_date || ''),
                            vote_average: Number(it.vote_average || 0),
                            type: (it.name && !it.title) || it.first_air_date || it.method === 'tv' ? 'tv' : 'movie'
                        };
                    }
                    return makeSafeProxy({
                        add: function(cfg) {
                            var r = cfg || {};
                            var rowId = String(r.name || nextId('row_'));
                            var rowTitle = String(r.title || rowId);
                            var entry = { id: rowId, title: rowTitle, items: [] };
                            _rows.push(entry);
                            if (Array.isArray(r.results)) {
                                entry.items = r.results.map(mapCard).filter(Boolean);
                                emitRows();
                            } else if (typeof r.create === 'function') {
                                try {
                                    r.create(function(res) {
                                        var arr = Array.isArray(res) ? res : (res && Array.isArray(res.results) ? res.results : []);
                                        entry.items = arr.map(mapCard).filter(Boolean);
                                        emitRows();
                                    });
                                } catch(e) {}
                            }
                        }
                    });
                })(),
                ParentalControl: makeSafeProxy({ query: function(ok) { if (ok) ok(); } }),
                PlayerIPTV: makeSafeProxy({ redrawChannel: noop }),
                DB: function() { return makeSafeProxy({ openDatabase: noop, get: function(){ return Promise.resolve(null); }, set: function(){ return Promise.resolve(); } }); },
                Input: makeSafeProxy({ edit: noop }),
                Empty: function() { return makeSafeProxy({ render: function(){ return $('<div></div>'); } }); },
                Endless: function() { return makeSafeProxy({ render: function(){ return $('<div></div>'); }, clear: noop }); },
                Explorer: function() { return makeSafeProxy({ render: function(){ return $('<div></div>'); }, clear: noop, appendFiles: noop, appendHead: noop }); },
                Status: function() { return makeSafeProxy({ append: noop, render: function(){ return $('<div></div>'); } }); },
                InteractionCategory: function() { return makeSafeProxy({ create: noop, render: function(){ return $('<div></div>'); } }); },
                InteractionMain: function() { return makeSafeProxy({ create: noop, render: function(){ return $('<div></div>'); } }); }
            });

            window.__prismDispatchFull = function(card) {
                _currentCardKey = (card.method || 'movie') + '_' + card.id;
                if (_renderButtons) _renderButtons.innerHTML = '';
                var fakeAct = makeSafeProxy({
                    render: function() { return $(_fullRoot); },
                    card: card,
                    movie: card
                });
                ActiveActivityObj = { component: 'full', card: card, movie: card, activity: fakeAct };
                var payload = { type: 'complite', data: { movie: card }, object: { movie: card, card: card, activity: fakeAct } };
                Lampa.Listener.send('full', payload);
                setTimeout(syncCardButtons, 80);
                setTimeout(syncCardButtons, 400);
            };

            window.__prismTriggerAction = function(actionId) {
                var node = _actions[actionId];
                if (!node) return;
                $(node).trigger('hover:enter').trigger('click');
                try { node.dispatchEvent(new Event('click', { bubbles: true })); } catch(e) {}
            };
        })();
        """.trimIndent()
    }

    inner class NativeJsBridge {
        @JavascriptInterface
        fun onCardActions(cardKey: String, actionsJson: String) {
            val actions = PluginBridgeParser.parseActions(cardKey, actionsJson, json)
            val current = _cardActionsByKey.value
            _cardActionsByKey.value = current + (cardKey to actions)
        }

        @JavascriptInterface
        fun onShowModal(modalId: String, title: String, optionsJson: String, message: String) {
            val opts = PluginBridgeParser.parseModalOptions(optionsJson, json)
            _activeModal.value = PluginUiModal(
                modalId = modalId,
                title = title.ifBlank { "Выбор" },
                options = opts,
                message = message
            )
        }

        @JavascriptInterface
        fun onPluginSettings(settingsJson: String) {
            _pluginSettings.value = PluginBridgeParser.parseSettings(settingsJson, json)
        }

        @JavascriptInterface
        fun onContentRows(rowsJson: String) {
            _pluginHomeRows.value = PluginBridgeParser.parseContentRows(rowsJson, json)
        }

        @JavascriptInterface
        fun onPlay(title: String, url: String, playlistJson: String) {
            val playlist = PluginBridgeParser.parsePlaylist(playlistJson, json)
            _playRequests.tryEmit(PluginPlayRequest(title = title, url = url, playlist = playlist))
        }

        @JavascriptInterface
        fun onNotify(msg: String) {
            if (msg.isNotBlank()) _notifications.tryEmit(msg)
        }

        @JavascriptInterface
        fun onLog(line: String) {
            if (line.isNotBlank()) appendLog(line)
        }

        @JavascriptInterface
        fun setStorage(key: String, value: String) {
            storagePrefs.edit().putString(key, value).apply()
        }

        @JavascriptInterface
        fun removeStorage(key: String) {
            storagePrefs.edit().remove(key).apply()
        }

        @JavascriptInterface
        fun httpRequest(reqId: String, url: String, method: String, headersJson: String, body: String) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                val safeReqId = JSONObject.quote(reqId)
                mainHandler.post {
                    evalJs("window.__prismHttpResolve && window.__prismHttpResolve($safeReqId, 400, '');")
                }
                return
            }
            scope.launch {
                val (code, respBody) = runCatching {
                    val hdrMap = runCatching {
                        json.parseToJsonElement(headersJson).jsonObject
                    }.getOrNull() ?: JsonObject(emptyMap())
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    hdrMap.forEach { (k, v) ->
                        val str = runCatching { v.jsonPrimitive.content }.getOrNull()
                        if (!str.isNullOrBlank()) reqBuilder.header(k, str)
                    }
                    if (method.equals("POST", ignoreCase = true)) {
                        val contentType = hdrMap["Content-Type"]?.jsonPrimitive?.content ?: "application/x-www-form-urlencoded"
                        reqBuilder.post(body.toRequestBody(contentType.toMediaTypeOrNull()))
                    } else {
                        reqBuilder.get()
                    }
                    pluginHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        resp.code to (resp.body?.string().orEmpty())
                    }
                }.getOrElse { ex ->
                    appendLog("HTTP ($url): ${ex.localizedMessage}")
                    0 to ""
                }

                val safeReqId = JSONObject.quote(reqId)
                val safeText = JSONObject.quote(respBody)
                mainHandler.post {
                    evalJs("window.__prismHttpResolve && window.__prismHttpResolve($safeReqId, $code, $safeText);")
                }
            }
        }
    }
}
