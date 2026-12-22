package ir.carunit.invoicesms.util

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

class SecurityManager(context: Context) {
    private val prefs = context.getSharedPreferences("invoice_security_prefs", Context.MODE_PRIVATE)

    var lastBackgroundTime: Long
        get() = prefs.getLong("last_bg_time", 0L)
        set(value) = prefs.edit().putLong("last_bg_time", value).apply()

    var autoLockMinutes: Int
        get() = prefs.getInt("auto_lock_min", 1)
        set(value) = prefs.edit().putInt("auto_lock_min", value).apply()

    var biometricEnabled: Boolean
        get() = prefs.getBoolean("biometric_enabled", true)
        set(value) = prefs.edit().putBoolean("biometric_enabled", value).apply()

    fun hasPin(): Boolean = !prefs.getString("pin_hash", null).isNullOrBlank()

    fun setPin(pin: String) {
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hash = sha256(saltB64 + pin)
        prefs.edit()
            .putString("pin_salt", saltB64)
            .putString("pin_hash", hash)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = prefs.getString("pin_salt", null) ?: return false
        val savedHash = prefs.getString("pin_hash", null) ?: return false
        return sha256(saltB64 + pin) == savedHash
    }

    fun shouldAutoLock(): Boolean {
        if (!hasPin()) return false
        val last = lastBackgroundTime
        if (last == 0L) return false
        val elapsedMs = System.currentTimeMillis() - last
        return autoLockMinutes == 0 || elapsedMs >= autoLockMinutes * 60_000L
    }

    fun canUseBiometric(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptBiometric(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("اثرانگشت تأیید نشد")
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("ورود با اثرانگشت")
            .setSubtitle("برای دسترسی به یادآور صورتحساب، هویت خود را تأیید کنید")
            .setNegativeButtonText("ورود با رمز")
            .build()
        prompt.authenticate(info)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
