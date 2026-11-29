package com.sakayori.music.desktop.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sakayori.innertube.YouTube
import com.sakayori.innertube.models.ArtistItem
import com.sakayori.innertube.models.PlaylistItem
import com.sakayori.innertube.models.SongItem
import com.sakayori.innertube.models.YTItem
import com.sakayori.innertube.pages.AlbumPage
import com.sakayori.innertube.pages.ArtistPage
import com.sakayori.innertube.pages.BrowseResult
import com.sakayori.innertube.pages.ExplorePage
import com.sakayori.innertube.pages.HomePage
import com.sakayori.innertube.pages.PlaylistPage
import com.sakayori.innertube.pages.SearchResult
import com.sakayori.innertube.pages.SearchSummaryPage
import com.sakayori.music.desktop.data.DesktopLibraryStore
import com.sakayori.music.desktop.model.DetailDestination
import com.sakayori.music.desktop.model.LocalPlaylist
import com.sakayori.music.desktop.model.NavigationTab
import com.sakayori.music.desktop.model.SearchFilterTab
import com.sakayori.music.desktop.model.Song
import com.sakayori.music.desktop.model.toDesktopSong
import com.sakayori.music.desktop.player.DesktopAudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class LoadedDetail {
    data class AlbumLoaded(val page: AlbumPage) : LoadedDetail()
    data class PlaylistLoaded(val page: PlaylistPage) : LoadedDetail()
    data class ArtistLoaded(val page: ArtistPage) : LoadedDetail()
    data class LocalPlaylistLoaded(val playlist: LocalPlaylist) : LoadedDetail()
    data class BrowseLoaded(val title: String, val result: BrowseResult) : LoadedDetail()
}

private data class NavRouteState(
    val tab: NavigationTab,
    val detail: DetailDestination?,
)

