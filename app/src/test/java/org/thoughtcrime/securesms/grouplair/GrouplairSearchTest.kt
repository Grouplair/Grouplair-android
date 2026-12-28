package org.thoughtcrime.securesms.grouplair

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GrouplairSearchTest {
    @Test fun searchPathEncodesQuery() {
        assertEquals("search?q=cats+%26+dogs&page=2&category=3", GrouplairSearchPaths.search("cats & dogs", 3, 2))
        assertEquals("search?q=&page=0", GrouplairSearchPaths.search("", null, 0))
    }

    @Test fun decodesServerReply() {
        // exact shape returned by grouplair-search
        val body = """{"items":[{"id":600,"name":"Hot pics","description":"d","category":"Other","members":54,"join_code":"6CTFUMWY","nsfw":1}],"page":0,"more":false}"""
        val r = Json { ignoreUnknownKeys = true }.decodeFromString(GrouplairSearchResponse.serializer(), body)
        assertEquals("6CTFUMWY", r.items.single().joinCode)
        assertEquals(true, r.items.single().isAdult)
        assertFalse(r.more)
    }

    @Test fun decodesOneGroup() {
        val body = """{"id":664,"name":"AI Talk","description":"d","category":"Technology & AI","members":4,"join_code":"47D76H9T","nsfw":0,"gid":"f0","protected":1}"""
        assertEquals(true, Json { ignoreUnknownKeys = true }.decodeFromString(GrouplairGroup.serializer(), body).hidesIds)
        assertEquals("group?code=47D76H9T", GrouplairSearchPaths.group("47D76H9T"))
    }

    @Test fun decodesCategories() {
        val body = """{"categories":[{"id":32,"name":"Other","nsfw":0,"count":4}]}"""
        val r = Json { ignoreUnknownKeys = true }.decodeFromString(GrouplairCategoriesResponse.serializer(), body)
        assertEquals(GrouplairCategory(32, "Other", 0, 4), r.categories.single())
    }

    @Test fun serverConstants() {
        assertEquals("https://grouplair.com", GrouplairSearchPaths.BASE_URL)
        assertEquals("8435bd1c6f8ed57d596a51017ce8dbcb283ad2b87feb49339a4d87c91ef7443a", GrouplairSearchPaths.X25519_PUBKEY)
    }
}
