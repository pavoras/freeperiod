package org.freeperiod.app.data.db

/** Runs [block] in one write transaction; DAO calls inside it join the transaction. */
expect suspend fun <R> FreePeriodDatabase.transaction(block: suspend () -> R): R
