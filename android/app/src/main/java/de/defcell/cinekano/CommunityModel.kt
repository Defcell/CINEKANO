package de.defcell.cinekano

import androidx.compose.runtime.*
import de.defcell.cinekano.core.Models.Anime
import de.defcell.cinekano.core.PublicCollections
import de.defcell.cinekano.core.PublicCollections.Entry
import kotlinx.coroutines.*

/** Per-catalogue public browsing state; no account or credential dependency. */
internal class CommunityModel(
    private val media: String,
    private val store: CollectionStore,
    private val source: PublicCollections,
    private val scope: CoroutineScope,
) {
    var saved by mutableStateOf(store.saved(media))
        private set

    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set

    var titles by mutableStateOf<List<Anime>>(emptyList())
        private set

    var opened by mutableStateOf<Entry?>(null)
        private set

    var savedOnly by mutableStateOf(false)
        private set

    var query by mutableStateOf("")
        private set

    var loading by mutableStateOf(false)
        private set

    var failed by mutableStateOf(false)
        private set

    private var directoryNext by mutableStateOf("")
    private var titlesNext by mutableStateOf("")
    val hasNext
        get() =
            if (opened == null) directoryNext.isNotEmpty() && !savedOnly
            else titlesNext.isNotEmpty()

    private var job: Job? = null
    private var appendFailed = false

    fun favorite(entry: Entry) = saved.any { it.url() == entry.url() }

    fun toggle(entry: Entry) {
        store.favorite(media, entry, !favorite(entry))
        saved = store.saved(media)
    }

    fun browse(onlySaved: Boolean) {
        job?.cancel()
        savedOnly = onlySaved
        opened = null
        failed = false
        loading = false
        if (!savedOnly) fetch(false)
    }

    fun search(term: String) {
        query = term
        fetch(false, 300)
    }

    fun open(value: Entry) {
        opened = value
        titles = emptyList()
        titlesNext = ""
        fetch(false)
    }

    fun close(): Boolean {
        if (opened == null) return false
        job?.cancel()
        opened = null
        titles = emptyList()
        failed = false
        loading = false
        return true
    }

    fun more() {
        if (hasNext && !loading) fetch(true)
    }

    fun retry() {
        fetch(appendFailed)
    }

    private fun fetch(append: Boolean, debounce: Long = 0) {
        job?.cancel()
        val entry = opened
        val term = query
        if (!append && entry == null) {
            entries = emptyList()
            directoryNext = ""
        }
        failed = false
        loading = true
        job =
            scope.launch {
                try {
                    delay(debounce)
                    if (entry == null) {
                        val page =
                            withContext(Dispatchers.IO) {
                                source.directory(term, if (append) directoryNext else "")
                            }
                        entries =
                            ((if (append) entries else emptyList()) + page.entries()).distinctBy {
                                it.url()
                            }
                        directoryNext = page.next()
                    } else {
                        val page =
                            withContext(Dispatchers.IO) {
                                source.items(entry, if (append) titlesNext else "")
                            }
                        titles =
                            ((if (append) titles else emptyList()) + page.items()).distinctBy {
                                it.url()
                            }
                        titlesNext = page.nextUrl()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    appendFailed = append
                    failed = true
                } finally {
                    if (isActive) loading = false
                }
            }
    }
}
