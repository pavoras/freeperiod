package org.freeperiod.app.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSURL

actual abstract class DocumentUri {
    actual abstract override fun toString(): String
}

/** A file the user picked through the iOS document picker. */
class IosDocument(val url: NSURL) : DocumentUri() {
    override fun toString(): String = url.absoluteString.orEmpty()
}

actual open class IoException actual constructor() : Exception()

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
