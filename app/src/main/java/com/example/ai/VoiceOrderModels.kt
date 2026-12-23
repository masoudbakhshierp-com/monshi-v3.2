package com.example.ai

import com.example.data.model.CarpetItem
import com.example.data.model.Driver
import com.example.data.model.PaymentMethod

data class VoiceCarpetExtraction(
    val carpetTypeHint: String = "",
    val lengthMeters: Double = 0.0,
    val widthMeters: Double = 0.0,
    val areaSqm: Double = 0.0,
    val quantity: Int = 1,
    val serviceHints: List<String> = emptyList(),
    val hasStain: Boolean = false,
    val stainDetails: String = "",
    val notes: String = ""
)

data class VoiceOrderExtraction(
    val transcript: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val useLatestIncomingCall: Boolean = false,
    val customerAddress: String = "",
    val subscriptionCode: String = "",
    val carpets: List<VoiceCarpetExtraction> = emptyList(),
    val pickupDate: String = "",
    val deliveryDate: String = "",
    val discountAmount: Long = 0L,
    val depositAmount: Long = 0L,
    val paymentMethodKey: String = "unpaid",
    val driverNameHint: String = "",
    val notes: String = "",
    val confidenceWarnings: List<String> = emptyList()
)

data class VoiceOrderPrefill(
    val transcript: String,
    val customerName: String,
    val customerPhone: String,
    val useLatestIncomingCall: Boolean = false,
    val customerAddress: String,
    val subscriptionCode: String,
    val lat: Double?,
    val lng: Double?,
    val matchedCustomerName: String?,
    val carpets: List<CarpetItem>,
    val pickupDate: String,
    val deliveryDate: String,
    val discountAmount: Long,
    val depositAmount: Long,
    val paymentMethod: PaymentMethod,
    val assignedDriver: Driver?,
    val notes: String,
    val warnings: List<String>,
    val engineLabel: String = "موتور هوشمند آفلاین فارسی"
)

sealed interface VoiceOrderUiState {
    data object Idle : VoiceOrderUiState
    data class Recording(
        val elapsedSeconds: Int = 0,
        val amplitude: Float = 0f
    ) : VoiceOrderUiState
    data class Analyzing(val statusLabel: String = "در حال تبدیل گفتار به متن و تحلیل هوشمند سفارش...") : VoiceOrderUiState
    data class Error(val message: String) : VoiceOrderUiState
}
