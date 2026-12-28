package org.thoughtcrime.securesms.grouplair

import java.net.URI

/** Cloudflare Turnstile check on grouplair.com before publishing a group from the app. */
object GrouplairCaptcha {
    const val URL = "https://grouplair.com/app/captcha"
    private val ALLOWED_HOSTS = setOf("grouplair.com", "challenges.cloudflare.com")
    private val TOKEN = Regex("^[A-Za-z0-9._\\-:]{1,2048}$")

    /** The captcha WebView may only show the captcha page and Cloudflare's challenge, over https. */
    fun isAllowedUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme == "https" && uri.host?.lowercase() in ALLOWED_HOSTS
    }

    fun isPlausibleToken(token: String?): Boolean = token != null && TOKEN.matches(token)
}
