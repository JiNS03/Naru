package com.daejeontransit.app.widget

/**
 * 위젯 크기(dp)와 보여 줄 즐겨찾기 수로 배치를 정한다 (순수 계산, 단위 테스트 있음).
 * 크기는 런처가 알려 주는 **실제 크기**다 (TransitWidget 은 SizeMode.Exact).
 *
 * 한 위젯 = 한 화면. 위젯 설정의 '한 화면 최대 개수'(N)와 '몇 번째 화면'(k)으로 고른 목록 중
 * k번째 N개를 보인다. N개를 넘는 것은 다음 화면 위젯에 두고, 삼성 홈의 '위젯 스택'으로 겹쳐서 옆으로 밀어 본다
 * (안드로이드 위젯은 위젯 안에서 옆으로 밀기를 지원하지 않는다).
 *
 * 화면 안 배치 (스크롤·넘기기 버튼·2열 없이 한 줄씩 세로로)
 * | 모양 | 배치 |
 * | --- | --- |
 * | 가로 띠 (높이 100dp 미만) | 옆으로 나란히, 칸 폭 [STRIP_CELL_DP] 이상 |
 * | 1개 | 크게 보기 (이름 + 큰 숫자 + 다음 도착) |
 * | 여러 개 | 두 줄 목록 → 자리가 모자라면 한 줄 목록(이름 · 숫자) → 그래도 모자라면 들어가는 만큼만 |
 *
 * 글자가 잘리지 않게
 * - 세로: 줄마다 들어갈 글자 줄 높이(글자 크기 × [LINE] × 휴대폰 글자 크기 배율)가 자리보다 크면 글자를 줄인다.
 * - 가로: 위젯 글자는 끝에 '…'을 붙여 주지 않아서 [fit] 으로 미리 줄이고 '…'을 붙인다 (위젯에서는 휴대폰 글꼴로 실제로 잰다).
 */
object WidgetLayout {
    enum class Kind { STRIP, HERO, LIST }

    data class Plan(
        val kind: Kind,
        /** 이 화면에 그릴 개수 */
        val count: Int,
        /** 글자 배율 [MIN_SCALE] ~ 1.6 */
        val scale: Float,
        /** 머리글(제목·새로고침)을 보일지 */
        val header: Boolean,
        /** 줄마다 '다음 도착'을 한 줄 더 보일 공간이 있는지 */
        val showNext: Boolean,
        /** 한 칸(목록 한 줄, 띠 한 칸, 크게 보기)의 글자 영역 폭(dp) */
        val cellWidth: Float = 0f,
        /** 고른 목록에서 이 화면이 시작하는 위치 */
        val start: Int = 0,
        /** 한 줄짜리 목록 (이름 · 큰 숫자만, 작은 글 없음) */
        val compact: Boolean = false,
        /** 이 화면에 와야 할 개수 */
        val wanted: Int = count,
        /** 화면 수와 지금 화면 (0부터) */
        val pages: Int = 1,
        val pageIndex: Int = 0,
        /** 아래에 점(● ○) 줄을 그릴지. 누르면 다음 화면 */
        val dots: Boolean = false,
    )

    private const val HEADER_DP = 34f
    private const val PAD_DP = 20f
    private const val ROW_DP = 48f
    const val MIN_SCALE = 0.8f
    /** 한 줄 목록은 조금 더 줄여도 읽힌다 */
    const val MIN_COMPACT_SCALE = 0.75f
    /** 가로 띠 한 칸 최소 폭 */
    const val STRIP_CELL_DP = 90f
    /** 아래 점 줄 높이 (누르는 자리 포함) */
    const val DOTS_DP = 18f
    /** 띠 위젯은 이 높이 이상일 때만 점을 둔다 (그보다 낮으면 삼성 위젯 스택이나 '몇 번째 화면'으로) */
    const val STRIP_DOTS_MIN_H = 56f
    const val STRIP_DOTS_DP = 10f

    /** 글자 한 줄 높이 ≈ 글자 크기(sp) × 1.35 (dp) */
    const val LINE = 1.35f

    // 칸마다 쌓이는 글자 크기 합(sp). TransitWidget 의 글자 크기와 맞춘다.
    /** 목록 한 줄 오른쪽: 큰 숫자 18 + 작은 글 11 (+ 다음 도착 11) */
    private const val LIST_SP = 18f + 11f
    private const val LIST_NEXT_SP = 11f
    /** 한 줄 목록: 큰 숫자 18 한 줄 */
    private const val COMPACT_SP = 18f
    /** 크게 보기: 이름 15 + 정류장 12 + 큰 숫자 30 + 작은 글 12 (+ 다음 도착 12) */
    private const val HERO_SP = 15f + 12f + 30f + 12f
    private const val HERO_NEXT_SP = 12f
    /** 띠 한 칸: 이름 12 + 큰 숫자 18 */
    private const val STRIP_SP = 12f + 18f

