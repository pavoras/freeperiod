package org.freeperiod.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.runBlocking
import org.freeperiod.app.backup.DocumentUri
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSBundle

// Phase 3 adds the iOS document pickers and pages; until then every launcher reports that none is available.

@Composable
actual fun rememberOpenDocument(onResult: (DocumentUri?) -> Unit): (mimeTypes: List<String>) -> Boolean = { false }

@Composable
actual fun rememberCreateDocument(mime: String, onResult: (DocumentUri?) -> Unit): (filename: String) -> Boolean = { false }

@Composable
actual fun rememberOpenFolder(onResult: (String?) -> Unit): () -> Boolean = { false }

private object NoExternalPages : ExternalPages {
    override fun openUrl(url: String) = false
    override fun openLanguageSettings() = false
}

@Composable
actual fun rememberExternalPages(): ExternalPages = NoExternalPages

@Composable
actual fun appVersion(): String =
    remember { NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "" }

@Composable
actual fun rememberText(): (StringResource) -> String = remember { { runBlocking { getString(it) } } }
