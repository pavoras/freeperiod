package org.freeperiod.app.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

actual typealias DocumentUri = android.net.Uri

actual typealias IoException = java.io.IOException

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
