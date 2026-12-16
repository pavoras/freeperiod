package org.freeperiod.app.support

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.StringResource

/** The optional supporter purchase. It unlocks nothing: Play builds sell it, F-Droid builds have none. */
interface Supporter {
    val state: StateFlow<SupportState>
    /** Licence line for the store library in About, null when the build has none. */
    val libraryNotice: StringResource?
    /** Loads products and earlier purchases (also from other phones); safe to call often. */
    fun refresh()
    fun buy(activity: Activity, productId: String)
}

object NoSupporter : Supporter {
    override val state: StateFlow<SupportState> = MutableStateFlow(SupportState()).asStateFlow()
    override val libraryNotice: StringResource? = null
    override fun refresh() {}
    override fun buy(activity: Activity, productId: String) {}
}
