package org.freeperiod.app.support

/** A one-time product to support FreePeriod; [price] comes formatted from the store. */
data class SupportProduct(val id: String, val price: String)

/** Settings show the support page only when there is something to buy or the user already supports. */
data class SupportState(val products: List<SupportProduct> = emptyList(), val supported: Boolean = false, val pending: Boolean = false,
    /** Counts purchases completed in this app session; each new one plays the thank-you. */
    val celebration: Int = 0) {
    val shown get() = products.isNotEmpty() || supported || pending
}

/** Product ids as created in Play Console (one-time; the app consumes them so they can be bought again), in the order shown: 4.99 € and 9.99 €. */
val supportProductIds = listOf("support_small", "support_large")

/** Products in [supportProductIds] order; ids the store doesn't know are left out. */
fun supportState(prices: Map<String, String>, supported: Boolean, pending: Boolean, celebration: Int = 0) =
    SupportState(supportProductIds.mapNotNull { id -> prices[id]?.let { SupportProduct(id, it) } }, supported, pending && !supported, celebration)
