package org.thoughtcrime.securesms.groups

import android.content.Context
import android.content.Intent
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.session.libsession.database.StorageProtocol
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2
import org.thoughtcrime.securesms.database.RecipientRepository
import org.thoughtcrime.securesms.util.AvatarUtils


@HiltViewModel(assistedFactory = GroupMembersViewModel.Factory::class)
class GroupMembersViewModel @AssistedInject constructor(
    @Assisted private val address: Address.Group,
    @param:ApplicationContext private val context: Context,
    private val storage: StorageProtocol,
    configFactory: ConfigFactoryProtocol,
    avatarUtils: AvatarUtils,
    recipientRepository: RecipientRepository,
    private val dmPolicy: org.thoughtcrime.securesms.grouplair.GroupDmPolicy,
    private val groupDms: org.thoughtcrime.securesms.grouplair.GroupDms,
    private val botChannel: org.thoughtcrime.securesms.grouplair.GrouplairBotChannel,
) : BaseGroupMembersViewModel(address, context, storage, configFactory, avatarUtils, recipientRepository) {

    // Grouplair: in a protected group a member is a group identity; a DM must come from OUR group identity
    private val isProtected = configFactory.isGrouplairProtected(address.accountId)
    /** Own ID group (2026-12-15): the admin's DM policy applies in the app before a normal real-ID chat opens. */
    private val isOwnId = !isProtected && configFactory.isGrouplairOwnId(address.accountId)
    /** Owner only: member group ID -> real Session ID, from the bot, kept in memory only. */
    private val realIds = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())
    private val _canSeeRealIds = kotlinx.coroutines.flow.MutableStateFlow(false)
    val canSeeRealIds: kotlinx.coroutines.flow.StateFlow<Boolean> get() = _canSeeRealIds
    private val _toasts = Channel<String>()
    val toasts get() = _toasts.receiveAsFlow()

    /** Members as shown: with their real ID after the owner asked for it. */
    val shownMembers: kotlinx.coroutines.flow.StateFlow<List<GroupMemberState>> =
        kotlinx.coroutines.flow.combine(members, realIds) { list, real ->
            list.map { m ->
                val hex = m.accountId.hexString
                if (hex !in real) m
                else m.copy(statusLabel = org.thoughtcrime.securesms.grouplair.GrouplairVipView.subtitle(m.statusLabel, real[hex]))
            }
        }.stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())

    init {
        if (isProtected || isOwnId) viewModelScope.launch {
            if (dmPolicy.refresh(address.accountId)) {
                // The bot answers a real-ID lookup only for the owner (2026-12-23), not for other VIPs
                _canSeeRealIds.value = isProtected && dmPolicy.youVip(address.accountId) &&
                    org.thoughtcrime.securesms.grouplair.VipLooks.current?.isOwner(storage.getUserPublicKey()) == true
            }
        }
    }

    private val _navigationActions = Channel<Intent>()
    val navigationActions get() = _navigationActions.receiveAsFlow()

    @AssistedFactory
    interface Factory {
        fun create(address: Address.Group): GroupMembersViewModel
    }

    /** Owner: fetch the members' real Session IDs from the bot (logged and rate-limited there). */
    fun onShowRealIds() {
        viewModelScope.launch(Dispatchers.Default) {
            val reply = botChannel.viplookup(address.accountId.hexString)
            if (reply?.status == "ok") realIds.value = reply.members
            else _toasts.send(context.getString(network.loki.messenger.R.string.grouplair_vip_lookup_failed))
        }
    }

    fun onMemberClicked(accountId: AccountId) {
        // Real IDs shown (owner): a normal chat from the own account to the member's real ID (spec §5b)
        realIds.value[accountId.hexString]?.let { real ->
            viewModelScope.launch(Dispatchers.Default) {
                _navigationActions.send(ConversationActivityV2.createIntent(context, Address.Standard(AccountId(real))))
            }
            return
        }
        if (isProtected || isOwnId) return onProtectedMemberClicked(accountId)
        viewModelScope.launch(Dispatchers.Default) {
            _navigationActions.send(ConversationActivityV2.createIntent(
                context, Address.Standard(accountId)
            ))
        }
    }

    private fun onProtectedMemberClicked(accountId: AccountId) {
        viewModelScope.launch(Dispatchers.Default) {
            val g = address.accountId
            val refusal = if (isOwnId) dmPolicy.ownIdRefusal(g, accountId.hexString) else {
                if (!dmPolicy.isFresh(g)) dmPolicy.refresh(g)
                dmPolicy.refusal(g, accountId.hexString)
            }
            if (refusal != null) {
                _toasts.send(context.getString(when (refusal) {
                    org.thoughtcrime.securesms.grouplair.GroupDmPolicy.Refusal.OFF -> network.loki.messenger.R.string.grouplair_dm_off
                    org.thoughtcrime.securesms.grouplair.GroupDmPolicy.Refusal.VIPS_ONLY -> network.loki.messenger.R.string.grouplair_dm_vips_only
                    org.thoughtcrime.securesms.grouplair.GroupDmPolicy.Refusal.NOT_MEMBER -> network.loki.messenger.R.string.grouplair_dm_not_member
                    org.thoughtcrime.securesms.grouplair.GroupDmPolicy.Refusal.UNKNOWN -> network.loki.messenger.R.string.grouplair_dm_unknown
                }))
                return@launch
            }
            if (isOwnId) { // own ID group: a normal chat between real IDs
                _navigationActions.send(ConversationActivityV2.createIntent(context, Address.Standard(accountId)))
                return@launch
            }
            groupDms.add(accountId.hexString, g) // before the thread opens: every send to this peer uses our group identity
            // A normal 1:1 thread is created through the Contacts config; group-DM peers never go there, so create it here
            storage.getOrCreateThreadIdFor(Address.Standard(accountId))
            _navigationActions.send(ConversationActivityV2.createIntent(context, Address.Standard(accountId)))
        }
    }
}
