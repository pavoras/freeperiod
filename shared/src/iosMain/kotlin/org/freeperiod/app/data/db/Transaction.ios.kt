package org.freeperiod.app.data.db

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

actual suspend fun <R> FreePeriodDatabase.transaction(block: suspend () -> R): R =
    useWriterConnection { connection -> connection.immediateTransaction { block() } }
