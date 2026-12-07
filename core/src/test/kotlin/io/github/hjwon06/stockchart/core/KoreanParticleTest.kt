package io.github.hjwon06.stockchart.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KoreanParticleTest {
    @Test
    fun jongNeedsEuro() {
        assertEquals("으로", KoreanParticle.ro("판단"))
        assertEquals("으로", KoreanParticle.ro("보유 기한"))
    }

    @Test
    fun noJongOrRieulNeedsRo() {
        assertEquals("로", KoreanParticle.ro("손절"))
        assertEquals("로", KoreanParticle.ro("본전 손절"))
        assertEquals("로", KoreanParticle.ro("강제 매도"))
        assertEquals("로", KoreanParticle.ro("절반 익절"))
    }

    @Test
    fun emptyOrNonHangulNeedsRo() {
        assertEquals("로", KoreanParticle.ro(""))
        assertEquals("로", KoreanParticle.ro("stop"))
        assertEquals("로", KoreanParticle.ro("10%"))
    }
}
