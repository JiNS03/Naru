package com.daejeontransit.app

import com.daejeontransit.app.widget.WidgetLayout
import com.daejeontransit.app.widget.WidgetLayout.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {
    @Test fun `1줄 띠는 폭에 맞춰 옆으로 나란히, 머리글 없음, 넘치면 쪽 넘기기`() {
        val narrow = WidgetLayout.plan(110f, 68f, items = 4)
        assertEquals(Kind.STRIP, narrow.kind)
        assertEquals(1, narrow.count)
        assertEquals(4, narrow.pages)
        assertFalse(narrow.header)
        val wide = WidgetLayout.plan(400f, 68f, items = 3)
        assertEquals(3, wide.count)
        assertEquals(1, wide.pages)
        val over = WidgetLayout.plan(300f, 68f, items = 6)
        assertTrue(over.pages > 1)
        assertEquals(6, over.total)
    }

    @Test fun `작은 정사각형은 하나만 크게, 여러 개면 한 개씩 넘긴다`() {
        val p = WidgetLayout.plan(161f, 184f, items = 3)
        assertEquals(Kind.HERO, p.kind)
        assertEquals(1, p.count)
        assertEquals(3, p.pages)
        assertEquals(1..1, WidgetLayout.pageRange(p, 1))
        assertEquals(0..0, WidgetLayout.pageRange(p, 3)) // 끝에서 처음으로
        assertEquals(2..2, WidgetLayout.pageRange(p, -1)) // 처음에서 뒤로 가면 마지막
    }

    @Test fun `넓은데 하나만 고르면 크게 보기로 글자를 키운다 - 608 하나`() {
        val p = WidgetLayout.plan(252f, 221f, items = 1)
        assertEquals(Kind.HERO, p.kind)
        assertEquals(1, p.pages)
        assertTrue(p.scale > 1f)
        assertTrue(p.showNext)
    }

    @Test fun `고른 개수를 그대로 보이고, 적으면 글자를 키운다`() {
        val four = WidgetLayout.plan(252f, 221f, items = 4)
        assertEquals(Kind.LIST, four.kind)
        assertEquals(4, four.count)
        assertFalse(four.scroll)
        val two = WidgetLayout.plan(252f, 221f, items = 2)
        assertEquals(2, two.count)
        assertTrue(two.scale > four.scale)
    }

    @Test fun `글자를 줄여도 안 들어가면 위아래로 밀어 본다`() {
        val p = WidgetLayout.plan(252f, 221f, items = 10)
        assertTrue(p.scroll)
        assertEquals(10, p.count)
        assertEquals(1f, p.scale, 0.001f)
    }

    @Test fun `넓고 크면 2열로`() {
        val p = WidgetLayout.plan(362f, 330f, items = 6)
        assertEquals(6, p.count)
        assertEquals(2, p.columns)
        assertFalse(p.scroll)
    }

    @Test fun `사용자가 정한 개수만큼 - 크기 안내보다 많아도 줄여서 맞춘다`() {
        assertEquals(2, WidgetLayout.plan(252f, 330f, items = 6, maxItems = 2).count)
        // 4x2 크기(안내 3개)에 5개를 고르면 5개 모두 (글자만 줄인다)
        val five = WidgetLayout.plan(252f, 221f, items = 8, maxItems = 5)
        assertEquals(5, five.count)
        assertFalse(five.scroll)
        assertTrue(five.scale >= WidgetLayout.MIN_SCALE)
        // 자동이면 전부
        assertEquals(6, WidgetLayout.plan(252f, 330f, items = 6, maxItems = 0).count)
    }

    @Test fun `글자 배율은 0_8배에서 1_6배 사이`() {
        assertEquals(1.6f, WidgetLayout.plan(500f, 600f, items = 1).scale, 0.001f)
        for (n in 1..10) {
            val p = WidgetLayout.plan(252f, 221f, items = n, fontScale = 1.3f)
            assertTrue(p.scale in WidgetLayout.MIN_SCALE..1.6f)
        }
    }

    @Test fun `글자를 줄이지 않고 들어가는 개수 안내`() {
        assertEquals(1, WidgetLayout.capacity(161f, 184f))
        assertEquals(3, WidgetLayout.capacity(252f, 221f))
    }
}
