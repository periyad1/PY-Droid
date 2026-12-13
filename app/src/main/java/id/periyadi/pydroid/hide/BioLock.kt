package id.periyadi.pydroid.hide

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import id.periyadi.pydroid.util.tr
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Buka PY-Hide dengan sidik jari: kunci induk dibungkus kunci AES di Android Keystore (chip keamanan HP)
 * yang hanya bisa dipakai setelah autentikasi biometrik kuat. Bila sidik jari baru didaftarkan di HP,
 * kunci ini otomatis tidak berlaku lagi → pengguna harus memakai kata sandi lalu mengaktifkan ulang.
 * Bungkusan disimpan di penyimpanan privat aplikasi (terikat ke HP ini).
 */
object BioLock {
    private const val ALIAS = "pyhide_bio"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pyhide", Context.MODE_PRIVATE)

    fun available(ctx: Context) =
        BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    fun enabled(ctx: Context) = prefs(ctx).contains("bio_ct")

    fun disable(ctx: Context) {
        prefs(ctx).edit().remove("bio_ct").remove("bio_iv").apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun key(create: Boolean): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply { if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG) }
            .build()
        kg.init(spec)
        return kg.generateKey()
    }

    private fun prompt(act: FragmentActivity, title: String, cipher: Cipher, onOk: (Cipher) -> Unit, onErr: (String) -> Unit) {
        val p = BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                result.cryptoObject?.cipher?.let(onOk) ?: onErr(tr("Sidik jari gagal", "Fingerprint failed"))
            }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_CANCELED) onErr(msg.toString())
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("PY-Hide")
            .setNegativeButtonText(tr("Pakai kata sandi", "Use password"))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        p.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    /** Aktifkan (brankas harus sedang terbuka). */
    fun enable(act: FragmentActivity, onDone: () -> Unit, onErr: (String) -> Unit) {
        val ks = Vault.rawKeyset() ?: return onErr(tr("Buka PY-Hide dulu", "Unlock PY-Hide first"))
        try {
            disable(act)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(true)) }
            prompt(act, tr("Aktifkan sidik jari", "Enable fingerprint"), c, { ok ->
                try {
                    val ct = ok.doFinal(ks)
                    val e = Base64.getEncoder()
                    prefs(act).edit().putString("bio_ct", e.encodeToString(ct)).putString("bio_iv", e.encodeToString(ok.iv)).apply()
                    onDone()
                } catch (t: Throwable) {
                    onErr(t.message ?: t.javaClass.simpleName)
                } finally {
                    ks.fill(0)
                }
            }, { ks.fill(0); onErr(it) })
        } catch (t: Throwable) {
            ks.fill(0); onErr(t.message ?: t.javaClass.simpleName)
        }
    }

    /** Buka brankas dengan sidik jari. */
    fun unlock(act: FragmentActivity, onDone: () -> Unit, onErr: (String) -> Unit) {
        val p = prefs(act)
        val d = Base64.getDecoder()
        val ct = p.getString("bio_ct", null)?.let(d::decode) ?: return onErr(tr("Sidik jari belum diaktifkan", "Fingerprint not enabled"))
        val iv = p.getString("bio_iv", null)?.let(d::decode) ?: return onErr(tr("Sidik jari belum diaktifkan", "Fingerprint not enabled"))
        val c = try {
            val k = key(false) ?: throw KeyPermanentlyInvalidatedException()
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            disable(act)
            return onErr(tr("Sidik jari di HP berubah. Buka dengan kata sandi, lalu aktifkan sidik jari lagi.",
                "Fingerprints on this phone changed. Unlock with your password, then enable fingerprint again."))
        } catch (t: Throwable) {
            return onErr(t.message ?: t.javaClass.simpleName)
        }
        prompt(act, tr("Buka PY-Hide", "Unlock PY-Hide"), c, { ok ->
            try {
                val ks = ok.doFinal(ct)
                Vault.unlockKeyset(ks)
                ks.fill(0)
                onDone()
            } catch (t: Throwable) {
                onErr(t.message ?: t.javaClass.simpleName)
            }
        }, onErr)
    }
}
