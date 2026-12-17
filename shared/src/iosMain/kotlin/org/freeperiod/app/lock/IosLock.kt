package org.freeperiod.app.lock

import kotlinx.cinterop.ExperimentalForeignApi
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

// Face ID, Touch ID or the device passcode: the iOS match for Android's BIOMETRIC_WEAK or DEVICE_CREDENTIAL.

/** The device has a passcode, so the app lock may be turned on. */
@OptIn(ExperimentalForeignApi::class)
fun iosLockAvailable(): Boolean = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, null)

/** Asks the system to authenticate; [done] runs on the main thread. */
fun iosAuthenticate(reason: String, done: (Boolean) -> Unit) {
    val context = LAContext()
    context.evaluatePolicy(LAPolicyDeviceOwnerAuthentication, localizedReason = reason) { success, _ ->
        dispatch_async(dispatch_get_main_queue()) {
            context.invalidate()
            done(success)
        }
    }
}
