package org.thoughtcrime.securesms.accounts

import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import org.thoughtcrime.securesms.grouplair.ReportProblemActivity
import org.thoughtcrime.securesms.grouplair.ReportTour
import org.thoughtcrime.securesms.grouplair.TourSpotlight
import org.thoughtcrime.securesms.grouplair.VipGradient
import org.thoughtcrime.securesms.grouplair.screenRect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import network.loki.messenger.R
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.components.BaseBottomSheet
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Removes an inactive account: stop it (turning its push off first), then delete its folder. */
suspend fun removeAccount(context: Context, entry: AccountEntry) = withContext(Dispatchers.IO) {
    require(entry.slot != AccountSlots.MAIN)
    SlotRounds.release(context, entry.slot)
    if (entry.isSetUp) {
        SlotService.start(context, entry.slot, SlotService.ACTION_REMOVE)
        delay(9_000)
    }
    check(AppProcesses.killAndWait(context, listOf(entry.slot))) { "Account ${entry.slot} is still running, not removed" }
    AccountSwitcher(AccountSlots.realDataDir(context)).removeSlot(entry.slot)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AccountSwitcherSheet(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditProfile: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val dataDir = remember { AccountSlots.realDataDir(context) }
    var entries by remember { mutableStateOf(emptyList<AccountEntry>()) }
    var removing by remember { mutableStateOf(setOf<String>()) }
    var confirmRemove by remember { mutableStateOf<AccountEntry?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            entries = withContext(Dispatchers.IO) { AccountDirectory(dataDir).list() }
            delay(5_000)
        }
    }

    val tour = remember { ReportTour.get(context) }
    val tourStep by tour.step.collectAsState()
    var bugButton by remember { mutableStateOf<LayoutCoordinates?>(null) }

    BaseBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onDismiss) {
        // The accounts scroll when there are many; "Report a bug" always stays in view below them
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.sucsession_accounts),
                style = LocalType.current.h7,
                color = LocalColors.current.text,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )

            // Current account: highlighted card with its own actions.
            entries.firstOrNull { it.active }?.let { current ->
                CurrentAccountCard(
                    entry = current,
                    onEditProfile = { onDismiss(); onEditProfile() },
                    onShare = { onDismiss(); onShare() },
                    onSettings = { onDismiss(); onOpenSettings() },
                )
            }

            // Other accounts: tap to switch.
            val others = entries.filter { !it.active }
            Text(
                stringResource(R.string.grouplair_account_switch_to),
                style = LocalType.current.h8,
                color = LocalColors.current.text,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp)
            )
            Text(
                stringResource(R.string.grouplair_account_switch_hint),
                style = LocalType.current.small,
                color = LocalColors.current.textSecondary,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 6.dp)
            )
            for (entry in others) {
                AccountRow(
                    entry = entry,
                    busy = entry.slot in removing,
                    onClick = {
                        if (entry.slot !in removing) {
                            context.startActivity(AccountSwitchActivity.switchIntent(context, entry.slot, entry.meta?.accountId))
                        }
                        onDismiss()
                    },
                    onLongClick = { if (entry.slot !in removing) confirmRemove = entry },
                )
            }
            val full = entries.size >= 1 + AccountSlots.SLOTS.size
            SheetAction(
                text = stringResource(if (full) R.string.sucsession_account_full else R.string.sucsession_account_add),
                icon = R.drawable.ic_plus,
                enabled = !full
            ) {
                context.startActivity(AccountSwitchActivity.addAccountIntent(context))
                onDismiss()
            }
            if (others.isNotEmpty()) {
                Text(
                    stringResource(R.string.grouplair_account_remove_hint),
                    style = LocalType.current.extraSmall,
                    color = LocalColors.current.textSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
            }
        }
        ReportBugButton(Modifier.onGloballyPositioned { bugButton = it }) {
            context.startActivity(ReportProblemActivity.intent(context))
            onDismiss()
        }
        if (tourStep == ReportTour.Step.REPORT) TourSpotlight(target = { bugButton.screenRect() }, counter = 2,
            title = R.string.grouplair_tour_report, text = R.string.grouplair_tour_report_desc, corner = 16.dp) { tour.done(ReportTour.Step.REPORT) }
    }

    confirmRemove?.let { entry ->
        val name = entry.meta?.name ?: entry.meta?.accountId?.take(10) ?: ""
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = stringResource(R.string.sucsession_account_remove),
            text = if (entry.isSetUp) {
                stringResource(R.string.sucsession_account_remove_text, name, entry.meta?.accountId ?: "")
            } else {
                stringResource(R.string.sucsession_account_remove_empty)
            },
            buttons = listOf(
                DialogButtonData(
                    GetString(stringResource(R.string.sucsession_account_remove)),
                    color = LocalColors.current.danger,
                    onClick = {
                        removing = removing + entry.slot
                        // Not the sheet's scope: closing the sheet must not abort a half-done removal.
                        @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
                        kotlinx.coroutines.GlobalScope.launch(Dispatchers.Main) {
                            runCatching { removeAccount(context.applicationContext, entry) }.onFailure {
                                Log.w("AccountSwitcherSheet", "Account not removed", it)
                                Toast.makeText(context.applicationContext, R.string.grouplair_account_remove_failed, Toast.LENGTH_LONG).show()
                            }
                            removing = removing - entry.slot
                            entries = withContext(Dispatchers.IO) { AccountDirectory(dataDir).list() }
                        }
                    }
                ),
                DialogButtonData(GetString(stringResource(R.string.cancel))),
            )
        )
    }
}

