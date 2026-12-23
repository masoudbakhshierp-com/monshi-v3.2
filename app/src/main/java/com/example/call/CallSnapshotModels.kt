package com.example.call

enum class CallLifecycleState {
    RINGING,
    DIALING,
    CONNECTING,
    ACTIVE,
    HOLDING,
    DISCONNECTED
}

data class CallUiSnapshot(
    val callId: String,
    val phoneNumber: String,
    val telecomCallerName: String? = null,
    val state: CallLifecycleState,
    val isIncoming: Boolean,
    val wasAnswered: Boolean = false,
    val isDeviceContactFromTelecom: Boolean = false,
    val connectTimeMillis: Long = 0L,
    val disconnectReason: String? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val canHold: Boolean = false,
    val callerIdentity: CallerIdentity = CallerIdentity(),
    val workshopName: String = "منشی هوشمند"
)
