package com.daejeontransit.app.widget

import android.os.Build
import android.app.ActivityManager
import kotlinx.coroutines.flow.first
import com.daejeontransit.app.data.fav.FavGroup
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Slider
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.daejeontransit.app.data.ThemeMode
import com.daejeontransit.app.data.fav.Favorite
import com.daejeontransit.app.data.fav.FavoriteType
import com.daejeontransit.app.transitApp
import com.daejeontransit.app.ui.components.BadgeKind
import com.daejeontransit.app.ui.components.KindBadge
import com.daejeontransit.app.ui.components.Segmented
import com.daejeontransit.app.ui.theme.TransitColors
import com.daejeontransit.app.ui.theme.TransitTheme
import kotlinx.coroutines.launch

/**
 * 위젯 설정 화면. 홈 화면에 위젯을 놓을 때, 위젯을 길게 눌러 '설정'을 고를 때, 앱 설정 탭에서 열린다.
 * 위젯마다 무엇을 띄울지 따로 저장한다.
 */
class WidgetConfigActivity : ComponentActivity() {
    companion object {
        /** 앱 설정 탭에서 열었는지 (닫을 때 앱으로 돌아갈지, 홈으로 돌아갈지) */
        const val EXTRA_FROM_APP = "from_app"

        /** 지금 떠 있는 설정 화면. 나루 앱을 열거나 설정을 다시 열면 이전 것을 닫는다. */
        private var current: java.lang.ref.WeakReference<WidgetConfigActivity>? = null

        /** 떠 있는 위젯 설정 화면을 닫는다 (나루 앱 화면이 열릴 때) */
        fun closeOpen() {
            current?.get()?.takeIf { !it.isFinishing }?.finish()
            current = null
        }
    }

    private val fromApp: Boolean get() = intent?.getBooleanExtra(EXTRA_FROM_APP, false) == true

    /** 닫기: 홈 화면에서 열었으면 앱을 뒤로 보내 홈으로, 앱에서 열었으면 앱으로 */
    private fun close() {
        when {
            fromApp -> finish()
            isTaskRoot -> finishAndRemoveTask()
            // 나루 앱 화면 위에 열렸으면(같은 작업) 앱 화면이 튀어나오지 않게 작업을 뒤로 보낸다.
            inOwnAppTask() -> {
                moveTaskToBack(true)
                finish()
            }
            // 위젯을 놓을 때는 홈 화면(런처)의 작업 안에서 열린다. 남의 작업을 뒤로 보내면
            // 런처가 '설정 완료' 결과를 못 받아 위젯이 생기지 않았다. 그냥 닫으면 홈으로 돌아간다.
            else -> finish()
        }
    }

