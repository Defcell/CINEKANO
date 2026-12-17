package app.cinekano

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Comment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Text-only comments. Session scope is checked before posting; submissions are never retried
 * automatically.
 */
@Composable
internal fun CommentSection(
    model: PhoneModel,
    seriesId: Long,
    episodeId: Long,
    en: Boolean,
    login: () -> Unit,
) {
    fun tr(de: String, english: String) = if (en) english else de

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

    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 20.dp)) {
        Text(tr("Kommentare", "Comments"), fontSize = 21.sp)
        val allowed = model.signedIn && episodeId > 0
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
        comments.forEach { comment ->
            var revealed by remember(comment.id) { mutableStateOf(!comment.spoiler) }
            Text(
                comment.author.ifBlank { tr("Nutzer", "User") },
                Modifier.padding(top = 18.dp, bottom = 5.dp),
                fontSize = 13.sp,
            )
            Text(
                if (revealed) comment.body
                else tr("Spoiler · Antippen zum Anzeigen", "Spoiler · Tap to reveal"),
                Modifier.padding(bottom = 14.dp).clickable(enabled = !revealed) { revealed = true },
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
