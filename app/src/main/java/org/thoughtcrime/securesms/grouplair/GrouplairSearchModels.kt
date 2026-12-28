package org.thoughtcrime.securesms.grouplair

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URLEncoder

/** grouplair-search server, reached only via Session onion requests. */
object GrouplairSearchPaths {
    const val BASE_URL = "https://grouplair.com"
    const val X25519_PUBKEY = "8435bd1c6f8ed57d596a51017ce8dbcb283ad2b87feb49339a4d87c91ef7443a"

    fun search(query: String, categoryId: Int?, page: Int): String =
        "search?q=" + URLEncoder.encode(query, "UTF-8") + "&page=$page" + (categoryId?.let { "&category=$it" } ?: "")

    fun group(code: String): String = "group?code=" + URLEncoder.encode(code, "UTF-8")

    const val CATEGORIES = "categories"
}

@Serializable
data class GrouplairGroup(
    val id: Int,
    val name: String,
    val description: String = "",
    val category: String = "",
    val members: Int = 0,
    @SerialName("join_code") val joinCode: String,
    val nsfw: Int = 0,
    /** [JoinedGroups.hash] of the group ID. */
    val gid: String = "",
    /** 1 = members only see each other's group ID; only sent for a single group. */
    @SerialName("protected") val protectedFlag: Int = 0,
) {
    val hidesIds: Boolean get() = protectedFlag != 0
    val isAdult: Boolean get() = nsfw != 0
}

@Serializable
data class GrouplairSearchResponse(val items: List<GrouplairGroup>, val page: Int = 0, val more: Boolean = false)

@Serializable
data class GrouplairCategory(val id: Int, val name: String, val nsfw: Int = 0, val count: Int = 0)

@Serializable
data class GrouplairCategoriesResponse(val categories: List<GrouplairCategory>)
