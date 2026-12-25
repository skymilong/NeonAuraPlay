package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.LocalVideoEntity
import com.example.data.model.AppMode
import com.example.data.model.ExternalSourceOption
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.JellyfinVideoItem
import com.example.data.model.MediaFileParser
import com.example.data.model.MediaListSortOption
import com.example.data.model.MediaListSorter
import com.example.data.model.MusicChartTrack
import com.example.data.model.MusicSearchSuggestion
import com.example.data.model.RemoteMediaItem
import com.example.data.model.VideoSubMode
import com.example.ui.components.ExternalSourceFilterBar
import com.example.ui.components.MediaSortSelectorChip
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.KtvTheme
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonMagentaSoft
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpotlightGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ktvAppBackground
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.DiscoverUiState
import com.example.viewmodel.MusicSearchPhase
import com.example.viewmodel.MusicSearchUiState
import com.example.viewmodel.MusicUiState
import com.example.viewmodel.VideoHubUiState

private enum class MusicSearchCategory(val label: String) {
    ALL("综合"),
    TRACKS("单曲"),
    ARTISTS("歌手"),
    ALBUMS("专辑"),
    PLAYLISTS("歌单"),
    EXTERNAL("外部扩展")
}

private enum class VideoSearchCategory(val label: String) {
    ALL("综合"),
    JELLYFIN("Jellyfin 影视"),
    OPENLIST("OpenList 网盘"),
    LOCAL("本地视频")
}