class DesktopMusicController(
    private val scope: CoroutineScope,
    val libraryStore: DesktopLibraryStore,
    val player: DesktopAudioPlayer,
) {
    var currentTab by mutableStateOf(NavigationTab.HOME)
        private set

    var activeDetail by mutableStateOf<DetailDestination?>(null)
        private set

    private val backStack = mutableStateListOf<NavRouteState>()
    private val forwardStack = mutableStateListOf<NavRouteState>()

    val canGoBack: Boolean get() = backStack.isNotEmpty()
    val canGoForward: Boolean get() = forwardStack.isNotEmpty()

    // Home state
    var homePage by mutableStateOf<HomePage?>(null)
        private set
    var baseHomePage by mutableStateOf<HomePage?>(null)
        private set
    var selectedChip by mutableStateOf<HomePage.Chip?>(null)
        private set
    var isHomeLoading by mutableStateOf(false)
        private set
    var homeError by mutableStateOf<String?>(null)
        private set

    // Explore state
    var explorePage by mutableStateOf<ExplorePage?>(null)
        private set
    var isExploreLoading by mutableStateOf(false)
        private set

    // Search state
    var searchQuery by mutableStateOf("")
        private set
    var submittedSearchQuery by mutableStateOf("")
        private set
    var searchFilter by mutableStateOf(SearchFilterTab.ALL)
        private set
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var searchSummary by mutableStateOf<SearchSummaryPage?>(null)
        private set
    var searchFilteredResult by mutableStateOf<SearchResult?>(null)
        private set
    var isSearchLoading by mutableStateOf(false)
        private set

    // Detail state
    var loadedDetail by mutableStateOf<LoadedDetail?>(null)
        private set
    var isDetailLoading by mutableStateOf(false)
        private set
    var detailError by mutableStateOf<String?>(null)
        private set

    // Modal overlay states
    var isQueueOpen by mutableStateOf(false)
    var isLyricsOpen by mutableStateOf(false)
    var isFullPlayerOpen by mutableStateOf(false)
    var showFullPlayerLyrics by mutableStateOf(true)
    var isSettingsOpen by mutableStateOf(false)
    var isEqualizerOpen by mutableStateOf(false)
    var isSleepTimerOpen by mutableStateOf(false)
    var isOffline by mutableStateOf(false)
        private set
    var librarySubTab by mutableStateOf(0)
    var createPlaylistForSong by mutableStateOf<Song?>(null)
    var addToPlaylistSong by mutableStateOf<Song?>(null)

    private var suggestionsJob: Job? = null
    private var searchJob: Job? = null
    private var detailJob: Job? = null

    init {
        loadHome()
        loadExplore()
    }

    fun selectTab(tab: NavigationTab) {
        if (currentTab == tab && activeDetail == null) return
        pushHistory()
        currentTab = tab
        activeDetail = null
        loadedDetail = null
        if (tab == NavigationTab.EXPLORE && explorePage == null) {
            loadExplore()
        }
    }

    fun openDetail(destination: DetailDestination) {
        if (destination == activeDetail) return
        pushHistory()
        activeDetail = destination
        fetchDetail(destination)
    }

    fun openItem(item: YTItem) {
        when (item) {
            is SongItem -> player.playSingleSong(item.toDesktopSong())
            is com.sakayori.innertube.models.EpisodeItem -> player.playSingleSong(item.toDesktopSong())
            is com.sakayori.innertube.models.AlbumItem -> openDetail(
                DetailDestination.AlbumDetail(item.browseId, item.title, item.thumbnail)
            )
            is PlaylistItem -> openDetail(
                DetailDestination.PlaylistDetail(item.id, item.title, item.thumbnail.orEmpty())
            )
            is ArtistItem -> openDetail(
                DetailDestination.ArtistDetail(item.id, item.title, item.thumbnail.orEmpty())
            )
            is com.sakayori.innertube.models.PodcastItem -> openDetail(
                DetailDestination.PlaylistDetail(item.id, item.title, item.thumbnail.orEmpty())
            )
        }
    }

    fun goBack() {
        val prev = backStack.removeLastOrNull() ?: return
        forwardStack.add(NavRouteState(currentTab, activeDetail))
        currentTab = prev.tab
        activeDetail = prev.detail
        prev.detail?.let(::fetchDetail) ?: run { loadedDetail = null }
    }

    fun goForward() {
        val next = forwardStack.removeLastOrNull() ?: return
        backStack.add(NavRouteState(currentTab, activeDetail))
        currentTab = next.tab
        activeDetail = next.detail
        next.detail?.let(::fetchDetail) ?: run { loadedDetail = null }
    }

    private fun pushHistory() {
        backStack.add(NavRouteState(currentTab, activeDetail))
        if (backStack.size > 40) backStack.removeFirst()
        forwardStack.clear()
    }

    fun loadHome() {
        if (isHomeLoading) return
        isHomeLoading = true
        homeError = null
        selectedChip = null
        scope.launch(Dispatchers.IO) {
            val res = YouTube.home()
            withContext(Dispatchers.Main) {
                isHomeLoading = false
                res.onSuccess { page ->
                    val cleaned = page.copy(
                        sections = page.sections.filter { it.items.isNotEmpty() }
                    )
                    homePage = cleaned
                    baseHomePage = cleaned
                    isOffline = false
                }.onFailure { err ->
                    homeError = err.message ?: "Unable to connect to YouTube Music"
                    if (homePage == null) isOffline = true
                }
            }
        }
    }

    fun toggleHomeChip(chip: HomePage.Chip) {
        if (chip == selectedChip) {
            selectedChip = null
            homePage = baseHomePage
            return
        }
        selectedChip = chip
        isHomeLoading = true
        scope.launch(Dispatchers.IO) {
            val res = YouTube.home(params = chip.endpoint?.params)
            withContext(Dispatchers.Main) {
                isHomeLoading = false
                res.onSuccess { page ->
                    homePage = page.copy(
                        chips = baseHomePage?.chips ?: page.chips,
                        sections = page.sections.filter { it.items.isNotEmpty() },
                    )
                }
            }
        }
    }

    fun loadMoreHome(continuation: String?) {
        if (continuation == null || isHomeLoading) return
        isHomeLoading = true
        scope.launch(Dispatchers.IO) {
            val res = YouTube.home(continuation = continuation)
            withContext(Dispatchers.Main) {
                isHomeLoading = false
                res.onSuccess { nextPage ->
                    val existing = homePage?.sections.orEmpty()
                    homePage = nextPage.copy(
                        chips = homePage?.chips,
                        sections = (existing + nextPage.sections).filter { it.items.isNotEmpty() },
                    )
                }
            }
        }
    }

    fun loadExplore() {
        if (isExploreLoading) return
        isExploreLoading = true
        scope.launch(Dispatchers.IO) {
            val res = YouTube.explore()
            withContext(Dispatchers.Main) {
                isExploreLoading = false
                res.onSuccess { page ->
                    explorePage = page
                    isOffline = false
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery = query
        suggestionsJob?.cancel()
        if (query.isBlank()) {
            suggestions = emptyList()
            return
        }
        suggestionsJob = scope.launch(Dispatchers.IO) {
            delay(220)
            YouTube.searchSuggestions(query).onSuccess { res ->
                withContext(Dispatchers.Main) {
                    if (searchQuery == query) {
                        suggestions = res.queries.take(8)
                    }
                }
            }
        }
    }

    fun submitSearch(queryOverride: String = searchQuery) {
        val q = queryOverride.trim()
        if (q.isEmpty()) return
        searchQuery = q
        submittedSearchQuery = q
        suggestions = emptyList()
        if (currentTab != NavigationTab.SEARCH || activeDetail != null) {
            pushHistory()
            currentTab = NavigationTab.SEARCH
            activeDetail = null
            loadedDetail = null
        }
        executeSearch(q, searchFilter)
    }

    fun selectSearchFilter(filter: SearchFilterTab) {
        searchFilter = filter
        val q = submittedSearchQuery
        if (q.isNotBlank()) {
            executeSearch(q, filter)
        }
    }

    private fun executeSearch(query: String, filter: SearchFilterTab) {
        searchJob?.cancel()
        isSearchLoading = true
        searchJob = scope.launch(Dispatchers.IO) {
            if (filter == SearchFilterTab.ALL) {
                val res = YouTube.searchSummary(query)
                withContext(Dispatchers.Main) {
                    isSearchLoading = false
                    res.onSuccess { summary -> searchSummary = summary }
                }
            } else {
                val ytFilter = when (filter) {
                    SearchFilterTab.SONGS -> YouTube.SearchFilter.FILTER_SONG
                    SearchFilterTab.ALBUMS -> YouTube.SearchFilter.FILTER_ALBUM
                    SearchFilterTab.ARTISTS -> YouTube.SearchFilter.FILTER_ARTIST
                    SearchFilterTab.PLAYLISTS -> YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST
                    SearchFilterTab.ALL -> YouTube.SearchFilter.FILTER_SONG
                }
                val res = YouTube.search(query, ytFilter)
                withContext(Dispatchers.Main) {
                    isSearchLoading = false
                    res.onSuccess { sr -> searchFilteredResult = sr }
                }
            }
        }
    }

    private fun fetchDetail(destination: DetailDestination) {
        detailJob?.cancel()
        loadedDetail = null
        detailError = null

        if (destination is DetailDestination.LocalPlaylistDetail) {
            val local = libraryStore.playlists.firstOrNull { it.id == destination.playlistId }
            if (local != null) {
                loadedDetail = LoadedDetail.LocalPlaylistLoaded(local)
            } else {
                detailError = "Playlist not found"
            }
            isDetailLoading = false
            return
        }

        isDetailLoading = true
        detailJob = scope.launch(Dispatchers.IO) {
            val result: Result<LoadedDetail> = when (destination) {
                is DetailDestination.AlbumDetail ->
                    YouTube.album(destination.browseId).map { LoadedDetail.AlbumLoaded(it) }
                is DetailDestination.PlaylistDetail ->
                    YouTube.playlist(destination.browseId).map { LoadedDetail.PlaylistLoaded(it) }
                is DetailDestination.ArtistDetail ->
                    YouTube.artist(destination.browseId).map { LoadedDetail.ArtistLoaded(it) }
                is DetailDestination.BrowseSection ->
                    YouTube.browse(destination.browseId, destination.params).map {
                        LoadedDetail.BrowseLoaded(destination.titleHint.ifBlank { it.title ?: "Browse" }, it)
                    }
                is DetailDestination.LocalPlaylistDetail -> Result.failure(IllegalStateException())
            }
            withContext(Dispatchers.Main) {
                isDetailLoading = false
                result.onSuccess { loadedDetail = it }
                    .onFailure { detailError = it.message ?: "Failed to load page" }
            }
        }
    }
}
