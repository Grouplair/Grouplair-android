package org.thoughtcrime.securesms.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import network.loki.messenger.BuildConfig
import network.loki.messenger.R
import org.thoughtcrime.securesms.grouplair.InviteProgress
import org.thoughtcrime.securesms.ui.ProBadgeText
import org.thoughtcrime.securesms.ui.SearchBar
import org.thoughtcrime.securesms.ui.qaTag
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import org.thoughtcrime.securesms.ui.theme.PreviewTheme
import org.thoughtcrime.securesms.ui.theme.bold
import org.thoughtcrime.securesms.ui.theme.primaryBlue
import org.thoughtcrime.securesms.ui.theme.primaryOrange
import org.thoughtcrime.securesms.util.AvatarUIData
import org.thoughtcrime.securesms.util.AvatarUIElement

/**
 * A fully Compose implementation of the conversation top bar
 * with HorizontalPager for settings and dot indicators
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationAppBar(
    data: ConversationAppBarData,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    onSearchQueryClear: () -> Unit,
    onSearchCanceled: () -> Unit,
    onBackPressed: () -> Unit,
    onCallPressed: () -> Unit,
    onAvatarPressed: () -> Unit,
    switchConvoVersion: () -> Unit,
    modifier: Modifier = Modifier,
    onAddPeoplePressed: () -> Unit = {},
    inviteProgress: InviteProgress.State? = null,
    onRetryInvites: () -> Unit = {},
    onInviteProgressSeen: () -> Unit = {},
) {
    Column(modifier = modifier) {
        // cross fade between the default app bar and the search bar
        Crossfade(targetState = data.showSearch) { showSearch ->
            when(showSearch){
                false -> {
                    val pagerState = rememberPagerState(pageCount = { data.pagerData.size })

                    CenterAlignedTopAppBar(
                        title = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                var titleModifier: Modifier = Modifier
                                // we want the title to also open the UCS, but we will follow
                                // the logic for the avatar, so if the avatar isn't showing,
                                // do not apply the onClick
                                if(data.showAvatar) {
                                    titleModifier = titleModifier.clickable{ onAvatarPressed() }
                                }

                                ProBadgeText(
                                    modifier = titleModifier.qaTag(R.string.AccessibilityId_conversationTitle),
                                    text = data.title,
                                    showBadge = data.showProBadge,
                                    statusAccountId = data.statusAccountId,
                                    // The shared `pro-badge-icon` is on every badge in the app, and the
                                    // name text beside it renders unconditionally — so a test reaching
                                    // this badge by traversing to the *text* would pass whether or not
                                    // the badge was shown. This id addresses the badge itself, which is
                                    // the thing worth asserting.
                                    badgeQaTag = R.string.qa_conversation_header_pro_badge
                                )

                                val inviteText = inviteProgressText(inviteProgress)
                                if (inviteText != null) {
                                    Text(
                                        modifier = Modifier.padding(top = 2.dp),
                                        text = inviteText,
                                        maxLines = 1,
                                        color = LocalColors.current.accentText,
                                        style = LocalType.current.extraSmall
                                    )
                                } else if (data.pagerData.isNotEmpty()) {
                                    // Settings content pager
                                    ConversationSettingsPager(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .fillMaxWidth(0.8f),
                                        pages = data.pagerData,
                                        pagerState = pagerState
                                    )

                                    // Dot indicators
                                    PagerIndicator(
                                        modifier = Modifier.padding(top = 2.dp),
                                        pageCount = data.pagerData.size,
                                        currentPage = pagerState.currentPage
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            AppBarBackIcon(onBack = onBackPressed)
                        },
                        actions = {
                            if (BuildConfig.DEBUG) {
                                IconButton(
                                    onClick = switchConvoVersion
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_pro_sparkle_custom),
                                        contentDescription = null,
                                        modifier = Modifier.size(LocalDimensions.current.iconMedium)
                                    )
                                }
                            }

                            if (data.showCall) {
                                IconButton(
                                    onClick = onCallPressed
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_phone),
                                        contentDescription = stringResource(id = R.string.AccessibilityId_call),
                                        tint = LocalColors.current.text,
                                        modifier = Modifier.size(LocalDimensions.current.iconMedium)
                                    )
                                }
                            }

                            // Grouplair: group admins add people from here
                            if (data.showAddPeople) {
                                IconButton(onClick = onAddPeoplePressed) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_user_round_plus),
                                        contentDescription = stringResource(id = R.string.grouplair_add_people),
                                        tint = LocalColors.current.text,
                                        modifier = Modifier.size(LocalDimensions.current.iconMedium)
                                    )
                                }
                            }

                            // Avatar
                            if (data.showAvatar) {
                                Avatar(
                                    modifier = Modifier
                                        .qaTag(R.string.qa_conversation_avatar)
                                        .padding(
                                            start = if (data.showCall || data.showAddPeople) 0.dp else LocalDimensions.current.xsSpacing,
                                            end = LocalDimensions.current.xsSpacing
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = ripple(
                                                bounded = false,
                                                radius = LocalDimensions.current.iconLargeAvatar / 2
                                            ),
                                            onClick = onAvatarPressed
                                        ),
                                    size = LocalDimensions.current.iconLargeAvatar,
                                    data = data.avatarUIData
                                )
                            }
                        },
                        colors = appBarColors(LocalColors.current.background)
                    )
                }

                true -> {
                    Row(
                        modifier = Modifier
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                )
                            )
                            .padding(horizontal = LocalDimensions.current.smallSpacing)
                            .heightIn(min = LocalDimensions.current.appBarHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {

                        val focusRequester = remember { FocusRequester() }
                        LaunchedEffect (Unit) {
                            focusRequester.requestFocus()
                        }

                        SearchBar(
                            query = searchQuery,
                            onValueChanged = onSearchQueryChanged,
                            onClear = onSearchQueryClear,
                            placeholder = stringResource(R.string.search),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            backgroundColor = LocalColors.current.backgroundSecondary,
                        )

                        Spacer(Modifier.width(LocalDimensions.current.xsSpacing))

                        Text(
                            modifier = Modifier
                                .qaTag(R.string.qa_conversation_search_cancel)
                                .clickable {
                                    onSearchCanceled()
                                },
                            text = stringResource(R.string.cancel),
                            style = LocalType.current.large,
                        )
                    }
                }
            }

        }

        InviteProgressLine(inviteProgress, onRetryInvites, onInviteProgressSeen)
    }
}

/** Grouplair: takes the place of the member count while a big invite is going out. */
@Composable
private fun inviteProgressText(state: InviteProgress.State?): String? = when (state) {
    is InviteProgress.Sending -> stringResource(R.string.grouplair_invites_sending, state.done, state.total)
    is InviteProgress.Finished ->
        if (state.failed.isEmpty()) stringResource(R.string.grouplair_invites_sent, state.sent) else null
    null -> null
}

