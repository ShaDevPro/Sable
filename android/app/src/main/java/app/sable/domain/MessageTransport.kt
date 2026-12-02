package app.sable.domain

data class OutboundMessage(
    val addresses: List<String>,
    val body: String,
    val subscriptionId: Int,
    val mediaPath: String? = null,
    val mediaMime: String? = null,
)

interface MessageTransport {
    suspend fun send(message: OutboundMessage)
}

enum class SmsDeliveryReceipt {
    DELIVERED,
    PENDING,
    FAILED,
    UNKNOWN,
}

fun smsDeliveryReceipt(status: Int, format: String): SmsDeliveryReceipt =
    when (format) {
        "3gpp" -> when (status) {
            in 0x00..0x1F -> SmsDeliveryReceipt.DELIVERED
            in 0x20..0x3F -> SmsDeliveryReceipt.PENDING
            in 0x40..0x7F -> SmsDeliveryReceipt.FAILED
            else -> SmsDeliveryReceipt.UNKNOWN
        }

        "3gpp2" -> {
            val errorClass = status ushr 24 and 0x03
            val statusCode = status ushr 16 and 0x3F
            when {
                errorClass == 0 && statusCode == 0x02 -> SmsDeliveryReceipt.DELIVERED
                errorClass == 3 -> SmsDeliveryReceipt.FAILED
                errorClass == 0 || errorClass == 2 -> SmsDeliveryReceipt.PENDING
                else -> SmsDeliveryReceipt.UNKNOWN
            }
        }

        else -> SmsDeliveryReceipt.UNKNOWN
    }

fun smsDeliveryStatus(
    sentParts: Int,
    deliveredParts: Int,
    reportedParts: Int,
    totalParts: Int,
    deliveryRequested: Boolean,
): String {
    val total = totalParts.coerceAtLeast(1)
    if (deliveryRequested && deliveredParts >= total && reportedParts >= total) return "delivered"
    if (sentParts < total) return "sending"
    if (!deliveryRequested) return "sent"
    if (reportedParts < total) return "awaiting_delivery"
    return if (deliveredParts >= total) "delivered" else "delivery_failed"
}
