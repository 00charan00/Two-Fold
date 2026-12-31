package com.twofold.app.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Asks the phone to confirm who is holding it: fingerprint or face when set up, otherwise the PIN, pattern or password. */
object DeviceAuth {
    private val AUTHENTICATORS: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** False when the phone has no screen lock at all (or nothing that can be used), so nobody could be asked. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /** Why a prompt ended without success. */
    enum class Outcome {
        /** The person pressed Cancel or Back. */
        USER_CANCELLED,

        /** The system closed it, for example because the app went to the background. Nothing was wrong. */
        INTERRUPTED,

        /** It could not be shown or too many wrong tries. */
        FAILED,
    }

    /** Shows the system prompt. [onSuccess] runs once the person passed; [onFailure] says how it ended otherwise. */
    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (Outcome) -> Unit,
    ) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onFailure(
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON -> Outcome.USER_CANCELLED
                        BiometricPrompt.ERROR_CANCELED -> Outcome.INTERRUPTED
                        else -> Outcome.FAILED
                    },
                )
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}