    /** 이 크기에서 두 줄 목록(글자 배율 1)으로 들어가는 개수. '자동'일 때 한 화면 개수이자 설정 화면 안내. */
    fun capacity(widthDp: Float, heightDp: Float): Int = when {
        heightDp < 100f -> stripFit(widthDp)
        else -> ((heightDp - HEADER_DP - PAD_DP) / ROW_DP).toInt().coerceIn(1, WidgetConfig.MAX_ROWS)
    }

    /** 이 크기에서 한 줄 목록으로 넣을 수 있는 가장 많은 개수 (설정 화면 안내: 이보다 많이 고르면 잘린다) */
    fun maxFit(widthDp: Float, heightDp: Float, fontScale: Float = 1f): Int {
        if (heightDp < 100f) return stripFit(widthDp)
        val fs = fontScale.coerceIn(0.8f, 2f)
        val row = (COMPACT_SP * LINE * fs + 4f) * MIN_COMPACT_SCALE
        return ((heightDp - HEADER_DP - PAD_DP) / row).toInt().coerceIn(1, WidgetConfig.MAX_ROWS)
    }

    private fun stripFit(widthDp: Float): Int = ((widthDp - 20f) / STRIP_CELL_DP).toInt().coerceIn(1, 4)

    /** [perScreen] 이 0(자동)이면 크기에 맞춘 개수 */
    fun perScreen(widthDp: Float, heightDp: Float, maxItems: Int): Int =
        if (maxItems > 0) maxItems else capacity(widthDp, heightDp)

    /**
     * [items] 고른 즐겨찾기 수, [maxItems] 한 화면 최대 개수(0 이면 자동), [screen] 몇 번째 화면(1부터),
     * [fontScale] 휴대폰 글자 크기 배율 (설정 > 글자 크기, 보통 1).
     */
    fun plan(
        widthDp: Float,
        heightDp: Float,
        items: Int,
        maxItems: Int = 0,
        fontScale: Float = 1f,
        screen: Int = 1,
        /** 위젯 아래 점(● ○)을 눌러 넘긴 횟수. 마지막 화면 다음은 처음으로 돌아간다. */
        page: Int = 0,
    ): Plan {
        val fs = fontScale.coerceIn(0.8f, 2f)
        val per0 = perScreen(widthDp, heightDp, maxItems).coerceIn(1, WidgetConfig.MAX_ROWS)

        if (heightDp < 100f) {
            // 가로 띠: 머리글 없이 옆으로 나란히. 높이가 넉넉하면 아래에 점을 둔다.
            val per = minOf(per0, stripFit(widthDp))
            val pages = screens(items, per)
            val dots = pages > 1 && heightDp >= STRIP_DOTS_MIN_H
            val idx = pageIndex(screen, if (dots) page else 0, pages)
            val start = (idx * per).coerceAtMost(items)
            val wanted = minOf(per, items - start).coerceAtLeast(0)
            val n = wanted.coerceAtLeast(1)
            val space = heightDp - 12f - if (dots) STRIP_DOTS_DP else 0f
            val twoLine = STRIP_SP * LINE * fs
            // 두 줄(이름 위, 숫자 아래)이 안 들어가는 낮은 띠는 한 줄("608 3분")로
            val compact = space < twoLine * MIN_COMPACT_SCALE
            val s = fitScale(space, if (compact) COMPACT_SP * LINE * fs else twoLine, min = 0.6f, max = 1f)
            return Plan(Kind.STRIP, wanted, s, header = false, showNext = false,
                cellWidth = (widthDp - 20f) / n - 8f, start = start, compact = compact, wanted = wanted,
                pages = pages, pageIndex = idx, dots = dots)
        }
        val compactNeed = COMPACT_SP * LINE * fs + 4f
        fun compactFit(body: Float) = (body / (compactNeed * MIN_COMPACT_SCALE)).toInt().coerceAtLeast(1)
        val baseBody = heightDp - HEADER_DP - PAD_DP
        // 한 화면에 다 못 넣으면 아래 점 줄 자리를 빼고, 그 자리에 들어가는 만큼씩 화면을 나눈다.
        var dots = items > per0
        var body = baseBody - if (dots) DOTS_DP else 0f
        var per = minOf(per0, compactFit(body))
        if (!dots && items > per) {
            dots = true
            body = baseBody - DOTS_DP
            per = minOf(per0, compactFit(body))
        }
        val pages = screens(items, per)
        val idx = pageIndex(screen, page, pages)
        val start = (idx * per).coerceAtMost(items)
        val wanted = minOf(per, items - start).coerceAtLeast(0)
        val cellWidth = widthDp - 28f
        fun done(p: Plan) = p.copy(pages = pages, pageIndex = idx, dots = dots && pages > 1)

        if (wanted <= 1) {
            // 하나를 크게
            val showNext = body >= (HERO_SP + HERO_NEXT_SP) * LINE * fs + 4f
            val need = (HERO_SP + if (showNext) HERO_NEXT_SP else 0f) * LINE * fs + 4f
            val s = minOf(widthDp / 160f, fitScale(body, need, min = MIN_SCALE, max = 1.6f)).coerceIn(MIN_COMPACT_SCALE, 1.6f)
            // 크게 보기도 안 들어가는 낮은 위젯은 한 줄 목록으로
            if (need * s <= body + 0.5f) {
                return done(Plan(Kind.HERO, wanted, s, header = true, showNext = showNext, cellWidth = cellWidth, start = start, wanted = wanted))
            }
        }
        val rowSpace = body / wanted.coerceAtLeast(1)
        val listNeed = LIST_SP * LINE * fs + 4f
        if (rowSpace >= listNeed * MIN_SCALE) {
            val showNext = rowSpace >= (LIST_SP + LIST_NEXT_SP) * LINE * fs + 4f
            val need = (LIST_SP + if (showNext) LIST_NEXT_SP else 0f) * LINE * fs + 4f
            return done(Plan(Kind.LIST, wanted, fitScale(rowSpace, need, min = MIN_SCALE, max = 1.6f), header = true,
                showNext = showNext, cellWidth = cellWidth, start = start, wanted = wanted))
        }
        // 두 줄로는 안 들어가면 한 줄 목록(이름 · 숫자)
        return done(Plan(Kind.LIST, wanted, fitScale(body / wanted.coerceAtLeast(1), compactNeed, min = MIN_COMPACT_SCALE, max = 1.3f), header = true,
            showNext = false, cellWidth = cellWidth, start = start, compact = true, wanted = wanted))
    }

