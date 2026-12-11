package com.skyserver.panel

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class Aprobador(private val activity: FragmentActivity) {
    private val prefs = activity.getSharedPreferences("skyserver_aprobador", Context.MODE_PRIVATE)
    private val alias = "svubu_aprobador"
    private val autenticadores = BiometricManager.Authenticators.BIOMETRIC_STRONG

    private fun clave(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .build(),
        )
        return g.generateKey()
    }

    private fun olvidar() {
        prefs.edit().clear().apply()
        try {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
        } catch (e: Exception) {   }
    }

    private fun pedir(cipher: Cipher, titulo: String, detalle: String, ok: (Cipher) -> Unit, fallo: (String?) -> Unit) {
        if (BiometricManager.from(activity).canAuthenticate(autenticadores) != BiometricManager.BIOMETRIC_SUCCESS) {
            return fallo("Este celular no tiene huella configurada.")
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(titulo)
            .setSubtitle("skyserver")
            .setDescription(detalle)
            .setNegativeButtonText("Cancelar")
            .setAllowedAuthenticators(autenticadores)
            .build()
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val c = result.cryptoObject?.cipher
                if (c == null) fallo("No se pudo usar la huella.") else ok(c)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelo = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON || errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                fallo(if (cancelo) null else errString.toString())
            }
        })
        prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    fun emparejar(codigo: String, ok: () -> Unit, fallo: (String?) -> Unit) {
        val hex = codigo.trim().lowercase()
        if (!Regex("[0-9a-f]{64}").matches(hex)) return fallo("El código no es válido: son 64 letras y números.")
        try {
            olvidar()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").also { it.init(Cipher.ENCRYPT_MODE, clave()) }
            pedir(cipher, "Emparejar con el servidor", "Se guardará el código de aprobaciones protegido por tu huella.", { c ->
                try {
                    val cif = c.doFinal(hex.toByteArray(Charsets.UTF_8))
                    prefs.edit().putString("cif", Base64.encodeToString(cif, Base64.NO_WRAP)).putString("iv", Base64.encodeToString(c.iv, Base64.NO_WRAP)).apply()
                    ok()
                } catch (e: Exception) { fallo("No se pudo guardar el código.") }
            }, fallo)
        } catch (e: Exception) {
            fallo("No se pudo preparar la huella en este celular.")
        }
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    fun firmar(id: String, canon: String, expira: String, ok: (String) -> Unit, fallo: (String?) -> Unit) {
        val cif = prefs.getString("cif", null)
        val iv = prefs.getString("iv", null)
        if (cif == null || iv == null) return fallo("Este celular no está emparejado (Mantenimiento → Aprobaciones).")
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").also {
                it.init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            }
            pedir(cipher, "Aprobar acción de administrador", canon.take(500), { c ->
                try {
                    val secreto = c.doFinal(Base64.decode(cif, Base64.NO_WRAP)).toString(Charsets.UTF_8)
                    val llave = ByteArray(secreto.length / 2) { secreto.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
                    val resumen = hex(MessageDigest.getInstance("SHA-256").digest(canon.toByteArray(Charsets.UTF_8)))
                    val mac = Mac.getInstance("HmacSHA256").also { it.init(SecretKeySpec(llave, "HmacSHA256")) }
                    ok(hex(mac.doFinal("$id|$resumen|$expira".toByteArray(Charsets.UTF_8))))
                } catch (e: Exception) { fallo("No se pudo firmar.") }
            }, fallo)
        } catch (e: KeyPermanentlyInvalidatedException) {
            olvidar()
            fallo("Cambiaron las huellas del celular: hay que emparejar de nuevo.")
        } catch (e: Exception) {
            fallo("No se pudo usar la huella.")
        }
    }
}
