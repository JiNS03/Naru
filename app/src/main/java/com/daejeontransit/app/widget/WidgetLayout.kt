package com.daejeontransit.app.widget

/**
 * 위젯 크기(dp)와 보여 줄 즐겨찾기 수로 배치를 정한다 (순수 계산, 단위 테스트 있음).
 * 크기는 런처가 알려 주는 **실제 크기**다 (TransitWidget 은 SizeMode.Exact). 예전에는 미리 정한 몇 가지 크기 중
 * 들어가는 가장 큰 것을 받아서, 실제보다 작게 계산해 이름이 '…'으로 줄고 고른 개수보다 적게 나왔다.
 *
 * 보여 줄 개수: 위젯 설정의 '최대 개수'(자동이면 고른 것 전부, 최대 [WidgetConfig.MAX_ROWS]).
 * | 모양 | 다 들어가면 | 넘치면 |
 * | --- | --- | --- |
 * | 가로 띠 (높이 100dp 미만) | 옆으로 나란히 (칸 폭 [STRIP_CELL_DP] 이상) | ‹ › 로 쪽 넘기기 |
 * | 작은 정사각형 (폭·높이 200dp 미만) 또는 1개 | 하나를 크게 | ‹ › 로 쪽 넘기기 |
 * | 목록 | 글자를 줄여(최소 [MIN_SCALE]배) 한 화면에, 넓으면 2열 | 위아래로 밀어 보기(스크롤) |
 * 안드로이드 위젯은 옆으로 밀기(스와이프)를 지원하지 않아 작은 위젯은 버튼으로 넘긴다.
 *
 * 글자가 잘리지 않게
 * - 세로: 줄마다 들어갈 글자 줄 높이(글자 크기 × [LINE] × 휴대폰 글자 크기 배율)가 자리보다 크면 글자를 줄인다.
 * - 가로: 위젯 글자는 끝에 '…'을 붙여 주지 않아서 [fit] 으로 미리 줄이고 '…'을 붙인다 (위젯에서는 휴대폰 글꼴로 실제로 잰다).
 */
object WidgetLayout {
    enum class Kind { STRIP, HERO, LIST }

    data class Plan(
        val kind: Kind,
        /** 한 화면(한 쪽)에 그릴 개수. 스크롤이면 전체 개수 */
        val count: Int,
        val columns: Int,
        /** 글자 배율 [MIN_SCALE] ~ 1.6 */
        val scale: Float,
        /** 머리글(제목·새로고침)을 보일지 */
        val header: Boolean,
        /** 줄마다 '다음 도착'을 한 줄 더 보일 공간이 있는지 */
        val showNext: Boolean,
        /** 한 칸(목록 한 줄, 띠 한 칸, 크게 보기)의 글자 영역 폭(dp) */
        val cellWidth: Float = 0f,
        /** 목록이 넘쳐 위아래로 밀어 본다 */
        val scroll: Boolean = false,
        /** 쪽 수 (1 이면 넘기기 없음). 한 쪽에 [count] 개 */
        val pages: Int = 1,
        /** 보여 줄 전체 개수 */
        val total: Int = count,
        /** 한 줄짜리 목록 (이름 · 큰 숫자만, 작은 글 없음). 고른 개수를 한 화면에 넣으려고 줄 높이를 줄인 것 */
        val compact: Boolean = false,
    )

    private const val HEADER_DP = 34f
    private const val PAD_DP = 24f
    private const val ROW_DP = 48f
    const val MIN_SCALE = 0.8f
    /** 가로 띠 한 칸 최소 폭 */
    const val STRIP_CELL_DP = 90f
    /** 쪽 넘기기 버튼 폭 (띠 오른쪽 끝) */
    const val PAGER_DP = 36f
    /** 크게 보기 아래 ‹ 1/3 › 줄 높이 */
    const val HERO_PAGER_DP = 30f

    /** 글자 한 줄 높이 ≈ 글자 크기(sp) × 1.35 (dp) */
    const val LINE = 1.35f

    // 칸마다 쌓이는 글자 크기 합(sp). TransitWidget 의 글자 크기와 맞춘다.
    /** 목록 한 줄 오른쪽: 큰 숫자 18 + 작은 글 11 (+ 다음 도착 11) */
    private const val LIST_SP = 18f + 11f
    private const val LIST_NEXT_SP = 11f
    /** 크게 보기: 이름 15 + 정류장 12 + 큰 숫자 30 + 작은 글 12 (+ 다음 도착 12) */
    private const val HERO_SP = 15f + 12f + 30f + 12f
    private const val HERO_NEXT_SP = 12f
    /** 한 줄 목록: 큰 숫자 18 한 줄 */
    private const val COMPACT_SP = 18f
    /** 띠 한 칸: 이름 12 + 큰 숫자 18 */
    private const val STRIP_SP = 12f + 18f

    /** 이 크기에서 글자를 줄이지 않고(배율 1) 한 화면에 들어가는 개수. 설정 화면 안내용. */
    fun capacity(widthDp: Float, heightDp: Float): Int = when {
        heightDp < 100f -> stripFit(widthDp, 0)
        widthDp < 200f && heightDp < 200f -> 1
        else -> {
            val rows = ((heightDp - HEADER_DP - PAD_DP) / ROW_DP).toInt().coerceIn(1, WidgetConfig.MAX_ROWS)
            val cols = if (widthDp >= 320f && heightDp >= 200f) 2 else 1
            (rows * cols).coerceAtMost(WidgetConfig.MAX_ROWS)
        }
    }

