package com.statusify.android

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class DiscordLoginActivity : Activity() {
    companion object {
        const val EXTRA_TOKEN = "discord_token"
    }

    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var finished = false

    private val tokenPoller = object : Runnable {
        override fun run() {
            if (finished) return
            val js = """
                (function() {
                    try {
                        var t = localStorage.getItem('token');
                        if (!t) {
                            var f = document.createElement('iframe');
                            f.style.display = 'none';
                            document.body.appendChild(f);
                            t = f.contentWindow.localStorage.getItem('token');
                            f.remove();
                        }
                        return t || '';
                    } catch (e) {
                        return '';
                    }
                })();
            """.trimIndent()
            webView?.evaluateJavascript(js) { raw ->
                if (finished) return@evaluateJavascript
                val cleaned = raw
                    ?.trim()
                    ?.removeSurrounding("\"")
                    ?.replace("\\\"", "")
                    ?.trim()
                    .orEmpty()
                if (cleaned.length >= 30 && !cleaned.equals("null", ignoreCase = true)) {
                    completeWithToken(cleaned)
                } else {
                    handler.postDelayed(this, 1200L)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#09090C"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#141418"))
            setPadding(32, 24, 24, 24)
        }

        val title = TextView(this).apply {
            text = "Discord Login (Auto Token)"
            setTextColor(Color.WHITE)
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val cancelBtn = Button(this).apply {
            text = "Cancel"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#720D1D"))
            setOnClickListener {
                setResult(RESULT_CANCELED)
                finish()
            }
        }

        header.addView(title)
        header.addView(cancelBtn)

        val wv = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    handler.removeCallbacks(tokenPoller)
                    handler.postDelayed(tokenPoller, 800L)
                }
            }
        }

        root.addView(header)
        root.addView(wv)
        setContentView(root)

        webView = wv
        wv.loadUrl("https://discord.com/login")
        handler.postDelayed(tokenPoller, 1500L)
    }

    private fun completeWithToken(token: String) {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            webView?.clearCache(true)
        }
        val data = Intent().putExtra(EXTRA_TOKEN, token)
        setResult(RESULT_OK, data)
        finish()
    }

    override fun onDestroy() {
        finished = true
        handler.removeCallbacksAndMessages(null)
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}
