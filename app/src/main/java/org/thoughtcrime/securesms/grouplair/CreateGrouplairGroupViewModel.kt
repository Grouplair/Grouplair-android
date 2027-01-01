package org.thoughtcrime.securesms.grouplair

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.session.libsession.messaging.groups.GroupManagerV2
import org.session.libsession.utilities.Address
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import javax.inject.Inject

/**
 * Grouplair: create a protected Grouplair group (bot admin, join code; Public = listed on grouplair.com).
 * With [CreateGrouplairGroupActivity.EXTRA_GROUP] set, an existing group is published instead (bot added if needed).
 */
@HiltViewModel
class CreateGrouplairGroupViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val groupManager: GroupManagerV2,
    private val channel: GrouplairBotChannel,
    private val storage: org.session.libsession.database.StorageProtocol,
) : ViewModel() {

    enum class Step { FORM, CREATING, ADDING_BOT, PUBLISHING, DONE, FAILED }

    data class UiState(
        val existingGroup: String? = null,
        val name: String = "",
        val description: String = "",
        val nsfw: Boolean = false,
        /** Hide member IDs (protected group, app only); off = own ID group (2026-12-15 default). */
        val hideIds: Boolean = false,
        /** Grouplair group: Public (listed on grouplair.com) or Private (join code only). */
        val publish: Boolean = true,
        val step: Step = Step.FORM,
        val groupAddress: Address.Group? = null,
        val publishStatus: String? = null,
        val joinCode: String = "",
        val url: String = "",
        /** Our name inside the new group; empty = the account name. */
        val selfName: String = "",
        /** New group whose description from step 1 is too short to be listed: ask for it here when it goes public. */
        val askDescription: Boolean = false,
    ) {
        val formValid get() = CreateGroupForm.canCreate(name, description, publish || existingGroup != null)
        val canSubmit get() = formValid && step == Step.FORM

        /** A new group that already exists must not look failed: people would make a second one. */
        fun failed(): UiState =
            if (existingGroup == null && groupAddress != null) copy(step = Step.DONE, publishStatus = NO_CODE) else copy(step = Step.FAILED)
    }

    private val _state = MutableStateFlow(UiState(
        existingGroup = savedState.get<String>(CreateGrouplairGroupActivity.EXTRA_GROUP),
        name = savedState.get<String>(CreateGrouplairGroupActivity.EXTRA_NAME).orEmpty(),
        description = savedState.get<String>(CreateGrouplairGroupActivity.EXTRA_DESCRIPTION).orEmpty(),
        askDescription = CreateGroupForm.descriptionMissing(
            savedState.get<String>(CreateGrouplairGroupActivity.EXTRA_DESCRIPTION).orEmpty(), publish = true) > 0,
    ))
    val state: StateFlow<UiState> = _state

    fun onName(v: String) = _state.update { it.copy(name = v.take(CreateGroupForm.MAX_NAME)) }
    fun onDescription(v: String) = _state.update {
        it.copy(description = if (it.existingGroup != null) v.take(CreateGroupForm.MAX_DESCRIPTION)
            else CreateGroupForm.fit(v, CreateGroupForm.MAX_GROUP_DESCRIPTION_BYTES))
    }
    fun onSelfName(v: String) = _state.update { it.copy(selfName = v.take(CreateGroupForm.MAX_NAME)) }
    fun onNsfw(v: Boolean) = _state.update { it.copy(nsfw = v) }
    fun onPublish(v: Boolean) = _state.update { it.copy(publish = v) }
    fun onHideIds(v: Boolean) = _state.update { it.copy(hideIds = v) }

    /** Whether submitting needs a captcha token first (anything that publishes on grouplair.com). */
    val needsCaptcha: Boolean get() = _state.value.let { it.publish || it.existingGroup != null }

    fun submit(captcha: String = "") {
        val s = _state.value
        if (!s.canSubmit) return
        viewModelScope.launch {
            try {
                when {
                    s.existingGroup != null -> publishExisting(s, AccountId(s.existingGroup), captcha)
                    s.hideIds -> createProtected(s, captcha)
                    else -> createOwnId(s, captcha)
                }
                Log.i("CreateGrouplairGroup", "done")
            } catch (e: Exception) {
                Log.w("CreateGrouplairGroup", "failed", e)
                _state.update { it.failed() }
            }
        }
    }

    /** Own ID group (2026-12-15): classic group with the bot as admin; Session users join by code too. */
    private suspend fun createOwnId(s: UiState, captcha: String) {
        val out = creator(s, captcha).createOwnIdGroup(s.name.trim(), s.description.trim(), public = s.publish) { stage, gid ->
            _state.update { it.copy(step = stepFor(stage), groupAddress = gid?.let(Address::Group) ?: it.groupAddress) }
        }
        _state.update { it.copy(step = Step.DONE, groupAddress = Address.Group(out.groupId), joinCode = out.joinCode,
            publishStatus = out.publishReply?.status ?: if (s.publish) "timeout" else null, url = out.publishReply?.url.orEmpty()) }
    }

    private fun creator(s: UiState, captcha: String) = GrouplairGroupCreator(groupManager, channel, storage) { gid, member ->
        channel.publish(gid.hexString, s.name.trim(), s.description.trim(), s.nsfw, captcha, member)
    }

    private fun stepFor(stage: GrouplairGroupCreator.Stage) = when (stage.also { Log.i("CreateGrouplairGroup", "stage $it") }) {
        GrouplairGroupCreator.Stage.CREATING -> Step.CREATING
        GrouplairGroupCreator.Stage.ADDING_BOT -> Step.ADDING_BOT
        GrouplairGroupCreator.Stage.PUBLISHING -> Step.PUBLISHING
    }

    /** Hidden ID group: protected Grouplair group (spec 2026-11-29 §1). */
    private suspend fun createProtected(s: UiState, captcha: String) {
        val out = creator(s, captcha).createGrouplairGroup(s.name.trim(), s.description.trim(), public = s.publish,
            selfName = s.selfName.trim().ifEmpty { null }) { stage, gid ->
            _state.update { it.copy(step = stepFor(stage), groupAddress = gid?.let(Address::Group) ?: it.groupAddress) }
        }
        _state.update { it.copy(step = Step.DONE, groupAddress = Address.Group(out.groupId), joinCode = out.joinCode,
            publishStatus = out.publishReply?.status ?: if (s.publish) "timeout" else null, url = out.publishReply?.url.orEmpty()) }
    }

    /** List an existing (classic) group: unchanged from before part 2 (part 4 decides its future). */
    private suspend fun publishExisting(s: UiState, groupId: AccountId, captcha: String) {
        val bot = AccountId(GrouplairProtocol.BOT_ID)
        _state.update { it.copy(step = Step.ADDING_BOT, groupAddress = Address.Group(groupId)) }
        runCatching { groupManager.inviteMembers(groupId, listOf(bot), shareHistory = false, isReinvite = false) }
        groupManager.promoteMember(groupId, listOf(bot), isRepromote = false)
        _state.update { it.copy(step = Step.PUBLISHING) }
        val reply = askUntilAdmin(CreateGroupForm.PUBLISH_RETRY_MS) {
            channel.publish(groupId.hexString, s.name.trim(), s.description.trim(), s.nsfw, captcha, null)
        }
        _state.update { it.copy(step = Step.DONE, publishStatus = reply?.status ?: "timeout",
            joinCode = reply?.joinCode.orEmpty(), url = reply?.url.orEmpty()) }
    }

    companion object {
        /** The group is there, but the bot could not be added or gave no join code. */
        const val NO_CODE = "no_code"
    }
}
