package com.daejeontransit.app

import com.daejeontransit.app.widget.WidgetLayout
import com.daejeontransit.app.widget.WidgetLayout.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {
    @Test fun `1줄 띠는 폭에 맞춰 옆으로 나란히, 머리글 없음`() {
        val narrow = WidgetLayout.plan(110f, 68f, items = 4)
        assertEquals(Kind.STRIP, narrow.kind)
        assertEquals(1, narrow.count)
        assertFalse(narrow.header)
        assertEquals(3, WidgetLayout.plan(362f, 68f, items = 4).count)
        assertEquals(4, WidgetLayout.plan(500f, 68f, items = 6).count)
    }

    @Test fun `작은 정사각형은 하나만 크게`() {
        val p = WidgetLayout.plan(161f, 184f, items = 3)
        assertEquals(Kind.HERO, p.kind)
        assertEquals(1, p.count)
    }

    @Test fun `넓은데 하나만 고르면 크게 보기로 글자를 키운다 - 608 하나`() {
        val p = WidgetLayout.plan(252f, 221f, items = 1)
        assertEquals(Kind.HERO, p.kind)
        assertTrue(p.scale > 1f)
        assertTrue(p.showNext)
    }

    @Test fun `보통 크기는 3줄, 고른 게 적으면 줄을 키운다`() {
        val full = WidgetLayout.plan(252f, 221f, items = 6)
        assertEquals(Kind.LIST, full.kind)
        assertEquals(3, full.count)
        val two = WidgetLayout.plan(252f, 221f, items = 2)
        assertEquals(2, two.count)
        assertTrue(two.scale > full.scale)
    }

    @Test fun `넓고 크면 2열로 6개`() {
        val p = WidgetLayout.plan(362f, 330f, items = 6)
        assertEquals(6, p.count)
        assertEquals(2, p.columns)
    }

    @Test fun `사용자가 정한 최대 개수를 넘지 않는다`() {
        assertEquals(2, WidgetLayout.plan(252f, 330f, items = 6, maxItems = 2).count)
        // 자동(0)이면 크기 기준
        assertEquals(5, WidgetLayout.plan(252f, 330f, items = 6, maxItems = 0).count)
    }

    @Test fun `글자 배율은 1배에서 1_6배 사이`() {
        val p = WidgetLayout.plan(500f, 600f, items = 1)
        assertEquals(1.6f, p.scale, 0.001f)
    }
}
