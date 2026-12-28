package org.thoughtcrime.securesms.grouplair

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import network.loki.messenger.R
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType

/** Shows a [StatusEmoji], moving on Android 9+ unless the user turned system animations off. */
class StatusEmojiImageView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatImageView(context, attrs) {

    private var shown: StatusEmoji? = null
    private var accountId: String? = null
    private var follow: Job? = null
    private var scope: CoroutineScope? = null

    fun show(status: StatusEmoji?) {
        if (status == shown) return
        shown = status
        contentDescription = status?.let { context.getString(it.label) }
        setImageDrawable(null)
        if (status == null) return
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                setImageDrawable(ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, status.image)))
            } else {
                setImageBitmap(resources.openRawResource(status.image).use(BitmapFactory::decodeStream))
            }
            startIfAllowed()
        } catch (e: Exception) {
            Log.w("StatusEmoji", "Unable to show status emoji", e)
        }
    }

    /** List rows: follow this person's status while on screen; hides itself when there is none. */
    fun followAccount(hex: String?) {
        accountId = hex
        if (isAttachedToWindow) startFollowing() else applyStatus()
    }

    private fun applyStatus() {
        val status = StatusEmojis.current?.statusOf(accountId)
        show(status)
        isVisible = status != null
    }

    private fun startFollowing() {
        follow?.cancel()
        applyStatus()
        if (accountId == null) return
        val store = StatusEmojis.current ?: return
        follow = scope?.launch {
            // Also when someone's VIP pass or look changes: VIP emojis depend on it
            val vips = VipLooks.current?.state
            if (vips == null) store.state.collect { applyStatus() } else combine(store.state, vips) { _, _ -> }.collect { applyStatus() }
        }
    }

    private fun startIfAllowed() {
        if (Build.VERSION.SDK_INT < 28) return
        (drawable as? AnimatedImageDrawable)?.let {
            it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            if (isAttachedToWindow && ValueAnimator.areAnimatorsEnabled()) it.start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(Dispatchers.Main.immediate)
        if (accountId != null) startFollowing()
        startIfAllowed()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        if (Build.VERSION.SDK_INT >= 28) (drawable as? AnimatedImageDrawable)?.stop()
        super.onDetachedFromWindow()
    }
}

/** The status of the account with this ID, kept up to date; null when there is none. */
@Composable
fun rememberStatusEmoji(accountId: String?): StatusEmoji? {
    val store = StatusEmojis.current ?: return null
    val state by store.state.collectAsState()
    rememberVipLook(accountId) // VIP emojis appear and disappear with the VIP look
    return store.statusOf(accountId, state)
}

@Composable
fun StatusEmojiIcon(status: StatusEmoji, modifier: Modifier = Modifier) {
    AndroidView(modifier = modifier, factory = ::StatusEmojiImageView, update = { it.show(status) })
}

/** Inline content for a name title, or null when this account has no status. */
@Composable
fun statusEmojiContent(accountId: String?): (@Composable () -> Unit)? =
    rememberStatusEmoji(accountId)?.let { status ->
        { StatusEmojiIcon(status, Modifier.padding(start = 6.dp).size(24.dp)) }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusEmojiPicker(onDismiss: () -> Unit) {
    val store = StatusEmojis.current ?: return
    val state by store.state.collectAsState()
    val vipLooks = VipLooks.current
    val isVip = vipLooks?.state?.collectAsState()?.value?.let(vipLooks::isOwnVip) == true
    val isOwner = vipLooks?.state?.collectAsState()?.value?.let { s -> vipLooks.isOwner(store.ownHex(), s) } == true
    DisposableEffect(Unit) {
        vipLooks?.renewLater(ask = true) // a new VIP gets their pass here
        onDispose { vipLooks?.syncGroupLook(store.ownStatusId(withPass = true)) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.grouplair_status_title),
        text = stringResource(R.string.grouplair_status_description),
        content = {
          // The VIP options make it taller than a small screen
          Column(
            Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Spacer(Modifier.height(LocalDimensions.current.xsSpacing))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 4,
            ) {
                StatusEmoji.entries.filter { (!it.vip || isVip) && (!it.owner || isOwner) }.forEach { status ->
                    val shape = RoundedCornerShape(12.dp)
                    StatusEmojiIcon(
                        status,
                        Modifier
                            .clip(shape)
                            .clickable { store.setOwn(status); onDismiss() }
                            .border(
                                2.dp,
                                if (state.own == status.id) LocalColors.current.accent else Color.Transparent,
                                shape
                            )
                            .padding(8.dp)
                            .size(40.dp)
                    )
                }
            }
            Spacer(Modifier.height(LocalDimensions.current.smallSpacing))
            Text(
                text = stringResource(if (isVip) R.string.grouplair_status_later_vip else R.string.grouplair_status_later),
                style = LocalType.current.small,
                color = LocalColors.current.textSecondary,
                textAlign = TextAlign.Center,
            )
          }
        },
        buttons = listOf(
            DialogButtonData(
                text = GetString(R.string.grouplair_status_none),
                onClick = { store.setOwn(null); onDismiss() }
            ),
            DialogButtonData(text = GetString(R.string.close), onClick = onDismiss),
        )
    )
}
