package com.daejeontransit.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.daejeontransit.app.MainActivity
import com.daejeontransit.app.ui.theme.DarkTransitPalette
import com.daejeontransit.app.ui.theme.LightTransitPalette

// 앱 테마(TransitPalette)와 같은 값. 시스템 다크 모드를 따른다.
private val Ink = ColorProvider(day = LightTransitPalette.ink, night = DarkTransitPalette.ink)
private val Sub = ColorProvider(day = LightTransitPalette.subInk, night = DarkTransitPalette.subInk)
private val Urgent = ColorProvider(day = LightTransitPalette.urgent, night = DarkTransitPalette.urgent)
private val Bg = ColorProvider(day = LightTransitPalette.surface, night = DarkTransitPalette.surface)

class TransitWidget : GlanceAppWidget() {
    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = WidgetData.load(context)
        WidgetUpdater.scheduleTick(context, state.nextChange)
        provideContent { WidgetContent(context, state) }
    }
}

@Composable
private fun WidgetContent(context: Context, state: WidgetState) {
    val small = LocalSize.current.width < 200.dp
    Column(
        GlanceModifier.fillMaxSize().background(Bg).cornerRadius(22.dp).padding(14.dp)
            .clickable(actionRunCallback<RefreshAction>()),
    ) {
        Row(GlanceModifier.fillMaxWidth()) {
            Text(state.header, style = TextStyle(color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.defaultWeight())
            if (!small) Text(state.updatedAt, style = TextStyle(color = Sub, fontSize = 12.sp))
        }
        if (state.rows.isEmpty()) {
            Spacer(GlanceModifier.height(8.dp))
            Text("앱에서 즐겨찾기를 추가하세요", style = TextStyle(color = Sub, fontSize = 13.sp))
            return@Column
        }
        if (small) {
            SmallRow(context, state.rows.first())
        } else {
            state.rows.forEach { row ->
                Spacer(GlanceModifier.height(8.dp))
                MediumRow(context, row)
            }
        }
    }
}

private fun openIntent(context: Context, row: WidgetRow): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        row.station?.let { putExtra(MainActivity.EXTRA_STATION, it) }
        row.direction?.let { putExtra(MainActivity.EXTRA_DIRECTION, it) }
        row.stopId?.let { putExtra(MainActivity.EXTRA_STOP_ID, it) }
    }

@Composable
private fun SmallRow(context: Context, row: WidgetRow) {
    Column(GlanceModifier.fillMaxSize().clickable(actionStartActivity(openIntent(context, row)))) {
        Text(row.title, style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(row.subtitle, style = TextStyle(color = Sub, fontSize = 12.sp), maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(row.big, style = TextStyle(color = if (row.urgent) Urgent else Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold))
        Text(row.small, style = TextStyle(color = Sub, fontSize = 12.sp), maxLines = 1)
    }
}

@Composable
private fun MediumRow(context: Context, row: WidgetRow) {
    Row(
        GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openIntent(context, row))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight()) {
            Text(row.title, style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Text(row.subtitle, style = TextStyle(color = Sub, fontSize = 12.sp), maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(row.big, style = TextStyle(color = if (row.urgent) Urgent else Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            Text(row.small, style = TextStyle(color = Sub, fontSize = 11.sp), maxLines = 1)
        }
    }
}

/** 위젯 빈 곳을 누르면 즉시 새로고침(버스 실시간 포함). */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TransitWidget().update(context, glanceId)
    }
}

class TransitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TransitWidget()
}
