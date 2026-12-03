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
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Huella(private val activity: FragmentActivity) {
    private val prefs = activity.getSharedPreferences("skyserver_huella", Context.MODE_PRIVATE)
    private val alias = "svubu_huella"
    private val autenticadores = BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun disponible(): Boolean =
        BiometricManager.from(activity).canAuthenticate(autenticadores) == BiometricManager.BIOMETRIC_SUCCESS

    fun guardada(): Boolean = prefs.contains("cif") && prefs.contains("iv")

    fun olvidar() {
        prefs.edit().clear().apply()
        try {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
        } catch (e: Exception) {   }
    }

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

    private fun pedir(cipher: Cipher, titulo: String, ok: (Cipher) -> Unit, fallo: (String?) -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(titulo)
            .setSubtitle("skyserver")
            .setNegativeButtonText("Usar la contraseña")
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

    fun guardar(clave: String, ok: () -> Unit, fallo: (String?) -> Unit) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").also { it.init(Cipher.ENCRYPT_MODE, clave()) }
            pedir(cipher, "Activar la huella", { c ->
                try {
                    val cif = c.doFinal(clave.toByteArray(Charsets.UTF_8))
                    prefs.edit().putString("cif", Base64.encodeToString(cif, Base64.NO_WRAP)).putString("iv", Base64.encodeToString(c.iv, Base64.NO_WRAP)).apply()
                    ok()
                } catch (e: Exception) { fallo("No se pudo guardar la contraseña con la huella.") }
            }, fallo)
        } catch (e: Exception) {
            fallo("No se pudo activar la huella en este celular.")
        }
    }

    fun abrir(ok: (String) -> Unit, fallo: (String?) -> Unit) {
        val cif = prefs.getString("cif", null)
        val iv = prefs.getString("iv", null)
        if (cif == null || iv == null) return fallo("No hay una huella activada.")
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").also {
                it.init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            }
            pedir(cipher, "Entrar con tu huella", { c ->
                try {
                    ok(String(c.doFinal(Base64.decode(cif, Base64.NO_WRAP)), Charsets.UTF_8))
                } catch (e: Exception) { fallo("No se pudo leer la contraseña guardada.") }
            }, fallo)
        } catch (e: KeyPermanentlyInvalidatedException) {
            olvidar()
            fallo("Cambiaron las huellas del celular: escribe la contraseña y vuelve a activar la huella.")
        } catch (e: Exception) {
            fallo("No se pudo usar la huella.")
        }
    }
}
