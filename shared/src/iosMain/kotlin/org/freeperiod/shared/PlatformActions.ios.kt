@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.runBlocking
import org.freeperiod.app.backup.DocumentUri
import org.freeperiod.app.backup.IosDocument
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Any file can be picked; the app checks the content itself, as on Android. */
@Composable
actual fun rememberOpenDocument(onResult: (DocumentUri?) -> Unit): (mimeTypes: List<String>) -> Boolean {
    val result by rememberUpdatedState(onResult)
    return remember { { _: List<String> -> pickDocument { url -> result(url?.let { IosDocument(it) }) } } }
}

/** The file is written to a temporary place first; [org.freeperiod.app.backup.IosDocumentIo] then lets the user save it to Files. */
@Composable
actual fun rememberCreateDocument(mime: String, onResult: (DocumentUri?) -> Unit): (filename: String) -> Boolean {
    val result by rememberUpdatedState(onResult)
    return remember {
        { filename: String ->
            val url = exportUrl(filename)
            if (url != null) dispatch_async(dispatch_get_main_queue()) { result(IosDocument(url, export = true)) }
            url != null
        }
    }
}

/** Automatic backups into a folder are not part of the iOS app (v1); the section is hidden there. */
@Composable
actual fun rememberOpenFolder(onResult: (String?) -> Unit): () -> Boolean = { false }

private fun open(url: NSURL?): Boolean {
    if (url == null || !UIApplication.sharedApplication.canOpenURL(url)) return false
    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    return true
}

private object IosExternalPages : ExternalPages {
    override fun openUrl(url: String) = open(NSURL.URLWithString(url))
    /** The app's page in the Settings app, which has the language choice once the app lists several languages. */
    override fun openLanguageSettings() = open(NSURL.URLWithString(UIApplicationOpenSettingsURLString))
}

@Composable
actual fun rememberExternalPages(): ExternalPages = IosExternalPages

@Composable
actual fun appVersion(): String =
    remember { NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "" }

@Composable
actual fun rememberText(): (StringResource) -> String = remember { { runBlocking { getString(iosResourceEnvironment(), it) } } }
