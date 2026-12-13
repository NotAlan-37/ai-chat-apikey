package com.damar.aichat

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import java.io.ByteArrayInputStream

private val headRe = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
private val htmlRe = Regex("<html[^>]*>", RegexOption.IGNORE_CASE)

fun wrapHtml(html: String, dark: Boolean): String {
    val fg = if (dark) "#F2F3F6" else "#0B0C10"
    val meta = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<style>html,body{margin:0;padding:0;background:transparent;color:" + fg + ";" +
        "font-family:-apple-system,system-ui,sans-serif;font-size:15px;line-height:1.5;word-wrap:break-word}" +
        "img{max-width:100%;height:auto;border-radius:8px}" +
        "table{border-collapse:collapse;width:100%;font-size:13.5px}" +
        "th,td{border:1px solid rgba(128,128,128,.35);padding:6px 8px;text-align:left}" +
        "pre,code{font-family:monospace;font-size:13px;white-space:pre-wrap;word-break:break-word}" +
        "a{color:#2F6BF6}h1,h2,h3{line-height:1.25}</style>"
    val head = headRe.find(html)
    if (head != null) return html.replaceRange(head.range, head.value + meta)
    val root = htmlRe.find(html)
    if (root != null) return html.replaceRange(root.range, root.value + "<head>" + meta + "</head>")
    return "<!doctype html><html><head>" + meta + "</head><body>" + html + "</body></html>"
}

private val heightJs =
    "(function(){var b=document.body?document.body.scrollHeight:0;" +
        "var d=document.documentElement?document.documentElement.scrollHeight:0;" +
        "return Math.max(b,d);})()"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlView(html: String, dark: Boolean, modifier: Modifier = Modifier, maxHeightDp: Int = 560, fill: Boolean = false) {
    var heightDp by remember(fill) { mutableStateOf(if (fill) 0 else 140) }
    val bgColor = if (dark) 0xFF0B0C0F.toInt() else 0xFFFFFFFF.toInt()
    AndroidView(
        modifier = modifier.then(if (fill) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(heightDp.dp)),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                isVerticalScrollBarEnabled = false
                setBackgroundColor(bgColor)
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val u = request.url.toString()
                        val blocked = u.startsWith("http://") || u.startsWith("https://") || u.startsWith("ftp:")
                        if (!blocked) return null
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        var best = 0
                        for (delay in longArrayOf(120L, 500L, 1200L, 2200L)) {
                            view.postDelayed({
                                view.evaluateJavascript(heightJs) { value ->
                                    val px = value?.trim()?.trim('"')?.toFloatOrNull() ?: 0f
                                    if (px > 0f) {
                                        val dp = (px / view.resources.displayMetrics.density).toInt() + 6
                                        if (dp > best) {
                                            best = dp
                                            heightDp = dp.coerceIn(72, maxHeightDp)
                                        }
                                    }
                                }
                            }, delay)
                        }
                    }
                }
            }
        },
        update = { view ->
            val stamp = dark.toString() + html
            if (view.tag != stamp) {
                view.tag = stamp
                view.setBackgroundColor(bgColor)
                view.loadDataWithBaseURL(null, wrapHtml(html, dark), "text/html", "utf-8", null)
            }
        }
    )
}
