package io.github.hjwon06.stockchart.core

object KoreanParticle {
    private const val HANGUL_FIRST = 0xAC00
    private const val HANGUL_LAST = 0xD7A3
    private const val JONG_COUNT = 28
    private const val JONG_RIEUL = 8

    /** 방향 조사. 끝 글자가 받침 없음 · ㄹ받침이면 '로', 다른 받침이면 '으로', 한글이 아니거나 빈 글자면 '로'. */
    fun ro(word: String): String {
        val c = word.lastOrNull()?.code ?: return "로"
        if (c < HANGUL_FIRST || c > HANGUL_LAST) return "로"
        val jong = (c - HANGUL_FIRST) % JONG_COUNT
        return if (jong == 0 || jong == JONG_RIEUL) "로" else "으로"
    }
}