/** Thin line under the header while sending; a row with "Try again" when some invites failed. */
@Composable
private fun InviteProgressLine(state: InviteProgress.State?, onRetry: () -> Unit, onSeen: () -> Unit) {
    when (state) {
        is InviteProgress.Sending -> {
            val part by animateFloatAsState(if (state.total == 0) 0f else state.done.toFloat() / state.total, label = "invites")
            Box(Modifier.fillMaxWidth().height(3.dp).background(LocalColors.current.backgroundSecondary)) {
                Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(3.dp).background(LocalColors.current.accent))
            }
        }

        is InviteProgress.Finished -> if (state.failed.isEmpty()) {
            LaunchedEffect(state) {
                delay(5_000)
                onSeen()
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LocalColors.current.backgroundSecondary)
                    .padding(start = LocalDimensions.current.smallSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.grouplair_invites_failed, state.sent, state.failed.size),
                    color = LocalColors.current.text,
                    style = LocalType.current.base
                )
                Text(
                    modifier = Modifier
                        .clickable(onClick = onRetry)
                        .padding(LocalDimensions.current.xsSpacing),
                    text = stringResource(R.string.grouplair_invites_retry),
                    color = LocalColors.current.accentText,
                    style = LocalType.current.base.bold()
                )
                IconButton(onClick = onSeen) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_x),
                        contentDescription = stringResource(id = R.string.close),
                        tint = LocalColors.current.textSecondary,
                        modifier = Modifier.size(LocalDimensions.current.iconXSmall)
                    )
                }
            }
        }

        null -> Unit
    }
}

