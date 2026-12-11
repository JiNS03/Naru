package com.daejeontransit.app.widget

/**
 * 위젯 크기(dp)와 보여 줄 즐겨찾기 수로 배치를 정한다 (순수 계산, 단위 테스트 있음).
 *
 * 크기별 최대 개수 (위젯 설정의 '최대 개수'가 '자동'일 때)
 * | 모양 | 예 (홈 화면 칸) | 최대 |
 * | --- | --- | --- |
 * | 가로 띠 (높이 100dp 미만) | 2x1 / 3x1 / 5x1 | 1 / 2 / 3 (폭 100dp 마다 1개, 최대 4) |
 * | 작은 정사각형 | 2x2 | 1 (크게) |
 * | 좁고 긴 세로 | 2x3, 2x4 | 높이 48dp 마다 1개 |
 * | 보통 | 3x2, 4x2 (높이 약 220dp) | 3 |
 * | 크게 | 4x3 / 4x4 | 5 / 6 |
 * | 넓고 큼 (폭 320dp 이상) | 5x3 | 2열로 6 |
 *
 * 고른 것이 자리보다 적으면 남는 공간만큼 글자를 키우고(최대 1.6배) 위아래로 고르게 나눈다.
 * 1개만 보여 줄 때는 '크게 보기'(이름 + 큰 숫자 + 다음 도착)로 그린다.
 */
object WidgetLayout {
    enum class Kind { STRIP, HERO, LIST }

    data class Plan(
        val kind: Kind,
        /** 실제로 그릴 개수 */
        val count: Int,
        val columns: Int,
        /** 글자 배율 1.0 ~ 1.6 */
        val scale: Float,
        /** 머리글(제목·새로고침)을 보일지 */
        val header: Boolean,
        /** 줄마다 '다음 도착'을 한 줄 더 보일 공간이 있는지 */
        val showNext: Boolean,
    )

    private const val HEADER_DP = 34f
    private const val PAD_DP = 24f
    private const val ROW_DP = 48f

    /** 이 크기에서 자동으로 보여 줄 수 있는 최대 개수 */
    fun capacity(widthDp: Float, heightDp: Float): Int = when {
        heightDp < 100f -> (widthDp / 100f).toInt().coerceIn(1, 4)
        widthDp < 200f && heightDp < 200f -> 1
        else -> {
            val rows = ((heightDp - HEADER_DP - PAD_DP) / ROW_DP).toInt().coerceIn(1, WidgetConfig.MAX_ROWS)
            val cols = if (widthDp >= 320f && heightDp >= 200f) 2 else 1
            (rows * cols).coerceAtMost(WidgetConfig.MAX_ROWS)
        }
    }

    /**
     * [items] 보여 줄 수 있는 즐겨찾기 수, [maxItems] 사용자가 정한 최대 개수(0 이면 자동).
     */
    fun plan(widthDp: Float, heightDp: Float, items: Int, maxItems: Int = 0): Plan {
        val cap = capacity(widthDp, heightDp).let { if (maxItems > 0) minOf(it, maxItems) else it }
        val count = minOf(items, cap).coerceAtLeast(if (items > 0) 1 else 0)

        if (heightDp < 100f) {
            // 가로 띠: 머리글 없이 옆으로 나란히
            return Plan(Kind.STRIP, count, columns = count.coerceAtLeast(1), scale = 1f, header = false, showNext = false)
        }
        if (count <= 1) {
            // 하나만: 크기에 맞춰 크게
            val s = minOf(widthDp / 160f, (heightDp - HEADER_DP) / 110f).coerceIn(1f, 1.6f)
            return Plan(Kind.HERO, count, 1, s, header = true, showNext = heightDp >= 140f)
        }
        val columns = if (widthDp >= 320f && heightDp >= 200f && count > rowsFit(heightDp)) 2 else 1
        val perColumn = (count + columns - 1) / columns
        val rowSpace = (heightDp - HEADER_DP - PAD_DP) / perColumn
        val scale = (rowSpace / ROW_DP).coerceIn(1f, 1.6f)
        return Plan(Kind.LIST, count, columns, scale, header = true, showNext = rowSpace >= 70f)
    }

    private fun rowsFit(heightDp: Float): Int = ((heightDp - HEADER_DP - PAD_DP) / ROW_DP).toInt().coerceAtLeast(1)
}
