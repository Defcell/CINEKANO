package app.cinekano

import android.util.Log
import app.cinekano.core.Models.Comment
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "CommentTranslator"
private const val MODEL_DOWNLOAD_TIMEOUT_MS = 60_000L
private const val TRANSLATE_TIMEOUT_MS = 15_000L

internal object CommentTranslator {
    private val cache: MutableMap<String, String> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, String>(128, 0.75f, true) {
                override fun removeEldestEntry(
                    eldest: MutableMap.MutableEntry<String, String>?
                ): Boolean = size > 400
            }
        )

    private val languageIdentifier by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.35f)
                .build()
        )
    }

    private val translators = ConcurrentHashMap<Pair<String, String>, Translator>()
    private val downloadLocks = ConcurrentHashMap<Pair<String, String>, Mutex>()
    private val downloadedPairs = ConcurrentHashMap.newKeySet<Pair<String, String>>()

    private fun cacheKey(comment: Comment, targetEnglish: Boolean): String {
        val lang = if (targetEnglish) "en" else "de"
        return "$lang:${comment.id}:${comment.body.hashCode()}"
    }

    fun cachedFor(comments: List<Comment>, targetEnglish: Boolean): Map<Long, String> {
        val result = HashMap<Long, String>(comments.size)
        for (comment in comments) {
            val cached = cache[cacheKey(comment, targetEnglish)]
            if (!cached.isNullOrBlank()) {
                result[comment.id] = cached
            }
        }
        return result
    }

    suspend fun translateMissing(
        comments: List<Comment>,
        targetEnglish: Boolean,
    ): Map<Long, String> {
        val merged = cachedFor(comments, targetEnglish).toMutableMap()
        val missing =
            comments.filter { it.body.isNotBlank() && !merged.containsKey(it.id) }
        if (missing.isEmpty()) return merged

        val targetLang = if (targetEnglish) TranslateLanguage.ENGLISH else TranslateLanguage.GERMAN
        val fallbackSource = if (targetEnglish) TranslateLanguage.GERMAN else TranslateLanguage.ENGLISH

        for (comment in missing) {
            currentCoroutineContext().ensureActive()
            val original = comment.body.trim()
            if (original.isEmpty()) continue

            val sourceLang = detectSourceLanguage(original, fallbackSource)
            val translated =
                if (sourceLang == targetLang) {
                    comment.body
                } else {
                    translateLocally(original, sourceLang, targetLang)
                }

            if (translated.isNotBlank()) {
                cache[cacheKey(comment, targetEnglish)] = translated
                merged[comment.id] = translated
            }
        }
        return merged
    }

    suspend fun translateSynopsis(text: String, languageTag: String): String {
        if (text.isBlank()) return text
        val target = TranslateLanguage.fromLanguageTag(languageTag) ?: return text
        val key = "synopsis:$target:$text"
        cache[key]?.let { return it }
        val fallback = if (target == TranslateLanguage.ENGLISH) TranslateLanguage.GERMAN else TranslateLanguage.ENGLISH
        val source = detectSourceLanguage(text, fallback)
        val result = if (source == target) text else translateLocally(text, source, target)
        if (result.isNotBlank()) cache[key] = result
        return result.ifBlank { text }
    }

    private suspend fun detectSourceLanguage(text: String, fallback: String): String {
        return try {
            val tag = languageIdentifier.identifyLanguage(text).awaitTask()
            val mapped = if (tag != "und") TranslateLanguage.fromLanguageTag(tag) else null
            if (mapped != null) {
                mapped
            } else {
                val candidates = languageIdentifier.identifyPossibleLanguages(text).awaitTask()
                candidates
                    .asSequence()
                    .mapNotNull { TranslateLanguage.fromLanguageTag(it.languageTag) }
                    .firstOrNull()
                    ?: fallback
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Language identification fallback used", e)
            fallback
        }
    }

    private suspend fun translateLocally(
        text: String,
        sourceLang: String,
        targetLang: String,
    ): String {
        val pair = sourceLang to targetLang
        val translator =
            translators.getOrPut(pair) {
                Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(sourceLang)
                        .setTargetLanguage(targetLang)
                        .build()
                )
            }
        if (pair !in downloadedPairs) {
            val lock = downloadLocks.getOrPut(pair) { Mutex() }
            lock.withLock {
                if (pair !in downloadedPairs) {
                    withTimeout(MODEL_DOWNLOAD_TIMEOUT_MS) {
                        val conditions = DownloadConditions.Builder().build()
                        translator.downloadModelIfNeeded(conditions).awaitTask()
                    }
                    downloadedPairs.add(pair)
                }
            }
        }
        return withTimeout(TRANSLATE_TIMEOUT_MS) {
            translator.translate(text).awaitTask()
        }
    }

    private suspend fun <T> Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
