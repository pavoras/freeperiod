package org.freeperiod.app.data.db

import androidx.room.withTransaction

// Android keeps Room's SupportSQLite transaction, as before the move to shared code.
actual suspend fun <R> FreePeriodDatabase.transaction(block: suspend () -> R): R = withTransaction { block() }