    /** 위젯 설정의 '몇 번째 화면'([screen])에서 [page] 번 넘긴 화면 (0부터, 끝 다음은 처음) */
    fun pageIndex(screen: Int, page: Int, pages: Int): Int {
        if (pages <= 1) return 0
        val i = (screen.coerceAtLeast(1) - 1) + page
        return ((i % pages) + pages) % pages
    }

    /** [space] 에 [need](배율 1 기준 높이)가 들어가는 배율 */
    private fun fitScale(space: Float, need: Float, min: Float, max: Float): Float =
        if (need <= 0f) 1f else (space / need).coerceIn(min, max)

    /** 고른 [items] 개를 한 화면 [perScreen] 개씩 나누면 몇 화면인지 */
    fun screens(items: Int, perScreen: Int): Int = if (items <= 0) 1 else (items + perScreen.coerceAtLeast(1) - 1) / perScreen.coerceAtLeast(1)

    /** 글자 폭 추정(dp). 한글·한자 1em, 숫자·영문 0.6em, 공백·기호 0.35em (굵은 글씨 기준으로 넉넉히). */
    fun textWidth(text: String, sp: Float, fontScale: Float = 1f): Float = text.sumOf { c ->
        val em = when {
            c in '가'..'힣' || c in 'ㄱ'..'ㆎ' || c in '一'..'鿿' -> 1.0
            c.isLetterOrDigit() -> 0.62
            c == ' ' -> 0.3
            else -> 0.4
        }
        em
    }.toFloat() * sp * fontScale

    /** [widthDp] 안에 들어가게 자르고 '…'을 붙인다. 들어가면 그대로. 폭은 추정값([textWidth])으로 잰다. */
    fun fit(text: String, widthDp: Float, sp: Float, fontScale: Float = 1f): String =
        fit(text, widthDp) { textWidth(it, sp, fontScale) }

    /** [measure] 로 잰 폭(dp)이 [widthDp] 안에 들어가게 자른다. 위젯은 휴대폰 글꼴로 실제로 잰 값을 넘긴다. */
    fun fit(text: String, widthDp: Float, measure: (String) -> Float): String {
        if (widthDp <= 0f || measure(text) <= widthDp) return text
        val ellipsis = measure("…")
        var end = text.length
        while (end > 0 && measure(text.substring(0, end)) + ellipsis > widthDp) end--
        return if (end <= 0) "…" else text.substring(0, end).trimEnd() + "…"
    }
}
