package com.example.util

import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.ContextCompat
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AppRole(val label: String, val subtitle: String) {
    OWNER("Owner", "Full access to all documents & locked KYC vault"),
    STAFF("Staff / Billing", "Can scan & bill; locked customer vault stays protected")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

object SecurityVault {
    private const val PREFS_NAME = "pdf_scaner_security_vault"
    private const val KEY_GUEST_MODE = "guest_mode_enabled"
    private const val KEY_PIN_HASH = "pin_hash_v1"
    private const val KEY_PIN_SALT = "pin_salt_v1"
    private const val KEY_APP_LOCK = "app_lock_enabled"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_ROLE = "active_role"
    private const val KEY_CUSTOM_FOLDERS = "custom_folders"
    private const val KEY_AUTO_SAVE_JPG = "auto_save_jpg_gallery"
    private const val KEY_AI_AUTO_ENHANCE = "ai_auto_enhance_on_capture"
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_DEFAULT_FILTER = "default_scan_filter"
    private const val KEY_DEFAULT_PDF_SIZE = "default_pdf_page_size"
    private const val KEY_DEFAULT_PDF_QUALITY = "default_pdf_quality"
    private const val KEY_DEFAULT_OCR_LANG = "default_ocr_language"
    private const val KEYSTORE_ALIAS = "pdf_scaner_local_aes_key"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isGuestMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GUEST_MODE, false)

    fun setGuestMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GUEST_MODE, enabled).apply()
    }

    fun getActiveRole(context: Context): AppRole {
        val raw = prefs(context).getString(KEY_ROLE, AppRole.OWNER.name) ?: AppRole.OWNER.name
        return runCatching { AppRole.valueOf(raw) }.getOrDefault(AppRole.OWNER)
    }

    fun setActiveRole(context: Context, role: AppRole) {
        prefs(context).edit().putString(KEY_ROLE, role.name).apply()
    }

    fun hasPin(context: Context): Boolean =
        !prefs(context).getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun isAppLockEnabled(context: Context): Boolean =
        hasPin(context) && prefs(context).getBoolean(KEY_APP_LOCK, false)

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_LOCK, enabled && hasPin(context)).apply()
    }

    fun isBiometricEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BIOMETRIC, true)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun isAutoSaveJpgEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SAVE_JPG, false)

    fun setAutoSaveJpgEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SAVE_JPG, enabled).apply()
    }

    fun isAiAutoEnhanceEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AI_AUTO_ENHANCE, false)

    fun setAiAutoEnhanceEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AI_AUTO_ENHANCE, enabled).apply()
    }

    fun getThemeMode(context: Context): AppThemeMode {
        val raw = prefs(context).getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name
        return runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getDefaultScanFilterName(context: Context): String =
        prefs(context).getString(KEY_DEFAULT_FILTER, "MAGIC_SCAN") ?: "MAGIC_SCAN"

    fun setDefaultScanFilterName(context: Context, filterName: String) {
        prefs(context).edit().putString(KEY_DEFAULT_FILTER, filterName).apply()
    }

    fun getDefaultPdfPageSize(context: Context): PdfPageSize {
        val raw = prefs(context).getString(KEY_DEFAULT_PDF_SIZE, PdfPageSize.A4.name) ?: PdfPageSize.A4.name
        return runCatching { PdfPageSize.valueOf(raw) }.getOrDefault(PdfPageSize.A4)
    }

    fun setDefaultPdfPageSize(context: Context, size: PdfPageSize) {
        prefs(context).edit().putString(KEY_DEFAULT_PDF_SIZE, size.name).apply()
    }

    fun getDefaultPdfQuality(context: Context): PdfQuality {
        val raw = prefs(context).getString(KEY_DEFAULT_PDF_QUALITY, PdfQuality.HIGH.name) ?: PdfQuality.HIGH.name
        return runCatching { PdfQuality.valueOf(raw) }.getOrDefault(PdfQuality.HIGH)
    }

    fun setDefaultPdfQuality(context: Context, quality: PdfQuality) {
        prefs(context).edit().putString(KEY_DEFAULT_PDF_QUALITY, quality.name).apply()
    }

    fun getDefaultOcrLanguage(context: Context): OcrLanguage {
        val raw = prefs(context).getString(KEY_DEFAULT_OCR_LANG, OcrLanguage.AUTO.name) ?: OcrLanguage.AUTO.name
        return runCatching { OcrLanguage.valueOf(raw) }.getOrDefault(OcrLanguage.AUTO)
    }

    fun setDefaultOcrLanguage(context: Context, language: OcrLanguage) {
        prefs(context).edit().putString(KEY_DEFAULT_OCR_LANG, language.name).apply()
    }

    fun setPin(context: Context, rawPin: String) {
        val clean = rawPin.trim()
        require(clean.length in 4..6 && clean.all { it.isDigit() }) { "PIN must be 4-6 digits" }
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = sha256Hex("$saltB64:$clean")
        prefs(context).edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_APP_LOCK, true)
            .apply()
    }

    fun verifyPin(context: Context, attempt: String): Boolean {
        val salt = prefs(context).getString(KEY_PIN_SALT, null) ?: return false
        val expected = prefs(context).getString(KEY_PIN_HASH, null) ?: return false
        val actual = sha256Hex("$salt:${attempt.trim()}")
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            actual.toByteArray(StandardCharsets.UTF_8)
        )
    }

    fun clearPin(context: Context) {
        prefs(context).edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_APP_LOCK, false)
            .apply()
    }

    fun getCustomFolders(context: Context): List<String> {
        val raw = prefs(context).getStringSet(KEY_CUSTOM_FOLDERS, emptySet()) ?: emptySet()
        return raw.sorted()
    }

    fun addCustomFolder(context: Context, folderName: String) {
        val clean = folderName.trim().take(28)
        if (clean.isEmpty()) return
        val existing = prefs(context).getStringSet(KEY_CUSTOM_FOLDERS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.add(clean)
        prefs(context).edit().putStringSet(KEY_CUSTOM_FOLDERS, existing).apply()
    }

    fun canUseNativeBiometric(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    fun promptBiometricUnlock(
        context: Context,
        title: String = "Unlock PDF Scaner Vault",
        subtitle: String = "Verify with fingerprint or face",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometric prompt requires Android 9+. Please enter your PIN.")
            return
        }
        try {
            val executor = ContextCompat.getMainExecutor(context)
            val cancellationSignal = CancellationSignal()
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Use PIN", executor) { _, _ -> }
                .build()

            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onError(errString?.toString() ?: "Biometric unlock unavailable — use PIN")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onError("Biometric not recognized. Try again or enter PIN.")
                    }
                }
            )
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Biometric hardware unavailable — use PIN")
        }
    }

    /**
     * Encrypts sensitive local text using Android Keystore AES-256-GCM for encrypted local storage.
     */
    fun encryptLocalText(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            "ENC1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault(plainText)
    }

    fun decryptLocalText(stored: String): String {
        if (!stored.startsWith("ENC1:")) return stored
        return runCatching {
            val combined = Base64.decode(stored.removePrefix("ENC1:"), Base64.NO_WRAP)
            if (combined.size <= 12) return@runCatching ""
            val iv = combined.copyOfRange(0, 12)
            val cipherBytes = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
