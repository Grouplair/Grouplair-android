package org.thoughtcrime.securesms.grouplair

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Machine messages between the Grouplair app and the grouplair bot: [MARKER] followed by one JSON object.
 */
object GrouplairProtocol {
    const val MARKER = "⟦gl1⟧"
    const val BOT_ID = "05deadbeefda0989372cb40c2a5348e74dfe622c07afd78527d4843624a1764931"
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ" // same as the bridge: no 0/O/1/I/L

    data class Reply(
        val id: String,
        val ok: Boolean,
        val status: String,
        val name: String,
        val actions: List<String> = emptyList(),
        val botAdmin: Boolean = false,
        val detail: String = "",
        val joinCode: String = "",
        val url: String = "",
        val group: String = "",
        val auth: String = "",
        /** Part 3: DM policy (off / vips / members), VIP group identities, whether we are VIP, VIP lookup result. */
        val dmPolicy: String = "",
        val vips: List<String> = emptyList(),
        val youVip: Boolean = false,
        val members: Map<String, String> = emptyMap(),
        /** VIP look (2026-12-23): our signed pass, and the looks VIPs show in a protected group. */
        val exp: Long = 0,
        val sig: String = "",
        val ownerSig: String = "",
        val looks: Map<String, VipLook> = emptyMap(),
        /** Join cooldown (2026-12-23): seconds until we may join another group. */
        val retryAfter: Long = 0,
    )

    /** Whether a chat belongs in the chat list: always, except the bot's while it has no real messages. */
    fun showsInList(address: String, lastMessage: String?): Boolean =
        !address.equals(BOT_ID, ignoreCase = true) || (lastMessage != null && !isMachine(lastMessage))

    fun isMachine(text: String?): Boolean = text?.startsWith(MARKER) == true

