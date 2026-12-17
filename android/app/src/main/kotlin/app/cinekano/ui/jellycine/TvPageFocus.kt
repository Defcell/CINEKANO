package app.cinekano

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

internal val LocalTvFocusMemory = compositionLocalOf<TvPageFocusMemory?> { null }
internal val LocalTvFocusPage = compositionLocalOf<String?> { null }

/** Retains the focused control even when a nested page removes the previous page from composition. */
internal class TvPageFocusMemory {
    private val lastControl = mutableMapOf<String, Int>()
    var pendingPage by mutableStateOf<String?>(null)
        private set

    fun restore(page: String): Boolean {
        if (page !in lastControl) return false
        pendingPage = page
        return true
    }

    fun isPending(page: String, key: Int) = pendingPage == page && lastControl[page] == key

    fun focused(page: String, key: Int) {
        if (pendingPage != page) lastControl[page] = key
    }

    fun cancel() {
        pendingPage = null
    }
}

@Suppress("DEPRECATION")
internal fun Modifier.tvRememberFocus(): Modifier = composed {
    val memory = LocalTvFocusMemory.current ?: return@composed this
    val page = LocalTvFocusPage.current ?: return@composed this
    val key = currentCompositeKeyHash
    val requester = remember { FocusRequester() }
    val pending = memory.isPending(page, key)
    LaunchedEffect(pending) {
        if (pending) {
            withFrameNanos { }
            if (memory.isPending(page, key) && runCatching { requester.requestFocus() }.getOrDefault(false)) {
                memory.cancel()
            }
        }
    }
    focusRequester(requester).onFocusChanged {
        if (it.isFocused) memory.focused(page, key)
    }
}
