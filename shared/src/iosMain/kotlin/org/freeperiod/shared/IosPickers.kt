@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.freeperiod.shared

import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

/** The view controller on top, which presents pickers and sheets. */
internal fun topViewController(): UIViewController? {
    @Suppress("DEPRECATION")
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

/** UIKit keeps only a weak reference to the delegate; this one stays alive until the picker closes. */
private var activePicker: PickerDelegate? = null

private class PickerDelegate(private val done: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
        finish(didPickDocumentsAtURLs.firstOrNull() as? NSURL)

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = finish(null)

    private fun finish(url: NSURL?) {
        if (activePicker === this) activePicker = null
        done(url)
    }
}

private fun present(picker: UIDocumentPickerViewController, done: (NSURL?) -> Unit): Boolean {
    val top = topViewController() ?: return false
    val delegate = PickerDelegate(done)
    activePicker = delegate
    picker.delegate = delegate
    top.presentViewController(picker, animated = true, completion = null)
    return true
}

/** Opens the document picker for any file; the app checks the content itself. The picker hands over a private copy. */
internal fun pickDocument(done: (NSURL?) -> Unit): Boolean =
    present(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true), done)

/** Lets the user save [url] (a file the app wrote) to a place in Files; false when cancelled. */
internal suspend fun exportToFiles(url: NSURL): Boolean = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { continuation ->
        val shown = present(UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)) { saved ->
            if (continuation.isActive) continuation.resume(saved != null)
        }
        if (!shown) continuation.resume(false)
    }
}

/** A new, empty place for a file named [filename] in the app's temporary folder. */
internal fun exportUrl(filename: String): NSURL? {
    val folder = NSURL.fileURLWithPath(NSTemporaryDirectory()).URLByAppendingPathComponent("export", isDirectory = true) ?: return null
    NSFileManager.defaultManager.createDirectoryAtURL(folder, withIntermediateDirectories = true, attributes = null, error = null)
    val url = folder.URLByAppendingPathComponent(filename.replace('/', '-')) ?: return null
    NSFileManager.defaultManager.removeItemAtURL(url, null)
    return url
}