/**
 * Dedicated QQ-Music-style fullscreen search workspace supporting:
 * - Persisted search history chips (single remove + clear all)
 * - Dynamic quick recommendations from actual loaded media libraries
 * - Categorized result tabs for both Music and Video modes
 * - Instant Grid <-> List layout switch right inside the search screen
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaSearchScreen(
    appMode: AppMode,
    videoSubMode: VideoSubMode,
    initialQuery: String,
    searchHistory: List<String>,
    musicState: MusicUiState,
    musicSearchState: MusicSearchUiState = MusicSearchUiState(),
    videoHubState: VideoHubUiState,
    discoverState: DiscoverUiState,
    localVideos: List<LocalVideoEntity>,
    isGridLayout: Boolean,
    onToggleGridLayout: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMusicLiveSearch: (String) -> Unit = {},
    onLoadMoreMusicSearchTracks: () -> Unit = {},
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    // Music callbacks
    onPlayMusicTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onPlayAudiobookEpisode: (JellyfinTrack) -> Unit = {},
    onToggleMusicFavorite: (JellyfinTrack) -> Unit = {},
    onAddMusicToQueue: (JellyfinTrack) -> Unit = {},
    onAddMusicToPlaylist: (JellyfinTrack) -> Unit = {},
    onOpenMusicArtist: (JellyfinArtist) -> Unit,
    onOpenMusicAlbum: (JellyfinAlbum) -> Unit,
    onOpenMusicPlaylist: (JellyfinPlaylist) -> Unit,
    // Optional self-hosted music-bridge external search & import (hidden in pure open-source mode)
    isExternalBridgeConfigured: Boolean = false,
    externalBridgeServiceName: String = "",
    activeExternalImportCount: Int = 0,
    onSearchExternalTracks: (String) -> Unit = {},
    onSelectExternalSourceGroup: (String) -> Unit = {},
    onPlayExternalTrack: (MusicChartTrack) -> Unit = {},
    onRequestExternalTrackImport: (MusicChartTrack) -> Unit = {},
    onOpenImportTasks: () -> Unit = {},
    // Video callbacks
    onPlayJellyfinVideo: (JellyfinVideoItem, List<JellyfinVideoItem>) -> Unit,
    onOpenJellyfinSeries: (JellyfinVideoItem) -> Unit,
    onPlayOpenListVideo: (RemoteMediaItem, List<RemoteMediaItem>) -> Unit,
    onBrowseOpenListFolder: (String) -> Unit,
    onOrderKtvRemote: (RemoteMediaItem, Boolean) -> Unit,
    onPlayLocalVideo: (LocalVideoEntity, List<LocalVideoEntity>) -> Unit,
    onClose: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val isMusic = appMode == AppMode.MUSIC
    val isVideoKtv = appMode == AppMode.VIDEO && videoSubMode == VideoSubMode.KTV
    val isAudiobookLibraryMode = isMusic && musicState.selectedLibrary?.let {
        it.isAudiobook || it.name.contains("书") || it.name.contains("听")
    } == true
    val isExternalSearchEnabled = isMusic && !isAudiobookLibraryMode && isExternalBridgeConfigured
    val accent = tokens.accent
    val accentSoft = tokens.accentSoft

    var query by remember { mutableStateOf(initialQuery) }
    var musicCategory by remember { mutableStateOf(MusicSearchCategory.ALL) }
    var videoCategory by remember { mutableStateOf(VideoSearchCategory.ALL) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    BackHandler(onBack = onClose)

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(isMusic, initialQuery) {
        if (isMusic && initialQuery.isNotBlank() && musicSearchState.phase == MusicSearchPhase.IDLE) {
            onSubmitQuery(initialQuery)
        }
    }

    LaunchedEffect(isAudiobookLibraryMode, isExternalSearchEnabled) {
        if (isAudiobookLibraryMode || (!isExternalSearchEnabled && musicCategory == MusicSearchCategory.EXTERNAL)) {
            musicCategory = MusicSearchCategory.ALL
        }
    }

    val cleanQuery = query.trim()
    val lowerQuery = cleanQuery.lowercase()

    // Live server-side Jellyfin Music & Audiobook matches
    val matchedTracks = if (cleanQuery.isEmpty()) emptyList() else musicSearchState.tracks
    val matchedArtists = if (cleanQuery.isEmpty()) emptyList() else musicSearchState.artists
    val matchedAlbums = if (cleanQuery.isEmpty()) emptyList() else musicSearchState.albums
    val matchedPlaylists = if (cleanQuery.isEmpty()) emptyList() else musicSearchState.playlists
    val tracksTotalCount = maxOf(matchedTracks.size, musicSearchState.tracksTotalCount)
    val artistsTotalCount = maxOf(matchedArtists.size, musicSearchState.artistsTotalCount)
    val albumsTotalCount = maxOf(matchedAlbums.size, musicSearchState.albumsTotalCount)

    // Live Video matches
    val matchedJellyfinVideos = remember(lowerQuery, videoHubState.jellyfinItems) {
        if (lowerQuery.isEmpty()) emptyList()
        else videoHubState.jellyfinItems.filter {
            it.title.lowercase().contains(lowerQuery) ||
                it.originalTitle.lowercase().contains(lowerQuery) ||
                it.overview.lowercase().contains(lowerQuery)
        }
    }
    val matchedOpenListItems = remember(lowerQuery, discoverState.items) {
        if (lowerQuery.isEmpty()) emptyList()
        else discoverState.items.filter {
            it.title.lowercase().contains(lowerQuery) ||
                it.artist.lowercase().contains(lowerQuery) ||
                it.name.lowercase().contains(lowerQuery)
        }
    }
    val matchedLocalVideos = remember(lowerQuery, localVideos) {
        if (lowerQuery.isEmpty()) emptyList()
        else localVideos.filter {
            it.title.lowercase().contains(lowerQuery) ||
                it.folderName.lowercase().contains(lowerQuery)
        }
    }

    // Dynamic quick recommendations derived from real loaded library items (never hardcoded fake data)
    val dynamicSuggestions = remember(isMusic, musicState.artists, musicState.latestAlbums, videoHubState.jellyfinItems, discoverState.items) {
        if (isMusic) {
            (musicState.artists.map { it.name } + musicState.latestAlbums.map { it.name })
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)
        } else {
            (videoHubState.jellyfinItems.map { it.title } + discoverState.items.filter { !it.isDirectory }.map { it.artist })
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "未知歌手" }
                .distinct()
                .take(10)
        }
    }

    fun executeSearch(target: String) {
        val trimmed = target.trim()
        query = trimmed
        if (trimmed.isNotEmpty()) {
            onSubmitQuery(trimmed)
            keyboardController?.hide()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(Modifier.ktvAppBackground(KtvTheme.tokens))
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .testTag("media_search_screen")
    ) {
        // QQ-Music-style Top Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("search_page_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = TextPrimary)
            }

            OutlinedTextField(
                value = query,
                onValueChange = { next ->
                    query = next
                    if (isMusic) {
                        onMusicLiveSearch(next)
                    }
                },
                placeholder = {
                    Text(
                        text = when {
                            isAudiobookLibraryMode -> "搜索有声书名或分集..."
                            isMusic -> "搜索歌曲、歌手、专辑或歌单..."
                            isVideoKtv -> "搜索 K 歌 MV、歌手或关键词..."
                            else -> "搜索电影、剧集、网盘或本地视频..."
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = ""
                                if (isMusic) onMusicLiveSearch("")
                            },
                            modifier = Modifier.testTag("search_page_clear_input_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "清空输入", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(tokens.inputCorner),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .testTag("search_page_input")
            )

            // Grid <-> List Switch right on the search bar (hidden while in Step-1 autocomplete transit)
            if (!isMusic || musicSearchState.phase == MusicSearchPhase.RESULTS) {
                val toggleShape = RoundedCornerShape(tokens.buttonCorner)
                IconButton(
                    onClick = onToggleGridLayout,
                    modifier = Modifier
                        .clip(toggleShape)
                        .background(ObsidianSurface)
                        .border(tokens.borderWidth, ObsidianBorder, toggleShape)
                        .testTag("search_layout_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (isGridLayout) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = if (isGridLayout) "切换列表视图" else "切换网格视图",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            TextButton(
                onClick = { executeSearch(query) },
                modifier = Modifier.testTag("search_page_submit_btn")
            ) {
                Text("搜索", color = accent, fontWeight = FontWeight.Bold)
            }
        }

        HorizontalDivider(color = ObsidianBorder, thickness = 0.5.dp)

        if (cleanQuery.isEmpty()) {
            // Landing State: Search History + Library Quick Suggestions
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (searchHistory.isNotEmpty()) {
                    item(key = "history_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "搜索历史",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                }
                                TextButton(
                                    onClick = onClearHistory,
                                    modifier = Modifier.testTag("search_clear_history_btn")
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("清空", color = TextSecondary)
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                searchHistory.forEach { term ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = ObsidianSurface,
                                        modifier = Modifier
                                            .border(1.dp, ObsidianBorder, RoundedCornerShape(999.dp))
                                            .testTag("search_history_chip")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(start = 14.dp, end = 2.dp)
                                        ) {
                                            Text(
                                                text = term,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .clickable { executeSearch(term) }
                                                    .padding(vertical = 10.dp)
                                            )
                                            IconButton(
                                                onClick = { onRemoveHistory(term) },
                                                modifier = Modifier.testTag("search_history_remove_btn")
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "删除历史记录：$term",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (dynamicSuggestions.isNotEmpty()) {
                    item(key = "suggestions_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (isMusic) "曲库快捷探索" else "片库快捷推荐",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                dynamicSuggestions.forEach { label ->
                                    Surface(
                                        onClick = { executeSearch(label) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = accentSoft,
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (searchHistory.isEmpty() && dynamicSuggestions.isEmpty()) {
                    item(key = "empty_landing") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(38.dp))
                                Text("输入关键词开始全局检索", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = if (isMusic) "支持按歌名、歌手、专辑、歌单分类筛选并切换网格/列表" else "支持跨 Jellyfin 影视、OpenList 网盘与本地视频分类搜索",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        } else if (isMusic && musicSearchState.phase == MusicSearchPhase.SUGGESTING) {
            // Step-1 Transit State: Autocomplete Suggestions (confirm song/book name before entering Results Detail)
            MusicSearchSuggestionsList(
                query = cleanQuery,
                suggestions = musicSearchState.suggestions,
                isLoading = musicSearchState.isLoadingSuggestions,
                isAudiobookLibrary = isAudiobookLibraryMode,
                onConfirmKeyword = { keyword -> executeSearch(keyword) },
                onOpenDirectAudiobook = { album ->
                    onSubmitQuery(album.name)
                    onOpenMusicAlbum(album)
                    onClose()
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            // Step-2 Results Detail State: Category Tabs + Grid/List Results
            if (isMusic) {
                val visibleCategories = when {
                    isAudiobookLibraryMode -> listOf(
                        MusicSearchCategory.ALL,
                        MusicSearchCategory.ALBUMS,
                        MusicSearchCategory.TRACKS
                    )
                    isExternalSearchEnabled -> MusicSearchCategory.entries
                    else -> listOf(
                        MusicSearchCategory.ALL,
                        MusicSearchCategory.TRACKS,
                        MusicSearchCategory.ARTISTS,
                        MusicSearchCategory.ALBUMS,
                        MusicSearchCategory.PLAYLISTS
                    )
                }
                val externalTracks = if (cleanQuery.isEmpty() || !isExternalSearchEnabled) {
                    emptyList()
                } else {
                    musicSearchState.externalTracks
                }
                val filteredExternalTracks = if (cleanQuery.isEmpty() || !isExternalSearchEnabled) {
                    emptyList()
                } else {
                    musicSearchState.filteredExternalTracks
                }
                val externalAvailableSources = if (cleanQuery.isEmpty() || !isExternalSearchEnabled) {
                    emptyList()
                } else {
                    musicSearchState.externalAvailableSources
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleCategories.forEach { cat ->
                        val catLabel = when {
                            isAudiobookLibraryMode && cat == MusicSearchCategory.ALBUMS -> "有声书"
                            isAudiobookLibraryMode && cat == MusicSearchCategory.TRACKS -> "匹配分集"
                            else -> cat.label
                        }
                        val count = when (cat) {
                            MusicSearchCategory.ALL -> if (isAudiobookLibraryMode) {
                                albumsTotalCount + tracksTotalCount
                            } else {
                                tracksTotalCount + artistsTotalCount + albumsTotalCount + matchedPlaylists.size + externalTracks.size
                            }
                            MusicSearchCategory.TRACKS -> tracksTotalCount
                            MusicSearchCategory.ARTISTS -> artistsTotalCount
                            MusicSearchCategory.ALBUMS -> albumsTotalCount
                            MusicSearchCategory.PLAYLISTS -> matchedPlaylists.size
                            MusicSearchCategory.EXTERNAL -> externalTracks.size
                        }
                        val chipText = when {
                            cat == MusicSearchCategory.EXTERNAL && musicSearchState.isSearchingExternal -> "$catLabel (搜索中)"
                            cat == MusicSearchCategory.EXTERNAL && !musicSearchState.externalSearchAttempted -> catLabel
                            else -> "$catLabel ($count)"
                        }
                        FilterChip(
                            selected = musicCategory == cat,
                            onClick = {
                                musicCategory = cat
                                if (cat == MusicSearchCategory.EXTERNAL &&
                                    isExternalSearchEnabled &&
                                    cleanQuery.isNotEmpty() &&
                                    !musicSearchState.externalSearchAttempted &&
                                    !musicSearchState.isSearchingExternal
                                ) {
                                    onSearchExternalTracks(cleanQuery)
                                }
                            },
                            label = { Text(chipText) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (cat == MusicSearchCategory.EXTERNAL) {
                                    ElectricCyan.copy(alpha = 0.18f)
                                } else {
                                    accentSoft
                                },
                                selectedLabelColor = if (cat == MusicSearchCategory.EXTERNAL) {
                                    ElectricCyan
                                } else {
                                    accent
                                }
                            ),
                            modifier = Modifier.testTag("search_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                val favoriteTrackIds = remember(musicState.favoriteTracks) {
                    musicState.favoriteTracks.mapTo(HashSet()) { it.id }
                }
                MusicSearchResultsBody(
                    query = cleanQuery,
                    category = musicCategory,
                    isAudiobookLibrary = isAudiobookLibraryMode,
                    isGridLayout = isGridLayout,
                    tracks = matchedTracks,
                    favoriteTrackIds = favoriteTrackIds,
                    tracksTotalCount = tracksTotalCount,
                    artists = if (isAudiobookLibraryMode) emptyList() else matchedArtists,
                    artistsTotalCount = if (isAudiobookLibraryMode) 0 else artistsTotalCount,
                    albums = matchedAlbums,
                    albumsTotalCount = albumsTotalCount,
                    playlists = if (isAudiobookLibraryMode) emptyList() else matchedPlaylists,
                    isSearching = musicSearchState.isSearching,
                    isLoadingMoreTracks = musicSearchState.isLoadingMoreTracks,
                    hasMoreTracks = musicSearchState.hasMoreTracks,
                    error = musicSearchState.error,
                    isExternalSearchEnabled = isExternalSearchEnabled,
                    externalServiceName = externalBridgeServiceName,
                    externalTracks = filteredExternalTracks,
                    totalExternalTrackCount = externalTracks.size,
                    externalAvailableSources = externalAvailableSources,
                    selectedExternalSourceGroup = musicSearchState.selectedExternalSourceGroup,
                    isSearchingExternal = musicSearchState.isSearchingExternal,
                    externalSearchAttempted = musicSearchState.externalSearchAttempted,
                    externalSearchError = musicSearchState.externalSearchError,
                    externalSearchUnsupported = musicSearchState.externalSearchUnsupported,
                    activeExternalImportCount = activeExternalImportCount,
                    onSelectCategory = { musicCategory = it },
                    onLoadMoreTracks = onLoadMoreMusicSearchTracks,
                    onSearchExternalTracks = { onSearchExternalTracks(cleanQuery) },
                    onSelectExternalSourceGroup = onSelectExternalSourceGroup,
                    onPlayExternalTrack = { extTrack ->
                        onPlayExternalTrack(extTrack)
                    },
                    onRequestExternalTrackImport = onRequestExternalTrackImport,
                    onOpenImportTasks = onOpenImportTasks,
                    onPlayTrack = { track ->
                        if (isAudiobookLibraryMode) {
                            onPlayAudiobookEpisode(track)
                            onClose()
                        } else {
                            onPlayMusicTrack(track, matchedTracks)
                            onClose()
                        }
                    },
                    onToggleFavorite = onToggleMusicFavorite,
                    onAddToQueue = onAddMusicToQueue,
                    onAddToPlaylist = onAddMusicToPlaylist,
                    onOpenArtist = { artist ->
                        onOpenMusicArtist(artist)
                        onClose()
                    },
                    onOpenAlbum = { album ->
                        onOpenMusicAlbum(album)
                        onClose()
                    },
                    onOpenPlaylist = { playlist ->
                        onOpenMusicPlaylist(playlist)
                        onClose()
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoSearchCategory.entries.forEach { cat ->
                        val count = when (cat) {
                            VideoSearchCategory.ALL -> matchedJellyfinVideos.size + matchedOpenListItems.size + matchedLocalVideos.size
                            VideoSearchCategory.JELLYFIN -> matchedJellyfinVideos.size
                            VideoSearchCategory.OPENLIST -> matchedOpenListItems.size
                            VideoSearchCategory.LOCAL -> matchedLocalVideos.size
                        }
                        FilterChip(
                            selected = videoCategory == cat,
                            onClick = { videoCategory = cat },
                            label = { Text("${cat.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentSoft,
                                selectedLabelColor = accent
                            ),
                            modifier = Modifier.testTag("search_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                VideoSearchResultsBody(
                    category = videoCategory,
                    isVideoKtv = isVideoKtv,
                    isGridLayout = isGridLayout,
                    jellyfinVideos = matchedJellyfinVideos,
                    openListItems = matchedOpenListItems,
                    localVideos = matchedLocalVideos,
                    onPlayJellyfin = { item ->
                        onSubmitQuery(cleanQuery)
                        if (item.isSeries) onOpenJellyfinSeries(item)
                        else onPlayJellyfinVideo(item, matchedJellyfinVideos)
                        onClose()
                    },
                    onClickOpenList = { item ->
                        onSubmitQuery(cleanQuery)
                        if (item.isDirectory) {
                            onBrowseOpenListFolder(item.remotePath)
                            onClose()
                        } else if (isVideoKtv) {
                            onOrderKtvRemote(item, false)
                        } else {
                            onPlayOpenListVideo(item, matchedOpenListItems)
                            onClose()
                        }
                    },
                    onPlayLocal = { video ->
                        onSubmitQuery(cleanQuery)
                        onPlayLocalVideo(video, matchedLocalVideos)
                        onClose()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MusicSearchSuggestionsList(
    query: String,
    suggestions: List<MusicSearchSuggestion>,
    isLoading: Boolean,
    isAudiobookLibrary: Boolean,
    onConfirmKeyword: (String) -> Unit,
    onOpenDirectAudiobook: (JellyfinAlbum) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_suggestions_list"),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        item(key = "confirm_raw_query") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onConfirmKeyword(query) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("search_suggestion_confirm_raw"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = "搜索「$query」",
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isLoading) {
                    CircularProgressIndicator(
                        color = tokens.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.45f), thickness = 0.5.dp)
        }

        items(suggestions, key = { "sug_${it.keyword}_${it.directAlbum?.id.orEmpty()}" }) { item ->
            val highlighted = remember(item.keyword, query, tokens.accent) {
                buildHighlightedText(item.keyword, query, tokens.accent)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isAudiobookLibrary && item.directAlbum != null) {
                            onOpenDirectAudiobook(item.directAlbum)
                        } else {
                            onConfirmKeyword(item.keyword)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp)
                    .testTag("search_suggestion_item"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (item.directAlbum != null) Icons.Default.Headphones else Icons.Default.Search,
                    contentDescription = null,
                    tint = if (item.directAlbum != null) tokens.accent else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = highlighted,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (item.typeBadge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (item.directAlbum != null) tokens.accentSoft else ObsidianSurfaceElevated
                    ) {
                        Text(
                            text = if (item.directAlbum != null) "直达详情" else item.typeBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.directAlbum != null) tokens.accent else TextSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            HorizontalDivider(
                color = ObsidianBorder.copy(alpha = 0.35f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 46.dp)
            )
        }
    }
}

@Composable
private fun MusicSearchResultsBody(
    query: String,
    category: MusicSearchCategory,
    isAudiobookLibrary: Boolean,
    isGridLayout: Boolean,
    tracks: List<JellyfinTrack>,
    favoriteTrackIds: Set<String>,
    tracksTotalCount: Int,
    artists: List<JellyfinArtist>,
    artistsTotalCount: Int,
    albums: List<JellyfinAlbum>,
    albumsTotalCount: Int,
    playlists: List<JellyfinPlaylist>,
    isSearching: Boolean,
    isLoadingMoreTracks: Boolean,
    hasMoreTracks: Boolean,
    error: String?,
    isExternalSearchEnabled: Boolean,
    externalServiceName: String,
    externalTracks: List<MusicChartTrack>,
    totalExternalTrackCount: Int,
    externalAvailableSources: List<ExternalSourceOption>,
    selectedExternalSourceGroup: String,
    isSearchingExternal: Boolean,
    externalSearchAttempted: Boolean,
    externalSearchError: String?,
    externalSearchUnsupported: Boolean,
    activeExternalImportCount: Int,
    onSelectCategory: (MusicSearchCategory) -> Unit,
    onLoadMoreTracks: () -> Unit,
    onSearchExternalTracks: () -> Unit,
    onSelectExternalSourceGroup: (String) -> Unit,
    onPlayExternalTrack: (MusicChartTrack) -> Unit,
    onRequestExternalTrackImport: (MusicChartTrack) -> Unit,
    onOpenImportTasks: () -> Unit,
    onPlayTrack: (JellyfinTrack) -> Unit,
    onToggleFavorite: (JellyfinTrack) -> Unit,
    onAddToQueue: (JellyfinTrack) -> Unit,
    onAddToPlaylist: (JellyfinTrack) -> Unit,
    onOpenArtist: (JellyfinArtist) -> Unit,
    onOpenAlbum: (JellyfinAlbum) -> Unit,
    onOpenPlaylist: (JellyfinPlaylist) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val loadedCount = when (category) {
        MusicSearchCategory.ALL -> tracks.size + artists.size + albums.size + playlists.size
        MusicSearchCategory.TRACKS -> tracks.size
        MusicSearchCategory.ARTISTS -> artists.size
        MusicSearchCategory.ALBUMS -> albums.size
        MusicSearchCategory.PLAYLISTS -> playlists.size
        MusicSearchCategory.EXTERNAL -> totalExternalTrackCount
    }
    val supportsExternalFallbackHere = isExternalSearchEnabled && (
        category == MusicSearchCategory.ALL ||
            category == MusicSearchCategory.TRACKS ||
            category == MusicSearchCategory.EXTERNAL
        )

    if (category != MusicSearchCategory.EXTERNAL && isSearching && loadedCount == 0) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = tokens.accent)
                Text(
                    text = if (isAudiobookLibrary) "正在有声书库中检索..." else "正在检索当前媒体库...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        return
    }

    if (loadedCount == 0 && !supportsExternalFallbackHere) {
        Box(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = error ?: if (isAudiobookLibrary) {
                    "当前有声书库未找到匹配结果，试试更换关键词"
                } else {
                    "当前音乐库未找到匹配结果，试试更换关键词"
                },
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        return
    }

    val showArtists = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.ARTISTS) && artists.isNotEmpty()
    val showAlbums = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.ALBUMS) && albums.isNotEmpty()
    val showPlaylists = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.PLAYLISTS) && playlists.isNotEmpty()
    val showTracks = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.TRACKS) && tracks.isNotEmpty()
    val showExternalSection = supportsExternalFallbackHere && (
        category == MusicSearchCategory.EXTERNAL ||
            tracks.isEmpty() ||
            externalSearchAttempted ||
            externalTracks.isNotEmpty() ||
            isSearchingExternal
        )
    val showExternalPromptOnly = supportsExternalFallbackHere &&
        !showExternalSection &&
        tracks.isNotEmpty()
    val showJellyfinEmptyNotice = supportsExternalFallbackHere &&
        category != MusicSearchCategory.EXTERNAL &&
        tracks.isEmpty() &&
        !isSearching

    val jellyfinSourceBadge = if (!isAudiobookLibrary && isExternalSearchEnabled) {
        "Jellyfin 曲库 · 无损" to EmeraldReady
    } else {
        null
    }

    var localSortOption by remember(query) { mutableStateOf(MediaListSortOption.RATING) }
    val sortedTracks = remember(tracks, localSortOption, isAudiobookLibrary) {
        if (isAudiobookLibrary) tracks else MediaListSorter.sortTracks(tracks, localSortOption)
    }
    val sortedArtists = remember(artists, localSortOption, isAudiobookLibrary) {
        if (isAudiobookLibrary) artists else MediaListSorter.sortArtists(artists, localSortOption)
    }
    val sortedAlbums = remember(albums, localSortOption, isAudiobookLibrary) {
        if (isAudiobookLibrary) albums else MediaListSorter.sortAlbums(albums, localSortOption)
    }
    val localSortTrailing: (@Composable () -> Unit)? = if (!isAudiobookLibrary) {
        {
            MediaSortSelectorChip(
                selectedOption = localSortOption,
                options = listOf(MediaListSortOption.RATING, MediaListSortOption.NAME),
                onSelectOption = { localSortOption = it },
                testTag = "search_local_sort_btn"
            )
        }
    } else null

    val safeTracksTotal = maxOf(sortedTracks.size, tracksTotalCount)
    val safeArtistsTotal = maxOf(sortedArtists.size, artistsTotalCount)
    val safeAlbumsTotal = maxOf(sortedAlbums.size, albumsTotalCount)
    val trackTitlePrefix = if (isAudiobookLibrary) "匹配分集" else "单曲"
    val albumTitlePrefix = if (isAudiobookLibrary) "有声书" else "专辑"
    val trackHeaderLabel = if (category == MusicSearchCategory.TRACKS && hasMoreTracks) {
        "$trackTitlePrefix (已加载 ${sortedTracks.size} / $safeTracksTotal)"
    } else {
        "$trackTitlePrefix ($safeTracksTotal)"
    }

    if (isGridLayout) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 900.dp -> 5
                maxWidth >= 640.dp -> 4
                maxWidth >= 420.dp -> 3
                else -> 2
            }
            val gridState = rememberLazyGridState()
            if (category == MusicSearchCategory.TRACKS && hasMoreTracks && !isLoadingMoreTracks) {
                LaunchedEffect(gridState, tracks.size, hasMoreTracks, isLoadingMoreTracks) {
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        last to info.totalItemsCount
                    }
                        .distinctUntilChanged()
                        .filter { (last, total) -> total > 0 && last >= total - 8 }
                        .collect { onLoadMoreTracks() }
                }
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // In Audiobook Library, prioritize Audiobook containers first!
                if (isAudiobookLibrary && showAlbums) {
                    item(key = "hdr_ab_first", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("$albumTitlePrefix ($safeAlbumsTotal)", if (category == MusicSearchCategory.ALL && safeAlbumsTotal > 6) "全部" else null) {
                            onSelectCategory(MusicSearchCategory.ALBUMS)
                        }
                    }
                    val displayAlbums = if (category == MusicSearchCategory.ALL) albums.take(6) else albums
                    items(displayAlbums, key = { "al_first_${it.id}" }) { album ->
                        SearchSquareCard(
                            title = album.name,
                            subtitle = listOfNotNull(
                                album.artist.takeIf { it.isNotBlank() && it != "未知艺术家" },
                                album.songCount.takeIf { it > 0 }?.let { "共 $it 集" }
                            ).joinToString(" · ").ifBlank { "点击进入选集" },
                            imageUrl = album.imageUrl,
                            placeholderIcon = Icons.Default.Headphones,
                            accent = tokens.accent,
                            onClick = { onOpenAlbum(album) }
                        )
                    }
                }
                if (showTracks) {
                    item(key = "hdr_tracks", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader(
                            title = trackHeaderLabel,
                            sourceBadge = jellyfinSourceBadge,
                            actionText = if (category == MusicSearchCategory.ALL && safeTracksTotal > 8) "全部 ($safeTracksTotal)" else null,
                            trailingContent = if (category == MusicSearchCategory.TRACKS) localSortTrailing else null
                        ) {
                            onSelectCategory(MusicSearchCategory.TRACKS)
                        }
                    }
                    val displayTracks = if (category == MusicSearchCategory.ALL) sortedTracks.take(8) else sortedTracks
                    items(displayTracks, key = { "tr_${it.id}" }) { track ->
                        SearchSquareCard(
                            title = track.title,
                            subtitle = listOfNotNull(
                                if (isAudiobookLibrary) "点即正序连播" else null,
                                track.artist.takeIf { it.isNotBlank() },
                                track.album.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            imageUrl = track.imageUrl,
                            placeholderIcon = Icons.Default.MusicNote,
                            accent = if (isAudiobookLibrary) tokens.secondary else NeonMagenta,
                            onClick = { onPlayTrack(track) }
                        )
                    }
                    if (category == MusicSearchCategory.TRACKS) {
                        item(key = "search_tracks_footer", span = { GridItemSpan(maxLineSpan) }) {
                            PaginationFooter(
                                loadedCount = sortedTracks.size,
                                totalCount = safeTracksTotal,
                                isLoadingMore = isLoadingMoreTracks,
                                hasMore = hasMoreTracks,
                                unitLabel = "条结果",
                                onLoadMore = onLoadMoreTracks
                            )
                        }
                    }
                }
                if (showArtists) {
                    item(key = "hdr_artists", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader(
                            title = "歌手 ($safeArtistsTotal)",
                            actionText = if (category == MusicSearchCategory.ALL && safeArtistsTotal > 6) "全部" else null,
                            trailingContent = if (category == MusicSearchCategory.ARTISTS) localSortTrailing else null
                        ) {
                            onSelectCategory(MusicSearchCategory.ARTISTS)
                        }
                    }
                    val displayArtists = if (category == MusicSearchCategory.ALL) sortedArtists.take(6) else sortedArtists
                    items(displayArtists, key = { "ar_${it.id}" }) { artist ->
                        SearchSquareCard(
                            title = artist.name,
                            subtitle = formatSearchArtistSubtitle(artist, compact = true),
                            imageUrl = artist.imageUrl,
                            placeholderIcon = Icons.Default.Person,
                            accent = ElectricCyan,
                            isCircularImage = true,
                            onClick = { onOpenArtist(artist) }
                        )
                    }
                }
                if (!isAudiobookLibrary && showAlbums) {
                    item(key = "hdr_albums", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader(
                            title = "$albumTitlePrefix ($safeAlbumsTotal)",
                            actionText = if (category == MusicSearchCategory.ALL && safeAlbumsTotal > 6) "全部" else null,
                            trailingContent = if (category == MusicSearchCategory.ALBUMS) localSortTrailing else null
                        ) {
                            onSelectCategory(MusicSearchCategory.ALBUMS)
                        }
                    }
                    val displayAlbums = if (category == MusicSearchCategory.ALL) sortedAlbums.take(6) else sortedAlbums
                    items(displayAlbums, key = { "al_${it.id}" }) { album ->
                        SearchSquareCard(
                            title = album.name,
                            subtitle = album.artist,
                            imageUrl = album.imageUrl,
                            placeholderIcon = Icons.Default.Album,
                            accent = SpotlightGold,
                            onClick = { onOpenAlbum(album) }
                        )
                    }
                }
                if (showPlaylists) {
                    item(key = "hdr_playlists", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("歌单 (${playlists.size})", if (category == MusicSearchCategory.ALL && playlists.size > 6) "全部" else null) {
                            onSelectCategory(MusicSearchCategory.PLAYLISTS)
                        }
                    }
                    val displayPlaylists = if (category == MusicSearchCategory.ALL) playlists.take(6) else playlists
                    items(displayPlaylists, key = { "pl_${it.id}" }) { playlist ->
                        SearchSquareCard(
                            title = playlist.name,
                            subtitle = "${playlist.songCount} 首曲目",
                            imageUrl = playlist.imageUrl,
                            placeholderIcon = Icons.Default.QueueMusic,
                            accent = EmeraldReady,
                            onClick = { onOpenPlaylist(playlist) }
                        )
                    }
                }
                if (showJellyfinEmptyNotice) {
                    item(key = "grid_jf_empty_notice", span = { GridItemSpan(maxLineSpan) }) {
                        JellyfinNoMatchFallbackNotice(query = query)
                    }
                }
                if (showExternalPromptOnly) {
                    item(key = "grid_ext_prompt", span = { GridItemSpan(maxLineSpan) }) {
                        ExternalSearchPromptBanner(
                            query = query,
                            serviceName = externalServiceName,
                            onSearchExternal = onSearchExternalTracks
                        )
                    }
                }
                if (showExternalSection) {
                    item(key = "grid_hdr_ext", span = { GridItemSpan(maxLineSpan) }) {
                        ExternalSearchSectionHeader(
                            serviceName = externalServiceName,
                            resultCount = totalExternalTrackCount,
                            activeImportCount = activeExternalImportCount,
                            isSearching = isSearchingExternal,
                            onRefreshExternal = onSearchExternalTracks,
                            onOpenImportTasks = onOpenImportTasks
                        )
                    }
                    if (externalAvailableSources.size > 1 && !isSearchingExternal) {
                        item(key = "grid_ext_source_tabs", span = { GridItemSpan(maxLineSpan) }) {
                            ExternalSourceFilterBar(
                                sources = externalAvailableSources,
                                selectedKey = selectedExternalSourceGroup,
                                onSelectSource = onSelectExternalSourceGroup,
                                testTagPrefix = "search_external_source_tab"
                            )
                        }
                    }
                    when {
                        isSearchingExternal && totalExternalTrackCount == 0 -> {
                            item(key = "grid_ext_loading", span = { GridItemSpan(maxLineSpan) }) {
                                ExternalSearchLoadingCard(
                                    query = query,
                                    serviceName = externalServiceName
                                )
                            }
                        }
                        externalTracks.isNotEmpty() -> {
                            items(
                                items = externalTracks,
                                key = { "grid_ext_${it.uniqueKey}_${it.sourceRef.orEmpty()}_${it.resolvedSourceGroup}" },
                                span = { GridItemSpan(maxLineSpan) }
                            ) { extTrack ->
                                ExternalSearchTrackRow(
                                    track = extTrack,
                                    onPlay = { onPlayExternalTrack(extTrack) },
                                    onRequestImport = { onRequestExternalTrackImport(extTrack) }
                                )
                            }
                        }
                        totalExternalTrackCount > 0 -> {
                            item(key = "grid_ext_tab_empty", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "当前音源下暂无匹配结果，可切换上方其他音源查看",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    modifier = Modifier.padding(vertical = 18.dp, horizontal = 8.dp)
                                )
                            }
                        }
                        externalSearchAttempted -> {
                            item(key = "grid_ext_fallback", span = { GridItemSpan(maxLineSpan) }) {
                                ExternalSearchEmptyStateCard(
                                    query = query,
                                    serviceName = externalServiceName,
                                    isEndpointUnsupported = externalSearchUnsupported,
                                    errorMessage = externalSearchError,
                                    onRetrySearch = onSearchExternalTracks
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        val listState = rememberLazyListState()
        if (category == MusicSearchCategory.TRACKS && hasMoreTracks && !isLoadingMoreTracks) {
            LaunchedEffect(listState, tracks.size, hasMoreTracks, isLoadingMoreTracks) {
                snapshotFlow {
                    val info = listState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    last to info.totalItemsCount
                }
                    .distinctUntilChanged()
                    .filter { (last, total) -> total > 0 && last >= total - 10 }
                    .collect { onLoadMoreTracks() }
            }
        }
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = modifier.fillMaxSize()
        ) {
            // In Audiobook Library, show matching Audiobooks first (click -> Minimalist Audiobook Detail Page)
            if (isAudiobookLibrary && showAlbums) {
                item(key = "hdr_ab_first") {
                    SearchSectionHeader("$albumTitlePrefix ($safeAlbumsTotal)", if (category == MusicSearchCategory.ALL && safeAlbumsTotal > 6) "全部" else null) {
                        onSelectCategory(MusicSearchCategory.ALBUMS)
                    }
                }
                val displayAlbums = if (category == MusicSearchCategory.ALL) albums.take(6) else albums
                items(displayAlbums, key = { "al_first_${it.id}" }) { album ->
                    SearchListRow(
                        title = album.name,
                        subtitle = listOfNotNull(
                            album.artist.takeIf { it.isNotBlank() && it != "未知艺术家" },
                            album.songCount.takeIf { it > 0 }?.let { "共 $it 集" }
                        ).joinToString(" · ").ifBlank { "点击进入有声书选集" },
                        imageUrl = album.imageUrl,
                        placeholderIcon = Icons.Default.Headphones,
                        accent = tokens.accent,
                        badge = "进详情",
                        onClick = { onOpenAlbum(album) }
                    )
                }
            }
            if (showTracks) {
                item(key = "hdr_tracks") {
                    SearchSectionHeader(
                        title = trackHeaderLabel,
                        sourceBadge = jellyfinSourceBadge,
                        actionText = if (category == MusicSearchCategory.ALL && safeTracksTotal > 8) "全部 ($safeTracksTotal)" else null,
                        trailingContent = if (category == MusicSearchCategory.TRACKS) localSortTrailing else null
                    ) {
                        onSelectCategory(MusicSearchCategory.TRACKS)
                    }
                }
                val displayTracks = if (category == MusicSearchCategory.ALL) sortedTracks.take(8) else sortedTracks
                items(displayTracks, key = { "tr_${it.id}" }) { track ->
                    if (isAudiobookLibrary) {
                        val badgeLabel = if (track.durationMs > 0L) {
                            MediaFileParser.formatDurationMs(track.durationMs)
                        } else {
                            "正序连播"
                        }
                        SearchListRow(
                            title = track.title,
                            subtitle = listOf(track.album, track.artist).filter { it.isNotBlank() }.joinToString(" · "),
                            imageUrl = track.imageUrl,
                            placeholderIcon = Icons.Default.Headphones,
                            accent = tokens.secondary,
                            badge = badgeLabel,
                            onClick = { onPlayTrack(track) }
                        )
                    } else {
                        MusicSongSearchResultRow(
                            track = track,
                            isFavorite = track.isFavorite || track.id in favoriteTrackIds,
                            onPlay = { onPlayTrack(track) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
                if (category == MusicSearchCategory.TRACKS) {
                    item(key = "search_tracks_footer") {
                        PaginationFooter(
                            loadedCount = sortedTracks.size,
                            totalCount = safeTracksTotal,
                            isLoadingMore = isLoadingMoreTracks,
                            hasMore = hasMoreTracks,
                            unitLabel = "条结果",
                            onLoadMore = onLoadMoreTracks
                        )
                    }
                }
            }
            if (showArtists) {
                item(key = "hdr_artists") {
                    SearchSectionHeader(
                        title = "歌手 ($safeArtistsTotal)",
                        actionText = if (category == MusicSearchCategory.ALL && safeArtistsTotal > 6) "全部" else null,
                        trailingContent = if (category == MusicSearchCategory.ARTISTS) localSortTrailing else null
                    ) {
                        onSelectCategory(MusicSearchCategory.ARTISTS)
                    }
                }
                val displayArtists = if (category == MusicSearchCategory.ALL) sortedArtists.take(6) else sortedArtists
                items(displayArtists, key = { "ar_${it.id}" }) { artist ->
                    SearchListRow(
                        title = artist.name,
                        subtitle = formatSearchArtistSubtitle(artist, compact = false),
                        imageUrl = artist.imageUrl,
                        placeholderIcon = Icons.Default.Person,
                        accent = ElectricCyan,
                        badge = if (artist.songCount > 0) "${artist.songCount} 首" else "歌手",
                        onClick = { onOpenArtist(artist) }
                    )
                }
            }
            if (!isAudiobookLibrary && showAlbums) {
                item(key = "hdr_albums") {
                    SearchSectionHeader(
                        title = "$albumTitlePrefix ($safeAlbumsTotal)",
                        actionText = if (category == MusicSearchCategory.ALL && safeAlbumsTotal > 6) "全部" else null,
                        trailingContent = if (category == MusicSearchCategory.ALBUMS) localSortTrailing else null
                    ) {
                        onSelectCategory(MusicSearchCategory.ALBUMS)
                    }
                }
                val displayAlbums = if (category == MusicSearchCategory.ALL) sortedAlbums.take(6) else sortedAlbums
                items(displayAlbums, key = { "al_${it.id}" }) { album ->
                    SearchListRow(
                        title = album.name,
                        subtitle = album.artist,
                        imageUrl = album.imageUrl,
                        placeholderIcon = Icons.Default.Album,
                        accent = SpotlightGold,
                        badge = album.year?.toString() ?: "专辑",
                        onClick = { onOpenAlbum(album) }
                    )
                }
            }
            if (showPlaylists) {
                item(key = "hdr_playlists") {
                    SearchSectionHeader("歌单 (${playlists.size})", if (category == MusicSearchCategory.ALL && playlists.size > 6) "全部" else null) {
                        onSelectCategory(MusicSearchCategory.PLAYLISTS)
                    }
                }
                val displayPlaylists = if (category == MusicSearchCategory.ALL) playlists.take(6) else playlists
                items(displayPlaylists, key = { "pl_${it.id}" }) { playlist ->
                    SearchListRow(
                        title = playlist.name,
                        subtitle = "${playlist.songCount} 首曲目",
                        imageUrl = playlist.imageUrl,
                        placeholderIcon = Icons.Default.QueueMusic,
                        accent = EmeraldReady,
                        badge = "歌单",
                        onClick = { onOpenPlaylist(playlist) }
                    )
                }
            }
            if (showJellyfinEmptyNotice) {
                item(key = "list_jf_empty_notice") {
                    JellyfinNoMatchFallbackNotice(query = query)
                }
            }
            if (showExternalPromptOnly) {
                item(key = "list_ext_prompt") {
                    ExternalSearchPromptBanner(
                        query = query,
                        serviceName = externalServiceName,
                        onSearchExternal = onSearchExternalTracks
                    )
                }
            }
            if (showExternalSection) {
                item(key = "list_hdr_ext") {
                    ExternalSearchSectionHeader(
                        serviceName = externalServiceName,
                        resultCount = totalExternalTrackCount,
                        activeImportCount = activeExternalImportCount,
                        isSearching = isSearchingExternal,
                        onRefreshExternal = onSearchExternalTracks,
                        onOpenImportTasks = onOpenImportTasks
                    )
                }
                if (externalAvailableSources.size > 1 && !isSearchingExternal) {
                    item(key = "list_ext_source_tabs") {
                        ExternalSourceFilterBar(
                            sources = externalAvailableSources,
                            selectedKey = selectedExternalSourceGroup,
                            onSelectSource = onSelectExternalSourceGroup,
                            testTagPrefix = "search_external_source_tab"
                        )
                    }
                }
                when {
                    isSearchingExternal && totalExternalTrackCount == 0 -> {
                        item(key = "list_ext_loading") {
                            ExternalSearchLoadingCard(
                                query = query,
                                serviceName = externalServiceName
                            )
                        }
                    }
                    externalTracks.isNotEmpty() -> {
                        items(
                            items = externalTracks,
                            key = { "list_ext_${it.uniqueKey}_${it.sourceRef.orEmpty()}_${it.resolvedSourceGroup}" }
                        ) { extTrack ->
                            ExternalSearchTrackRow(
                                track = extTrack,
                                onPlay = { onPlayExternalTrack(extTrack) },
                                onRequestImport = { onRequestExternalTrackImport(extTrack) }
                            )
                        }
                    }
                    totalExternalTrackCount > 0 -> {
                        item(key = "list_ext_tab_empty") {
                            Text(
                                text = "当前音源下暂无匹配结果，可切换上方其他音源查看",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                                modifier = Modifier.padding(vertical = 18.dp, horizontal = 8.dp)
                            )
                        }
                    }
                    externalSearchAttempted -> {
                        item(key = "list_ext_fallback") {
                            ExternalSearchEmptyStateCard(
                                query = query,
                                serviceName = externalServiceName,
                                isEndpointUnsupported = externalSearchUnsupported,
                                errorMessage = externalSearchError,
                                onRetrySearch = onSearchExternalTracks
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicSongSearchResultRow(
    track: JellyfinTrack,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .clickable(onClick = onPlay)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("search_song_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArtThumb(imageUrl = track.imageUrl, sizeDp = 44, cornerDp = 8)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" - "),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.testTag("search_song_fav_${track.id}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (isFavorite) "取消喜欢" else "喜欢",
                tint = if (isFavorite) NeonMagenta else TextMuted,
                modifier = Modifier.size(19.dp)
            )
        }
        IconButton(
            onClick = onAddToQueue,
            modifier = Modifier.testTag("search_song_add_queue_${track.id}")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "加入播放列表",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onAddToPlaylist,
            modifier = Modifier.testTag("search_song_add_playlist_${track.id}")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = "加入歌单",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun VideoSearchResultsBody(
    category: VideoSearchCategory,
    isVideoKtv: Boolean,
    isGridLayout: Boolean,
    jellyfinVideos: List<JellyfinVideoItem>,
    openListItems: List<RemoteMediaItem>,
    localVideos: List<LocalVideoEntity>,
    onPlayJellyfin: (JellyfinVideoItem) -> Unit,
    onClickOpenList: (RemoteMediaItem) -> Unit,
    onPlayLocal: (LocalVideoEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = KtvTheme.tokens
    val showJellyfin = (category == VideoSearchCategory.ALL || category == VideoSearchCategory.JELLYFIN) && jellyfinVideos.isNotEmpty()
    val showOpenList = (category == VideoSearchCategory.ALL || category == VideoSearchCategory.OPENLIST) && openListItems.isNotEmpty()
    val showLocal = (category == VideoSearchCategory.ALL || category == VideoSearchCategory.LOCAL) && localVideos.isNotEmpty()

    if (!showJellyfin && !showOpenList && !showLocal) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("未找到匹配的视频结果，试试按「搜索」触发网盘索引查询", color = TextSecondary)
        }
        return
    }

    if (isGridLayout) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 900.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showJellyfin) {
                    item(key = "hdr_jf", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("Jellyfin 影视 (${jellyfinVideos.size})")
                    }
                    items(jellyfinVideos, key = { "jf_${it.id}" }) { item ->
                        SearchSquareCard(
                            title = item.title,
                            subtitle = item.displaySubtitle.ifBlank { if (item.isSeries) "剧集" else "电影" },
                            imageUrl = item.imageUrl,
                            placeholderIcon = Icons.Default.Movie,
                            accent = tokens.accent,
                            aspectRatio = 16f / 10f,
                            onClick = { onPlayJellyfin(item) }
                        )
                    }
                }
                if (showOpenList) {
                    item(key = "hdr_ol", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("OpenList 网盘 (${openListItems.size})")
                    }
                    items(openListItems, key = { "ol_${it.serverId}:${it.remotePath}" }) { item ->
                        SearchSquareCard(
                            title = if (item.isDirectory) item.name else item.title,
                            subtitle = when {
                                item.isDirectory -> "文件夹"
                                isVideoKtv -> "${item.artist} · 点歌"
                                else -> item.artist.takeIf { it.isNotBlank() && it != "未知歌手" } ?: "网盘秒播"
                            },
                            imageUrl = null,
                            placeholderIcon = if (item.isDirectory) Icons.Default.Folder else Icons.Default.LiveTv,
                            accent = if (item.isDirectory) SpotlightGold else tokens.accent,
                            aspectRatio = 16f / 10f,
                            onClick = { onClickOpenList(item) }
                        )
                    }
                }
                if (showLocal) {
                    item(key = "hdr_loc", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("本地视频 (${localVideos.size})")
                    }
                    items(localVideos, key = { "loc_${it.id}" }) { video ->
                        SearchSquareCard(
                            title = video.title,
                            subtitle = video.folderName,
                            imageUrl = null,
                            placeholderIcon = Icons.Default.VideoFile,
                            accent = EmeraldReady,
                            aspectRatio = 16f / 10f,
                            onClick = { onPlayLocal(video) }
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = modifier.fillMaxSize()
        ) {
            if (showJellyfin) {
                item(key = "hdr_jf") { SearchSectionHeader("Jellyfin 影视 (${jellyfinVideos.size})") }
                items(jellyfinVideos, key = { "jf_${it.id}" }) { item ->
                    SearchListRow(
                        title = item.title,
                        subtitle = item.displaySubtitle.ifBlank { if (item.isSeries) "剧集" else "影片" },
                        imageUrl = item.imageUrl,
                        placeholderIcon = Icons.Default.Movie,
                        accent = tokens.accent,
                        badge = if (item.isSeries) "剧集" else "影视",
                        onClick = { onPlayJellyfin(item) }
                    )
                }
            }
            if (showOpenList) {
                item(key = "hdr_ol") { SearchSectionHeader("OpenList 网盘 (${openListItems.size})") }
                items(openListItems, key = { "ol_${it.serverId}:${it.remotePath}" }) { item ->
                    SearchListRow(
                        title = if (item.isDirectory) item.name else item.title,
                        subtitle = if (item.isDirectory) "目录" else "${item.artist} · ${MediaFileParser.formatFileSize(item.sizeBytes)}",
                        imageUrl = null,
                        placeholderIcon = if (item.isDirectory) Icons.Default.Folder else Icons.Default.PlayArrow,
                        accent = if (item.isDirectory) SpotlightGold else tokens.accent,
                        badge = if (isVideoKtv && !item.isDirectory) "点歌" else "网盘",
                        onClick = { onClickOpenList(item) }
                    )
                }
            }
            if (showLocal) {
                item(key = "hdr_loc") { SearchSectionHeader("本地视频 (${localVideos.size})") }
                items(localVideos, key = { "loc_${it.id}" }) { video ->
                    SearchListRow(
                        title = video.title,
                        subtitle = video.folderName,
                        imageUrl = null,
                        placeholderIcon = Icons.Default.VideoFile,
                        accent = EmeraldReady,
                        badge = "本地",
                        onClick = { onPlayLocal(video) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(
    title: String,
    actionText: String? = null,
    sourceBadge: Pair<String, Color>? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sourceBadge != null) {
                LibrarySourceBadge(label = sourceBadge.first, tint = sourceBadge.second)
            }
        }
        if (trailingContent != null) {
            trailingContent()
        } else if (!actionText.isNullOrBlank()) {
            TextButton(onClick = onAction) {
                Text(actionText, style = MaterialTheme.typography.labelMedium, color = KtvTheme.tokens.accent)
            }
        }
    }
}

@Composable
private fun SearchSquareCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    aspectRatio: Float = 1f,
    isCircularImage: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.22f), ObsidianSurfaceElevated)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = if (isCircularImage) {
                        Modifier
                            .padding(12.dp)
                            .fillMaxSize()
                            .clip(CircleShape)
                    } else {
                        Modifier.fillMaxSize()
                    }
                )
            } else {
                Icon(placeholderIcon, contentDescription = null, tint = accent, modifier = Modifier.size(34.dp))
            }
        }
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle.ifBlank { "点击查看" },
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SearchListRow(
    title: String,
    subtitle: String,
    imageUrl: String?,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    badge: String? = null,
    onClick: () -> Unit
) {
    val tokens = KtvTheme.tokens
    val cardShape = RoundedCornerShape(tokens.cardCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(ObsidianSurface)
            .border(tokens.borderWidth, ObsidianBorder, cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(tokens.buttonCorner))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(placeholderIcon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

private fun formatSearchArtistSubtitle(artist: JellyfinArtist, compact: Boolean): String {
    val parts = buildList {
        if (artist.albumCount > 0) {
            add(if (compact) "${artist.albumCount} 专辑" else "${artist.albumCount} 张专辑")
        }
        if (artist.songCount > 0) {
            add(if (compact) "${artist.songCount} 曲" else "${artist.songCount} 首歌曲")
        }
    }
    return parts.joinToString(" · ").ifBlank { "歌手主页" }
}
