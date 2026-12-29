package com.hakkanshah.wingman.core.privacy

/**
 * Runs before anything is stored. One-time codes are dropped completely; card-like numbers and
 * typed-out passwords are masked while the rest of the message is kept.
 */
object SensitiveFilter {
    private val otpWord = Regex("""(?i)\b(otp|one[\s-]?time (?:password|pin|code)|verification code|security code|login code|auth(?:entication)? code|2fa)\b""")
    private val codeWord = Regex("""(?i)\b(code|pin)\b""")
    private val doNotShare = Regex("""(?i)(do not|don't|never|please do not) share|valid for \d+ ?(min|sec)|expires? in \d+""")
    private val digits = Regex("""(?<!\d)\d(?:[\s-]?\d){3,7}(?!\d)""")
    private val card = Regex("""(?<!\d)(?:\d[ -]?){12,18}\d(?!\d)""")
    private val secret = Regex("""(?i)\b(password|passcode|passwd|pwd|cvv|cvc|upi pin|atm pin|mpin)\b(\s*(?:is|:|=|-)\s*)(\S+)""")

    fun isOneTimeCode(text: String): Boolean {
        if (!digits.containsMatchIn(text)) return false
        return otpWord.containsMatchIn(text) || codeWord.containsMatchIn(text) && doNotShare.containsMatchIn(text)
    }

    /** Null means the message must not be stored at all. */
    fun sanitize(text: String): String? {
        if (isOneTimeCode(text)) return null
        val masked = card.replace(text) { m ->
            val d = m.value.filter(Char::isDigit)
            if (d.length in 13..19 && luhn(d)) "[card number hidden]" else m.value
        }
        return secret.replace(masked) { "${it.groupValues[1]}${it.groupValues[2]}[hidden]" }
    }

    private fun luhn(d: String): Boolean = d.reversed().mapIndexed { i, c ->
        val v = c - '0'
        if (i % 2 == 1) (v * 2).let { if (it > 9) it - 9 else it } else v
    }.sum() % 10 == 0
}
