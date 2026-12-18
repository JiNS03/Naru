package com.daejeontransit.app

import com.daejeontransit.app.widget.WidgetConfig
import com.daejeontransit.app.widget.WidgetKind
import com.daejeontransit.app.widget.WidgetLayout
import com.daejeontransit.app.widget.WidgetLayout.Kind
import com.daejeontransit.app.widget.WidgetSource
import com.daejeontransit.app.widget.WidgetTextTone
import com.daejeontransit.app.widget.WidgetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {
    @Test fun `1줄 띠는 폭에 맞춰 옆으로 나란히, 머리글 없음`() {
        val narrow = WidgetLayout.plan(110f, 68f, items = 4)
        assertEquals(Kind.STRIP, narrow.kind)
        assertEquals(1, narrow.count)
        assertFalse(narrow.header)
        assertEquals(3, WidgetLayout.plan(300f, 68f, items = 3).count)
    }

    @Test fun `하나면 크게 보기`() {
        val p = WidgetLayout.plan(252f, 221f, items = 1)
        assertEquals(Kind.HERO, p.kind)
        assertTrue(p.scale > 1f)
        assertTrue(p.showNext)
    }

    @Test fun `작은 정사각형에 여러 개를 고르면 목록으로 (예전엔 하나만)`() {
        val p = WidgetLayout.plan(161f, 184f, items = 3, maxItems = 3)
        assertEquals(Kind.LIST, p.kind)
        assertEquals(3, p.count)
    }

    @Test fun `4x2·4x3 도 2열 없이 한 줄씩 세로로`() {
        for ((w, h) in listOf(338f to 221f, 338f to 330f, 362f to 330f)) {
            val p = WidgetLayout.plan(w, h, items = 6, maxItems = 6)
            assertEquals(Kind.LIST, p.kind)
            assertEquals(w - 28f, p.cellWidth, 0.01f) // 칸 폭 = 위젯 폭 전체 (2열이 아님)
        }
    }

    @Test fun `한 화면 최대 개수와 몇 번째 화면`() {
        // 7개를 한 화면 3개씩: 1화면 0~2, 2화면 3~5, 3화면 6
        val first = WidgetLayout.plan(252f, 330f, items = 7, maxItems = 3, screen = 1)
        assertEquals(0, first.start)
        assertEquals(3, first.count)
        val second = WidgetLayout.plan(252f, 330f, items = 7, maxItems = 3, screen = 2)
        assertEquals(3, second.start)
        assertEquals(3, second.count)
        val third = WidgetLayout.plan(252f, 330f, items = 7, maxItems = 3, screen = 3)
        assertEquals(6, third.start)
        assertEquals(1, third.count)
        assertEquals(3, WidgetLayout.screens(7, 3))
        // 화면이 하나뿐이면 몇 번째 화면이든 그 화면
        assertEquals(2, WidgetLayout.plan(252f, 330f, items = 2, maxItems = 3, screen = 2).count)
    }

    @Test fun `고른 개수가 두 줄로 안 들어가면 한 줄 목록으로 모두`() {
        val five = WidgetLayout.plan(252f, 221f, items = 8, maxItems = 5)
        assertEquals(5, five.count)
        assertTrue(five.compact)
        val two = WidgetLayout.plan(252f, 221f, items = 2)
        assertFalse(two.compact)
    }

    @Test fun `자동이면 크기에 맞춘 개수`() {
        assertEquals(3, WidgetLayout.plan(252f, 221f, items = 8).count)
        assertEquals(3, WidgetLayout.capacity(252f, 221f))
    }

    @Test fun `한 줄로도 안 들어가면 들어가는 만큼씩 화면을 나누고 아래 점으로 넘긴다`() {
        val p = WidgetLayout.plan(252f, 150f, items = 10, maxItems = 6)
        assertTrue(p.count < 6)
        assertTrue(p.dots)
        assertTrue(p.pages * p.count >= 10)
    }

    @Test fun `점을 누르면 다음 화면, 마지막 다음은 처음`() {
        val first = WidgetLayout.plan(252f, 221f, items = 7, maxItems = 3)
        assertTrue(first.dots)
        assertEquals(3, first.pages)
        assertEquals(0, first.start)
        assertEquals(3, WidgetLayout.plan(252f, 221f, items = 7, maxItems = 3, page = 1).start)
        assertEquals(6, WidgetLayout.plan(252f, 221f, items = 7, maxItems = 3, page = 2).start)
        assertEquals(0, WidgetLayout.plan(252f, 221f, items = 7, maxItems = 3, page = 3).start)
        // 위젯 스택용 '몇 번째 화면'에서 시작해 넘긴다
        assertEquals(6, WidgetLayout.plan(252f, 221f, items = 7, maxItems = 3, screen = 2, page = 1).start)
        // 다 들어가면 점 없음
        assertFalse(WidgetLayout.plan(252f, 221f, items = 3, maxItems = 3).dots)
    }

    @Test fun `낮은 띠는 점 자리가 없으면 점을 안 그린다`() {
        assertFalse(WidgetLayout.plan(110f, 40f, items = 3).dots)
        assertTrue(WidgetLayout.plan(110f, 68f, items = 3).dots)
    }

    /** 홈 화면에서 나올 수 있는 크기 전부에서, 글자 줄 높이가 자리를 넘지 않는다 (위아래 잘림 없음). */
    @Test fun `모든 크기·개수·글자 크기에서 세로로 넘치지 않는다`() {
        val widths = listOf(110f, 160f, 200f, 252f, 300f, 338f, 400f, 500f)
        val heights = listOf(40f, 60f, 80f, 99f, 110f, 150f, 184f, 221f, 260f, 330f, 440f, 560f)
        for (w in widths) for (h in heights) for (fs in listOf(1f, 1.08f, 1.3f)) for (n in 1..10) for (max in 0..6) {
            val first = WidgetLayout.plan(w, h, items = n, maxItems = max, fontScale = fs)
            val seen = mutableSetOf<Int>()
            for (page in 0 until first.pages) {
                val p = WidgetLayout.plan(w, h, items = n, maxItems = max, fontScale = fs, page = page)
                val where = "w=$w h=$h fs=$fs n=$n max=$max page=$page $p"
                assertTrue(where, p.count >= 1)
                (p.start until p.start + p.count).forEach { seen += it }
                val dotsH = if (!p.dots) 0f else if (p.kind == Kind.STRIP) WidgetLayout.STRIP_DOTS_DP else WidgetLayout.DOTS_DP
                when (p.kind) {
                    Kind.STRIP -> assertTrue(where, (if (p.compact) 18f else 12f + 18f) * WidgetLayout.LINE * fs * p.scale <= h - 12f - dotsH + 0.5f)
                    Kind.HERO -> {
                        val need = (15f + 12f + 30f + 12f + if (p.showNext) 12f else 0f) * WidgetLayout.LINE * fs * p.scale
                        assertTrue(where, need <= h - 54f - dotsH + 0.5f)
                    }
                    Kind.LIST -> {
                        val sp = if (p.compact) 18f else 18f + 11f + if (p.showNext) 11f else 0f
                        val rows = sp * WidgetLayout.LINE * fs * p.scale * p.count
                        assertTrue(where, rows <= h - 54f - dotsH + 0.5f)
                    }
                }
            }
            // 점으로 넘길 수 있으면 고른 것이 모두 어느 화면엔가 나온다 (점이 없는 낮은 띠는 '몇 번째 화면'/위젯 스택으로)
            if (first.dots || first.pages == 1) assertEquals("w=$w h=$h fs=$fs n=$n max=$max", (0 until n).toSet(), seen)
        }
    }

    @Test fun `다음 화면 위젯에 넘길 설정을 글로 바꿨다 되돌린다`() {
        val c = WidgetConfig(
            source = WidgetSource.PICK, picked = listOf(3, 1, 7), kind = WidgetKind.BUS, title = "집|학교",
            showTime = false, showTitle = false, bgOpacity = 0, textTone = WidgetTextTone.LIGHT, maxItems = 3,
            theme = WidgetTheme.LIGHT, screen = 2,
        )
        assertEquals(c.copy(title = "집 학교"), WidgetConfig.decode(c.encode()))
        assertNull(WidgetConfig.decode("깨진|값"))
    }
}
