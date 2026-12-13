package com.damar.aichat

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.view.MotionEvent
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.aspectRatio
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

private val headRe = Regex("<head\\b[^>]*>", RegexOption.IGNORE_CASE)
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
    val out = when {
        head != null -> html.replaceRange(head.range, head.value + meta)
        htmlRe.find(html) != null -> {
            val root = htmlRe.find(html)!!
            html.replaceRange(root.range, root.value + "<head>" + meta + "</head>")
        }
        else -> "<!doctype html><html><head>" + meta + "</head><body>" + html + "</body></html>"
    }
    // halaman buatan AI sering memakai 100vh/overflow:hidden sehingga terpotong
    return if (out.contains("</head>", ignoreCase = true)) {
        out.replace(closeHeadRe, fitCss + "</head>")
    } else {
        out + fitCss
    }
}

private val closeHeadRe = Regex("</head>", RegexOption.IGNORE_CASE)

private const val fitCss = "<style>html,body{height:auto!important;min-height:0!important;" +
    "max-height:none!important;overflow:visible!important}body{position:static!important}" +
    "body>*{max-height:none!important}</style>"

private val heightJs =
    "(function(){var b=document.body?document.body.scrollHeight:0;" +
        "var d=document.documentElement?document.documentElement.scrollHeight:0;" +
        "return Math.max(b,d);})()"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HtmlView(html: String, dark: Boolean, modifier: Modifier = Modifier, maxHeightDp: Int = 1200, fill: Boolean = false, ratio: Float? = null) {
    var heightDp by remember(fill) { mutableStateOf(140) }
    val bgColor = if (dark) 0xFF0B0C0F.toInt() else 0xFFFFFFFF.toInt()
    AndroidView(
        modifier = modifier.then(
            when {
                fill -> Modifier.fillMaxSize()
                ratio != null -> Modifier.fillMaxWidth().aspectRatio(ratio)
                else -> Modifier.fillMaxWidth().height(heightDp.dp)
            }
        ),
        factory = { ctx ->
            WebView(ctx).apply {
                var lastY = 0f
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false
                settings.loadWithOverviewMode = false
                settings.useWideViewPort = false
                isVerticalScrollBarEnabled = false
                setOnTouchListener { view, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            lastY = e.y
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dy = e.y - lastY
                            val atTop = !view.canScrollVertically(-1)
                            val atBottom = !view.canScrollVertically(1)
                            val block = !((dy > 0 && atTop) || (dy < 0 && atBottom))
                            view.parent?.requestDisallowInterceptTouchEvent(block)
                            lastY = e.y
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                                    false
                }
                setBackgroundColor(bgColor)
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val u = request.url.toString()
                        val blocked = u.startsWith("http://") || u.startsWith("https://") || u.startsWith("ftp:")
                        if (!blocked) return null
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        if (fill) return
                        val page = view.tag
                        for (delay in longArrayOf(120L, 400L, 900L, 1600L, 2600L, 3800L)) {
                            view.postDelayed(measure@{
                                if (view.tag !== page) return@measure
                                val byApi = view.contentHeight.toFloat()
                                view.evaluateJavascript(heightJs) { value ->
                                    // At device width the DOM already reports CSS pixels, not physical pixels.
                                    val css = value?.toFloatOrNull() ?: 0f
                                    val target = maxOf(css, byApi).toInt().coerceIn(72, maxHeightDp)
                                    if (view.tag === page && target > heightDp) {
                                        heightDp = target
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
                heightDp = 140
                view.setBackgroundColor(bgColor)
                view.loadDataWithBaseURL(null, wrapHtml(html, dark), "text/html", "utf-8", null)
            }
        }
    )
}
