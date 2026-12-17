@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.coroutines.launch
import org.freeperiod.app.lock.AppLock
import org.freeperiod.app.lock.iosAuthenticate
import org.freeperiod.app.lock.iosLockAvailable
import org.freeperiod.app.ui.components.FpButton
import org.freeperiod.app.ui.nav.AppNav
import org.freeperiod.app.ui.settings.FeedbackMail
import org.freeperiod.app.ui.settings.LocalFeedbackMail
import org.freeperiod.app.ui.settings.SUPPORT_EMAIL
import org.freeperiod.app.ui.theme.Accent
import org.freeperiod.app.ui.theme.FpSpacing
import org.freeperiod.app.ui.theme.FreePeriodTheme
import org.freeperiod.app.ui.theme.LocalDaylight
import org.freeperiod.app.ui.theme.ThemeMode
import org.freeperiod.app.ui.theme.isDark
import org.freeperiod.app.ui.today.TodayViewModel
import org.freeperiod.shared.ProvideResourceLocale
import org.freeperiod.shared.iosResourceEnvironment
import org.freeperiod.shared.resources.*
import org.freeperiod.shared.stringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSBundle
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSString
import platform.Foundation.NSLocale
import platform.Foundation.NSURL
import platform.Foundation.preferredLanguages
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.posix.CLOCK_MONOTONIC
import platform.posix.clock_gettime
import platform.posix.timespec

/** The app's one container; Swift reads [lockEnabled] for the privacy cover. */
private val container by lazy { IosAppContainer().also { DemoData.seed(it); it.start() } }

/** The Swift entry point: the whole app in one Compose view controller. */
fun MainViewController(): UIViewController = ComposeUIViewController { ProvideResourceLocale { IosApp(container) } }

/**
 * True while the app lock is on; Swift then covers the app with its own window whenever it is not active, so the app
 * switcher shows no content (Android's FLAG_SECURE).
 */
fun lockEnabled(): Boolean = IosPrivacy.lockEnabled

private object IosPrivacy { var lockEnabled = false }

/** Milliseconds that keep counting while the device sleeps (Darwin's CLOCK_MONOTONIC), like Android's elapsedRealtime. */
@OptIn(ExperimentalForeignApi::class)
private fun elapsedMs(): Long = memScoped {
    val now = alloc<timespec>()
    clock_gettime(CLOCK_MONOTONIC.toUInt(), now.ptr)
    now.tv_sec * 1000 + now.tv_nsec / 1_000_000
}

@Composable
private fun IosApp(container: IosAppContainer) {
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val lock = viewModel { AppLock() }
    val today = viewModel { TodayViewModel(container.repository, container.settings, container.clock) }
    val locked by lock.locked.collectAsStateWithLifecycle()
    var unlockMessage by remember { mutableStateOf<StringResource?>(null) }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // Deciding already when the app comes to the foreground (still covered, not yet active) means the locked
                // screen is drawn before the cover goes; ON_RESUME repeats it for the first start and after Face ID.
                Lifecycle.Event.ON_START -> settings?.let { lock.resume(it.lockEnabled, it.lockTimeout, elapsedMs()) }
                Lifecycle.Event.ON_RESUME -> {
                    today.onResume()
                    settings?.let { lock.resume(it.lockEnabled, it.lockTimeout, elapsedMs()) }
                }
                Lifecycle.Event.ON_STOP -> lock.background(elapsedMs())
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(settings) {
        val value = settings ?: return@LaunchedEffect
        IosPrivacy.lockEnabled = value.lockEnabled
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) lock.resume(value.lockEnabled, value.lockTimeout, elapsedMs())
    }
    val dark = (settings?.themeMode ?: ThemeMode.SYSTEM).isDark()
    InterfaceStyle(settings?.themeMode ?: ThemeMode.SYSTEM)
    val navigationState = rememberSaveableStateHolder()
    FreePeriodTheme(darkTheme = dark, accent = settings?.accent ?: Accent.CORAL) {
        settings?.let {
            if (it.lockEnabled && locked) LockedScreen(unlockMessage) {
                if (!iosLockAvailable()) unlockMessage = Res.string.lock_unavailable
                else {
                    unlockMessage = null
                    // The reason shows with Touch ID and the passcode; Face ID shows NSFaceIDUsageDescription.
                    scope.launch {
                        iosAuthenticate(getString(iosResourceEnvironment(), Res.string.locked_message)) { success ->
                            if (success) lock.unlock() else unlockMessage = Res.string.lock_auth_error
                        }
                    }
                }
            }
            else navigationState.SaveableStateProvider("app-navigation") {
                CompositionLocalProvider(LocalFeedbackMail provides IosFeedbackMail) {
                    AppNav(container, today, it.onboardingDone, start = remember { DemoData.startRoute(container.clock()) })
                }
            }
        }
    }
}

/** The status bar and system sheets follow the theme chosen in the app, not only the system one. */
@Composable
private fun InterfaceStyle(mode: ThemeMode) {
    val controller = LocalUIViewController.current
    LaunchedEffect(mode) {
        val style = when (mode) {
            ThemeMode.SYSTEM -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            ThemeMode.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
            else -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        }
        @Suppress("DEPRECATION")
        (controller.view.window ?: UIApplication.sharedApplication.keyWindow)?.overrideUserInterfaceStyle = style
    }
}

@Composable
private fun LockedScreen(message: StringResource?, onUnlock: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = LocalDaylight.current.background) {
        Column(Modifier.fillMaxSize().padding(FpSpacing.screen), verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(Res.string.locked_message))
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            FpButton(onClick = onUnlock) { Text(stringResource(Res.string.unlock)) }
        }
    }
}

/** Hands a prepared email to the user's mail app; FreePeriod itself sends nothing and needs no internet. */
private object IosFeedbackMail : FeedbackMail {
    @Suppress("CAST_NEVER_SUCCEEDS")
    private fun String.encoded(): String =
        (this as NSString).stringByAddingPercentEncodingWithAllowedCharacters(NSCharacterSet.URLQueryAllowedCharacterSet)
            ?.replace("&", "%26")?.replace("+", "%2B") ?: ""

    /** Technical lines only; never cycle data, entries or notes. The user sees and can edit them in the mail app. */
    private fun info(): String {
        val version = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "?"
        val device = UIDevice.currentDevice
        val language = NSLocale.preferredLanguages.firstOrNull() as? String ?: "?"
        return "FreePeriod $version · ${device.systemName} ${device.systemVersion} · ${device.model} · $language"
    }

    override fun open(subject: String, includeInfo: Boolean): Boolean {
        val body = if (includeInfo) "\n\n—\n" + info() else ""
        val url = NSURL.URLWithString("mailto:$SUPPORT_EMAIL?subject=${subject.encoded()}&body=${body.encoded()}") ?: return false
        if (!UIApplication.sharedApplication.canOpenURL(url)) return false
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
        return true
    }
}