    /** 지금 작업이 나루 앱의 작업인지 (런처 같은 다른 앱의 작업이면 false) */
    private fun inOwnAppTask(): Boolean = runCatching {
        val am = getSystemService(ActivityManager::class.java)
        am.appTasks.any { t ->
            val info = t.taskInfo ?: return@any false
            @Suppress("DEPRECATION")
            val id = if (Build.VERSION.SDK_INT >= 29) info.taskId else info.persistentId
            id == taskId
        }
    }.getOrDefault(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // 기본값은 '취소': 설정하지 않고 나가면 런처가 새 위젯을 놓지 않는다.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        // 다른 앱이 이 화면을 열어 남의 위젯 번호를 넘기지 못하게, 우리 위젯인지 확인한다.
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || info?.provider?.packageName != packageName) {
            finish()
            return
        }
        removeOtherConfigTasks()
        // 설정 화면은 하나만: 이미 떠 있던 것은 닫는다.
        current?.get()?.takeIf { it !== this && !it.isFinishing }?.finish()
        current = java.lang.ref.WeakReference(this)
        // 홈 화면에서 연 설정은 뒤로 가기 때 앱 화면이 아니라 홈으로 돌아간다.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        })
        enableEdgeToEdge()
        // 화면을 그리기 전에 지금 설정·즐겨찾기·테마를 한 번에 읽는다.
        // 예전에는 빈 화면을 먼저 그리고 설정을 불러와 바뀌면서 들어갈 때 화면이 덜컥거렸다.
        lifecycleScope.launch {
            val app = transitApp
            val glanceId = runCatching { GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId) }.getOrNull()
            val prefs = glanceId?.let { runCatching { getAppWidgetState(this@WidgetConfigActivity, PreferencesGlanceStateDefinition, it) }.getOrNull() }
            // 새 위젯이면 '다음 화면 위젯 추가'로 넘겨 둔 설정부터 (없으면 기본값)
            val initial = when {
                prefs != null && WidgetConfig.isConfigured(prefs) -> WidgetConfig.read(prefs)
                else -> WidgetPending.take(this@WidgetConfigActivity) ?: prefs?.let { WidgetConfig.read(it) } ?: WidgetConfig()
            }
            val favorites = app.favorites.all()
            val groups = app.favorites.allGroups()
            val theme = app.settings.themeMode.first()
            show(widgetId, initial, favorites, groups, theme)
        }
    }

    private fun show(widgetId: Int, initial: WidgetConfig, favorites: List<Favorite>, groups: List<FavGroup>, theme: ThemeMode) {
        setContent {
            val mode by transitApp.settings.themeMode.collectAsState(initial = theme)
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            TransitTheme(dark = dark) {
                // 글자 기본색을 테마에 맞춘다 (없으면 어두운 모드에서 제목이 검게 나온다).
                Surface(color = TransitColors.Background, contentColor = TransitColors.Ink) {
                    WidgetConfigScreen(
                        initial, favorites, groups, widgetSize(widgetId),
                        onDone = { save(widgetId, it) },
                        onAddNext = { cur, next -> addNextScreen(widgetId, cur, next) },
                    )
                }
            }
        }
    }

    /**
     * 위젯 설정을 여러 번 열면 최근 앱 목록에 설정 화면이 쌓였다 (빈 taskAffinity 는 매번 새 작업).
     * 이 앱의 다른 위젯 설정 작업을 지워 하나만 남긴다. 자기 앱의 작업만 다룰 수 있다(appTasks).
     */
    private fun removeOtherConfigTasks() {
        runCatching {
            val am = getSystemService(ActivityManager::class.java)
            am.appTasks.forEach { t ->
                val info = runCatching { t.taskInfo }.getOrNull() ?: return@forEach
                @Suppress("DEPRECATION")
                val id = if (Build.VERSION.SDK_INT >= 29) info.taskId else info.persistentId
                if (id != taskId && info.baseActivity?.className == WidgetConfigActivity::class.java.name) t.finishAndRemoveTask()
            }
        }
    }

    /** 지금 위젯 크기(dp, 세로 화면 기준: 최소 폭 x 최대 높이). 모르면 null */
    private fun widgetSize(widgetId: Int): Pair<Float, Float>? = runCatching {
        val o = AppWidgetManager.getInstance(this).getAppWidgetOptions(widgetId)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        if (w <= 0 || h <= 0) null else w.toFloat() to h.toFloat()
    }.getOrNull()

    /**
     * 이 위젯을 [current] 로 저장하고, 다음 화면([next]) 설정을 잠깐(5분) 맡겨 둔다.
     * 사용자가 이 위젯을 길게 눌러 '위젯 스택 만들기' → 나루를 고르면 같은 크기의 새 위젯이 겹쳐지고, 새 위젯 설정 화면이
     * 맡겨 둔 설정으로 채워져 열린다 (적용만 누르면 된다). 위젯 목록에서 따로 놓아도 같다.
     * (예전엔 '홈 화면에 추가' 요청을 썼는데 늘 2x2로 놓여서 크기가 다른 위젯과는 스택이 되지 않았다.)
     */
    private fun addNextScreen(widgetId: Int, current: WidgetConfig, next: WidgetConfig) {
        WidgetPending.put(this, next)
        android.widget.Toast.makeText(
            this,
            "이 위젯을 길게 눌러 '위젯 스택 만들기' → 나루를 고르면 ${next.screen}번째 화면이 들어가요",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        save(widgetId, current)
    }

    private fun save(widgetId: Int, config: WidgetConfig) {
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
            // 설정과 갱신 신호를 함께 저장해야 떠 있는 위젯도 바로 새 설정으로 다시 계산한다.
            updateAppWidgetState(this@WidgetConfigActivity, glanceId) {
                config.write(it)
                it[WidgetConfig.PAGE] = 0
                it[WidgetConfig.TICK] = System.currentTimeMillis()
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            // 화면은 바로 닫고, 위젯은 앱 범위에서 다시 그린다 (버스 정보를 받는 동안 기다리지 않게).
            val app = applicationContext
            WidgetUpdater.background.launch { TransitWidget().update(app, glanceId) }
            // 따로 연 설정 작업이면 최근 앱 목록에서도 지운다. 앱 안(설정 탭)에서 열었으면 앱으로 돌아간다.
            close()
        }
    }
}
