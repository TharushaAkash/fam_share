package com.example.familytracker.data.remote

import android.net.Uri

object InviteQrParser {

    /**
     * Extracts and normalizes an invite code from either:
     * - Full QR URI: `famshare://join?family=fam_123&code=K7P-94M`
     * - Plain manual code: `K7P-94M` or `k7p94m`
     *
     * Returns uppercase alphanumeric key without hyphens (e.g. `K7P94M`) for Firebase RTDB lookup.
     */
    fun extractCodeKey(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val rawCode = if (trimmed.startsWith("famshare://", ignoreCase = true)) {
            runCatching { Uri.parse(trimmed).getQueryParameter("code") }.getOrNull()
        } else {
            trimmed
        } ?: return null

        val normalized = rawCode
            .uppercase()
            .filter { it.isLetterOrDigit() }

        return normalized.takeIf { it.length in 4..12 }
    }

    /**
     * Formats a 6-character code key (`K7P94M`) as `K7P-94M` for readable display.
     */
    fun formatDisplayCode(codeKey: String): String {
        val clean = codeKey.uppercase().filter { it.isLetterOrDigit() }
        return if (clean.length == 6) {
            "${clean.substring(0, 3)}-${clean.substring(3, 6)}"
        } else {
            clean
        }
    }
}
