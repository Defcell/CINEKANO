package app.cinekano.core

import java.io.IOException

/** Common error types understood by the public player. */
object StreamResolver {
    class VerificationRequiredException : IOException("Playback verification required.")
    class ProviderResponseException(val status: Int, message: String) : IOException(message)

    fun challenge(html: String): Boolean = false
}
