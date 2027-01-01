package com.twofold.app.domain.text

/**
 * The app accepts no emoji anywhere (user's decision). This is the one place that knows what an emoji is, so every
 * text field and the backup restore use the same rule.
 *
 * Plain letters (including Tamil, Hindi and other scripts), digits, punctuation and currency signs such as the rupee sign
 * are never touched. The zero width joiner is also used by Indian scripts, so it is removed only when it glues emoji
 * together.
 */
object EmojiGuard {
    private const val ZWJ = 0x200D
    private const val VARIATION_SELECTOR_16 = 0xFE0F
    private const val KEYCAP = 0x20E3

    /** True when [text] holds at least one emoji or emoji part (flag, skin tone, keycap, tag ...). */
    fun containsEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (isEmojiPart(cp)) return true
            i += Character.charCount(cp)
        }
        return false
    }

    /** [text] without any emoji. Text without emoji is returned unchanged (same instance). */
    fun strip(text: String): String {
        if (!containsEmoji(text)) return text
        val points = text.codePoints().toArray()
        val out = StringBuilder(text.length)
        for ((index, cp) in points.withIndex()) {
            val drop = when {
                isEmojiPart(cp) -> true
                cp == ZWJ -> {
                    val before = points.getOrNull(index - 1)
                    val after = points.getOrNull(index + 1)
                    (before != null && isEmojiPart(before)) || (after != null && isEmojiPart(after))
                }
                else -> false
            }
            if (!drop) out.appendCodePoint(cp)
        }
        return out.toString()
    }

    private fun isEmojiPart(cp: Int): Boolean = when (cp) {
        VARIATION_SELECTOR_16, KEYCAP -> true
        0x203C, 0x2049 -> true
        in 0x2194..0x2199, 0x21A9, 0x21AA -> true
        0x231A, 0x231B, 0x2328, 0x23CF -> true
        in 0x23E9..0x23F3, in 0x23F8..0x23FA -> true
        0x24C2 -> true
        0x25AA, 0x25AB, 0x25B6, 0x25C0 -> true
        in 0x25FB..0x25FE -> true
        in 0x2600..0x27BF -> true // weather, symbols, dingbats (sun, heart, check marks, stars ...)
        0x2934, 0x2935 -> true
        in 0x2B05..0x2B07, 0x2B1B, 0x2B1C, 0x2B50, 0x2B55 -> true
        0x3030, 0x303D, 0x3297, 0x3299 -> true
        in 0x1F000..0x1FAFF -> true // cards, enclosed, flags, pictographs, emoticons, transport, skin tones, extended
        in 0xE0020..0xE007F -> true // tag characters used by subdivision flags
        else -> false
    }
}
