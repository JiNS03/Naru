package com.daejeontransit.app

import com.daejeontransit.app.ui.screens.during
import com.daejeontransit.app.ui.screens.ramp
import com.daejeontransit.app.ui.theme.DarkTransitPalette
import com.daejeontransit.app.ui.theme.LightTransitPalette
import com.daejeontransit.app.ui.theme.lerpPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 튜토리얼 그림과 테마 전환이 끊기지 않게 하는 계산 */
class TutorialMotionTest {
    @Test fun `ramp 는 구간 밖에서 멈추고 안에서는 계속 커진다`() {
        assertEquals(0f, ramp(0.1f, 0.2f, 0.4f), 0f)
        assertEquals(0.5f, ramp(0.3f, 0.2f, 0.4f), 1e-4f)
        assertEquals(1f, ramp(0.9f, 0.2f, 0.4f), 0f)
        assertTrue((0..100).map { ramp(it / 100f, 0.2f, 0.4f) }.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test fun `during 은 처음과 끝이 0 이라 되풀이할 때 이음매가 없다`() {
        assertEquals(0f, during(0f, 0f, 0.05f, 0.95f, 1f), 0f)
        assertEquals(1f, during(0.5f, 0f, 0.05f, 0.95f, 1f), 0f)
        assertEquals(0f, during(1f, 0f, 0.05f, 0.95f, 1f), 0f)
    }

    @Test fun `테마 색은 양 끝에서 원래 색 그대로다`() {
        assertEquals(LightTransitPalette, lerpPalette(LightTransitPalette, DarkTransitPalette, 0f))
        assertEquals(DarkTransitPalette, lerpPalette(LightTransitPalette, DarkTransitPalette, 1f))
        assertTrue(lerpPalette(LightTransitPalette, DarkTransitPalette, 0.5f).background != LightTransitPalette.background)
    }
}
