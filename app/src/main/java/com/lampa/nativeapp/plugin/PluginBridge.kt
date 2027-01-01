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
import kotlinx.serialization.json.JsonArray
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
}

/**
 * Hybrid headless WebView runtime implementing core Lampa JS APIs + jQuery/DOM shim
 * (`window.Lampa`, `$`, `Lampa.Reguest`, `Lampa.Select`, `Lampa.Modal`, `Lampa.Activity`,
 * `Lampa.Storage` persisted to SharedPreferences, `Lampa.Player`) and routing JS actions,
 * selection sheets, and playback playlists to native Jetpack Compose UI.
 */
class PluginBridge(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val storagePrefs = context.getSharedPreferences("prism_plugin_storage", Context.MODE_PRIVATE)

    private var webView: WebView? = null
    private var loadedUrls: List<String> = emptyList()
    private val cachedScripts = mutableMapOf<String, String>()
    private var lastCardItem: MediaItem? = null

    private val _cardActionsByKey = MutableStateFlow<Map<String, List<PluginActionItem>>>(emptyMap())
    val cardActionsByKey: StateFlow<Map<String, List<PluginActionItem>>> = _cardActionsByKey.asStateFlow()

    private val _activeModal = MutableStateFlow<PluginUiModal?>(null)
    val activeModal: StateFlow<PluginUiModal?> = _activeModal.asStateFlow()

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

        if (cleaned.isEmpty()) {
            _loadedPluginCount.value = 0
            return
        }

        scope.launch {
            val scripts = cleaned.mapNotNull { url ->
                val script = cachedScripts[url] ?: fetchScript(url)?.also { cachedScripts[url] = it }
                if (script == null) {
                    appendLog("Не удалось загрузить скрипт: $url")
                    null
                } else {
                    appendLog("Загружен плагин: $url (${script.length / 1024} KB)")
                    url to script
                }
            }
            _loadedPluginCount.value = scripts.size
            withContext(Dispatchers.Main) {
                initAndRun(scripts)
                lastCardItem?.let { dispatchCardOpened(it) }
            }
        }
    }

    fun dispatchCardOpened(item: MediaItem) {
        lastCardItem = item
        if (loadedUrls.isEmpty()) return
        val mediaJson = buildCardJson(item)
        mainHandler.post {
            evalJs("window.__prismDispatchFull && window.__prismDispatchFull($mediaJson);")
        }
    }

    fun triggerAction(actionId: String) {
        val safeId = escapeJsString(actionId)
        mainHandler.post {
            evalJs("window.__prismTriggerAction && window.__prismTriggerAction('$safeId');")
        }
    }

    fun selectModalItem(modalId: String, index: Int) {
        _activeModal.value = null
        val safeId = escapeJsString(modalId)
        mainHandler.post {
            evalJs("window.__prismModalSelect && window.__prismModalSelect('$safeId', $index);")
        }
    }

    fun dismissModal(modalId: String) {
        if (_activeModal.value?.modalId == modalId) {
            _activeModal.value = null
        }
        val safeId = escapeJsString(modalId)
        mainHandler.post {
            evalJs("window.__prismModalClose && window.__prismModalClose('$safeId');")
        }
    }

    fun clearLogs() {
        _pluginLogs.value = emptyList()
    }

    fun destroy() {
        mainHandler.post {
            webView?.destroy()
            webView = null
        }
    }

    private fun evalJs(script: String) {
        webView?.evaluateJavascript(script, null)
    }

    private fun appendLog(line: String) {
        val current = _pluginLogs.value
        val updated = (current + line).takeLast(40)
        _pluginLogs.value = updated
    }

    private fun fetchScript(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Prism/1.2.0 (Android)")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()

    private fun buildStorageInitJson(): String {
        val entries = storagePrefs.all.entries.mapNotNull { (k, v) ->
            val strVal = v?.toString() ?: return@mapNotNull null
            "\"${escapeJsString(k)}\":\"${escapeJsString(strVal)}\""
        }
        return "{${entries.joinToString(",")}}"
    }

    private fun buildCardJson(item: MediaItem): String {
        val type = item.mediaType.apiValue
        return """{
            "id": ${item.id},
            "method": "$type",
            "type": "$type",
            "title": "${escapeJsString(item.title)}",
            "name": "${escapeJsString(item.title)}",
            "original_title": "${escapeJsString(item.originalTitle)}",
            "original_name": "${escapeJsString(item.originalTitle)}",
            "release_date": "${escapeJsString(item.releaseDate)}",
            "first_air_date": "${escapeJsString(item.releaseDate)}",
            "imdb_id": "${escapeJsString(item.imdbId.orEmpty())}",
            "poster_path": "${escapeJsString(item.posterPath.orEmpty())}",
            "backdrop_path": "${escapeJsString(item.backdropPath.orEmpty())}",
            "vote_average": ${item.voteAverage},
            "overview": "${escapeJsString(item.overview)}"
        }""".trimIndent()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initAndRun(scripts: List<Pair<String, String>>) {
        webView?.destroy()
        val wv = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                    val lvl = msg.messageLevel()
                    if (lvl == ConsoleMessage.MessageLevel.ERROR || lvl == ConsoleMessage.MessageLevel.WARNING) {
                        appendLog("[JS ${lvl.name}] ${msg.message()}")
                    }
                    return true
                }
            }
            addJavascriptInterface(NativeJsBridge(), "NativeBridge")
        }
        webView = wv

        val storageInit = buildStorageInitJson()
        val html = buildString {
            append("<!DOCTYPE html><html><head><meta charset='utf-8'></head><body><script>")
            append(buildLampaRuntimeShim(storageInit))
            append("</script>")
            scripts.forEachIndexed { idx, (url, body) ->
                append("<script>")
                append("try { ")
                append(body)
                append(" } catch(e) { if (window.NativeBridge) NativeBridge.onLog('Plugin #" + idx + " (" + escapeJsString(url) + ") error: ' + (e && e.message ? e.message : e)); }")
                append("</script>")
            }
            append("<script>try { if (window.Lampa && Lampa.Listener) Lampa.Listener.send('app', { type: 'ready' }); } catch(e) {}</script>")
            append("</body></html>")
        }
        wv.webViewClient = object : WebViewClient() {}
        wv.loadDataWithBaseURL("https://lampa.mx/", html, "text/html", "UTF-8", null)
    }

    private fun buildLampaRuntimeShim(storageInitJson: String): String {
        return """
        (function() {
            var _actions = {};
            var _modals = {};
            var _httpCallbacks = {};
            var _seq = 1;
            var _playlist = [];
            var _storageCache = $storageInitJson || {};
            var _currentCardKey = '';
            var _renderButtons = null;

            function nextId(prefix) { return (prefix || 'id_') + (_seq++); }

            // Lightweight DOM node & jQuery-compatible wrapper
            function LNode(tag) {
                this._isLNode = true;
                this.tagName = (tag || 'div').toLowerCase();
                this._classes = {};
                this._attrs = {};
                this._data = {};
                this._css = {};
                this._text = '';
                this._children = [];
                this._parent = null;
                this._events = {};
            }

            LNode.prototype._emit = function(evt, extra) {
                var list = this._events[evt] || [];
                for (var i = 0; i < list.length; i++) {
                    try { list[i].call(this, { type: evt, target: this, currentTarget: this, preventDefault: function(){}, stopPropagation: function(){} }, extra); }
                    catch(e) { if (window.NativeBridge) NativeBridge.onLog('Handler error (' + evt + '): ' + (e && e.message ? e.message : e)); }
                }
            };

            LNode.prototype.getTextDeep = function() {
                var t = this._text ? String(this._text).trim() : '';
                var parts = t ? [t] : [];
                for (var i = 0; i < this._children.length; i++) {
                    var childText = this._children[i].getTextDeep ? this._children[i].getTextDeep() : '';
                    if (childText) parts.push(childText);
                }
                return parts.join(' ').replace(/\s+/g, ' ').trim();
            };

            LNode.prototype.matchSelector = function(sel) {
                if (!sel || typeof sel !== 'string') return false;
                var parts = sel.split(',');
                for (var p = 0; p < parts.length; p++) {
                    var fullSel = parts[p].trim();
                    if (!fullSel) continue;
                    var tokens = fullSel.split(/\s+/);
                    var s = tokens[tokens.length - 1];
                    if (s.charAt(0) === '.') {
                        var cls = s.slice(1).split(/[.:[]/)[0];
                        if (this._classes[cls]) return true;
                    } else if (s.charAt(0) === '#') {
                        if (this._attrs.id === s.slice(1).split(/[.:[]/)[0]) return true;
                    } else {
                        if (this.tagName === s.split(/[.:[]/)[0].toLowerCase()) return true;
                    }
                }
                return false;
            };

            LNode.prototype.findList = function(sel, out) {
                out = out || [];
                for (var i = 0; i < this._children.length; i++) {
                    var c = this._children[i];
                    if (c.matchSelector && c.matchSelector(sel)) out.push(c);
                    if (c.findList) c.findList(sel, out);
                }
                return out;
            };

            function parseHtmlFragment(htmlStr) {
                var s = String(htmlStr || '').trim();
                var rootTagMatch = s.match(/^<([a-zA-Z0-9-]+)/);
                var node = new LNode(rootTagMatch ? rootTagMatch[1] : 'div');
                var classMatch = s.match(/\bclass\s*=\s*["']([^"']*)["']/i);
                if (classMatch) {
                    classMatch[1].split(/\s+/).forEach(function(c) { if (c) node._classes[c] = true; });
                }
                var idMatch = s.match(/\bid\s*=\s*["']([^"']*)["']/i);
                if (idMatch) node._attrs.id = idMatch[1];

                // Extract inner button/span/selector blocks for readable label extraction
                var cleanText = s.replace(/<svg[\s\S]*?<\/svg>/gi, ' ')
                                 .replace(/<style[\s\S]*?<\/style>/gi, ' ')
                                 .replace(/<script[\s\S]*?<\/script>/gi, ' ')
                                 .replace(/<[^>]+>/g, ' ')
                                 .replace(/&nbsp;/g, ' ')
                                 .replace(/&amp;/g, '&')
                                 .replace(/\s+/g, ' ').trim();
                node._text = cleanText;

                // Preserve common inner structural classes (.full-start__buttons, .selector, span)
                if (s.indexOf('full-start__buttons') !== -1 || s.indexOf('full-start-new__buttons') !== -1) {
                    var btnCont = new LNode('div');
                    btnCont._classes['full-start__buttons'] = true;
                    btnCont._classes['full-start-new__buttons'] = true;
                    btnCont._parent = node;
                    node._children.push(btnCont);
                }
                var subSelectorRegex = /<(div|span|a)[^>]*class=["']([^"']*(?:selector|item|button|title|text)[^"']*)["'][^>]*>([\s\S]*?)<\/\1>/gi;
                var m;
                while ((m = subSelectorRegex.exec(s)) !== null) {
                    var ch = new LNode(m[1]);
                    m[2].split(/\s+/).forEach(function(c) { if (c) ch._classes[c] = true; });
                    ch._text = m[3].replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
                    ch._parent = node;
                    node._children.push(ch);
                }
                return node;
            }

            function syncCardButtons() {
                if (!_renderButtons || !_currentCardKey || !window.NativeBridge) return;
                var list = [];
                var kids = _renderButtons._children || [];
                for (var i = 0; i < kids.length; i++) {
                    var ch = kids[i];
                    var label = ch.getTextDeep ? ch.getTextDeep() : '';
                    if (!label) label = ch._attrs['data-title'] || ch._attrs.title || '';
                    label = String(label || '').trim();
                    if (!label) continue;
                    if (!ch._prismActionId) ch._prismActionId = nextId('act_');
                    _actions[ch._prismActionId] = ch;
                    list.push({ id: ch._prismActionId, title: label.slice(0, 36), subtitle: '' });
                }
                NativeBridge.onCardActions(_currentCardKey, JSON.stringify(list));
            }

            function makeCollection(nodes) {
                var arr = nodes || [];
                var col = arr.slice();
                col.jquery = '3.7.1';
                col._isJQuery = true;

                function wrapOne(x) {
                    if (!x) return null;
                    if (x._isLNode) return x;
                    if (x._isJQuery) return x[0] || null;
                    if (typeof x === 'string') return parseHtmlFragment(x);
                    return null;
                }

                col.find = function(sel) {
                    var res = [];
                    col.forEach(function(n) { if (n.findList) n.findList(sel, res); });
                    return makeCollection(res);
                };
                col.children = function(sel) {
                    var res = [];
                    col.forEach(function(n) {
                        (n._children || []).forEach(function(c) {
                            if (!sel || (c.matchSelector && c.matchSelector(sel))) res.push(c);
                        });
                    });
                    return makeCollection(res);
                };
                col.parent = function() {
                    var res = [];
                    col.forEach(function(n) { if (n._parent) res.push(n._parent); });
                    return makeCollection(res);
                };
                col.closest = function(sel) {
                    var res = [];
                    col.forEach(function(n) {
                        var cur = n;
                        while (cur) {
                            if (cur.matchSelector && cur.matchSelector(sel)) { res.push(cur); break; }
                            cur = cur._parent;
                        }
                    });
                    return makeCollection(res);
                };
                col.eq = function(idx) {
                    return col[idx] ? makeCollection([col[idx]]) : makeCollection([]);
                };
                col.first = function() { return col.eq(0); };
                col.last = function() { return col.length ? col.eq(col.length - 1) : makeCollection([]); };
                col.each = function(fn) {
                    for (var i = 0; i < col.length; i++) fn.call(col[i], i, col[i]);
                    return col;
                };
                col.append = function(child) {
                    var items = (child && child._isJQuery) ? child : [wrapOne(child)];
                    col.forEach(function(p) {
                        items.forEach(function(ch) {
                            var cNode = wrapOne(ch);
                            if (cNode && p._children) {
                                cNode._parent = p;
                                p._children.push(cNode);
                            }
                        });
                        if (p === _renderButtons) syncCardButtons();
                    });
                    return col;
                };
                col.prepend = function(child) {
                    var items = (child && child._isJQuery) ? child : [wrapOne(child)];
                    col.forEach(function(p) {
                        items.forEach(function(ch) {
                            var cNode = wrapOne(ch);
                            if (cNode && p._children) {
                                cNode._parent = p;
                                p._children.unshift(cNode);
                            }
                        });
                        if (p === _renderButtons) syncCardButtons();
                    });
                    return col;
                };
                col.after = function(sibling) {
                    var sNode = wrapOne(sibling);
                    if (sNode && col[0] && col[0]._parent) {
                        var siblings = col[0]._parent._children;
                        var idx = siblings.indexOf(col[0]);
                        sNode._parent = col[0]._parent;
                        siblings.splice(idx + 1, 0, sNode);
                        if (col[0]._parent === _renderButtons) syncCardButtons();
                    }
                    return col;
                };
                col.before = col.after;
                col.prependTo = function(target) { $(target).prepend(col); return col; };
                col.appendTo = function(target) { $(target).append(col); return col; };
                col.remove = function() {
                    col.forEach(function(n) {
                        if (n._parent && n._parent._children) {
                            var idx = n._parent._children.indexOf(n);
                            if (idx !== -1) n._parent._children.splice(idx, 1);
                            if (n._parent === _renderButtons) syncCardButtons();
                        }
                    });
                    return col;
                };
                col.empty = function() {
                    col.forEach(function(n) { n._children = []; n._text = ''; if (n === _renderButtons) syncCardButtons(); });
                    return col;
                };
                col.text = function(val) {
                    if (val === undefined) return col[0] ? col[0].getTextDeep() : '';
                    col.forEach(function(n) { n._text = String(val); });
                    return col;
                };
                col.html = function(val) {
                    if (val === undefined) return col[0] ? col[0].getTextDeep() : '';
                    var parsed = wrapOne(val);
                    col.forEach(function(n) {
                        n._children = parsed ? [parsed] : [];
                        n._text = parsed ? parsed._text : String(val);
                    });
                    return col;
                };
                col.attr = function(k, v) {
                    if (v === undefined) return col[0] ? col[0]._attrs[k] : undefined;
                    col.forEach(function(n) { n._attrs[k] = v; });
                    return col;
                };
                col.data = function(k, v) {
                    if (v === undefined) return col[0] ? (col[0]._data[k] !== undefined ? col[0]._data[k] : col[0]._attrs['data-' + k]) : undefined;
                    col.forEach(function(n) { n._data[k] = v; });
                    return col;
                };
                col.addClass = function(cls) {
                    String(cls || '').split(/\s+/).forEach(function(c) { if (c) col.forEach(function(n) { n._classes[c] = true; }); });
                    return col;
                };
                col.removeClass = function(cls) {
                    String(cls || '').split(/\s+/).forEach(function(c) { if (c) col.forEach(function(n) { delete n._classes[c]; }); });
                    return col;
                };
                col.hasClass = function(cls) { return !!(col[0] && col[0]._classes[cls]); };
                col.toggleClass = function(cls, state) {
                    col.forEach(function(n) {
                        var has = !!n._classes[cls];
                        var next = state !== undefined ? !!state : !has;
                        if (next) n._classes[cls] = true; else delete n._classes[cls];
                    });
                    return col;
                };
                col.show = function() { return col.removeClass('hide'); };
                col.hide = function() { return col.addClass('hide'); };
                col.css = function(k, v) {
                    if (typeof k === 'string' && v === undefined) return col[0] ? col[0]._css[k] : '';
                    col.forEach(function(n) { if (typeof k === 'object') Object.assign(n._css, k); else n._css[k] = v; });
                    return col;
                };
                col.is = function(sel) { return !!(col[0] && col[0].matchSelector && col[0].matchSelector(sel)); };
                col.on = function(evts, selOrFn, maybeFn) {
                    var fn = typeof selOrFn === 'function' ? selOrFn : maybeFn;
                    if (typeof fn !== 'function') return col;
                    String(evts || '').split(/\s+/).forEach(function(ev) {
                        if (!ev) return;
                        col.forEach(function(n) {
                            if (!n._events[ev]) n._events[ev] = [];
                            n._events[ev].push(fn);
                        });
                    });
                    return col;
                };
                col.off = function(evts) {
                    if (!evts) { col.forEach(function(n) { n._events = {}; }); return col; }
                    String(evts).split(/\s+/).forEach(function(ev) { col.forEach(function(n) { delete n._events[ev]; }); });
                    return col;
                };
                col.trigger = function(ev, extra) {
                    col.forEach(function(n) { if (n._emit) n._emit(ev, extra); });
                    return col;
                };
                col.click = function(fn) { return fn ? col.on('click', fn) : col.trigger('click'); };
                col.blur = function() { return col; };
                col.focus = function() { return col.trigger('hover:focus'); };
                col.scrollTop = function() { return 0; };
                return col;
            }

            var _docRoot = new LNode('body');
            function $(arg, ctx) {
                if (!arg) return makeCollection([]);
                if (arg._isJQuery) return arg;
                if (arg._isLNode) return makeCollection([arg]);
                if (typeof arg === 'function') { setTimeout(arg, 0); return makeCollection([]); }
                if (typeof arg === 'string') {
                    var s = arg.trim();
                    if (s.charAt(0) === '<') return makeCollection([parseHtmlFragment(s)]);
                    var scopeNode = ctx ? $(ctx)[0] : _docRoot;
                    if (!scopeNode) return makeCollection([]);
                    return makeCollection(scopeNode.findList(s));
                }
                if (Array.isArray(arg)) return makeCollection(arg);
                return makeCollection([new LNode('div')]);
            }

            $.extend = function() {
                var target = arguments[0] || {};
                var deep = false, i = 1;
                if (typeof target === 'boolean') { deep = target; target = arguments[1] || {}; i = 2; }
                for (; i < arguments.length; i++) {
                    var src = arguments[i];
                    if (!src) continue;
                    Object.keys(src).forEach(function(k) {
                        if (deep && src[k] && typeof src[k] === 'object' && !Array.isArray(src[k])) {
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
                if (Array.isArray(obj)) {
                    for (var i = 0; i < obj.length; i++) if (fn.call(obj[i], i, obj[i]) === false) break;
                } else {
                    var keys = Object.keys(obj);
                    for (var j = 0; j < keys.length; j++) if (fn.call(obj[keys[j]], keys[j], obj[keys[j]]) === false) break;
                }
                return obj;
            };
            $.isArray = Array.isArray;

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
                            try { if (txt.trim().charAt(0) === '{' || txt.trim().charAt(0) === '[') parsed = JSON.parse(txt); } catch(e) {}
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

            // Route fetch() through native OkHttp to avoid CORS errors for plugins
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
                        function(err) {
                            reject(new Error('HTTP ' + (err && err.status ? err.status : 0)));
                        }
                    );
                });
            };

            // Route XMLHttpRequest through native OkHttp
            function NativeXHR() {
                this._headers = {};
                this.readyState = 0;
                this.status = 0;
                this.responseText = '';
            }
            NativeXHR.prototype.open = function(method, url) { this._method = method; this._url = url; this.readyState = 1; };
            NativeXHR.prototype.setRequestHeader = function(k, v) { this._headers[k] = v; };
            NativeXHR.prototype.abort = function() {};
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

            // Core Lampa Event Listener
            var _listeners = {};
            function makeEmitter() {
                var map = {};
                return {
                    follow: function(ev, fn) { if (!map[ev]) map[ev] = []; map[ev].push(fn); },
                    remove: function(ev, fn) { if (map[ev]) map[ev] = map[ev].filter(function(f){ return f !== fn; }); },
                    send: function(ev, data) {
                        (map[ev] || []).forEach(function(fn) {
                            try { fn(data); }
                            catch(e) { if (window.NativeBridge) NativeBridge.onLog('Listener(' + ev + ') error: ' + (e && e.message ? e.message : e)); }
                        });
                    }
                };
            }
            var appListener = makeEmitter();

            // Storage backed by Android SharedPreferences
            var storageListener = makeEmitter();
            var Storage = {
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
                remove: function(key) { delete _storageCache[key]; if (window.NativeBridge) NativeBridge.removeStorage(String(key)); }
            };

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
            Reguest.prototype.clear = function() {};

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
                    catch(e) { if (window.NativeBridge) NativeBridge.onLog('Select error: ' + (e && e.message ? e.message : e)); }
                }
            };
            window.__prismModalClose = function(modalId) {
                var m = _modals[modalId];
                delete _modals[modalId];
                if (m && m.onClose) {
                    try { m.onClose(); } catch(e) {}
                }
            };

            window.Lampa = {
                Manifest: { app_version: '1.2.0', app_digital: 300, css_version: '3.0.0', plugins: [] },
                Listener: appListener,
                Storage: Storage,
                Reguest: Reguest,
                Network: {
                    silent: function(url, ok, err) { new Reguest().silent(url, ok, err); },
                    native: function(url, ok, err) { new Reguest().native(url, ok, err); }
                },
                Platform: {
                    is: function(p) { return p === 'android'; },
                    tv: function() { return false; },
                    desktop: function() { return false; },
                    mouse: function() { return false; }
                },
                Lang: {
                    translate: function(k) { return k; },
                    add: function() {}
                },
                Template: {
                    add: function(name, html) { Templates[name] = html; },
                    get: function(name, vars, raw) {
                        var h = Templates[name] || '<div class="selector"></div>';
                        return raw ? h : $(h);
                    }
                },
                Component: {
                    add: function(name, creator) { Components[name] = creator; },
                    get: function(name) { return Components[name]; }
                },
                Activity: {
                    listener: makeEmitter(),
                    active: function() { return ActiveActivityObj || { component: 'full', card: {}, activity: { render: function() { return $(); } } }; },
                    push: function(obj) {
                        ActiveActivityObj = obj;
                        var Creator = Components[obj && obj.component];
                        if (!Creator) {
                            if (window.NativeBridge) NativeBridge.onNotify('Открыт плагин: ' + (obj && obj.title ? obj.title : 'компонент'));
                            return;
                        }
                        try {
                            var comp = new Creator(obj);
                            var captured = [];
                            var rootNode = new LNode('div');
                            var fakeActivity = {
                                render: function() { return $(rootNode); },
                                loader: function() {},
                                empty: function() {},
                                toggle: function() {},
                                listener: makeEmitter()
                            };
                            comp.activity = comp.activity || fakeActivity;
                            if (comp.create) {
                                var created = comp.create();
                                if (created) $(rootNode).append(created);
                            }
                            if (comp.start) comp.start();
                            // Collect any selector nodes added asynchronously after 450ms
                            setTimeout(function() {
                                var selectors = $(rootNode).find('.selector');
                                if (!selectors.length && comp.render) selectors = $(comp.render()).find('.selector');
                                var items = [];
                                selectors.each(function(i, el) {
                                    var t = $(el).text().trim();
                                    if (t) items.push({ title: t, _node: el });
                                });
                                if (items.length) {
                                    presentModalList(obj.title || 'Выбор', items, function(chosen) {
                                        if (chosen._node && chosen._node._emit) {
                                            chosen._node._emit('hover:enter');
                                            chosen._node._emit('click');
                                        }
                                    }, function() { if (comp.destroy) comp.destroy(); });
                                }
                            }, 550);
                        } catch(e) {
                            if (window.NativeBridge) NativeBridge.onLog('Activity(' + (obj && obj.component) + ') error: ' + (e && e.message ? e.message : e));
                        }
                    },
                    back: function() {},
                    replace: function(o) { window.Lampa.Activity.push(o); }
                },
                Select: {
                    show: function(params) {
                        var p = params || {};
                        presentModalList(p.title || 'Выбор', p.items || [], p.onSelect, p.onBack || p.onCancel);
                    },
                    close: function() {}
                },
                Modal: {
                    open: function(params) {
                        var p = params || {};
                        var htmlText = p.html ? $(p.html).text().trim() : '';
                        var selectors = p.html ? $(p.html).find('.selector') : [];
                        var items = [];
                        if (selectors && selectors.each) {
                            selectors.each(function(i, el) {
                                var t = $(el).text().trim();
                                if (t) items.push({ title: t, _node: el });
                            });
                        }
                        var modalId = nextId('modal_');
                        var serialized = items.map(function(it, i) { return { index: i, title: it.title, subtitle: '', selected: false, separator: false }; });
                        _modals[modalId] = { items: items, onSelect: function(ch) { if (ch._node && ch._node._emit) { ch._node._emit('hover:enter'); ch._node._emit('click'); } }, onClose: p.onBack };
                        if (window.NativeBridge) {
                            NativeBridge.onShowModal(modalId, String(p.title || 'Плагин'), JSON.stringify(serialized), htmlText);
                        }
                    },
                    close: function() {},
                    update: function() {}
                },
                SettingsApi: { addComponent: function(){}, addParam: function(){}, removeParam: function(){} },
                Controller: { add: function(){}, toggle: function(){}, collectionSet: function(){}, collectionFocus: function(){}, enabled: function(){ return {}; } },
                Noty: {
                    show: function(msg) { if (window.NativeBridge) NativeBridge.onNotify(String(msg || '')); }
                },
                Player: {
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
                    callback: function() {},
                    closed: function() {}
                },
                Utils: {
                    time: function() { return Date.now(); },
                    hash: function(s) { var h=0; for(var i=0;i<s.length;i++){ h=((h<<5)-h)+s.charCodeAt(i); h|=0; } return Math.abs(h).toString(36); },
                    capitalizeFirstLetter: function(s) { s = String(s || ''); return s ? s.charAt(0).toUpperCase() + s.slice(1) : ''; },
                    secondsToTime: function(sec) { sec = Math.floor(sec || 0); var m = Math.floor(sec / 60), s = sec % 60; return m + ':' + (s < 10 ? '0' : '') + s; },
                    copyTextToClipboard: function() {},
                    uid: function() { return 'prism_' + Math.random().toString(36).slice(2, 10); }
                },
                Arrays: {
                    clone: function(o) { return JSON.parse(JSON.stringify(o || {})); },
                    extend: $.extend
                },
                Loading: { start: function(){}, stop: function(){} },
                Keypad: { listener: makeEmitter() },
                Bell: { push: function(){} }
            };

            window.__prismDispatchFull = function(card) {
                _currentCardKey = (card.method || 'movie') + '_' + card.id;
                var root = new LNode('div');
                root._classes['full-start'] = true;
                var btnRow = new LNode('div');
                btnRow._classes['full-start__buttons'] = true;
                btnRow._classes['full-start-new__buttons'] = true;
                btnRow._classes['full-start__buttons-scroll'] = true;
                btnRow._parent = root;
                root._children.push(btnRow);
                _renderButtons = btnRow;

                var fakeAct = {
                    render: function() { return $(root); },
                    card: card,
                    movie: card
                };
                ActiveActivityObj = { component: 'full', card: card, movie: card, activity: fakeAct };
                var payload = { type: 'complite', data: { movie: card }, object: { movie: card, card: card, activity: fakeAct } };
                Lampa.Listener.send('full', payload);
                setTimeout(syncCardButtons, 80);
                setTimeout(syncCardButtons, 400);
            };

            window.__prismTriggerAction = function(actionId) {
                var node = _actions[actionId];
                if (!node) return;
                if (node._emit) {
                    node._emit('hover:enter');
                    node._emit('click');
                }
            };
        })();
        """.trimIndent()
    }

    private fun escapeJsString(input: String): String =
        input
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("</", "<\\/")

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
                mainHandler.post {
                    evalJs("window.__prismHttpResolve && window.__prismHttpResolve('${escapeJsString(reqId)}', 400, '');")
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
                    httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                        resp.code to (resp.body?.string().orEmpty())
                    }
                }.getOrElse { ex ->
                    appendLog("HTTP ошибка ($url): ${ex.localizedMessage}")
                    0 to ""
                }

                val safeReqId = escapeJsString(reqId)
                val safeText = escapeJsString(respBody)
                mainHandler.post {
                    evalJs("window.__prismHttpResolve && window.__prismHttpResolve('$safeReqId', $code, '$safeText');")
                }
            }
        }
    }
}
