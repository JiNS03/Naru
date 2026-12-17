package com.daejeontransit.app.data

import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * 문제 보내기 (순수 계산 부분, 단위 테스트 있음).
 *
 * 사용자가 설정 > 문제 보내기에서 겪은 일을 적고 '보내기'를 누를 때만, 휴대폰 공유 창(카카오톡·메일 등)을 연다.
 * 앱이 직접 보내는 것은 없다. 앱이 멈춘 기록은 플레이스토어 출시 뒤 Play Console(Android vitals)이 모아 주므로
 * 앱 안에서 따로 남기지 않는다.
 * 담는 것: 사용자가 적은 글, 앱 버전, 휴대폰 제조사·모델, 안드로이드 버전.
 * 담지 않는 것: 위치, 즐겨찾기, 검색 기록, 기기 고유 번호. 적은 글에 들어간 좌표·주소 뒤 값·전화번호·메일 주소는
 * [sanitize] 로 가린다 (모르고 붙여 넣은 경우).
 */
object ProblemReport {
    const val MAX_NOTE = 500

    data class AppInfo(val versionName: String, val versionCode: Int, val sdk: Int, val device: String)

    private val COORD = Regex("""-?\d{1,3}\.\d{4,}""")
    private val QUERY = Regex("""(https?://[^\s?#]+)\?[^\s#]*""")
    private val PHONE = Regex("""\b01[016789][- ]?\d{3,4}[- ]?\d{4}\b""")
    private val EMAIL = Regex("""[\w.+-]+@[\w-]+(\.[\w-]+)+""")
    private val TOKEN = Regex("""(?i)(token|key|authorization)[=:]\s*\S+""")

    /** 글에서 개인 정보로 보일 수 있는 것을 가린다 */
    fun sanitize(text: String): String = text
        .replace(QUERY, "$1?…")
        .replace(TOKEN) { "${it.groupValues[1]}=…" }
        .replace(EMAIL, "(메일 주소)")
        .replace(PHONE, "(전화번호)")
        .replace(COORD, "(좌표)")

    /** 공유 창으로 보낼 글 */
    fun reportText(note: String, info: AppInfo): String = buildString {
        appendLine("[나루 문제 보고]")
        val n = sanitize(note.trim().take(MAX_NOTE))
        appendLine(if (n.isBlank()) "(적은 내용 없음)" else n)
        appendLine()
        appendLine("앱 버전: ${info.versionName} (${info.versionCode})")
        appendLine("휴대폰: ${info.device} · 안드로이드 API ${info.sdk}")
    }.trimEnd()

    fun appInfo(context: Context): AppInfo {
        val pi = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) pi?.longVersionCode?.toInt() ?: 0 else pi?.versionCode ?: 0
        return AppInfo(pi?.versionName ?: "?", code, Build.VERSION.SDK_INT, "${Build.MANUFACTURER} ${Build.MODEL}")
    }

    /** 휴대폰 공유 창을 연다 (받는 사람·앱은 사용자가 고른다) */
    fun share(context: Context, text: String, info: AppInfo) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "나루 문제 보고 (${info.versionName})")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "문제 보내기").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
