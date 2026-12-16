// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SearchContainer(m: PhoneModel) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    LaunchedEffect(m.query, m.selectedGenre, m.media) { listState.scrollToItem(0) }
    Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(top = 120.dp).testTag("phone-content"),
            state = listState,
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
    val tv = tvUi
    var editing by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var restoreSearchFocus by remember { mutableStateOf(false) }
    var imeWasVisible by remember { mutableStateOf(false) }
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    fun finishEditing(restoreFocus: Boolean = true) {
        keyboardController?.hide()
        restoreSearchFocus = restoreFocus
        imeWasVisible = false
        editing = false
    }
    LaunchedEffect(editing) {
        if (tv && editing) {
            fieldFocus.requestFocus()
            keyboardController?.show()
        } else if (tv && restoreSearchFocus) {
            focusRequester.requestFocus()
            restoreSearchFocus = false
        }
    }
    LaunchedEffect(tv, editing, imeVisible) {
        if (tv && editing) {
            if (imeVisible) imeWasVisible = true
            else if (imeWasVisible) finishEditing()
        }
    }
    BackHandler(enabled = tv && editing) { finishEditing() }
    val searchShape = RoundedCornerShape(25.dp)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Card(
            modifier = Modifier.weight(1f).then(
                if (tv && !editing) Modifier.focusRequester(focusRequester)
                    .tvFocus(searchShape)
                    .tvFocusAction { editing = true }
                else Modifier
            ),
            colors = CardDefaults.cardColors(containerColor = if (tvUi) Color.White.copy(alpha = 0.1f) else Color.Black),
            shape = searchShape,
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
                    if (tv && !editing) {
                        Text(query.ifBlank { hint }, color = if (query.isBlank()) Muted else Turquoise, maxLines = 1)
                    } else BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions =
                            KeyboardActions(
                                onSearch = {
                                    if (tv) finishEditing() else keyboardController?.hide()
                                    onSearch()
                                }
                            ),
                        modifier =
                            Modifier.fillMaxWidth()
                                .testTag("anime-search")
                                .focusRequester(if (tv) fieldFocus else focusRequester)
                                .then(if (tv) Modifier
                                    .onPreviewKeyEvent {
                                        if (it.key != Key.DirectionDown || it.type != KeyEventType.KeyDown) false
                                        else {
                                            val moved = focusManager.moveFocus(FocusDirection.Down)
                                            finishEditing(restoreFocus = !moved)
                                            true
                                        }
                                    } else Modifier),
                    )

                    if (query.isEmpty() && (!tv || editing)) {
                        Text(text = hint, color = Color.Gray, fontSize = 16.sp)
                    }
                }

                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp).tvFocus(CircleShape)) {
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
            modifier = Modifier.tvFocus(CircleShape),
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
            modifier = Modifier.tvFocus(CircleShape),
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
        item(key = "search-category-heading") {
            Text(
                m.categoryTitle(m.media),
                Modifier.padding(start = 16.dp, bottom = 12.dp),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        grid(matches.take(m.shown), m, columnCount = 3)
        if (!m.searchError && !m.searchLoading && (matches.size > m.shown || m.catalogNext.isNotBlank())) {
            item(key = "search-load-more") {
                LaunchedEffect(m.shown, m.catalogNext, matches.size, m.media, m.selectedGenre, m.query) {
                    m.moreCatalog()
                }
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp))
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
