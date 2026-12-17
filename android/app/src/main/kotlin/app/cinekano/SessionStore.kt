package app.cinekano

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Only encrypted, app-private session cookies scoped per profile; no passwords or plaintext fallback. */
internal class SessionStore(context: Context, private val provider: String = "") {
    private val suffix = if (provider.isEmpty()) "" else "_$provider"
    private val appContext = context.applicationContext

    private fun prefs(profileId: String): SharedPreferences =
        appContext.getSharedPreferences(prefName(profileId) + suffix, Context.MODE_PRIVATE)

    private fun alias(profileId: String): String =
        "${appContext.packageName}.session.p_$profileId$suffix"

    private fun key(alias: String): SecretKey {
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

    fun load(profileId: String): String {
        if (profileId.isBlank()) return ""
        val store = prefs(profileId)
        val sealed = store.getString("sealed", "").orEmpty()
        if (sealed.isBlank()) return ""
        val keyAlias = alias(profileId)
        return try {
            decrypt(key(keyAlias), Base64.decode(sealed, Base64.NO_WRAP), keyAlias)
        } catch (_: Exception) {
            store.edit().clear().commit()
            ""
        }
    }

    fun loadLegacy(): String {
        val alias = "${appContext.packageName}.session.v1"
        val sealed = appContext.getSharedPreferences("encrypted_session", Context.MODE_PRIVATE)
            .getString("sealed", "").orEmpty()
        if (sealed.isBlank()) return ""
        return try {
            decrypt(key(alias), Base64.decode(sealed, Base64.NO_WRAP), alias)
        } catch (_: Exception) {
            ""
        }
    }

    @Synchronized
    fun save(profileId: String, snapshot: String) {
        if (profileId.isBlank()) return
        val store = prefs(profileId)
        val keyAlias = alias(profileId)
        try {
            if (snapshot.isBlank()) {
                store.edit().clear().commit()
            } else {
                val encoded = Base64.encodeToString(encrypt(key(keyAlias), snapshot, keyAlias), Base64.NO_WRAP)
                check(store.edit().putString("sealed", encoded).commit())
            }
        } catch (_: Exception) {
            store.edit().clear().commit()
        }
    }

    companion object {
        private fun prefName(profileId: String) = "encrypted_session_p_$profileId"

        fun clearProfile(context: Context, profileId: String) {
            if (profileId.isBlank()) return
            context.applicationContext.getSharedPreferences(prefName(profileId), Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            try {
                val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                val alias = "${context.applicationContext.packageName}.session.p_$profileId"
                for (keyAlias in listOf(alias, "${alias}_series")) {
                    if (store.containsAlias(keyAlias)) store.deleteEntry(keyAlias)
                }
            } catch (_: Exception) {
            }
        }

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
