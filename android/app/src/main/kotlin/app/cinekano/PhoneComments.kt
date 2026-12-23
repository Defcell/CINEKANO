package app.cinekano

import android.util.Log
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Comment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

/**
 * Text-only comments with automatic translation matching the active app language. Session scope
 * is checked before posting; submissions are never retried automatically.
 */
@Composable
internal fun CommentSection(
    model: PhoneModel,
    seriesId: Long,
    episodeId: Long,
    en: Boolean,
    login: () -> Unit,
) {
    fun tr(de: String, english: String) = AppLanguage.text(de, english)

    val scope = rememberCoroutineScope()
    var comments by remember(seriesId, episodeId) { mutableStateOf<List<Comment>>(emptyList()) }
    var next by remember(seriesId, episodeId) { mutableIntStateOf(0) }
    var loading by remember(seriesId, episodeId) { mutableStateOf(false) }
    var error by remember(seriesId, episodeId) { mutableStateOf(false) }
    var version by remember(seriesId, episodeId) { mutableIntStateOf(0) }
    var body by remember(seriesId, episodeId) { mutableStateOf("") }
    var spoiler by remember(seriesId, episodeId) { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }

    var translations by remember(seriesId, episodeId, en) { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var translating by remember(seriesId, episodeId, en) { mutableStateOf(false) }
    var translationError by remember(seriesId, episodeId, en) { mutableStateOf<String?>(null) }
    var translationRetry by remember(seriesId, episodeId, en) { mutableIntStateOf(0) }

    fun load(page: Int, append: Boolean) {
        if (loading) return
        loading = true
        error = false
        val realm = model.accountSnapshot()
        scope.launch {
            try {
                val result = model.comments(seriesId, episodeId, page)
                if (realm == model.accountSnapshot()) {
                    comments = if (append) comments + result.items else result.items
                    next = result.nextPage
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(seriesId, episodeId, version) {
        if (seriesId > 0 || episodeId > 0) load(1, false)
    }

    LaunchedEffect(comments, en, translationRetry) {
        val list = comments
        if (list.isEmpty()) {
            translations = emptyMap()
            translating = false
            translationError = null
            return@LaunchedEffect
        }
        val cached = model.cachedTranslatedComments(list, en)
        translations = cached
        val hasMissing = list.any { it.body.isNotBlank() && !cached.containsKey(it.id) }
        if (!hasMissing) {
            translating = false
            translationError = null
            return@LaunchedEffect
        }
        translating = true
        translationError = null
        try {
            translations = model.translateComments(list, en)
        } catch (e: TimeoutCancellationException) {
            Log.e("PhoneComments", "Comment translation timed out", e)
            translationError =
                tr(
                    "Kommentar-Übersetzung hat zu lange gedauert.",
                    "Comment translation timed out.",
                )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PhoneComments", "Comment translation failed", e)
            translationError =
                tr(
                        "Kommentare konnten gerade nicht übersetzt werden.",
                        "Comments could not be translated right now.",
                    )
        } finally {
            translating = false
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 20.dp)) {
        Text(tr("Kommentare", "Comments"), fontSize = 21.sp)
        val isTv = tvUi
        val allowed = !isTv && model.signedIn && episodeId > 0
        if (!isTv) {
            OutlinedTextField(
                body,
                { body = it.take(5000) },
                Modifier.fillMaxWidth().padding(top = 16.dp),
                enabled = allowed,
                minLines = 2,
                maxLines = 5,
                placeholder = {
                    Text(
                        when {
                            allowed -> tr("Kommentar schreiben …", "Write a comment …")
                            !model.signedIn -> tr(
                                "Zugriff nur nach Anmeldung bei AniWorld",
                                "Sign in to AniWorld to comment",
                            )
                            else -> tr("Zum Kommentieren eine Episode öffnen", "Open an episode to comment")
                        }
                    )
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (!model.signedIn) {
                Action(tr("Mit AniWorld anmelden", "Sign in to AniWorld"), onClick = login)
            }
        }
        if (allowed) {
            Row {
                Checkbox(spoiler, { spoiler = it })
                Text(tr("Enthält Spoiler", "Contains spoilers"), Modifier.padding(top = 13.dp))
            }
            Action(tr("Kommentar senden", "Post comment"), true, !sending && body.isNotBlank()) {
                val text = body.trim()
                val hide = spoiler
                val realm = model.accountSnapshot()
                sending = true
                scope.launch {
                    try {
                        model.comment(episodeId, text, hide, realm)
                        body = ""
                        spoiler = false
                        version++
                        feedback = tr(
                            "Dein Kommentar wurde übermittelt und kann vor der Anzeige geprüft werden.",
                            "Your comment was submitted and may be reviewed before it appears.",
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        feedback = tr(
                            "Bitte Anmeldung und Verbindung prüfen. Es wurde kein automatischer zweiter Versuch gestartet.",
                            "Check your sign-in and connection. The app did not automatically submit a second time.",
                        )
                    } finally {
                        sending = false
                    }
                }
            }
        }
        if (feedback.isNotBlank()) Text(feedback, color = Turquoise, fontSize = 13.sp)
        if (error) {
            Text(
                tr("Kommentare können gerade nicht geladen werden.", "Comments cannot be loaded right now."),
                color = Muted,
            )
        }
        if (loading) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp))
        if (translating) {
            Row(
                modifier = Modifier.padding(top = 12.dp).testTag("comments_translating"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Turquoise)
                Text(
                    tr("Kommentare werden übersetzt …", "Translating comments …"),
                    color = Turquoise,
                    fontSize = 12.sp,
                )
            }
        }
        if (translationError != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("comments_translation_error"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    translationError!!,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { translationRetry++ },
                    modifier = Modifier.testTag("comments_translation_retry"),
                ) {
                    Text(tr("Erneut", "Retry"), color = Turquoise, fontSize = 12.sp)
                }
            }
        }
        comments.forEach { comment ->
            var revealed by remember(comment.id) { mutableStateOf(!comment.spoiler) }
            val displayBody = translations[comment.id] ?: comment.body
            Text(
                comment.author.ifBlank { tr("Nutzer", "User") },
                Modifier.padding(top = 18.dp, bottom = 5.dp),
                fontSize = 13.sp,
            )
            Text(
                if (revealed) displayBody
                else tr("Spoiler · Antippen zum Anzeigen", "Spoiler · Tap to reveal"),
                Modifier.padding(bottom = 14.dp).then(
                    if (isTv && revealed) Modifier.tvFocus().focusable()
                    else Modifier.clickable(enabled = !revealed) { revealed = true }
                ),
                color = Muted,
                fontSize = 14.sp,
            )
        }
        if (!loading && !error && comments.isEmpty()) {
            Text(tr("Noch keine Kommentare.", "No comments yet."), color = Muted, fontSize = 13.sp)
        }
        if (next > 0) {
            Action(tr("Weitere Kommentare", "More comments"), enabled = !loading) {
                load(next, true)
            }
        }
    }
}
