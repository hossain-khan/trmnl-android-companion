package us.trmnl.companion.feature.pairing

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Delivers a successful user-initiated pairing to the dashboard within the current process. */
@Inject
@SingleIn(AppScope::class)
class PairingConfirmation {
    data class Receipt(
        val deviceId: String,
        val pairedAtEpochMs: Long,
    )

    private val pendingReceipt = MutableStateFlow<Receipt?>(null)
    val pending = pendingReceipt.asStateFlow()

    fun publish(receipt: Receipt) {
        pendingReceipt.value = receipt
    }

    fun consume(receipt: Receipt): Boolean = pendingReceipt.compareAndSet(receipt, null)
}
