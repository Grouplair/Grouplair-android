package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupAvatarUploaderTest {
    private val g1 = AccountId("03" + "01".repeat(32))
    private val g2 = AccountId("03" + "02".repeat(32))
    private var stored: String? = null
    private val profiles = GroupProfiles(load = { stored }, save = { stored = it }, accountName = { "Alice" })
    private var n = 0
    private val seeds = mutableListOf<ByteArray>()
    private val uploads = mutableListOf<ByteArray>()

    private val uploader = GroupAvatarUploader(
        profiles = profiles,
        randomSeed = { ByteArray(32) { (++n).toByte() } },
        encrypt = { data, seed -> seeds += seed; (data + seed) to seed.copyOf(32) },
        upload = { cipher -> uploads += cipher; "http://f/${uploads.size}" },
        nowSeconds = { 500L },
    )

    @Test fun samePictureInTwoGroupsGetsDifferentKeysAndUrls() = runTest {
        val pic = byteArrayOf(9, 9, 9)
        uploader.setPicture(g1, pic)
        uploader.setPicture(g2, pic)
        val p1 = profiles.get(g1)
        val p2 = profiles.get(g2)
        assertFalse(p1.picKey!!.contentEquals(p2.picKey!!))
        assertFalse(p1.picUrl == p2.picUrl)
        assertFalse(seeds[0].contentEquals(seeds[1]))
    }

    @Test fun keepsTheNameAndStoresUrlKeyAndTime() = runTest {
        profiles.set(g1, GroupProfile("Spike G", null, null, 1))
        uploader.setPicture(g1, byteArrayOf(1))
        val p = profiles.get(g1)
        assertEquals("Spike G", p.name)
        assertEquals("http://f/1", p.picUrl)
        assertArrayEquals(ByteArray(32) { (it + 1).toByte() }, p.picKey)
        assertEquals(500L, p.updatedSeconds)
    }

    @Test fun renameKeepsThePicture() = runTest {
        uploader.setPicture(g1, byteArrayOf(1))
        uploader.setName(g1, "  New name ")
        val p = profiles.get(g1)
        assertEquals("New name", p.name)
        assertEquals("http://f/1", p.picUrl)
    }
}
