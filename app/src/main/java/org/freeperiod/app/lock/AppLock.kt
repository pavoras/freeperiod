package org.freeperiod.app.lock

import android.app.KeyguardManager
import android.content.Context
import androidx.biometric.BiometricManager

// shouldLock and AppLock live in the shared module (same package), so iOS locks by the same rules.

internal fun canEnableLock(deviceSecure: Boolean, authenticationAvailable: Boolean): Boolean = deviceSecure && authenticationAvailable

fun lockAvailable(context: Context): Boolean = canEnableLock(
    context.getSystemService(KeyguardManager::class.java).isDeviceSecure,
    BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS)

const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
