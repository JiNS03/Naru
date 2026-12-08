package com.daejeontransit.app.widget

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
    }

    companion object {
        const val MAX_TITLE = 12
        private val SOURCE = stringPreferencesKey("widget_source")
        private val GROUP = longPreferencesKey("widget_group")
        private val PICKED = stringPreferencesKey("widget_picked")
        private val KIND = stringPreferencesKey("widget_kind")
        private val TITLE = stringPreferencesKey("widget_title")
        private val SHOW_TIME = booleanPreferencesKey("widget_show_time")

        /** 저장된 값이 깨졌거나 없으면 기본값으로 읽는다. */
        fun read(p: Preferences): WidgetConfig = WidgetConfig(
            source = p[SOURCE]?.let { runCatching { WidgetSource.valueOf(it) }.getOrNull() } ?: WidgetSource.ORDER,
            groupId = p[GROUP],
            picked = p[PICKED].orEmpty().split(",").mapNotNull { it.toLongOrNull() }.distinct().take(MAX_ROWS),
            kind = p[KIND]?.let { runCatching { WidgetKind.valueOf(it) }.getOrNull() } ?: WidgetKind.ALL,
            title = p[TITLE].orEmpty().take(MAX_TITLE),
            showTime = p[SHOW_TIME] ?: true,
        )

        /** 위젯 한 개에 보이는 최대 줄 수 (가장 큰 크기 기준) */
        const val MAX_ROWS = 6
    }
}
