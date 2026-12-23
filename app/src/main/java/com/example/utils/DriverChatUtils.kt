package com.example.utils

import com.example.call.CustomerCallCache
import com.example.data.model.ChatMessage
import com.example.data.model.Driver

object DriverChatUtils {

    private val GENERIC_SENDER_LABELS = setOf(
        "",
        "سفیر راننده",
        "سفیر کارگاه",
        "راننده کارگاه",
        "راننده",
        "سفیر",
        "سفیر نامشخص",
        "راننده نامشخص",
        "سفیر پیش فرض",
        "راننده پیش فرض",
        "driver",
        "courier",
        "unknown",
        "unknown driver",
        "null"
    )

    private fun normalizeLabel(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return FarsiUtils.toEnglishDigits(raw)
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('\u200c', ' ')
            .replace(Regex("[\\s/\\\\\\-_()]+"), " ")
            .trim()
            .lowercase()
    }

    fun isGenericDriverSenderName(name: String?): Boolean {
        val norm = normalizeLabel(name)
        return norm in GENERIC_SENDER_LABELS
    }

    fun findDriverForChatMessage(message: ChatMessage, drivers: List<Driver>): Driver? {
        if (drivers.isEmpty()) return null

        val targetDriverId = message.driverId?.trim()?.takeIf { it.isNotBlank() }
        if (targetDriverId != null) {
            val byId = drivers.firstOrNull { drv ->
                drv.id == targetDriverId ||
                    (drv.secondaryId.isNotBlank() && drv.secondaryId == targetDriverId)
            }
            if (byId != null) return byId
        }

        if (!message.isFromOffice) {
            val senderToken = message.sender.trim()
            if (senderToken.isNotBlank() && senderToken != "driver") {
                val bySenderId = drivers.firstOrNull { drv ->
                    drv.id == senderToken ||
                        (drv.secondaryId.isNotBlank() && drv.secondaryId == senderToken) ||
                        (drv.phone.isNotBlank() && CustomerCallCache.phonesMatch(drv.phone, senderToken))
                }
                if (bySenderId != null) return bySenderId
            }

            val rawSenderName = message.senderName.trim()
            if (rawSenderName.isNotBlank()) {
                val byPhoneInName = drivers.firstOrNull { drv ->
                    drv.phone.isNotBlank() && CustomerCallCache.phonesMatch(drv.phone, rawSenderName)
                }
                if (byPhoneInName != null) return byPhoneInName

                if (!isGenericDriverSenderName(rawSenderName)) {
                    val normSender = normalizeLabel(rawSenderName)
                    val byExactName = drivers.firstOrNull { drv ->
                        normalizeLabel(drv.name) == normSender
                    }
                    if (byExactName != null) return byExactName
                }
            }
        }

        return null
    }

    fun resolveIncomingDriverDisplayName(message: ChatMessage, drivers: List<Driver>): String {
        val matchedDriver = findDriverForChatMessage(message, drivers)
        val matchedName = matchedDriver?.name?.trim()?.takeIf { it.isNotBlank() }
        val rawSenderName = message.senderName.trim()
        return when {
            matchedName != null && isGenericDriverSenderName(rawSenderName) -> matchedName
            rawSenderName.isNotBlank() && !isGenericDriverSenderName(rawSenderName) -> rawSenderName
            matchedName != null -> matchedName
            else -> "راننده"
        }
    }

    fun resolveChatBubbleHeaderName(message: ChatMessage, drivers: List<Driver>): String {
        val matchedDriver = findDriverForChatMessage(message, drivers)
        val matchedName = matchedDriver?.name?.trim()?.takeIf { it.isNotBlank() }
        return if (message.isFromOffice) {
            val officeName = message.senderName.trim().ifBlank { "دفتر مرکزی" }
            if (matchedName != null) {
                "$officeName ⟵ $matchedName"
            } else {
                message.senderName.trim().ifBlank { "دفتر مرکزی (همگانی)" }
            }
        } else {
            resolveIncomingDriverDisplayName(message, drivers)
        }
    }

    fun enrichMessagesWithDriverNames(
        messages: List<ChatMessage>,
        drivers: List<Driver>
    ): List<ChatMessage> {
        if (messages.isEmpty() || drivers.isEmpty()) return messages
        return messages.map { msg ->
            if (msg.isFromOffice) {
                msg
            } else {
                val matchedDriver = findDriverForChatMessage(msg, drivers)
                val resolvedName = resolveIncomingDriverDisplayName(msg, drivers)
                val shouldUpdateName = matchedDriver != null &&
                    isGenericDriverSenderName(msg.senderName) &&
                    resolvedName.isNotBlank() &&
                    msg.senderName != resolvedName
                val shouldUpdateDriverId = msg.driverId.isNullOrBlank() && matchedDriver != null
                if (shouldUpdateName || shouldUpdateDriverId) {
                    msg.copy(
                        senderName = if (shouldUpdateName) resolvedName else msg.senderName,
                        driverId = if (shouldUpdateDriverId) matchedDriver?.id else msg.driverId
                    )
                } else {
                    msg
                }
            }
        }
    }
}