    fun joinRequest(id: String, code: String): String =
        MARKER + JsonObject(mapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("join"), "code" to JsonPrimitive(code)))

    /** Own ID groups (2026-12-15): the creator asks for the join code of a private group. */
    fun oregisterRequest(id: String, groupId: String): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("oregister"), "group" to JsonPrimitive(groupId)))

    /** Protected groups: the creator (real account) registers their derived group identity [member]. */
    fun gregisterRequest(id: String, groupId: String, proof: GroupIdentityProof): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("gregister"),
            "group" to JsonPrimitive(groupId), "member" to JsonPrimitive(proof.member),
            "member_ed" to JsonPrimitive(proof.memberEd), "sig" to JsonPrimitive(proof.sig)))

    /** Protected groups: join by [code] under the derived group identity [member]; the reply carries group + auth. */
    fun gjoinRequest(id: String, code: String, proof: GroupIdentityProof): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("gjoin"),
            "code" to JsonPrimitive(code), "member" to JsonPrimitive(proof.member),
            "member_ed" to JsonPrimitive(proof.memberEd), "sig" to JsonPrimitive(proof.sig)))

    /** Part 3, sent as our group identity: DM policy + VIP group identities of a protected group. */
    fun ginfoRequest(id: String, groupId: String): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("ginfo"), "group" to JsonPrimitive(groupId)))

    /** Part 3, admin group identity: set the DM policy (off / vips / members). */
    fun gsettingsRequest(id: String, groupId: String, dmPolicy: String): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("gsettings"),
            "group" to JsonPrimitive(groupId), "dm_policy" to JsonPrimitive(dmPolicy)))

    /** Part 3, sent from the VIP's real account: real IDs of the group's members. */
    fun viplookupRequest(id: String, groupId: String): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("viplookup"), "group" to JsonPrimitive(groupId)))

    /** VIP look, sent from the real account: a 7-day proof that we are VIP. */
    fun vippassRequest(id: String): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("vippass")))

    /** VIP look, sent from the real account: what protected groups may show ([inGroups] = false: nothing). */
    fun viplookRequest(id: String, look: VipLook, inGroups: Boolean): String =
        MARKER + JsonObject(linkedMapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("viplook"),
            "style" to JsonPrimitive(look.style), "color" to JsonPrimitive(look.color),
            "emoji" to JsonPrimitive(look.emoji), "groups" to JsonPrimitive(inGroups)))

    /** Owner only, from the real account: the bot posts [text] in the group in its own name. */
    fun gsayRequest(id: String, groupId: String, text: String, look: MessageLook?): String =
        MARKER + JsonObject(buildMap {
            put("id", JsonPrimitive(id)); put("op", JsonPrimitive("gsay")); put("group", JsonPrimitive(groupId))
            put("text", JsonPrimitive(text))
            look?.takeUnless { it.isPlain }?.let { put("look", JsonPrimitive(it.toJson())) }
        })

    /** Safety (2026-11-30): report a message ([hash]/[author]/[text]) or, without those, the whole protected group. */
    fun greportRequest(id: String, groupId: String, reason: String, details: String,
                       hash: String? = null, author: String? = null, text: String? = null): String =
        MARKER + JsonObject(buildMap {
            put("id", JsonPrimitive(id)); put("op", JsonPrimitive("greport")); put("group", JsonPrimitive(groupId))
            put("reason", JsonPrimitive(reason)); put("details", JsonPrimitive(details.take(1000)))
            hash?.let { put("hash", JsonPrimitive(it)) }
            author?.let { put("author", JsonPrimitive(it)) }
            text?.let { put("text", JsonPrimitive(it.take(2000))) }
        })

    fun capabilitiesRequest(id: String, groupId: String): String =
        MARKER + JsonObject(mapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive("capabilities"), "group" to JsonPrimitive(groupId)))

    fun modRequest(
        id: String, groupId: String, action: String,
        target: String? = null, hash: String? = null, minutes: Int? = null, reason: String? = null,
    ): String {
        val fields = linkedMapOf<String, kotlinx.serialization.json.JsonElement>(
            "id" to JsonPrimitive(id), "op" to JsonPrimitive("mod"), "group" to JsonPrimitive(groupId), "action" to JsonPrimitive(action),
        )
        target?.let { fields["target"] = JsonPrimitive(it) }
        hash?.let { fields["hash"] = JsonPrimitive(it) }
        minutes?.let { fields["minutes"] = JsonPrimitive(it) }
        reason?.let { fields["reason"] = JsonPrimitive(it) }
        return MARKER + JsonObject(fields)
    }

    fun publishRequest(id: String, groupId: String, name: String, description: String, nsfw: Boolean, captcha: String,
                       member: String? = null): String =
        MARKER + JsonObject(buildMap {
            put("id", JsonPrimitive(id)); put("op", JsonPrimitive("publish")); put("group", JsonPrimitive(groupId))
            put("name", JsonPrimitive(name)); put("description", JsonPrimitive(description)); put("nsfw", JsonPrimitive(nsfw))
            put("captcha", JsonPrimitive(captcha))
            member?.let { put("member", JsonPrimitive(it)) }
        })

    /** Reasons accepted by grouplair.com (gl_reports.reason). */
    val REPORT_REASONS = listOf("dead_link", "scam", "inappropriate", "underage", "spam", "other")

    fun reportRequest(id: String, listingId: Int, reason: String, details: String): String =
        MARKER + JsonObject(mapOf(
            "id" to JsonPrimitive(id), "op" to JsonPrimitive("report"), "listing" to JsonPrimitive(listingId),
            "reason" to JsonPrimitive(reason), "details" to JsonPrimitive(details),
        ))

    fun parseReply(text: String): Reply? {
        if (!isMachine(text)) return null
        val obj = runCatching { Json.parseToJsonElement(text.removePrefix(MARKER)).jsonObject }.getOrNull() ?: return null
        val id = obj["id"]?.jsonPrimitive?.content ?: return null
        val status = obj["status"]?.jsonPrimitive?.content ?: return null
        return Reply(
            id = id,
            ok = obj["ok"]?.jsonPrimitive?.booleanOrNull ?: false,
            status = status,
            name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
            actions = runCatching { obj["actions"]?.jsonArray?.map { it.jsonPrimitive.content } }.getOrNull().orEmpty(),
            botAdmin = obj["botAdmin"]?.jsonPrimitive?.booleanOrNull ?: false,
            detail = obj["detail"]?.jsonPrimitive?.content.orEmpty(),
            joinCode = obj["join_code"]?.jsonPrimitive?.content.orEmpty(),
            url = obj["url"]?.jsonPrimitive?.content.orEmpty(),
            group = obj["group"]?.jsonPrimitive?.content.orEmpty(),
            auth = obj["auth"]?.jsonPrimitive?.content.orEmpty(),
            dmPolicy = obj["dm_policy"]?.jsonPrimitive?.content.orEmpty(),
            vips = runCatching { obj["vips"]?.jsonArray?.map { it.jsonPrimitive.content } }.getOrNull().orEmpty(),
            youVip = obj["you_vip"]?.jsonPrimitive?.booleanOrNull ?: false,
            members = runCatching {
                obj["members"]?.jsonArray?.associate {
                    it.jsonObject["member"]!!.jsonPrimitive.content to it.jsonObject["real"]!!.jsonPrimitive.content
                }
            }.getOrNull().orEmpty(),
            exp = runCatching { obj["exp"]?.jsonPrimitive?.long }.getOrNull() ?: 0,
            sig = runCatching { obj["sig"]?.jsonPrimitive?.content }.getOrNull().orEmpty(),
            ownerSig = runCatching { obj["owner_sig"]?.jsonPrimitive?.content }.getOrNull().orEmpty(),
            retryAfter = runCatching { obj["retry_after"]?.jsonPrimitive?.long }.getOrNull() ?: 0,
            looks = runCatching {
                obj["looks"]?.jsonObject?.mapValues { (_, v) ->
                    v.jsonArray.map { it.jsonPrimitive.int }.let { (style, color, emoji) -> VipLook(style, color, emoji) }
                }
            }.getOrNull().orEmpty(),
        )
    }

    /** Uppercased 8-char code without spaces/hyphens, or null when it cannot be a grouplair code. */
    fun normalizeCode(input: String): String? {
        val c = input.uppercase().filter { it != ' ' && it != '-' }
        return c.takeIf { it.length == 8 && it.all { ch -> ch in ALPHABET } }
    }
}
