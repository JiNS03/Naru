package com.daejeontransit.app.data

import android.content.Context
import android.os.Build
import com.daejeontransit.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * GitHub 릴리스에 새 버전이 있는지 하루에 한 번 확인한다.
 * 가장 최근 릴리스 주소가 어디로 넘겨지는지(…/releases/tag/v1.2.3)만 보고 버전 번호를 읽는다.
 * 앱이 파일을 직접 받거나 설치하지 않는다. 받기는 정해진 주소([DOWNLOAD_URL])를 브라우저로 연다.
 */
class UpdateChecker(private val context: Context, private val settings: Settings) {
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    /** 플레이스토어로 설치한 앱은 스토어가 업데이트하므로 확인하지 않는다. */
    val supported: Boolean by lazy { installer() != "com.android.vending" }

    /** 지금 앱보다 새 버전 번호. 없으면 null */
    val available: Flow<String?> = settings.latestVersion.map { v -> v?.takeIf { supported && isNewerVersion(it, BuildConfig.VERSION_NAME) } }

    /** 즐겨찾기 화면에 알릴 새 버전. 알림을 껐거나 이 버전을 이미 닫았으면 null */
    val notice: Flow<String?> = combine(available, settings.dismissedVersion, settings.updateNoticeEnabled) { v, dismissed, on ->
        v?.takeIf { on && it != dismissed }
    }

    /** 앱을 열 때 부른다. 켜져 있고 마지막 확인에서 하루가 지났을 때만 묻는다. */
    suspend fun checkDaily() {
        if (supported && settings.updateCheckDue(System.currentTimeMillis())) check()
    }

    /** 바로 확인한다. 받지 못하면 false (저장하지 않으므로 다음에 다시 묻는다) */
    suspend fun check(): Boolean = withContext(Dispatchers.IO) {
        val version = runCatching {
            client.newCall(Request.Builder().url(LATEST_URL).head().build()).execute().use { parseReleaseVersion(it.header("Location")) }
        }.getOrNull() ?: return@withContext false
        settings.setLatestVersion(version, System.currentTimeMillis())
        true
    }

    private fun installer(): String? = runCatching {
        if (Build.VERSION.SDK_INT >= 30) context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(context.packageName)
    }.getOrNull()

    companion object {
        private const val RELEASES = "https://github.com/JiNS03/Naru/releases"
        private const val LATEST_URL = "$RELEASES/latest"
        const val DOWNLOAD_URL = "$RELEASES/latest/download/naru.apk"
    }
}

private val RELEASE_TAG = Regex("""^https://github\.com/JiNS03/Naru/releases/tag/v(\d{1,4}\.\d{1,4}\.\d{1,4})$""")

/** 릴리스 주소에서 버전 번호만. 정해진 모양이 아니면 null */
internal fun parseReleaseVersion(location: String?): String? = location?.let { RELEASE_TAG.matchEntire(it)?.groupValues?.get(1) }

/** [latest] 가 [current] 보다 높은 버전인지 (1.0.9 < 1.0.18). 숫자로 읽을 수 없으면 false */
internal fun isNewerVersion(latest: String, current: String): Boolean {
    fun parts(v: String): List<Int>? = v.split('.').map { it.toIntOrNull() ?: return null }
    val a = parts(latest) ?: return false
    val b = parts(current) ?: return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
        if (d != 0) return d > 0
    }
    return false
}
