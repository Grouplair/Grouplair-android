package org.thoughtcrime.securesms.home.startconversation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.times
import network.loki.messenger.R
import org.thoughtcrime.securesms.home.startconversation.StartConversationDestination
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.ItemButton
import org.thoughtcrime.securesms.ui.adaptive.getAdaptiveInfo
import org.thoughtcrime.securesms.ui.components.AppBarCloseIcon
import org.thoughtcrime.securesms.ui.components.BasicAppBar
import org.thoughtcrime.securesms.ui.components.QrImage
import org.thoughtcrime.securesms.ui.components.annotatedStringResource
import org.thoughtcrime.securesms.ui.qaTag
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.ui.theme.PreviewTheme
import org.thoughtcrime.securesms.ui.theme.SessionColorsParameterProvider
import org.thoughtcrime.securesms.ui.theme.ThemeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StartConversationScreen(
    accountId: String,
    navigateTo: (StartConversationDestination) -> Unit,
    onClose: () -> Unit,
) {
    val isLandscape = getAdaptiveInfo().isLandscape

    Column(
        modifier = Modifier.background(
            LocalColors.current.backgroundSecondary,
            shape = MaterialTheme.shapes.small.copy(
                bottomStart = CornerSize(0.dp),
                bottomEnd = CornerSize(0.dp)
            )
        )
    ) {
        BasicAppBar(
            title = stringResource(R.string.conversationsStart),
            backgroundColor = Color.Transparent, // transparent to show the rounded shape of the container
            actions = { AppBarCloseIcon(onClose = onClose) },
            windowInsets = WindowInsets(0, 0, 0, 0), // Insets handled by the dialog
        )
        Surface(
            modifier = Modifier.nestedScroll(rememberNestedScrollInteropConnection()),
            color = LocalColors.current.backgroundSecondary
        ) {
            if (isLandscape) {
                LandscapeContent(accountId, navigateTo)
            } else {
                PortraitContent(accountId, navigateTo)
            }
        }
    }
}

@Composable
private fun PortraitContent(
    accountId: String,
    navigateTo: (StartConversationDestination) -> Unit
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        ActionList(navigateTo = navigateTo)
        QrPanel(
            accountId = accountId,
            modifier = Modifier
                .fillMaxWidth()
                .padding(LocalDimensions.current.spacing),
        )
    }
}

@Composable
private fun LandscapeContent(
    accountId: String,
    navigateTo: (StartConversationDestination) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth(),
    ) {
        // Left: independently scrollable actions list
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            ActionList(navigateTo = navigateTo)
        }

        // Right: QR panel, vertically centered, with square sizing
        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            QrPanel(
                accountId = accountId,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LocalDimensions.current.spacing)
                    .padding(bottom = LocalDimensions.current.spacing)
            )
        }

    }
}

@Composable
private fun QrPanel(
    accountId: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.widthIn(max = 420.dp),
    ) {
        Text(stringResource(R.string.accountIdYours), style = LocalType.current.xl)
        Spacer(modifier = Modifier.height(LocalDimensions.current.xxsSpacing))
        Text(
            text = stringResource(R.string.qrYoursDescription),
            color = LocalColors.current.textSecondary,
            style = LocalType.current.small
        )
        Spacer(modifier = Modifier.height(LocalDimensions.current.smallSpacing))
        BoxWithConstraints(modifier = Modifier) {
            val qrModifier = if (getAdaptiveInfo().isLandscape) {
                val shortest: Dp = min(maxWidth, maxHeight)
                val qrSide = (shortest * 0.70f).coerceIn(
                    LocalDimensions.current.minContentSize,
                    LocalDimensions.current.maxContentSize
                )
                Modifier.size(qrSide)
            } else {
                Modifier
            }
            QrImage(
                string = accountId,
                modifier = qrModifier
                    .qaTag(R.string.AccessibilityId_qrCode)
                    .aspectRatio(1f),
                icon = R.drawable.session
            )
        }
    }
}

@Composable
private fun ActionList(navigateTo: (StartConversationDestination) -> Unit) {
    val context = LocalContext.current
    val newMessageTitleTxt: String = context.resources.getQuantityString(R.plurals.messageNew, 1, 1)
    fun open(cls: Class<*>) = context.startActivity(android.content.Intent(context, cls))

    // Grouplair: contacts first, then grouplair (search first), communities last.
    SectionHeader(stringResource(R.string.sucsession_section_contacts))
    ActionItem(annotatedStringResource(newMessageTitleTxt), R.drawable.ic_message_square, R.string.AccessibilityId_messageNew) {
        navigateTo(StartConversationDestination.NewMessage)
    }
    ActionDivider()
    ActionItem(annotatedStringResource(R.string.sessionInviteAFriend), R.drawable.ic_user_round_plus, R.string.AccessibilityId_sessionInviteAFriendButton) {
        navigateTo(StartConversationDestination.InviteFriend)
    }

    SectionHeader(stringResource(R.string.sucsession_section_grouplair))
    ActionItem(annotatedStringResource(R.string.sucsession_find_groups), R.drawable.ic_search, R.string.qa_sucsession_generic) {
        open(org.thoughtcrime.securesms.grouplair.FindGroupsActivity::class.java)
    }
    ActionDivider()
    ActionItem(annotatedStringResource(R.string.sucsession_join_code_title), R.drawable.ic_link, R.string.qa_sucsession_generic) {
        open(org.thoughtcrime.securesms.grouplair.JoinByCodeActivity::class.java)
    }
    ActionDivider()
    // One "Create group" entry: name first, then bot or no bot
    ActionItem(annotatedStringResource(R.string.groupCreate), R.drawable.ic_users_group_custom, R.string.AccessibilityId_groupCreate) {
        navigateTo(StartConversationDestination.GroupDetails)
    }

    SectionHeader(stringResource(R.string.sucsession_section_communities))
    ActionItem(annotatedStringResource(R.string.communityJoin), R.drawable.ic_globe, R.string.AccessibilityId_communityJoin) {
        navigateTo(StartConversationDestination.JoinCommunity)
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = LocalType.current.base,
        color = LocalColors.current.textSecondary,
        modifier = Modifier.padding(
            start = LocalDimensions.current.spacing,
            end = LocalDimensions.current.spacing,
            top = LocalDimensions.current.smallSpacing,
            bottom = LocalDimensions.current.xxsSpacing,
        )
    )
}

@Composable
private fun ActionItem(
    text: androidx.compose.ui.text.AnnotatedString,
    iconRes: Int,
    qaTag: Int,
    onClick: () -> Unit,
) {
    ItemButton(
        text = text,
        textStyle = LocalType.current.xl,
        iconRes = iconRes,
        iconSize = LocalDimensions.current.iconMedium,
        minHeight = 50.dp,
        modifier = Modifier.qaTag(qaTag),
        onClick = onClick,
    )
}

@Composable
private fun ActionDivider() {
    Divider(
        paddingValues = PaddingValues(
            start = LocalDimensions.current.itemButtonIconSpacing + 2 * LocalDimensions.current.smallSpacing,
            end = LocalDimensions.current.smallSpacing
        )
    )
}

@Preview
@Composable
private fun PreviewStartConversationScreen(
    @PreviewParameter(SessionColorsParameterProvider::class) colors: ThemeColors
) {
    PreviewTheme(colors) {
        StartConversationScreen(
            accountId = "059287129387123",
            onClose = {},
            navigateTo = {}
        )
    }
}
