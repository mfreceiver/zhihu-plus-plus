/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.zly2006.zhihu.comments.commentPanelContent
import com.github.zly2006.zhihu.i18n.AppStrings
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.isSystemContactUri
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.reading.ReadingPlayerState
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.ui.comments.LocalCommentPanel
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppOverlayBlurController
import com.github.zly2006.zhihu.ui.components.AppOverlayHost
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.BindRefreshShortcutPanes
import com.github.zly2006.zhihu.ui.components.DEFAULT_PAGE_TRANSITION_PRESET
import com.github.zly2006.zhihu.ui.components.LocalAppGlassEnabled
import com.github.zly2006.zhihu.ui.components.LocalAppOverlayBlurController
import com.github.zly2006.zhihu.ui.components.LocalNavHostLifecycleOwner
import com.github.zly2006.zhihu.ui.components.appNavSwipeDismiss
import com.github.zly2006.zhihu.ui.components.appNavTransition
import com.github.zly2006.zhihu.ui.components.resolvePageTransitionPreset
import com.github.zly2006.zhihu.ui.navigation.AppNavDisplay
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import com.github.zly2006.zhihu.ui.navigation.LocalAppNavEntry
import com.github.zly2006.zhihu.ui.navigation.LocalNavEntryOverlayStack
import com.github.zly2006.zhihu.ui.navigation.NavEntryOverlayStack
import com.github.zly2006.zhihu.ui.state.AccountViewModelStoreProvider
import com.github.zly2006.zhihu.ui.subscreens.APP_BLUR_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.FLOATING_BOTTOM_BAR_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.PAGE_TRANSITION_PREFERENCE_KEY
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.filter.ContentFilterManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

