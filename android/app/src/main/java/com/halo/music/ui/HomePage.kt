package com.halo.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.halo.music.HaloApp
import com.halo.music.account.Feed
import com.halo.music.account.FeedItem
import com.halo.music.account.Shelf
import com.halo.music.library.Artwork
import com.halo.music.library.Catalog
import com.halo.music.library.Song
import com.halo.music.library.UserData
import com.halo.music.library.rememberCoverColors
import com.kyant.shapes.RoundedRectangle
import kotlin.random.Random

@Composable
fun HomePage(data: PageData) {
    val app = HaloApp.get()
    val catalog = data.catalog
    val online = data.user.settings.online
    fun known(id: Long) = catalog.byId[id]?.takeIf { online || it.remoteId == null }
    val playlists = data.user.playlists
    val recent = remember(catalog, data.user.history, online) { data.user.history.mapNotNull(::known).take(15) }
    val most = remember(catalog, data.user.plays, online) { data.user.plays.entries.sortedByDescending { it.value }.mapNotNull { known(it.key) }.take(15) }

    RootPage("Home", data, Icons.Person) {
        if (playlists.isEmpty() && recent.isEmpty() && catalog.songs.isEmpty()) { item { EmptyLibrary(catalog.loaded, data) }; return@RootPage }
        if (playlists.isNotEmpty()) item("playlists") {
            Column {
                SectionTitle("Your Playlists", { data.nav.open(Route.Playlists) })
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(playlists.sortedByDescending { it.createdAt }, key = { _, it -> it.id }) { _, list ->
                        val face = list.songs.firstNotNullOfOrNull(catalog.byId::get) ?: app.youtube.online("pl-${list.id}", list.name, "", 0, null)
                        CoverCard(face, list.name, count(list.songs.size, "song"), Modifier.width(140.dp)) { data.nav.open(Route.PlaylistPage(list.id)) }
                    }
                }
            }
        }
        tracks("Recently Played", recent, data)
        tracks("Most Played", most, data)
    }
}

private fun LazyListScope.tracks(title: String, songs: List<Song>, data: PageData) {
    if (songs.isEmpty()) return
    item(title) { SectionTitle(title) }
    itemsIndexed(songs, key = { _, it -> "$title ${it.id}" }) { i, song ->
        SongRow(song, { play(songs, i) }, { data.nav.sheet = Sheet.SongMenu(song) }, current = data.now.song?.id == song.id, playing = data.now.playing)
    }
}

/** YouTube Music's shelves: songs as pages of four, everything else as covers. */
internal fun LazyListScope.feedShelves(shelves: List<Shelf>, feed: Feed.State, data: PageData, again: () -> Unit) {
    shelves.forEachIndexed { at, shelf ->
        item("feed-$at-${shelf.title}") {
            Column {
                SectionTitle(shelf.title)
                val songs = shelf.items.mapNotNull { it.song }
                if (songs.size >= 4 && songs.size == shelf.items.size) SongPages(songs, data) { HaloApp.get().player.radio(songs[it]) }
                // Every third shelf of covers is a larger one, so the page has a rhythm to it.
                else CoverShelf(shelf.items, data, big = at % 3 == 2)
            }
        }
    }
    if (feed.busy) item("feed-busy") { Skeleton(short = true) }
    feed.trouble?.let { why -> item("feed-trouble") {
        Column(Modifier.fillMaxWidth().padding(36.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Label(why, Type.Callout, palette.dim, lines = 3, align = TextAlign.Center)
            Pill("Try Again", null, onClick = again)
        }
    } }
}

@Composable
private fun CoverShelf(items: List<FeedItem>, data: PageData, big: Boolean) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(items) { i, item -> CoverCard(item.picture(), item.title, item.subtitle, Modifier.appear(i).width(if (big) 216.dp else 158.dp)) { openItem(item, data) } }
    }
}

/** Songs four to a page, the next page peeking in. */
@Composable
internal fun SongPages(songs: List<Song>, data: PageData, onPlay: (Int) -> Unit) {
    val pages = songs.chunked(4)
    HorizontalPager(rememberPagerState { pages.size }, contentPadding = PaddingValues(end = 40.dp), verticalAlignment = Alignment.Top) { page ->
        Column {
            pages[page].forEachIndexed { row, song ->
                SongRow(song, { onPlay(page * 4 + row) }, { data.nav.sheet = Sheet.SongMenu(song) }, current = data.now.song?.id == song.id, playing = data.now.playing, line = row < pages[page].lastIndex)
            }
        }
    }
}

@Composable
private fun PickCard(pick: Pick, index: Int, row: LazyListState) {
    val lead = pick.covers.first()
    val colors by rememberCoverColors(lead)
    val calm = LocalCalm.current
    Column(Modifier.width(252.dp)) {
        Label(pick.reason, Type.Callout, palette.dim, Modifier.padding(bottom = 7.dp))
        Column(Modifier.clip(RoundedRectangle(16.dp)).background(colors.base).press { pick.open() }) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clipToBounds()) {
                // The picture lags a little behind its card as the row moves, which gives it depth.
                Box(Modifier.fillMaxSize().graphicsLayer {
                    if (calm) return@graphicsLayer
                    val x = row.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.offset ?: 0
                    scaleX = 1.14f; scaleY = 1.14f
                    translationX = (-x * 0.07f).coerceIn(-size.width * 0.07f, size.width * 0.07f)
                }) {
                    if (pick.covers.size == 4) Column {
                        pick.covers.chunked(2).forEach { pair -> Row(Modifier.weight(1f)) { pair.forEach { Cover(it, Artwork.CARD, Modifier.weight(1f).fillMaxSize(), 0.dp, false) } } }
                    } else Cover(lead, Artwork.CARD, Modifier.fillMaxSize(), 0.dp, false)
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to colors.base)))
            }
            Column(Modifier.fillMaxWidth().height(86.dp).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Label(pick.title, Type.Headline, Color.White)
                Label(pick.about, Type.Callout, Color.White.copy(alpha = 0.7f), lines = 2, align = TextAlign.Center)
            }
        }
    }
}

/** The shape of a page before it has arrived, with light passing over it. */
@Composable
internal fun Skeleton(short: Boolean = false) {
    val calm = LocalCalm.current
    val time = if (calm) null else frameSeconds()
    val pane = palette.field
    val glint = palette.text.copy(alpha = 0.07f)
    @Composable fun Block(modifier: Modifier) = Box(modifier.clip(RoundedRectangle(12.dp)).background(pane))
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 26.dp).clipToBounds().drawWithContent {
        drawContent()
        time?.let { val x = (it.value * 0.75f % 1.6f - 0.3f) * size.width; drawRect(Brush.linearGradient(listOf(Color.Transparent, glint, Color.Transparent), Offset(x - 160f, 0f), Offset(x + 160f, 90f))) }
    }, Arrangement.spacedBy(14.dp)) {
        if (!short) {
            Block(Modifier.size(190.dp, 22.dp))
            Row(Modifier.clipToBounds(), Arrangement.spacedBy(12.dp)) { repeat(2) { Block(Modifier.size(252.dp, 338.dp)) } }
            Spacer(Modifier.height(4.dp))
        }
        Block(Modifier.size(150.dp, 22.dp))
        Row(Modifier.clipToBounds(), Arrangement.spacedBy(12.dp)) { repeat(3) { Block(Modifier.size(158.dp)) } }
    }
}
