package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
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
import com.example.data.model.JellyfinAlbum
import com.example.data.model.JellyfinArtist
import com.example.data.model.JellyfinPlaylist
import com.example.data.model.JellyfinTrack
import com.example.data.model.JellyfinVideoItem
import com.example.data.model.MediaFileParser
import com.example.data.model.RemoteMediaItem
import com.example.data.model.VideoSubMode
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
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.DiscoverUiState
import com.example.viewmodel.MusicUiState
import com.example.viewmodel.VideoHubUiState

private enum class MusicSearchCategory(val label: String) {
    ALL("综合"),
    TRACKS("曲目"),
    ARTISTS("歌手"),
    ALBUMS("专辑"),
    PLAYLISTS("歌单")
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
    videoHubState: VideoHubUiState,
    discoverState: DiscoverUiState,
    localVideos: List<LocalVideoEntity>,
    isGridLayout: Boolean,
    onToggleGridLayout: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    // Music callbacks
    onPlayMusicTrack: (JellyfinTrack, List<JellyfinTrack>) -> Unit,
    onOpenMusicArtist: (JellyfinArtist) -> Unit,
    onOpenMusicAlbum: (JellyfinAlbum) -> Unit,
    onOpenMusicPlaylist: (JellyfinPlaylist) -> Unit,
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

    val cleanQuery = query.trim()
    val lowerQuery = cleanQuery.lowercase()

