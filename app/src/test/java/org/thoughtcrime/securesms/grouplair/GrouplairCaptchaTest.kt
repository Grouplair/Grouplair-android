package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrouplairCaptchaTest {
    @Test fun `captcha page and cloudflare are allowed`() {
        assertTrue(GrouplairCaptcha.isAllowedUrl("https://grouplair.com/app/captcha"))
        assertTrue(GrouplairCaptcha.isAllowedUrl("https://challenges.cloudflare.com/cdn-cgi/challenge-platform/x"))
    }

    @Test fun `other sites, plain http and look-alike hosts are blocked`() {
        assertFalse(GrouplairCaptcha.isAllowedUrl("http://grouplair.com/app/captcha"))
        assertFalse(GrouplairCaptcha.isAllowedUrl("https://evil.com/"))
        assertFalse(GrouplairCaptcha.isAllowedUrl("https://grouplair.com.evil.com/"))
        assertFalse(GrouplairCaptcha.isAllowedUrl("https://evilgrouplair.com/"))
        assertFalse(GrouplairCaptcha.isAllowedUrl("javascript:alert(1)"))
        assertFalse(GrouplairCaptcha.isAllowedUrl(""))
    }

    @Test fun `token is accepted only when sane`() {
        assertTrue(GrouplairCaptcha.isPlausibleToken("0.abcDEF-_123"))
        assertFalse(GrouplairCaptcha.isPlausibleToken(""))
        assertFalse(GrouplairCaptcha.isPlausibleToken("x".repeat(2049)))
    }
}
