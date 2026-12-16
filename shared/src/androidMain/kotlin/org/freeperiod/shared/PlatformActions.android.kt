package org.freeperiod.shared

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.freeperiod.app.backup.DocumentUri
import org.jetbrains.compose.resources.StringResource

private inline fun launching(launch: () -> Unit): Boolean =
    try { launch(); true }
    catch (_: ActivityNotFoundException) { false }
    catch (_: SecurityException) { false }

@Composable
actual fun rememberOpenDocument(onResult: (DocumentUri?) -> Unit): (mimeTypes: List<String>) -> Boolean {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), onResult)
    return remember(launcher) { { types -> launching { launcher.launch(types.toTypedArray()) } } }
}

@Composable
actual fun rememberCreateDocument(mime: String, onResult: (DocumentUri?) -> Unit): (filename: String) -> Boolean {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime), onResult)
    return remember(launcher) { { filename -> launching { launcher.launch(filename) } } }
}

@Composable
actual fun rememberOpenFolder(onResult: (String?) -> Unit): () -> Boolean {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { onResult(it?.toString()) }
    return remember(launcher) { { launching { launcher.launch(null) } } }
}

private class AndroidExternalPages(private val context: Context) : ExternalPages {
    private fun open(intent: Intent) = launching { context.startActivity(intent) }
    override fun openUrl(url: String) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    override fun openLanguageSettings() =
        open(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:${context.packageName}")))
}

@Composable
actual fun rememberExternalPages(): ExternalPages {
    val context = LocalContext.current
    return remember(context) { AndroidExternalPages(context) }
}

@Composable
actual fun appVersion(): String {
    val context = LocalContext.current
    return remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

@Composable
actual fun rememberText(): (StringResource) -> String {
    val context = LocalContext.current
    return remember(context) { { context.getString(it) } }
}