/**
 * Overall data class for convo app bar data
 */
data class ConversationAppBarData(
    val title: String,
    val pagerData: List<ConversationAppBarPagerData>,
    val showProBadge: Boolean = false,
    val statusAccountId: String? = null, // Grouplair: whose status emoji to show
    val showAvatar: Boolean = false,
    val showCall: Boolean = false,
    val showAddPeople: Boolean = false,
    val showSearch: Boolean = false,
    val avatarUIData: AvatarUIData
)

/**
 * Data class representing a pager item data
 */
data class ConversationAppBarPagerData(
    val title: String,
    val action: () -> Unit,
    @DrawableRes val icon: Int? = null,
    val qaTag: String? = null
)

/**
 * Horizontal pager for app bar
 */
@Composable
private fun ConversationSettingsPager(
    pages: List<ConversationAppBarPagerData>,
    pagerState: PagerState,
    modifier: Modifier = Modifier
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier,
    ) { page ->
        Row (
            modifier = Modifier
                .fillMaxWidth()
                .qaTag(pages[page].qaTag ?: pages[page].title)
                .clickable {
                    pages[page].action()
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // '<' icon
            if(pages.size > 1) {
                Image(
                    modifier = Modifier.size(12.dp),
                    painter = painterResource(id = R.drawable.ic_chevron_left),
                    colorFilter = ColorFilter.tint(LocalColors.current.text),
                    contentDescription = null,
                )
            }

            // optional icon
            if(pages[page].icon != null) {
                Spacer(modifier = Modifier.size(LocalDimensions.current.xxxsSpacing))
                Image(
                    modifier = Modifier.size(LocalDimensions.current.iconXXSmall),
                    painter = painterResource(id = pages[page].icon!!),
                    colorFilter = ColorFilter.tint(LocalColors.current.text),
                    contentDescription = null,
                )
            }

            // Page name
            Text(
                modifier = Modifier.padding(horizontal = LocalDimensions.current.xxxsSpacing),
                text = pages[page].title,
                textAlign = TextAlign.Center,
                color = LocalColors.current.text,
                style = LocalType.current.extraSmall
            )

            // '>' icon
            if(pages.size > 1) {
                Image(
                    modifier = Modifier
                        .size(12.dp)
                        .rotate(180f),
                    painter = painterResource(id = R.drawable.ic_chevron_left),
                    colorFilter = ColorFilter.tint(LocalColors.current.text),
                    contentDescription = null,
                )
            }
        }
    }
}

/**
 * Dots indicator for the pager
 */
@Composable
private fun PagerIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier
) {
    if (pageCount <= 1) return

    Row(
        modifier = modifier
            .height(LocalDimensions.current.xsSpacing),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { page ->
            val isSelected = page == currentPage

            Box(
                modifier = Modifier
                    .size(
                        width = 4.dp,
                        height = 4.dp
                    )
                    .clip(CircleShape)
                    .background(
                        if (isSelected)
                            LocalColors.current.text
                        else
                            LocalColors.current.text.copy(alpha = 0.3f)
                    )
            )
        }
    }
}


/**
 * Preview parameters for ConversationTopBar
 */
class ConversationTopBarPreviewParams(
    val title: String,
    val settingsPagesCount: Int,
    val isCallAvailable: Boolean,
    val showAvatar: Boolean,
    val showSearch: Boolean = false,
    val showProBadge: Boolean = false
)

/**
 * Provider for ConversationTopBar preview parameters
 */
