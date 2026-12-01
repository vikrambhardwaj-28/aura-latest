package com.sakayori.music.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sakayori.music.desktop.data.DesktopLibraryStore
import com.sakayori.music.desktop.model.DetailDestination
import com.sakayori.music.desktop.network.ArtworkPalette
import com.sakayori.music.desktop.network.AuraImageCache
import com.sakayori.music.desktop.network.DesktopUpdater
import com.sakayori.music.desktop.player.DesktopAudioPlayer
import com.sakayori.music.desktop.viewmodel.DesktopMusicController

@Composable
fun DesktopApp(
    searchFocusRequester: FocusRequester = remember { FocusRequester() },
    onPlayerReady: (DesktopAudioPlayer) -> Unit = {},
    onExitApp: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val libraryStore = remember { DesktopLibraryStore(scope) }
    val player = remember { DesktopAudioPlayer(scope, libraryStore) }
    val controller = remember { DesktopMusicController(scope, libraryStore, player) }

    LaunchedEffect(player) {
        onPlayerReady(player)
    }

    LaunchedEffect(Unit) {
        DesktopUpdater.checkForUpdates(scope, manual = false)
    }

    DisposableEffect(Unit) {
        onDispose {
            player.shutdown()
        }
    }

    var showSplash by remember { mutableStateOf(true) }
    var createPlaylistDialogOpen by remember { mutableStateOf(false) }

    val defaultPalette = remember {
        ArtworkPalette(
            primary = LiquidGlassTokens.DefaultAccent,
            secondary = Color(0xFF3E68FF),
            tertiary = LiquidGlassTokens.CyanAccent,
        )
    }
    var targetPalette by remember { mutableStateOf(defaultPalette) }
    val activeTrackUrl = player.currentSong?.thumbnailUrl
    LaunchedEffect(activeTrackUrl, libraryStore.preferences.dynamicAccent) {
        targetPalette = if (libraryStore.preferences.dynamicAccent && !activeTrackUrl.isNullOrBlank()) {
            AuraImageCache.extractPalette(activeTrackUrl, LiquidGlassTokens.DefaultAccent)
        } else {
            defaultPalette
        }
    }
    val dynamicAccent by animateColorAsState(
        targetValue = targetPalette.primary,
        animationSpec = tween(durationMillis = 650),
    )

    val isModalOpen =
        controller.isLyricsOpen ||
            controller.isFullPlayerOpen ||
            controller.isQueueOpen ||
            controller.isSettingsOpen ||
            controller.isEqualizerOpen ||
            controller.isSleepTimerOpen ||
            controller.addToPlaylistSong != null ||
            createPlaylistDialogOpen

    AuraTheme(accentColor = dynamicAccent) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Underlying app interface — smoothly blurred whenever ANY panel/modal opens
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isModalOpen) Modifier.blur(26.dp) else Modifier),
            ) {
                DynamicBlackLiquidBackdrop(
                    accentColor = dynamicAccent,
                    secondaryColor = targetPalette.secondary,
                    tertiaryColor = targetPalette.tertiary,
                    artworkUrl = activeTrackUrl,
                    dynamicThemeEnabled = libraryStore.preferences.dynamicAccent,
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f)) {
                        Sidebar(
                            currentTab = controller.currentTab,
                            isDetailActive = controller.activeDetail != null,
                            likedCount = libraryStore.likedSongs.size,
                            downloadedCount = libraryStore.downloadedSongs.size,
                            playlists = libraryStore.playlists,
                            accentColor = dynamicAccent,
                            onTabSelected = { controller.selectTab(it) },
                            onLikedClick = {
                                controller.librarySubTab = 0
                                controller.selectTab(com.sakayori.music.desktop.model.NavigationTab.LIBRARY)
                            },
                            onDownloadedClick = {
                                controller.librarySubTab = 1
                                controller.selectTab(com.sakayori.music.desktop.model.NavigationTab.LIBRARY)
                            },
                            onCreatePlaylist = {
                                controller.createPlaylistForSong = null
                                createPlaylistDialogOpen = true
                            },
                            onPlaylistSelected = { playlist ->
                                controller.openDetail(DetailDestination.LocalPlaylistDetail(playlist.id))
                            },
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            TopBar(
                                searchQuery = controller.searchQuery,
                                suggestions = controller.suggestions,
                                chips = controller.homePage?.chips.orEmpty(),
                                selectedChip = controller.selectedChip,
                                canGoBack = controller.canGoBack,
                                canGoForward = controller.canGoForward,
                                accentColor = dynamicAccent,
                                searchFocusRequester = searchFocusRequester,
                                onBack = { controller.goBack() },
                                onForward = { controller.goForward() },
                                onSearchQueryChange = { controller.onSearchQueryChanged(it) },
                                onSubmitSearch = { controller.submitSearch(it) },
                                onChipClick = { controller.toggleHomeChip(it) },
                                onRefreshClick = { controller.loadHome() },
                                onSettingsClick = { controller.isSettingsOpen = true },
                            )

                            MainContent(
                                controller = controller,
                                accentColor = dynamicAccent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    PlayerBar(
                        player = player,
                        isLiked = libraryStore.isLiked(player.currentSong?.id),
                        isDownloaded = libraryStore.isDownloaded(player.currentSong?.id),
                        downloadProgress = player.currentSong?.id?.let { libraryStore.downloadingIds[it] },
                        isLyricsOpen = controller.isLyricsOpen,
                        isQueueOpen = controller.isQueueOpen,
                        isEqualizerEnabled = libraryStore.preferences.eqEnabled,
                        accentColor = dynamicAccent,
                        onToggleLike = { player.currentSong?.let(libraryStore::toggleLike) },
                        onToggleDownload = { player.currentSong?.let(libraryStore::toggleDownload) },
                        onAddToPlaylist = {
                            player.currentSong?.let { controller.addToPlaylistSong = it }
                        },
                        onToggleLyrics = {
                            if (controller.isLyricsOpen || controller.isFullPlayerOpen) {
                                controller.showFullPlayerLyrics = !controller.showFullPlayerLyrics
                            } else {
                                controller.showFullPlayerLyrics = true
                                controller.isLyricsOpen = true
                                player.reloadLyricsIfNeeded()
                            }
                        },
                        onToggleQueue = { controller.isQueueOpen = !controller.isQueueOpen },
                        onOpenEqualizer = { controller.isEqualizerOpen = true },
                        onOpenSleepTimer = { controller.isSleepTimerOpen = true },
                        onExpandPlayer = {
                            controller.isFullPlayerOpen = true
                            player.reloadLyricsIfNeeded()
                        },
                    )
                }
            }

            // Frosted Modal Overlays (sit cleanly above blurred underlying interface)
            AnimatedVisibility(
                visible = controller.isLyricsOpen || controller.isFullPlayerOpen,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(170)),
            ) {
                LyricsView(
                    player = player,
                    isLiked = libraryStore.isLiked(player.currentSong?.id),
                    isDownloaded = libraryStore.isDownloaded(player.currentSong?.id),
                    downloadProgress = player.currentSong?.id?.let { libraryStore.downloadingIds[it] },
                    showLyrics = controller.showFullPlayerLyrics,
                    accentColor = dynamicAccent,
                    onToggleShowLyrics = {
                        controller.showFullPlayerLyrics = !controller.showFullPlayerLyrics
                    },
                    onToggleLike = { player.currentSong?.let(libraryStore::toggleLike) },
                    onToggleDownload = { player.currentSong?.let(libraryStore::toggleDownload) },
                    onAddToPlaylist = {
                        player.currentSong?.let { controller.addToPlaylistSong = it }
                    },
                    onClose = {
                        controller.isLyricsOpen = false
                        controller.isFullPlayerOpen = false
                    },
                )
            }

            if (controller.isQueueOpen) {
                QueueModal(
                    player = player,
                    accentColor = dynamicAccent,
                    onDismiss = { controller.isQueueOpen = false },
                )
            }

            if (controller.isSettingsOpen) {
                SettingsModal(
                    libraryStore = libraryStore,
                    player = player,
                    accentColor = dynamicAccent,
                    onOpenEqualizer = {
                        controller.isSettingsOpen = false
                        controller.isEqualizerOpen = true
                    },
                    onOpenSleepTimer = {
                        controller.isSettingsOpen = false
                        controller.isSleepTimerOpen = true
                    },
                    onStartUpdate = {
                        DesktopUpdater.startDownloadAndInstall(
                            scope = scope,
                            onPrepareExit = { player.shutdown() },
                            onExitApp = onExitApp,
                        )
                    },
                    onDismiss = { controller.isSettingsOpen = false },
                )
            }

            if (controller.isEqualizerOpen) {
                EqualizerModal(
                    libraryStore = libraryStore,
                    player = player,
                    accentColor = dynamicAccent,
                    onDismiss = { controller.isEqualizerOpen = false },
                )
            }

            if (controller.isSleepTimerOpen) {
                SleepTimerModal(
                    player = player,
                    accentColor = dynamicAccent,
                    onDismiss = { controller.isSleepTimerOpen = false },
                )
            }

            controller.addToPlaylistSong?.let { song ->
                AddToPlaylistModal(
                    song = song,
                    libraryStore = libraryStore,
                    accentColor = dynamicAccent,
                    onCreateNew = {
                        controller.addToPlaylistSong = null
                        controller.createPlaylistForSong = song
                        createPlaylistDialogOpen = true
                    },
                    onDismiss = { controller.addToPlaylistSong = null },
                )
            }

            if (createPlaylistDialogOpen) {
                CreatePlaylistModal(
                    initialSong = controller.createPlaylistForSong,
                    libraryStore = libraryStore,
                    accentColor = dynamicAccent,
                    onDismiss = {
                        createPlaylistDialogOpen = false
                        controller.createPlaylistForSong = null
                    },
                )
            }

            if (!showSplash) {
                UpdateBannerOverlay(
                    accentColor = dynamicAccent,
                    onUpdateNow = {
                        DesktopUpdater.startDownloadAndInstall(
                            scope = scope,
                            onPrepareExit = { player.shutdown() },
                            onExitApp = onExitApp,
                        )
                    },
                )
            }

            // Ultra-Minimal Liquid Glass Splash mounted over already pre-loading Home screen
            AnimatedVisibility(
                visible = showSplash,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(260)),
            ) {
                AuraDesktopSplashScreen(onFinished = { showSplash = false })
            }
        }
    }
}
