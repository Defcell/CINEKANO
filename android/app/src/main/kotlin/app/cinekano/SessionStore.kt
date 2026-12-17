package app.cinekano

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.cinekano.core.SiteClient
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Only encrypted, app-private session cookies; no passwords or plaintext fallback. */
internal class SessionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("encrypted_session", Context.MODE_PRIVATE)
    private val alias: String = "${context.packageName}.session.v1"
    private val io = Executors.newSingleThreadExecutor()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (store.containsAlias(alias)) {
            return (store.getEntry(alias, null) as KeyStore.SecretKeyEntry).secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    fun load(): String {
        val sealed = prefs.getString("sealed", "").orEmpty()
        if (sealed.isBlank()) return ""
        return try {
            decrypt(key(), Base64.decode(sealed, Base64.NO_WRAP), alias)
        } catch (_: Exception) {
            prefs.edit().clear().commit()
            ""
        }
    }

    fun save(site: SiteClient) {
        io.execute {
            try {
                val snapshot = site.exportSession()
                if (snapshot.isBlank()) {
                    prefs.edit().clear().commit()
                } else {
                    val encoded = Base64.encodeToString(encrypt(key(), snapshot, alias), Base64.NO_WRAP)
                    prefs.edit().putString("sealed", encoded).commit()
                }
            } catch (_: Exception) {
                prefs.edit().clear().commit()
            }
        }
    }

    companion object {
        fun encrypt(key: SecretKey, text: String, identity: String): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(identity.toByteArray(StandardCharsets.UTF_8))
            val payload = cipher.doFinal(text.toByteArray(StandardCharsets.UTF_8))
            val iv = cipher.iv
            val sealed = ByteArray(1 + iv.size + payload.size)
            sealed[0] = iv.size.toByte()
            System.arraycopy(iv, 0, sealed, 1, iv.size)
            System.arraycopy(payload, 0, sealed, 1 + iv.size, payload.size)
            return sealed
        }

        fun decrypt(key: SecretKey, sealed: ByteArray, identity: String): String {
            val length = sealed[0].toInt() and 255
            if (length != 12 || sealed.size < length + 17) throw GeneralSecurityException()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 1, length))
            cipher.updateAAD(identity.toByteArray(StandardCharsets.UTF_8))
            return String(
                cipher.doFinal(sealed, 1 + length, sealed.size - 1 - length),
                StandardCharsets.UTF_8,
            )
        }
    }
}
