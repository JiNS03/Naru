package com.daejeontransit.app.widget

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.daejeontransit.app.data.fav.FavGroup
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType

/** 위젯에 무엇을 보여 줄지. */
enum class WidgetSource(val label: String) {
    ORDER("즐겨찾기 순서대로"),
    GROUP("그룹 하나"),
    PICK("직접 고르기"),
}

enum class WidgetKind(val label: String) { ALL("모두"), SUBWAY("지하철만"), BUS("버스만") }

/** 위젯 글자색. 배경을 투명하게 하면 배경화면에 따라 골라야 읽힌다. */
enum class WidgetTextTone(val label: String) { AUTO("자동"), LIGHT("밝은 글자"), DARK("어두운 글자") }

/** 위젯 바탕색. 자동은 휴대폰 다크 모드를 따른다. 화이트·다크는 휴대폰 설정과 상관없이 고정. */
enum class WidgetTheme(val label: String) { AUTO("시스템 따라"), LIGHT("화이트"), DARK("다크") }

/**
 * 위젯 색 고르기 (순수 계산, 단위 테스트 있음).
 * 바탕은 [theme] 을, 글자는 [tone] 이 자동이면 바탕을 따르고 아니면 고른 대로.
 */
object WidgetColorRule {
    /** 바탕에 어두운 팔레트를 쓸지. [night] 는 휴대폰이 다크 모드인지. */
    fun darkBackground(theme: WidgetTheme, night: Boolean): Boolean = when (theme) {
        WidgetTheme.AUTO -> night
        WidgetTheme.LIGHT -> false
        WidgetTheme.DARK -> true
    }

    /** 글자에 어두운 팔레트의 글자색(밝은 글자)을 쓸지. */
    fun lightText(theme: WidgetTheme, tone: WidgetTextTone, night: Boolean): Boolean = when (tone) {
        WidgetTextTone.AUTO -> darkBackground(theme, night)
        WidgetTextTone.LIGHT -> true
        WidgetTextTone.DARK -> false
    }
}

/**
 * 위젯 하나의 설정. 위젯마다 따로 저장한다 (Glance 위젯 상태 = 위젯별 Preferences).
 * 휴대폰 안에만 저장되고, 즐겨찾기 ID만 들고 있다.
 */
