package com.lampa.nativeapp.plugin

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.asStringOrNull
import com.lampa.nativeapp.data.remote.escapeJson
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class PluginActionItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val cardKey: String = ""
)

data class PluginPlayRequest(
    val title: String,
    val url: String
)

/**
 * Headless WebView JS runtime that polyfills core `window.Lampa` APIs and routes
 * `Reguest` HTTP calls through OkHttp (bypassing CORS) so third-party Lampa JS plugins
 * can register card actions and trigger our native Media3 ExoPlayer.
 */
class PluginBridge(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var loadedUrls: List<String> = emptyList()
    @Volatile
    private var currentCardKey: String = ""

    private val _cardActionsByKey = MutableStateFlow<Map<String, List<PluginActionItem>>>(emptyMap())
    val cardActionsByKey: StateFlow<Map<String, List<PluginActionItem>>> = _cardActionsByKey.asStateFlow()

    private val _playRequests = MutableSharedFlow<PluginPlayRequest>(extraBufferCapacity = 4)
    val playRequests = _playRequests.asSharedFlow()

    private val _notifications = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notifications = _notifications.asSharedFlow()

    @SuppressLint("SetJavaScriptEnabled")
    fun syncPlugins(urls: List<String>) {
        if (urls == loadedUrls && webView != null) return
        loadedUrls = urls
        mainHandler.post {
            webView?.destroy()
            webView = null
            if (urls.isEmpty()) return@post

            val wv = WebView(context.applicationContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                addJavascriptInterface(NativeJsBridge(), "AndroidNativeBridge")
                webViewClient = WebViewClient()
            }
            webView = wv

            val scriptTags = urls.joinToString("\n") { u ->
                val escaped = u.replace("&", "&amp;").replace("\"", "&quot;")
                """<script src="$escaped" onerror="console.warn('Plugin load failed')"></script>"""
            }

            val html = """
                <!DOCTYPE html>
                <html>
                <head><meta charset="utf-8"></head>
                <body>
                <script>
                (function() {
                    const listeners = {};
                    const components = {};
                    const storage = {};
                    const pendingCallbacks = {};
                    let reqCounter = 1;

                    window.__lampaNativeHttpCallback = function(reqId, ok, statusCode, bodyText) {
                        const cb = pendingCallbacks[reqId];
                        if (!cb) return;
                        delete pendingCallbacks[reqId];
                        if (ok) {
                            let parsed = bodyText;
                            try { parsed = JSON.parse(bodyText); } catch (e) {}
                            cb.ok && cb.ok(parsed);
                        } else {
                            cb.err && cb.err({ status: statusCode, responseText: bodyText });
                        }
                    };

                    window.Lampa = {
                        Manifest: { app_version: '3.5.8', app_digital: 358, cub_domain: 'cub.best', plugins: [] },
                        Platform: { is: (p) => p === 'android', screen: () => false },
                        Lang: { translate: (k) => k, selected: () => true },
                        Storage: {
                            get: (k, d) => storage[k] !== undefined ? storage[k] : d,
                            set: (k, v) => { storage[k] = v; },
                            field: (k) => storage[k] !== undefined ? storage[k] : ''
                        },
                        Noty: {
                            show: (msg) => AndroidNativeBridge.onNotify(String(msg || ''))
                        },
                        Listener: {
                            follow: (ev, cb) => {
                                (ev || '').split(',').forEach(name => {
                                    const n = name.trim();
                                    if (!listeners[n]) listeners[n] = [];
                                    listeners[n].push(cb);
                                });
                            },
                            send: (ev, data) => {
                                (listeners[ev] || []).forEach(cb => {
                                    try { cb(data); } catch (e) {}
                                });
                            }
                        },
                        Component: {
                            add: (name, factory) => { components[name] = factory; },
                            get: (name) => components[name]
                        },
                        Player: {
                            play: (obj) => {
                                try {
                                    AndroidNativeBridge.onPlay(JSON.stringify(obj || {}));
                                } catch (e) {}
                            },
                            playlist: () => {}
                        },
                        Activity: {
                            push: (obj) => {
                                AndroidNativeBridge.onNotify('Открыт компонент плагина: ' + (obj && obj.component ? obj.component : ''));
                            },
                            active: () => ({})
                        },
                        Template: {
                            add: () => {},
                            get: () => document.createElement('div'),
                            string: () => ''
                        },
                        Reguest: function() {
                            const sendNative = (url, ok, err, postData) => {
                                const id = 'req_' + (reqCounter++);
                                pendingCallbacks[id] = { ok, err };
                                AndroidNativeBridge.httpRequest(id, String(url || ''), postData ? String(postData) : '');
                            };
                            this.silent = (url, ok, err, post) => sendNative(url, ok, err, post ? JSON.stringify(post) : '');
                            this.native = (url, ok, err, post) => sendNative(url, ok, err, post ? JSON.stringify(post) : '');
                            this.clear = () => {};
                        }
                    };
                    window.__lampaNativeRegisterAction = function(id, title, subtitle) {
                        AndroidNativeBridge.onAction(id, title, subtitle || '');
                    };
                    window.__lampaDispatchFull = function(cardKey, cardJson) {
                        const card = JSON.parse(cardJson);
                        AndroidNativeBridge.clearActions(cardKey);
                        window.Lampa.Listener.send('full', {
                            type: 'complite',
                            object: { card: card },
                            data: { movie: card }
                        });
                    };
                })();
                </script>
                $scriptTags
                </body>
                </html>
            """.trimIndent()

            wv.loadDataWithBaseURL("https://lampa.mx/", html, "text/html", "UTF-8", null)
        }
    }

    fun dispatchCardOpened(item: MediaItem) {
        val cardKey = item.uniqueKey
        currentCardKey = cardKey
        _cardActionsByKey.update { it + (cardKey to emptyList()) }

        val cardJson = buildString {
            append("{")
            append("\"id\":${item.id},")
            append("\"title\":\"${item.title.escapeJson()}\",")
            if (item.mediaType == MediaType.TV) {
                append("\"name\":\"${item.title.escapeJson()}\",")
            }
            append("\"original_title\":\"${item.originalTitle.escapeJson()}\",")
            append("\"release_date\":\"${item.releaseDate.escapeJson()}\"")
            append("}")
        }

        val escapedKey = cardKey.escapeJson()
        val escapedJson = cardJson.escapeJson()
        mainHandler.post {
            webView?.evaluateJavascript(
                "window.__lampaDispatchFull && window.__lampaDispatchFull(\"$escapedKey\", \"$escapedJson\");",
                null
            )
        }
    }

    fun destroy() {
        mainHandler.post {
            webView?.destroy()
            webView = null
        }
    }

    private inner class NativeJsBridge {
        @JavascriptInterface
        fun clearActions(cardKey: String) {
            _cardActionsByKey.update { it + (cardKey to emptyList()) }
        }

        @JavascriptInterface
        fun onAction(id: String, title: String, subtitle: String) {
            val key = currentCardKey
            _cardActionsByKey.update { map ->
                val list = map[key].orEmpty()
                if (list.any { it.id == id }) map
                else map + (key to (list + PluginActionItem(id = id, title = title, subtitle = subtitle, cardKey = key)))
            }
        }

        @JavascriptInterface
        fun onPlay(rawJson: String) {
            runCatching {
                val obj = json.parseToJsonElement(rawJson) as? JsonObject ?: return
                val url = obj["url"].asStringOrNull()?.takeIf { it.isNotBlank() } ?: return
                val title = obj["title"].asStringOrNull()?.takeIf { it.isNotBlank() } ?: "Видео"
                _playRequests.tryEmit(PluginPlayRequest(title = title, url = url))
            }
        }

        @JavascriptInterface
        fun onNotify(msg: String) {
            if (msg.isNotBlank()) _notifications.tryEmit(msg)
        }

        @JavascriptInterface
        fun httpRequest(reqId: String, url: String, postBody: String) {
            if (url.isBlank()) return
            Thread {
                val (ok, code, body) = runCatching {
                    val builder = Request.Builder().url(url)
                    if (postBody.isNotBlank()) {
                        builder.post(postBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    } else {
                        builder.get()
                    }
                    httpClient.newCall(builder.build()).execute().use { resp ->
                        Triple(resp.isSuccessful, resp.code, resp.body?.string().orEmpty())
                    }
                }.getOrElse { e ->
                    Triple(false, 0, e.localizedMessage ?: "Network error")
                }

                val jsBody = "\"${body.escapeJson()}\""
                val jsReqId = "\"${reqId.escapeJson()}\""
                mainHandler.post {
                    webView?.evaluateJavascript(
                        "window.__lampaNativeHttpCallback && window.__lampaNativeHttpCallback($jsReqId, $ok, $code, $jsBody);",
                        null
                    )
                }
            }.start()
        }
    }
}
