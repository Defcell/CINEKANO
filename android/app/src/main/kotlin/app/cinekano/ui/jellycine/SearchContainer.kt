// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SearchContainer(m: PhoneModel) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        if (
            m.failure == null &&
                !m.busy &&
                !m.searchError &&
                !m.searchLoading &&
                m.query.isBlank() &&
                m.selectedGenre.isBlank() &&
                m.catalog.isNotEmpty()
        ) {
            SuggestionsStoriesView(m, m.catalog.take(24))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(top = 120.dp).testTag("phone-content"),
                contentPadding = PaddingValues(bottom = 120.dp),
            ) {
                when {
                    m.busy -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                    m.failure != null ->
                        item {
                            PagePadding {
                                Text(m.failure!!)
                                Action(m.tr("Erneut versuchen", "Try again")) { m.refresh() }
                            }
                        }
                    else -> searchResults(m)
                }
            }
        }
        Box(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 72.dp, end = 16.dp)) {
            GenrePicker(m)
        }
        SearchBar(
            m,
            m.query,
            m::changeQuery,
            { m.navigate(m.rootRoute) },
            { keyboard?.hide() },
            requester,
            keyboard,
            Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
internal fun SearchBar(
    m: PhoneModel,
    query: String,
    onQueryChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    keyboardController: SoftwareKeyboardController?,
    modifier: Modifier = Modifier,
    hint: String = m.tr("Titel suchen …", "Search titles …"),
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = if (tvUi) Color.White.copy(alpha = 0.1f) else Color.Black),
            shape = RoundedCornerShape(25.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp),
                )

                Spacer(modifier = Modifier.width(12.dp))

                Box(modifier = Modifier.weight(1f)) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions =
                            KeyboardActions(
                                onSearch = {
                                    keyboardController?.hide()
                                    onSearch()
                                }
                            ),
                        modifier =
                            Modifier.fillMaxWidth()
                                .testTag("anime-search")
                                .focusRequester(focusRequester),
                    )

                    if (query.isEmpty()) {
                        Text(text = hint, color = Color.Gray, fontSize = 16.sp)
                    }
                }

                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp).tvFocus()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = m.tr("Löschen", "Clear"),
                            tint = Color.Gray,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        TextButton(
            onClick = onCancel,
            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
        ) {
            Text(
                text = m.tr("Abbrechen", "Cancel"),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun GenrePicker(m: PhoneModel) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = {
                val labels = listOf(m.tr("Alle Genres", "All genres")) + m.genres.map { it.title }
                m.dialog =
                    PhoneDialog.Choices(
                        m.tr("Genre auswählen", "Choose genre"),
                        labels,
                        (m.genres.indexOfFirst { it.url == m.selectedGenre } + 1).coerceAtLeast(0),
                    ) { index ->
                        m.chooseGenre(if (index == 0) "" else m.genres[index - 1].url)
                    }
            },
            enabled = m.genres.isNotEmpty(),
        ) {
            Spacer(Modifier.width(8.dp))
            Text(
                m.genres.firstOrNull { it.url == m.selectedGenre }?.title
                    ?: m.tr("Alle Genres", "All genres"),
                color = Ocean,
            )
        }
        if (m.genresLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
    }
}

private fun LazyListScope.searchResults(m: PhoneModel) {
    val matches = m.matches
    item {
        PagePadding {
            Text(
                "${matches.size} " + m.tr("Titel", "titles"),
                Modifier.padding(vertical = 12.dp),
                color = Turquoise,
                fontSize = 12.sp,
            )
            if (m.media == "anime" && m.site.catalogStale()) {
                Text(
                    m.tr(
                        "Letzter geladener Katalog · Aktualisierung fehlgeschlagen",
                        "Previously loaded catalogue · Refresh failed",
                    ),
                    color = Muted,
                )
            }
        }
    }
    if (matches.isNotEmpty()) {
        item {
            val state = rememberLazyListState()
            LaunchedEffect(m.query, m.selectedGenre) { state.scrollToItem(0) }
            val end by remember {
                derivedStateOf {
                    (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= m.shown - 4
                }
            }
            LaunchedEffect(end, m.shown, m.catalogNext, m.searchLoading) {
                if (
                    !m.searchError &&
                        !m.searchLoading &&
                        end &&
                        (matches.size > m.shown || m.catalogNext.isNotBlank())
                ) {
                    m.moreCatalog()
                }
            }
            Text(
                m.categoryTitle(m.media),
                Modifier.padding(start = 16.dp, bottom = 12.dp),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            LazyRow(
                state = state,
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(matches.take(m.shown)) { item ->
                    val cardMeta =
                        if (m.media == "movies" || m.media == "series") {
                            cardMetadata(item, m.media, m.en)
                        } else {
                            null
                        }
                    Column(Modifier.width(120.dp).tvFocus().clickable { m.openDetail(item.url) }) {
                        Artwork(
                            if (m.media == "series" && item.poster.contains("/backdrop/")) ""
                            else item.poster,
                            null,
                            Modifier.fillMaxWidth()
                                .aspectRatio(.67f)
                                .clip(RoundedCornerShape(12.dp)),
                            anime = item,
                            site = m.site,
                            source = m.artworkSource(),
                            fallbackUrl = cardMeta?.poster.orEmpty(),
                            media = m.media,
                            en = m.en,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            catalogueDisplayTitle(m, item),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 16.sp,
                        )
                        Text(
                            item.label.ifBlank { metadataBadgeLabel(cardMeta) },
                            color = Color.Gray,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    if (m.searchLoading) {
        item {
            PagePadding {
                if (m.media == "movies") {
                    Text(
                        m.tr(
                            "Vollständiger Filmkatalog wird geladen …",
                            "Loading complete movie catalogue …",
                        ),
                        color = Muted,
                        fontSize = 12.sp,
                    )
                }
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
    }
    if (m.searchError) {
        item {
            PagePadding {
                Text(
                    m.tr("Suche gerade nicht erreichbar.", "Search is currently unavailable."),
                    color = Muted,
                )
                Action(m.tr("Erneut versuchen", "Try again")) { m.refresh() }
            }
        }
    }
    if (matches.isEmpty() && !m.searchLoading && !m.searchError) {
        item {
            PagePadding {
                Text(
                    m.tr(
                        "Kein Titel gefunden. Versuche eine andere Schreibweise.",
                        "No titles found. Try another spelling.",
                    ),
                    color = Muted,
                )
            }
        }
    }
    if (matches.isEmpty() && m.catalogNext.isNotBlank()) {
        item {
            LaunchedEffect(m.shown, m.catalogNext, m.searchLoading) {
                if (!m.searchLoading && !m.searchError) m.moreCatalog()
            }
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                if (m.searchLoading) CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
    }
}
