package com.example.getallsms.model

/**
 * SMS Categories shown in UI chips
 * emoji + display label + background color hex
 */
enum class SmsCategory(
    val label: String,
    val emoji: String,
    val colorHex: String,
    val bgColorHex: String
) {
    OTP        ("OTP",         "🔐", "#7B1FA2", "#F3E5F5"),
    PROMOTIONAL("Promotional", "🎁", "#E65100", "#FFF3E0"),
    GOVERNMENT ("Government",  "🏛️", "#1565C0", "#E3F2FD"),
    FINANCE    ("Finance",     "💳", "#2E7D32", "#E8F5E9"),
    PERSONAL   ("Personal",    "💬", "#424242", "#F5F5F5")
}