data class WidgetConfig(
    val source: WidgetSource = WidgetSource.ORDER,
    val groupId: Long? = null,
    /** 직접 고른 즐겨찾기 ID, 고른 순서대로 */
    val picked: List<Long> = emptyList(),
    val kind: WidgetKind = WidgetKind.ALL,
    /** 비우면 자동 ("즐겨찾기" 또는 그룹 이름) */
    val title: String = "",
    val showTime: Boolean = true,
    /** 위젯 이름(머리글 제목)을 보일지. 끄면 새로고침 버튼만 남는다. */
    val showTitle: Boolean = true,
    /** 배경 불투명도 0(배경 없음)~100(불투명) */
    val bgOpacity: Int = 100,
    val textTone: WidgetTextTone = WidgetTextTone.AUTO,
    /** 이 위젯에 보일 최대 개수. 0 이면 자동(크기에 맞춰, [WidgetLayout] 표 참고) */
    val maxItems: Int = 0,
    val theme: WidgetTheme = WidgetTheme.AUTO,
    /** 정류장 즐겨찾기를 버스마다 한 줄씩 펼쳐 보일지 (꺼 두면 정류장 하나에 먼저 오는 버스 한 줄) */
    val expandStops: Boolean = false,
) {
    /** 설정에 맞는 즐겨찾기를 보여 줄 순서대로 고른다. [all] 은 즐겨찾기 화면 순서. */
    fun select(all: List<Favorite>): List<Favorite> {
        val base = when (source) {
            WidgetSource.ORDER -> all
            WidgetSource.GROUP -> all.filter { groupId != null && it.groupId == groupId }
            WidgetSource.PICK -> {
                val byId = all.associateBy { it.id }
                return picked.mapNotNull { byId[it] } // 지운 즐겨찾기는 빠진다. 종류 거르기는 하지 않는다.
            }
        }
        return when (kind) {
            WidgetKind.ALL -> base
            WidgetKind.SUBWAY -> base.filter { it.type == FavoriteType.SUBWAY }
            WidgetKind.BUS -> base.filter { it.type == FavoriteType.BUS_STOP }
        }
    }

    fun header(groups: List<FavGroup>): String = title.ifBlank {
        when (source) {
            WidgetSource.GROUP -> groups.firstOrNull { it.id == groupId }?.name ?: "즐겨찾기"
            else -> "즐겨찾기"
        }
    }

    /** 설정 화면 목록에 쓰는 한 줄 설명 */
    fun summary(groups: List<FavGroup>): String = when (source) {
        WidgetSource.ORDER -> "즐겨찾기 순서대로" + if (kind != WidgetKind.ALL) " · ${kind.label}" else ""
        WidgetSource.GROUP -> "그룹 '${groups.firstOrNull { it.id == groupId }?.name ?: "없음"}'" + if (kind != WidgetKind.ALL) " · ${kind.label}" else ""
        WidgetSource.PICK -> "직접 고른 ${picked.size}개"
    }

    fun write(p: androidx.datastore.preferences.core.MutablePreferences) {
        p[SOURCE] = source.name
        if (groupId != null) p[GROUP] = groupId else p.remove(GROUP)
        p[PICKED] = picked.joinToString(",")
        p[KIND] = kind.name
        p[TITLE] = title.trim().take(MAX_TITLE)
        p[SHOW_TIME] = showTime
        p[SHOW_TITLE] = showTitle
        p[BG_OPACITY] = bgOpacity.coerceIn(0, 100)
        p[TEXT_TONE] = textTone.name
        p[MAX_ITEMS] = maxItems.coerceIn(0, MAX_ROWS)
        p[THEME] = theme.name
        p[EXPAND_STOPS] = expandStops
    }

    companion object {
        const val MAX_TITLE = 12

        /** 갱신 신호. 위젯을 다시 계산하게 하려면 이 값을 바꾼다 (설정 값은 아님). */
        val TICK = longPreferencesKey("widget_tick")
        private val SOURCE = stringPreferencesKey("widget_source")
        private val GROUP = longPreferencesKey("widget_group")
        private val PICKED = stringPreferencesKey("widget_picked")
        private val KIND = stringPreferencesKey("widget_kind")
        private val TITLE = stringPreferencesKey("widget_title")
        private val SHOW_TIME = booleanPreferencesKey("widget_show_time")
        private val SHOW_TITLE = booleanPreferencesKey("widget_show_title")

        /** 아래 점을 눌러 넘긴 횟수 (설정 값 아님). 설정을 바꾸면 0으로 */
        val PAGE = intPreferencesKey("widget_page")

        /** 새로고침 중 표시 (설정 값 아님) */
        val REFRESHING = booleanPreferencesKey("widget_refreshing")
        private val BG_OPACITY = intPreferencesKey("widget_bg_opacity")
        private val TEXT_TONE = stringPreferencesKey("widget_text_tone")
        private val MAX_ITEMS = intPreferencesKey("widget_max_items")
        private val THEME = stringPreferencesKey("widget_theme")
        private val EXPAND_STOPS = booleanPreferencesKey("widget_expand_stops")

        /** 이 위젯에 저장된 설정이 있는지 (새로 놓은 위젯이면 false) */
        fun isConfigured(p: Preferences): Boolean = p[SOURCE] != null

        /** 저장된 값이 깨졌거나 없으면 기본값으로 읽는다. */
        fun read(p: Preferences): WidgetConfig = WidgetConfig(
            source = p[SOURCE]?.let { runCatching { WidgetSource.valueOf(it) }.getOrNull() } ?: WidgetSource.ORDER,
            groupId = p[GROUP],
            picked = p[PICKED].orEmpty().split(",").mapNotNull { it.toLongOrNull() }.distinct().take(MAX_ROWS),
            kind = p[KIND]?.let { runCatching { WidgetKind.valueOf(it) }.getOrNull() } ?: WidgetKind.ALL,
            title = p[TITLE].orEmpty().take(MAX_TITLE),
            showTime = p[SHOW_TIME] ?: true,
            showTitle = p[SHOW_TITLE] ?: true,
            bgOpacity = (p[BG_OPACITY] ?: 100).coerceIn(0, 100),
            textTone = p[TEXT_TONE]?.let { runCatching { WidgetTextTone.valueOf(it) }.getOrNull() } ?: WidgetTextTone.AUTO,
            maxItems = (p[MAX_ITEMS] ?: 0).coerceIn(0, MAX_ROWS),
            theme = p[THEME]?.let { runCatching { WidgetTheme.valueOf(it) }.getOrNull() } ?: WidgetTheme.AUTO,
            expandStops = p[EXPAND_STOPS] ?: false,
        )

        /** 위젯 하나에 넣을 수 있는 최대 개수 (넘치면 위젯을 눌러 다음 화면으로 넘긴다) */
        const val MAX_ROWS = 10
    }
}