@Composable
private fun AccountAvatar(entry: AccountEntry, name: String, size: Dp) {
    val bitmap = remember(entry.avatar, entry.meta?.updatedAt) {
        entry.avatar?.let { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() }
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(
            Modifier.size(size).clip(CircleShape).background(LocalColors.current.backgroundTertiary),
            contentAlignment = Alignment.Center
        ) {
            Text(name.take(1).uppercase(), style = LocalType.current.h8, color = LocalColors.current.text)
        }
    }
}

@Composable
private fun displayName(entry: AccountEntry): String =
    entry.meta?.name?.takeIf { it.isNotBlank() }
        ?: entry.meta?.accountId?.let { shortId(it) }
        ?: stringResource(R.string.sucsession_account_not_set_up)

private fun shortId(id: String) = id.take(6) + "…" + id.takeLast(4)

@Composable
private fun CurrentAccountCard(entry: AccountEntry, onEditProfile: () -> Unit, onShare: () -> Unit, onSettings: () -> Unit) {
    val accent = LocalColors.current.accent
    val name = displayName(entry)
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.5.dp, accent, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            AccountAvatar(entry, name, 52.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                    Text(stringResource(R.string.grouplair_account_current), style = LocalType.current.extraSmall, color = accent)
                }
                Text(name, style = LocalType.current.h8, color = LocalColors.current.text, maxLines = 1)
                entry.meta?.accountId?.let {
                    Text(shortId(it), style = LocalType.current.small, color = LocalColors.current.textSecondary, maxLines = 1)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardButton(stringResource(R.string.grouplair_account_edit_profile), R.drawable.ic_pencil, Modifier.weight(1f), onEditProfile)
            CardButton(stringResource(R.string.grouplair_account_share), R.drawable.ic_qr_code, Modifier.weight(1f), onShare)
            CardButton(stringResource(R.string.grouplair_account_settings), R.drawable.ic_settings, Modifier.weight(1f), onSettings)
        }
    }
}

@Composable
private fun CardButton(text: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LocalColors.current.backgroundSecondary)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = LocalColors.current.text, modifier = Modifier.size(20.dp))
        Text(text, style = LocalType.current.extraSmall, color = LocalColors.current.text, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountRow(entry: AccountEntry, busy: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val name = displayName(entry)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box {
            AccountAvatar(entry, name, 40.dp)
            if ((entry.meta?.unread ?: 0) > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape)
                        .background(LocalColors.current.accent)
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = LocalType.current.h8, color = LocalColors.current.text, maxLines = 1)
            val sub = when {
                busy -> "…"
                !entry.isSetUp -> stringResource(R.string.sucsession_account_not_set_up)
                else -> entry.meta?.accountId?.let { shortId(it) }
            }
            if (sub != null) Text(sub, style = LocalType.current.small, color = LocalColors.current.textSecondary, maxLines = 1)
        }
        if (!busy) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, LocalColors.current.accent, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(painterResource(R.drawable.ic_repeat_2), contentDescription = null, tint = LocalColors.current.accent, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.grouplair_account_switch), style = LocalType.current.small, color = LocalColors.current.accent)
            }
        }
    }
}

@Composable
private fun SheetAction(text: String, icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val color = if (enabled) LocalColors.current.text else LocalColors.current.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(LocalColors.current.backgroundTertiary),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        }
        Text(text, style = LocalType.current.large, color = color)
    }
}

/** Prominent on purpose (2026-12-28): two taps from the chat list. */
@Composable
private fun ReportBugButton(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp).then(modifier)
            .fillMaxWidth().clip(shape).background(VipGradient.button).border(1.dp, LocalColors.current.accent, shape)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(R.drawable.ic_bug), contentDescription = null, tint = VipGradient.text, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.grouplair_report_problem), style = LocalType.current.h8, color = VipGradient.text)
            Text(stringResource(R.string.grouplair_bug_button_desc), style = LocalType.current.small, color = VipGradient.textSoft)
        }
    }
}
