package com.example.getallsms.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmsModel(
    val id: Long = 0,
    val address: String = "",
    val body: String = "",
    val date: Long = 0,
    val type: Int = 1,
    val isRead: Boolean = true,
    val threadId: Long = 0,
    // ML classifier assigns this — default PERSONAL
    val category: SmsCategory = SmsCategory.PERSONAL
) {
    companion object {
        const val TYPE_INBOX  = 1
        const val TYPE_SENT   = 2
        const val TYPE_DRAFT  = 3
        const val TYPE_OUTBOX = 4
    }

    fun getTypeLabel(): String = when (type) {
        TYPE_INBOX  -> "INBOX"
        TYPE_SENT   -> "SENT"
        TYPE_DRAFT  -> "DRAFT"
        TYPE_OUTBOX -> "OUTBOX"
        else        -> "UNKNOWN"
    }

    fun getAvatarChar(): String {
        return if (address.isNotEmpty()) {
            if (address.first().isDigit() || address.first() == '+') category.emoji
            else address.first().uppercase()
        } else "?"
    }

    fun getFormattedDate(): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        return sdf.format(Date(date))
    }

    fun getShortTime(): String {
        val now  = System.currentTimeMillis()
        val diff = now - date
        return when {
            diff < 60_000         -> "Just now"
            diff < 3_600_000      -> "${diff / 60_000}m ago"
            diff < 86_400_000     -> SimpleDateFormat("hh:mm a",  Locale.getDefault()).format(Date(date))
            diff < 7 * 86_400_000 -> SimpleDateFormat("EEE",     Locale.getDefault()).format(Date(date))
            else                  -> SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(date))
        }
    }
}