    /** 띠에 나란히 들어가는 칸 수 (넘기기 버튼 자리를 빼고) */
    private fun stripFit(widthDp: Float, pagerDp: Int): Int = (((widthDp - 20f - pagerDp) / STRIP_CELL_DP).toInt()).coerceIn(1, 4)

    /**
     * [items] 보여 줄 수 있는 즐겨찾기 수, [maxItems] 사용자가 정한 최대 개수(0 이면 자동 = 전부),
     * [fontScale] 휴대폰 글자 크기 배율 (설정 > 글자 크기, 보통 1).
     */
    fun plan(widthDp: Float, heightDp: Float, items: Int, maxItems: Int = 0, fontScale: Float = 1f): Plan {
        val fs = fontScale.coerceIn(0.8f, 2f)
        val total = (if (maxItems > 0) minOf(items, maxItems) else items).coerceIn(0, WidgetConfig.MAX_ROWS)

        if (heightDp < 100f) {
            // 가로 띠: 머리글 없이 옆으로 나란히. 다 안 들어가면 오른쪽 끝 ‹ › 로 넘긴다.
            var per = stripFit(widthDp, 0)
            if (total > per) per = stripFit(widthDp, PAGER_DP.toInt())
            val count = minOf(total, per).coerceAtLeast(if (total > 0) 1 else 0)
            val pages = if (count == 0) 1 else (total + count - 1) / count
            val pager = if (pages > 1) PAGER_DP else 0f
            val n = count.coerceAtLeast(1)
            val s = fitScale(heightDp - 12f, STRIP_SP * fs, max = 1f)
            return Plan(Kind.STRIP, count, columns = n, scale = s, header = false, showNext = false,
                cellWidth = (widthDp - 20f - pager) / n - 8f, pages = pages, total = total)
        }
        val body = heightDp - HEADER_DP - PAD_DP
        val small = widthDp < 200f && heightDp < 200f
        if (total <= 1 || small) {
            // 하나를 크게. 여러 개면 아래 ‹ 1/3 › 줄로 한 개씩 넘긴다 (그 줄 높이만큼 뺀다).
            val heroBody = body - if (total > 1) HERO_PAGER_DP else 0f
            val showNext = heroBody >= (HERO_SP + HERO_NEXT_SP) * LINE * fs
            val need = (HERO_SP + if (showNext) HERO_NEXT_SP else 0f) * LINE * fs + 4f
            val s = minOf(widthDp / 160f, fitScale(heroBody, need, max = 1.6f)).coerceIn(MIN_SCALE, 1.6f)
            return Plan(Kind.HERO, total.coerceAtMost(1), 1, s, header = true, showNext = showNext,
                cellWidth = widthDp - 28f, pages = total.coerceAtLeast(1), total = total)
        }
        val listNeed = LIST_SP * LINE * fs + 4f
        val columns = if (widthDp >= 320f && heightDp >= 200f && total > rowsFit(heightDp)) 2 else 1
        val perColumn = (total + columns - 1) / columns
        val rowSpace = body / perColumn
        val cellWidth = (widthDp - 28f - (columns - 1) * 12f) / columns
        if (rowSpace < listNeed * MIN_SCALE) {
            // 두 줄로는 안 들어가면 한 줄 목록(이름 · 숫자)으로 고른 개수를 한 화면에 넣는다.
            val compactNeed = COMPACT_SP * LINE * fs + 4f
            if (rowSpace >= compactNeed * MIN_SCALE) {
                return Plan(Kind.LIST, total, columns, fitScale(rowSpace, compactNeed, max = 1.3f), header = true,
                    showNext = false, cellWidth = cellWidth, total = total, compact = true)
            }
            // 글자를 줄여도 안 들어간다: 한 줄 1열, 줄 높이는 배율 1, 위아래로 밀어 본다.
            return Plan(Kind.LIST, total, 1, 1f, header = true, showNext = false,
                cellWidth = widthDp - 28f, scroll = true, total = total)
        }
        val showNext = rowSpace >= (LIST_SP + LIST_NEXT_SP) * LINE * fs + 4f
        val need = (LIST_SP + if (showNext) LIST_NEXT_SP else 0f) * LINE * fs + 4f
        val scale = fitScale(rowSpace, need, max = 1.6f)
        return Plan(Kind.LIST, total, columns, scale, header = true, showNext = showNext, cellWidth = cellWidth, total = total)
    }

    /** 스크롤 목록 한 줄 높이(dp, 배율 1) */
    fun scrollRowDp(fontScale: Float = 1f): Float = LIST_SP * LINE * fontScale.coerceIn(0.8f, 2f) + 16f

    /** [space] 에 [need](배율 1 기준 높이)가 들어가는 배율. [MIN_SCALE] ~ [max]. */
    private fun fitScale(space: Float, need: Float, max: Float): Float =
        if (need <= 0f) 1f else (space / need).coerceIn(MIN_SCALE, max)

    private fun rowsFit(heightDp: Float): Int = ((heightDp - HEADER_DP - PAD_DP) / ROW_DP).toInt().coerceAtLeast(1)

    /** [page] 쪽에 보일 항목 범위 (쪽은 0부터, 넘으면 처음으로 돌아간다) */
    fun pageRange(plan: Plan, page: Int): IntRange {
        if (plan.pages <= 1 || plan.count <= 0) return 0 until plan.count
        val p = ((page % plan.pages) + plan.pages) % plan.pages
        val start = p * plan.count
        return start until minOf(start + plan.count, plan.total)
    }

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
