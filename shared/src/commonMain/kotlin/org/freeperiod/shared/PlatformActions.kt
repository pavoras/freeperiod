package org.freeperiod.shared

import androidx.compose.runtime.Composable
import org.freeperiod.app.backup.DocumentUri
import org.jetbrains.compose.resources.StringResource

// System pickers and pages. Each launcher returns false when the system has no app for it or refuses it.

/** Picks an existing document of one of [mimeTypes]; the result is null when the user cancels. */
@Composable
expect fun rememberOpenDocument(onResult: (DocumentUri?) -> Unit): (mimeTypes: List<String>) -> Boolean

/** Lets the user choose where a new document of [mime] goes, suggesting a file name. */
@Composable
expect fun rememberCreateDocument(mime: String, onResult: (DocumentUri?) -> Unit): (filename: String) -> Boolean

/** Picks a folder for automatic backups; the result is the folder's address, null when cancelled. */
@Composable
expect fun rememberOpenFolder(onResult: (String?) -> Unit): () -> Boolean

/** Web pages and the app's own system settings pages. */
interface ExternalPages {
    fun openUrl(url: String): Boolean
    /** Only called where [appLanguageSettingAvailable]. */
    fun openLanguageSettings(): Boolean
}

@Composable
expect fun rememberExternalPages(): ExternalPages

/** The version name users see in About. */
@Composable
expect fun appVersion(): String

/** Text lookup outside composition (summary rows, item set names), in the app's language. */
@Composable
expect fun rememberText(): (StringResource) -> String