/** 主栈与详情栏按访问 ID 持有状态；换肤和偏好重读不重建返回栈。 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ZhihuMain(
    modifier: Modifier = Modifier,
    navHost: AppNavHost,
    tabsState: ZhihuMainTabsState,
    navigationCoordinator: ZhihuMainNavigationCoordinator,
    openWebPage: ((String) -> Unit)? = null,
    enableLandscapeListDetail: Boolean = false,
    isListDetailCapable: Boolean = true,
    showMainNavigationBar: Boolean = true,
    showHomeTopActions: Boolean = true,
    blocklistSettingsNlpContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { PlatformNlpSettingsContent() },
    accountSheetVisible: Boolean = false,
    onDismissAccountSheet: () -> Unit = {},
) = BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val containerWidth = maxWidth
    val containerHeight = maxHeight
    val accountClient = rememberZhihuAccountStore().client
    val layoutDirection = LocalLayoutDirection.current
    val bottomPadding = ScaffoldDefaults.contentWindowInsets.asPaddingValues().calculateBottomPadding()
    val preferenceState = tabsState.preferences
    val autoHideBottomBar = preferenceState.autoHideBottomBar
    val reloadBottomBarPreferences = preferenceState::reload
    val readingPlayer = rememberReadingPlayerController()
    val readingPlayerState = readingPlayer?.state?.value ?: remember { ReadingPlayerState() }
    val settings = rememberSettingsStore()
    LaunchedEffect(Unit) {
        try {
            ContentFilterManager(getContentFilterDatabase().contentFilterDao()).clearExpiredViews()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("ZhihuMain", "Failed to expire feed exposures", e)
        }
    }
    val floatingBottomBar by rememberObservedSetting(settings, FLOATING_BOTTOM_BAR_PREFERENCE_KEY) {
        getBoolean(FLOATING_BOTTOM_BAR_PREFERENCE_KEY, false)
    }
    val appBlurEnabled by rememberObservedSetting(settings, APP_BLUR_PREFERENCE_KEY) {
        getBoolean(APP_BLUR_PREFERENCE_KEY, false)
    }
    val navTransition = appNavTransition()
    val navEffects = navDisplayEffects(aospStyle = false)
    val overlayBlurController = remember { AppOverlayBlurController() }
    val overlayBlurRadius by animateDpAsState(
        targetValue = if (appBlurEnabled && overlayBlurController.openedOverlayCount > 0) AppDimens.OverlayBlurRadius else 0.dp,
        animationSpec = tween(180),
        label = "overlayBlurRadius",
    )

    val paneState = rememberZhihuMainPaneState(settings)
    val readingUi = rememberZhihuMainReadingPlayerUiState(readingPlayerState)
    val density = LocalDensity.current

    val panes = zhihuMainPaneLayout(
        navHost = navHost,
        paneState = paneState,
        containerWidth = containerWidth,
        containerHeight = maxHeight,
        showMainNavigationBar = showMainNavigationBar,
        floatingBottomBar = floatingBottomBar,
        enableLandscapeListDetail = enableLandscapeListDetail,
        isListDetailCapable = isListDetailCapable,
        landscapeListDetailEnabled = preferenceState.landscapeListDetailEnabled,
    )
    val projection = panes.projection
    val backProjection = panes.backProjection
    val currentDestination = panes.currentEntry.destination
    val activeEntries = projection.activeEntries
    val primaryEntryId = panes.currentEntry.id
    val secondaryEntryId = activeEntries.firstOrNull { it.id != primaryEntryId }?.id
    val overlayStack = remember { NavEntryOverlayStack() }
    val overlayEntry = overlayStack.topEntryId(primaryEntryId, secondaryEntryId)
    val swipeBack = if (overlayEntry == null && overlayBlurController.openedOverlayCount == 0 && !accountSheetVisible) {
        appNavSwipeDismiss(layoutDirection == LayoutDirection.Rtl)
    } else {
        NavSwipeDirection.None
    }
    BindRefreshShortcutPanes(primaryEntryId, secondaryEntryId) {
        overlayEntry == null && overlayBlurController.openedOverlayCount == 0 &&
            navHost.topEntryId == primaryEntryId &&
            (secondaryEntryId == null || navHost.containsEntry(secondaryEntryId))
    }
    val answerSwitchState = remember(navHost, accountClient) { AnswerSwitchTransitionState() }
    // 图层由主壳持有，替换访问后旧页可以立即销毁。只给当前可见回答分配。
    val activeAnswer = activeEntries.firstOrNull { (it.destination as? Article)?.type == ArticleType.Answer }
    val answerLayer = if (activeAnswer != null) {
        key(accountClient, containerWidth, containerHeight) {
            val first = rememberGraphicsLayer()
            val second = rememberGraphicsLayer()
            DisposableEffect(first, second) {
                onDispose {
                    answerSwitchState.forget(first)
                    answerSwitchState.forget(second)
                }
            }
            remember(activeAnswer.id) { if (answerSwitchState.transition?.outgoing === first) second else first }
        }
    } else {
        null
    }
    val router = remember(navHost, panes.isLargeLandscape, navigationCoordinator, answerSwitchState) {
        ZhihuMainRouter(navHost, panes.isLargeLandscape, navigationCoordinator, answerSwitchState)
    }
    val currentItem = readingPlayerState.currentItem
    val readingEntry = currentItem?.let { item -> activeEntries.lastOrNull { it.destination.matchesReadingItem(item) } }
    val isViewingCurrentItem = readingEntry != null
    val isReadingPlayerExpanded = readingPlayerState.hasSession &&
        (isViewingCurrentItem || readingUi.isExpandedByUser)
    val shouldCompactPlayerOnBackgroundInteraction by rememberUpdatedState(
        readingUi.isExpandedByUser && !isViewingCurrentItem,
    )
    val readingPlayerOverlayPadding = if (isReadingPlayerExpanded) with(density) { readingUi.heightPx.toDp() } else 0.dp
    ZhihuMainReadingPlayerEffects(
        ui = readingUi,
        readingPlayerState = readingPlayerState,
        currentDestination = currentDestination,
        isOnArticle = panes.isOnArticle,
        autoFollowBlocked = overlayEntry != null || overlayBlurController.openedOverlayCount > 0 || accountSheetVisible,
        isReadingItemVisible = { item -> activeEntries.any { it.destination.matchesReadingItem(item) } },
        onOpenReadingDestination = { destination, previous -> router.openReadingDestination(destination, previous) },
    )

    val tabs = rememberZhihuMainTabs(
        state = tabsState,
        navHost = navHost,
        layout = panes,
        animatePageScroll = true,
        onTabClicked = { readingUi.isExpandedByUser = false },
    )
    val playerEntryId = readingEntry?.id ?: primaryEntryId
    val compactBottomBarHeight = if (readingPlayerState.hasSession && !isReadingPlayerExpanded) {
        maxOf(
            readingUi.bottomBarHeightReaders[playerEntryId]?.invoke() ?: 0.dp,
            if (playerEntryId == primaryEntryId && panes.showMainNavigation && showMainNavigationBar && !panes.sideRailEligible && (!autoHideBottomBar || tabs.state.isBottomBarVisible)) {
                with(density) { tabs.state.navigationBarHeightPx.toDp() }
            } else {
                0.dp
            },
        )
    } else {
        0.dp
    }

    val mainPaneNavigator = Navigator(
        onNavigate = navigateWithWebPageOpener(openWebPage) { router.navigate(it) },
        onNavigateBack = { router.back() },
        onReplace = { router.replace(it) },
        onSwitchAnswer = { destination, direction, axis -> router.switchAnswer(destination, direction, axis) },
    )

    val platformUriHandler = LocalUriHandler.current
    val messages = rememberUserMessageSink()
    CompositionLocalProvider(
        LocalNavigator provides mainPaneNavigator,
        LocalCommentPanel provides commentPanelContent,
        // 由读取链接的页面决定导航栏位，包括组件库自动处理的 URL 注解。
        LocalUriHandler providesComputed {
            val onNavigate = LocalNavigator.currentValue.onNavigate
            object : UriHandler {
                override fun openUri(uri: String) {
                    val destination = resolveNavigationUrl(uri)
                    when {
                        destination != null -> {
                            onNavigate(destination)
                        }

                        isSystemContactUri(uri) -> {
                            runCatching { platformUriHandler.openUri(uri) }
                                .onFailure { messages.showShortMessage(AppStrings.linkNoApp) }
                        }

                        else -> {
                            messages.showShortMessage(AppStrings.unsupportedLink)
                        }
                    }
                }
            }
        },
        LocalAppOverlayBlurController provides overlayBlurController,
        LocalNavEntryOverlayStack provides overlayStack,
        LocalAppGlassEnabled provides appBlurEnabled,
        LocalReadingPlayerBottomBarHeightReaders provides readingUi.bottomBarHeightReaders,
        LocalReadingPlayerOverlayPadding providesComputed {
            if (LocalAppNavEntry.currentValue?.id == playerEntryId) readingPlayerOverlayPadding else 0.dp
        },
        LocalReadingPlayerOverlayOffsetState providesComputed {
            if (LocalAppNavEntry.currentValue?.id == playerEntryId) readingUi.overlayOffsetState else null
        },
        LocalNavHostLifecycleOwner provides LocalLifecycleOwner.current,
    ) {
        AppOverlayHost {
            Box(Modifier.fillMaxSize().blur(overlayBlurRadius)) {
                val listPaneWidth = if (panes.isLargeLandscape) {
                    normalizedListPaneWidth(containerWidth, paneState.listPaneRatio, panes.minimumListWidth, panes.minimumDetailWidth)
                } else {
                    containerWidth
                }

                /** 两栏共用取整后的像素预算，避免独立舍入在细线旁留下缝隙。 */
                val detailPaneWidth = with(density) {
                    (containerWidth.roundToPx() - listPaneWidth.roundToPx() - LIST_DETAIL_DIVIDER_WIDTH.roundToPx())
                        .coerceAtLeast(0)
                        .toDp()
                }
                val detailPaneStart = containerWidth - detailPaneWidth
                val entries = navHost.pageEntries.toList()
                val paneTransitionHistory = remember(navHost, panes.isLargeLandscape, containerWidth, containerHeight) {
                    PaneTransitionHistory()
                }
                val transitionSnapshot = PaneTransitionSnapshot(
                    entries,
                    projection,
                    backProjection,
                    listPaneWidth,
                    detailPaneWidth,
                    detailPaneStart,
                    containerWidth,
                )
                val previousTransitionSnapshot = paneTransitionHistory.previousFor(transitionSnapshot)
                SideEffect { paneTransitionHistory.commit(transitionSnapshot, previousTransitionSnapshot) }
                AppScaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    CompositionLocalProvider(
                        LocalArticleNavHost provides navHost,
                        LocalSelectedContentDestination provides panes.listSelection,
                    ) {
                        if (panes.hasSplitPanes && (projection.right == null || backProjection.right == null)) {
                            val emptyPaneVisible = projection.right == null
                            val detailTitle = ReaderStrings.detailPaneTitle
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                                Box(
                                    Modifier.width(detailPaneWidth).fillMaxHeight().then(
                                        if (emptyPaneVisible) {
                                            Modifier.testTag("detail_pane").semantics {
                                                isTraversalGroup = true
                                                paneTitle = detailTitle
                                            }
                                        } else {
                                            Modifier.clearAndSetSemantics { }
                                        },
                                    ),
                                ) {
                                    EmptyDetailPane()
                                }
                            }
                        }
                        val visibleIds = activeEntries.map { it.id }.toSet()
                        val backIds = backProjection.activeEntries.map { it.id }.toSet()
                        AppNavDisplay(
                            navHost = navHost,
                            modifier = Modifier.fillMaxSize().afterEachGesture {
                                if (shouldCompactPlayerOnBackgroundInteraction) {
                                    delay(100)
                                    readingUi.isExpandedByUser = false
                                }
                            },
                            onBack = { router.back() },
                            transition = navTransition,
                            effects = if (panes.isLargeLandscape) {
                                navEffects.copy(
                                    enableCornerClip = false,
                                    dimAmount = 0f,
                                    backdropColor = if (panes.hasSplitPanes) Color.Transparent else navEffects.backdropColor,
                                )
                            } else {
                                navEffects
                            },
                            backContext = listOf(
                                containerWidth,
                                containerHeight,
                                accountClient,
                                overlayEntry,
                                overlayBlurController.openedOverlayCount,
                                accountSheetVisible,
                                readingUi.showQueue,
                                secondaryEntryId,
                            ),
                            interactiveEntryId = secondaryEntryId,
                            renderedEntryIds = visibleIds + backIds,
                            entryTransition = { entry, base ->
                                if (panes.isLargeLandscape) {
                                    listDetailEntryTransition(
                                        base = base,
                                        entryId = entry.id,
                                        current = transitionSnapshot,
                                        previous = previousTransitionSnapshot,
                                        effects = navEffects,
                                        layoutDirection = layoutDirection,
                                    )
                                } else {
                                    base
                                }
                            },
                            entryWrapper = { entry, content ->
                                val entryNavigator = Navigator(
                                    onNavigate = navigateWithWebPageOpener(openWebPage) { router.navigate(it, entry.id) },
                                    onNavigateBack = { router.backFrom(entry.id) },
                                    onReplace = { router.replace(it, entry.id) },
                                    onSwitchAnswer = { destination, direction, axis ->
                                        router.switchAnswer(destination, direction, axis, entry.id)
                                    },
                                )
                                CompositionLocalProvider(LocalNavigator provides entryNavigator) {
                                    AccountViewModelStoreProvider {
                                        ZhihuMainListEntryFrame(
                                            entry = entry,
                                            navHost = navHost,
                                            paneState = paneState,
                                            answerSwitchState = answerSwitchState,
                                            answerLayer = answerLayer.takeIf { entry.id == activeAnswer?.id },
                                            layout = panes,
                                            tabs = tabs,
                                            content = content,
                                        )
                                    }
                                }
                            },
                        ) {
                            entry<MainTabs>(swipeDismiss = NavSwipeDirection.None) {
                                ZhihuMainTabsSurface(
                                    tabs = tabs,
                                    isActive = panes.isMainTabsPaneVisible,
                                    showBottomBar = showMainNavigationBar && !panes.sideRailEligible,
                                    autoHideBottomBar = autoHideBottomBar,
                                    floatingBottomBar = floatingBottomBar,
                                    bottomPadding = bottomPadding,
                                    showHomeTopActions = showHomeTopActions,
                                )
                            }
                            mainStackPages(
                                navHost = navHost,
                                currentDestination = currentDestination,
                                innerPadding = innerPadding,
                                swipeBack = swipeBack,
                                reloadBottomBarPreferences = reloadBottomBarPreferences,
                                blocklistSettingsNlpContent = blocklistSettingsNlpContent,
                            )
                        }
                    }
                }

                // 与两栏同级且后绘制，使拖拽层先命中并向下共享输入；浮动栏仍在它之上。
                if (currentDestination != Login && panes.hasSplitPanes) {
                    ZhihuMainPaneDivider(
                        modifier = Modifier.align(Alignment.CenterStart).offset(x = listPaneWidth),
                        paneState = paneState,
                        settings = settings,
                        containerWidth = containerWidth,
                        minimumListWidth = panes.minimumListWidth,
                        minimumDetailWidth = panes.minimumDetailWidth,
                    )
                }

                if (readingPlayer != null) {
                    val playerPane = when {
                        panes.hasSplitPanes && playerEntryId == projection.left?.id -> {
                            Modifier.align(Alignment.CenterStart).width(listPaneWidth)
                        }

                        panes.hasSplitPanes && playerEntryId == projection.right?.id -> {
                            Modifier.align(Alignment.CenterEnd).width(detailPaneWidth)
                        }

                        else -> {
                            Modifier.fillMaxWidth()
                        }
                    }
                    Box(playerPane.fillMaxHeight()) {
                        ZhihuMainReadingPlayerBar(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPadding).fillMaxWidth(),
                            compactBottomBarHeight = compactBottomBarHeight,
                            ui = readingUi,
                            readingPlayer = readingPlayer,
                            readingPlayerState = readingPlayerState,
                            settings = settings,
                            isExpanded = isReadingPlayerExpanded,
                            isOnReadingDetail = isViewingCurrentItem,
                            isViewingCurrentItem = isViewingCurrentItem,
                            onOpenCurrent = {
                                currentItem?.let { router.openReadingDestination(it.toDestination(readingPlayerState.sourceId)) }
                            },
                        )
                    }
                }
            }

            AccountSettingSheet(
                visible = accountSheetVisible,
                onDismissRequest = onDismissAccountSheet,
            )

            if (readingPlayer != null) {
                ZhihuMainReadingQueueSheet(
                    ui = readingUi,
                    readingPlayer = readingPlayer,
                    readingPlayerState = readingPlayerState,
                    isOnReadingDetail = isViewingCurrentItem,
                    onOpenDestination = { router.openReadingDestination(it, fromQueue = true) },
                    onOpenSettings = {
                        if (currentDestination !is Account.ReadingPlaybackSettings) {
                            navigationCoordinator.navigate(Account.ReadingPlaybackSettings(), targetHost = navHost)
                        }
                    },
                )
            }
            ZhihuMainAccountDialogs(
                showExpiryPrompt = currentDestination != Login,
                onRelogin = { navigationCoordinator.navigate(Login, targetHost = navHost) },
            )
        }
    }
}