class ConversationTopBarParamsProvider : PreviewParameterProvider<ConversationTopBarPreviewParams> {
    override val values = sequenceOf(
        // Basic conversation with no settings
        ConversationTopBarPreviewParams(
            title = "Alice Smith",
            settingsPagesCount = 0,
            isCallAvailable = false,
            showAvatar = true
        ),
        // Basic conversation with no settings + Pro
        ConversationTopBarPreviewParams(
            title = "Alice Smith",
            settingsPagesCount = 0,
            isCallAvailable = false,
            showAvatar = true,
            showProBadge = true
        ),
        // Basic conversation with no settings
        ConversationTopBarPreviewParams(
            title = "Alice Smith",
            settingsPagesCount = 0,
            isCallAvailable = true,
            showAvatar = true
        ),
        // Basic conversation with no settings
        ConversationTopBarPreviewParams(
            title = "Alice Smith",
            settingsPagesCount = 3,
            isCallAvailable = true,
            showAvatar = true
        ),
        // Long title without call button
        ConversationTopBarPreviewParams(
            title = "Really Long Conversation Title That Should Ellipsize",
            settingsPagesCount = 0,
            isCallAvailable = false,
            showAvatar = true
        ),
        // Long title without call button + Pro
        ConversationTopBarPreviewParams(
            title = "Really Long Conversation Title That Should Ellipsize",
            settingsPagesCount = 0,
            isCallAvailable = false,
            showAvatar = true,
            showProBadge = true
        ),
        // Long title with call button
        ConversationTopBarPreviewParams(
            title = "Really Long Conversation Title That Should Ellipsize",
            settingsPagesCount = 0,
            isCallAvailable = true,
            showAvatar = true
        ),
        // Long title with call button + Pro
        ConversationTopBarPreviewParams(
            title = "Really Long Conversation Title That Should Ellipsize",
            settingsPagesCount = 0,
            isCallAvailable = true,
            showAvatar = true,
            showProBadge = true
        ),
        // With settings pages and all options
        ConversationTopBarPreviewParams(
            title = "Group Chat",
            settingsPagesCount = 3,
            isCallAvailable = true,
            showAvatar = true
        ),
        // No avatar
        ConversationTopBarPreviewParams(
            title = "New Contact",
            settingsPagesCount = 0,
            isCallAvailable = false,
            showAvatar = false
        ),
        // search
        ConversationTopBarPreviewParams(
            title = "Alice Smith",
            settingsPagesCount = 0,
            isCallAvailable = false,
            showAvatar = true,
            showSearch = true
        ),
    )
}


/**
 * Preview for ConversationTopBar with different configurations
 */
@Preview(showBackground = true)
@Composable
fun ConversationTopBarPreview(
    @PreviewParameter(ConversationTopBarParamsProvider::class) params: ConversationTopBarPreviewParams
) {
    PreviewTheme {
        // Create sample settings pages
        val settingsPages = List(params.settingsPagesCount) { index ->
            ConversationAppBarPagerData(
                title = "Settings $index",
                icon = R.drawable.ic_clock_11,
                action = {}
            )
        }

        ConversationAppBar(
            data = ConversationAppBarData(
                title = params.title,
                pagerData = settingsPages,
                showAvatar = params.showAvatar,
                showCall = params.isCallAvailable,
                showSearch = params.showSearch,
                showProBadge = params.showProBadge,
                avatarUIData = AvatarUIData(
                    listOf(
                        AvatarUIElement(
                            name = "TO",
                            color = primaryBlue
                        ),
                        AvatarUIElement(
                            name = "TA",
                            color = primaryOrange
                        )
                    )
                )
            ),
            onBackPressed = { /* no-op for preview */ },
            onCallPressed = { /* no-op for preview */ },
            onAvatarPressed = { /* no-op for preview */ },
            switchConvoVersion = { /* no-op for preview */ },
            searchQuery = "",
            onSearchQueryChanged = {},
            onSearchQueryClear = {},
            onSearchCanceled = {},
        )
    }
}

