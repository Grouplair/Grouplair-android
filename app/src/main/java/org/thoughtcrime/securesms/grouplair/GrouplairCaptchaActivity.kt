package org.thoughtcrime.securesms.grouplair

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import network.loki.messenger.R

/**
 * Grouplair: shows the Turnstile captcha from grouplair.com and returns its token ([EXTRA_TOKEN]).
 * Only grouplair.com and challenges.cloudflare.com can load; no file or content access.
 */
class GrouplairCaptchaActivity : ComponentActivity() {

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportMultipleWindows(false)
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !GrouplairCaptcha.isAllowedUrl(request.url.toString())
        }
        web.addJavascriptInterface(Bridge(), "GrouplairApp")
        setContentView(web)
        web.loadUrl(GrouplairCaptcha.URL)
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onToken(token: String?) {
            runOnUiThread {
                if (GrouplairCaptcha.isPlausibleToken(token)) {
                    setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_TOKEN, token))
                    finish()
                }
            }
        }

        @JavascriptInterface
        fun onError() {
            runOnUiThread {
                Toast.makeText(this@GrouplairCaptchaActivity, R.string.sucsession_captcha_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        const val EXTRA_TOKEN = "token"
    }
}
