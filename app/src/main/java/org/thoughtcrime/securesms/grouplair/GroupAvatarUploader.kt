package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.encrypt.Attachments
import org.session.libsession.messaging.file_server.FileServerApis
import org.session.libsession.messaging.file_server.FileUploadApi
import org.session.libsession.utilities.TextSecurePreferences
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.api.server.ServerApiExecutor
import org.thoughtcrime.securesms.api.server.ServerApiRequest
import org.thoughtcrime.securesms.api.server.execute
import org.thoughtcrime.securesms.attachments.AttachmentProcessor
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Our name/picture in one protected group (spec §4 "per-group profile", §8): every picture is its own upload, encrypted
 * with a key from a fresh random seed — never the account avatar's deterministic key, never shared between groups.
 */
@Singleton
class GroupAvatarUploader(
    private val profiles: GroupProfiles,
    private val randomSeed: () -> ByteArray,
    private val encrypt: (data: ByteArray, seed: ByteArray) -> Pair<ByteArray, ByteArray>,
    private val upload: suspend (ciphertext: ByteArray) -> String,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    @Inject constructor(
        profiles: GroupProfiles,
        attachmentProcessor: AttachmentProcessor,
        executor: ServerApiExecutor,
        fileUploadApiFactory: FileUploadApi.Factory,
        prefs: TextSecurePreferences,
    ) : this(
        profiles = profiles,
        randomSeed = { ByteArray(32).also(SecureRandom()::nextBytes) },
        encrypt = { data, seed ->
            attachmentProcessor.encryptWithSeed(data, seed, Attachments.Domain.ProfilePic).let { it.ciphertext to it.key }
        },
        upload = { cipher ->
            val fileServer = prefs.alternativeFileServer ?: FileServerApis.DEFAULT_FILE_SERVER
            executor.execute(ServerApiRequest(fileServer = fileServer,
                api = fileUploadApiFactory.create(fileServer = fileServer, data = cipher, usedDeterministicEncryption = true,
                    customExpiresSeconds = null))).fileUrl
        },
    )

    /** [processed] = picture already scaled/converted for avatars (AttachmentProcessor.processAvatar). */
    suspend fun setPicture(groupId: AccountId, processed: ByteArray) {
        val (cipher, key) = encrypt(processed, randomSeed())
        val url = upload(cipher)
        val current = profiles.get(groupId)
        profiles.set(groupId, GroupProfile(current.name, url, key, nowSeconds()))
    }

    fun setName(groupId: AccountId, name: String) {
        val current = profiles.get(groupId)
        profiles.set(groupId, GroupProfile(name.trim(), current.picUrl, current.picKey, nowSeconds()))
    }
}
