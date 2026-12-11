package space.trendflux.winflux.agent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Session(val accessToken: String, val refreshToken: String, val userId: String)

interface SessionStore {
    fun load(): Session?
    fun save(session: Session)
    fun clear()
}

// The account id inside a session token, or null when the text is not such a token. The server
// checks the token on every request; this only reads which account it names.
fun userIdOf(accessToken: String): String? = try {
    val payload = accessToken.split(".").getOrNull(1) ?: ""
    val json = String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)
    JSONObject(json).optString("sub").takeIf { it.isNotBlank() }
} catch (_: Exception) {
    null
}

// Keeps the session encrypted with a key that never leaves the phone's secure hardware store.
// The PIN itself is never kept.
class SecureSessionStore(context: Context) : SessionStore {
    private val prefs = context.getSharedPreferences("winflux_session", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun load(): Session? = try {
        val sealed = prefs.getString("sealed", null)
        val iv = prefs.getString("iv", null)
        if (sealed == null || iv == null) null
        else {
            val cipher = Cipher.getInstance(MODE)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.getDecoder().decode(iv)))
            val json = JSONObject(String(cipher.doFinal(Base64.getDecoder().decode(sealed)), Charsets.UTF_8))
            Session(json.getString("a"), json.getString("r"), json.getString("u"))
        }
    } catch (_: Exception) {
        clear()
        null
    }

    override fun save(session: Session) {
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val json = JSONObject().put("a", session.accessToken).put("r", session.refreshToken).put("u", session.userId)
        val sealed = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("sealed", Base64.getEncoder().encodeToString(sealed))
            .putString("iv", Base64.getEncoder().encodeToString(cipher.iv))
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val ALIAS = "winflux_session_key"
        const val MODE = "AES/GCM/NoPadding"
    }
}