    // Live Music matches
    val matchedTracks = remember(lowerQuery, musicState.tracks, musicState.dailyPicks, musicState.recentTracks, musicState.favoriteTracks) {
        if (lowerQuery.isEmpty()) emptyList()
        else {
            val pool = (musicState.tracks + musicState.dailyPicks + musicState.recentTracks + musicState.favoriteTracks)
                .distinctBy { it.id }
            pool.filter {
                it.title.lowercase().contains(lowerQuery) ||
                    it.artist.lowercase().contains(lowerQuery) ||
                    it.album.lowercase().contains(lowerQuery)
            }
        }
    }
    val matchedArtists = remember(lowerQuery, musicState.artists) {
        if (lowerQuery.isEmpty()) emptyList()
        else musicState.artists.filter { it.name.lowercase().contains(lowerQuery) }
    }
    val matchedAlbums = remember(lowerQuery, musicState.albums, musicState.latestAlbums) {
        if (lowerQuery.isEmpty()) emptyList()
        else (musicState.albums + musicState.latestAlbums).distinctBy { it.id }.filter {
            it.name.lowercase().contains(lowerQuery) || it.artist.lowercase().contains(lowerQuery)
        }
    }
    val matchedPlaylists = remember(lowerQuery, musicState.playlists) {
        if (lowerQuery.isEmpty()) emptyList()
        else musicState.playlists.filter { it.name.lowercase().contains(lowerQuery) }
    }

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
            .background(ObsidianBg)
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
                    if (next.trim().isNotEmpty()) {
                        onSubmitQuery(next.trim())
                    }
                },
                placeholder = {
                    Text(
                        text = when {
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
                            onClick = { query = "" },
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

            // Grid <-> List Switch right on the search bar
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
                                        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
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
        } else {
            // Active Query: Category Tabs + Grid/List Results
            if (isMusic) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MusicSearchCategory.entries.forEach { cat ->
                        val count = when (cat) {
                            MusicSearchCategory.ALL -> matchedTracks.size + matchedArtists.size + matchedAlbums.size + matchedPlaylists.size
                            MusicSearchCategory.TRACKS -> matchedTracks.size
                            MusicSearchCategory.ARTISTS -> matchedArtists.size
                            MusicSearchCategory.ALBUMS -> matchedAlbums.size
                            MusicSearchCategory.PLAYLISTS -> matchedPlaylists.size
                        }
                        FilterChip(
                            selected = musicCategory == cat,
                            onClick = { musicCategory = cat },
                            label = { Text("${cat.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentSoft,
                                selectedLabelColor = accent
                            ),
                            modifier = Modifier.testTag("search_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                MusicSearchResultsBody(
                    category = musicCategory,
                    isGridLayout = isGridLayout,
                    tracks = matchedTracks,
                    artists = matchedArtists,
                    albums = matchedAlbums,
                    playlists = matchedPlaylists,
                    onSelectCategory = { musicCategory = it },
                    onPlayTrack = { track ->
                        onSubmitQuery(cleanQuery)
                        onPlayMusicTrack(track, matchedTracks)
                    },
                    onOpenArtist = { artist ->
                        onSubmitQuery(cleanQuery)
                        onOpenMusicArtist(artist)
                        onClose()
                    },
                    onOpenAlbum = { album ->
                        onSubmitQuery(cleanQuery)
                        onOpenMusicAlbum(album)
                        onClose()
                    },
                    onOpenPlaylist = { playlist ->
                        onSubmitQuery(cleanQuery)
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
private fun MusicSearchResultsBody(
    category: MusicSearchCategory,
    isGridLayout: Boolean,
    tracks: List<JellyfinTrack>,
    artists: List<JellyfinArtist>,
    albums: List<JellyfinAlbum>,
    playlists: List<JellyfinPlaylist>,
    onSelectCategory: (MusicSearchCategory) -> Unit,
    onPlayTrack: (JellyfinTrack) -> Unit,
    onOpenArtist: (JellyfinArtist) -> Unit,
    onOpenAlbum: (JellyfinAlbum) -> Unit,
    onOpenPlaylist: (JellyfinPlaylist) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCount = when (category) {
        MusicSearchCategory.ALL -> tracks.size + artists.size + albums.size + playlists.size
        MusicSearchCategory.TRACKS -> tracks.size
        MusicSearchCategory.ARTISTS -> artists.size
        MusicSearchCategory.ALBUMS -> albums.size
        MusicSearchCategory.PLAYLISTS -> playlists.size
    }

    if (totalCount == 0) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("未找到匹配的音乐结果，试试更换关键词", color = TextSecondary)
        }
        return
    }

    val showArtists = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.ARTISTS) && artists.isNotEmpty()
    val showAlbums = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.ALBUMS) && albums.isNotEmpty()
    val showPlaylists = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.PLAYLISTS) && playlists.isNotEmpty()
    val showTracks = (category == MusicSearchCategory.ALL || category == MusicSearchCategory.TRACKS) && tracks.isNotEmpty()

    if (isGridLayout) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 900.dp -> 5
                maxWidth >= 640.dp -> 4
                maxWidth >= 420.dp -> 3
                else -> 2
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showTracks) {
                    item(key = "hdr_tracks", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("曲目 (${tracks.size})", if (category == MusicSearchCategory.ALL && tracks.size > 6) "全部" else null) {
                            onSelectCategory(MusicSearchCategory.TRACKS)
                        }
                    }
                    val displayTracks = if (category == MusicSearchCategory.ALL) tracks.take(8) else tracks
                    items(displayTracks, key = { "tr_${it.id}" }) { track ->
                        SearchSquareCard(
                            title = track.title,
                            subtitle = track.artist,
                            imageUrl = track.imageUrl,
                            placeholderIcon = Icons.Default.MusicNote,
                            accent = NeonMagenta,
                            onClick = { onPlayTrack(track) }
                        )
                    }
                }
                if (showArtists) {
                    item(key = "hdr_artists", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("歌手 (${artists.size})", if (category == MusicSearchCategory.ALL && artists.size > 6) "全部" else null) {
                            onSelectCategory(MusicSearchCategory.ARTISTS)
                        }
                    }
                    val displayArtists = if (category == MusicSearchCategory.ALL) artists.take(6) else artists
                    items(displayArtists, key = { "ar_${it.id}" }) { artist ->
                        SearchSquareCard(
                            title = artist.name,
                            subtitle = "${artist.albumCount} 专辑 · ${artist.songCount} 曲",
                            imageUrl = artist.imageUrl,
                            placeholderIcon = Icons.Default.Person,
                            accent = ElectricCyan,
                            isCircularImage = true,
                            onClick = { onOpenArtist(artist) }
                        )
                    }
                }
                if (showAlbums) {
                    item(key = "hdr_albums", span = { GridItemSpan(maxLineSpan) }) {
                        SearchSectionHeader("专辑 (${albums.size})", if (category == MusicSearchCategory.ALL && albums.size > 6) "全部" else null) {
                            onSelectCategory(MusicSearchCategory.ALBUMS)
                        }
                    }
                    val displayAlbums = if (category == MusicSearchCategory.ALL) albums.take(6) else albums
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
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = modifier.fillMaxSize()
        ) {
            if (showTracks) {
                item(key = "hdr_tracks") {
                    SearchSectionHeader("曲目 (${tracks.size})", if (category == MusicSearchCategory.ALL && tracks.size > 8) "全部" else null) {
                        onSelectCategory(MusicSearchCategory.TRACKS)
                    }
                }
                val displayTracks = if (category == MusicSearchCategory.ALL) tracks.take(8) else tracks
                items(displayTracks, key = { "tr_${it.id}" }) { track ->
                    SearchListRow(
                        title = track.title,
                        subtitle = "${track.artist} · ${track.album}",
                        imageUrl = track.imageUrl,
                        placeholderIcon = Icons.Default.MusicNote,
                        accent = NeonMagenta,
                        badge = if (track.durationMs > 0L) MediaFileParser.formatDurationMs(track.durationMs) else null,
                        onClick = { onPlayTrack(track) }
                    )
                }
            }
            if (showArtists) {
                item(key = "hdr_artists") {
                    SearchSectionHeader("歌手 (${artists.size})", if (category == MusicSearchCategory.ALL && artists.size > 6) "全部" else null) {
                        onSelectCategory(MusicSearchCategory.ARTISTS)
                    }
                }
                val displayArtists = if (category == MusicSearchCategory.ALL) artists.take(6) else artists
                items(displayArtists, key = { "ar_${it.id}" }) { artist ->
                    SearchListRow(
                        title = artist.name,
                        subtitle = "${artist.albumCount} 张专辑 · ${artist.songCount} 首歌曲",
                        imageUrl = artist.imageUrl,
                        placeholderIcon = Icons.Default.Person,
                        accent = ElectricCyan,
                        badge = "歌手",
                        onClick = { onOpenArtist(artist) }
                    )
                }
            }
            if (showAlbums) {
                item(key = "hdr_albums") {
                    SearchSectionHeader("专辑 (${albums.size})", if (category == MusicSearchCategory.ALL && albums.size > 6) "全部" else null) {
                        onSelectCategory(MusicSearchCategory.ALBUMS)
                    }
                }
                val displayAlbums = if (category == MusicSearchCategory.ALL) albums.take(6) else albums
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
    onAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        if (!actionText.isNullOrBlank()) {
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
