package com.lampa.nativeapp.plugin

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

data class PluginActionItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val pluginUrl: String = ""
)

data class PluginPlayRequest(
    val title: String,
    val url: String,
    val qualityMap: Map<String, String> = emptyMap(),
    val subtitlesUrl: String? = null
)

/**
 * Headless WebView JS runtime that polyfills core `window.Lampa` APIs so third-party
 * Lampa JS plugins (online balancers, extra buttons, etc.) can register actions and
 * trigger our native Media3 ExoPlayer without turning the whole UI into a web page.
 */
class PluginBridge(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var loadedUrls: List<String> = emptyList()

    private val _cardActions = MutableStateFlow<List<PluginActionItem>>(emptyList())
    val cardActions: StateFlow<List<PluginActionItem>> = _cardActions.asStateFlow()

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
                settings.allowUniversalAccessFromFileURLs = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                addJavascriptInterface(NativeJsBridge(), "AndroidNativeBridge")
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? = super.shouldInterceptRequest(view, request)
                }
            }
            webView = wv

            val scriptTags = urls.joinToString("\n") { u ->
                val escaped = u.replace("\"", "&quot;")
                """<script src="$escaped" onerror="console.warn('Plugin load failed: $escaped')"></script>"""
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
                            this.silent = (url, ok, err, post) => {
                                fetch(url, { method: post ? 'POST' : 'GET' })
                                    .then(r => r.json())
                                    .then(j => ok && ok(j))
                                    .catch(e => err && err(e));
                            };
                            this.clear = () => {};
                        }
                    };
                    window.__lampaNativeRegisterAction = function(id, title, subtitle) {
                        AndroidNativeBridge.onAction(id, title, subtitle || '');
                    };
                    window.__lampaDispatchFull = function(cardJson) {
                        const card = JSON.parse(cardJson);
                        AndroidNativeBridge.clearActions();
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

    fun dispatchCardOpened(cardJson: String) {
        _cardActions.value = emptyList()
        mainHandler.post {
            val escaped = cardJson.replace("\\", "\\\\").replace("'", "\\'")
            webView?.evaluateJavascript("window.__lampaDispatchFull && window.__lampaDispatchFull('$escaped');", null)
        }
    }

    fun testPluginReachable(url: String): Boolean {
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private inner class NativeJsBridge {
        @JavascriptInterface
        fun clearActions() {
            _cardActions.value = emptyList()
        }

        @JavascriptInterface
        fun onAction(id: String, title: String, subtitle: String) {
            val current = _cardActions.value.toMutableList()
            if (current.none { it.id == id }) {
                current.add(PluginActionItem(id = id, title = title, subtitle = subtitle))
                _cardActions.value = current
            }
        }

        @JavascriptInterface
        fun onPlay(rawJson: String) {
            runCatching {
                val obj = json.parseToJsonElement(rawJson).jsonObject
                val url = obj["url"]?.jsonPrimitive?.content ?: return
                val title = obj["title"]?.jsonPrimitive?.content ?: "Видео"
                _playRequests.tryEmit(PluginPlayRequest(title = title, url = url))
            }
        }

        @JavascriptInterface
        fun onNotify(msg: String) {
            if (msg.isNotBlank()) _notifications.tryEmit(msg)
        }
    }
}
