package com.daejeontransit.app.data

import android.content.Context
import android.content.Intent
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 문제 보내기 (순수 계산 부분, 단위 테스트 있음).
 *
 * 원칙: 앱은 오류를 **자동으로 보내지 않는다.** 멈춘 기록은 이 휴대폰에만 두고, 사용자가 '보내기'를 누를 때만
 * 휴대폰의 공유 창(카카오톡·메일 등)을 연다. 보낼 글은 사용자가 공유 창에서 그대로 보고 고를 수 있다.
 * 담는 것: 사용자가 적은 글, 앱 버전, 휴대폰 제조사·모델, 안드로이드 버전, (있으면) 마지막 멈춤 기록.
 * 담지 않는 것: 위치, 즐겨찾기, 검색 기록, 기기 고유 번호. 오류 글에 섞여 들어올 수 있는 좌표·주소 뒤 값·
 * 전화번호·메일 주소는 [sanitize] 로 가린다.
 */
object ProblemReport {
    /** 멈춤 기록 길이 상한 (공유 글이 너무 길지 않게) */
    const val MAX_TRACE = 6000
    const val MAX_NOTE = 500

    data class AppInfo(val versionName: String, val versionCode: Int, val sdk: Int, val device: String)

    private val COORD = Regex("""-?\d{1,3}\.\d{4,}""")
    private val QUERY = Regex("""(https?://[^\s?#]+)\?[^\s#]*""")
    private val PHONE = Regex("""\b01[016789][- ]?\d{3,4}[- ]?\d{4}\b""")
    private val EMAIL = Regex("""[\w.+-]+@[\w-]+(\.[\w-]+)+""")
    private val TOKEN = Regex("""(?i)(token|key|authorization)[=:]\s*\S+""")

    /** 오류 글에서 개인 정보로 보일 수 있는 것을 가린다 */
    fun sanitize(text: String): String = text
        .replace(QUERY, "$1?…")
        .replace(TOKEN) { "${it.groupValues[1]}=…" }
        .replace(EMAIL, "(메일 주소)")
        .replace(PHONE, "(전화번호)")
        .replace(COORD, "(좌표)")

    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** 멈춘 순간 기록할 글 (예외 종류·위치). 너무 길면 자른다. */
    fun crashText(error: Throwable, threadName: String, info: AppInfo, at: LocalDateTime): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val body = sanitize(trace).let { if (it.length > MAX_TRACE) it.take(MAX_TRACE) + "\n…(뒷부분 생략)" else it }
        return buildString {
            appendLine("멈춘 시각: ${at.format(TIME)}")
            appendLine("앱: ${info.versionName} (${info.versionCode})")
            appendLine("스레드: ${sanitize(threadName)}")
            append(body.trimEnd())
        }
    }

    /** 공유 창으로 보낼 글 */
    fun reportText(note: String, info: AppInfo, lastCrash: String?): String = buildString {
        appendLine("[나루 문제 보고]")
        val n = sanitize(note.trim().take(MAX_NOTE))
        appendLine(if (n.isBlank()) "(적은 내용 없음)" else n)
        appendLine()
        appendLine("앱 버전: ${info.versionName} (${info.versionCode})")
        appendLine("휴대폰: ${info.device} · 안드로이드 API ${info.sdk}")
        if (lastCrash != null) {
            appendLine()
            appendLine("--- 마지막 멈춤 기록 ---")
            append(lastCrash.trimEnd())
        }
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

/**
 * 마지막 멈춤 기록을 앱 내부 폴더에 한 개만 둔다 (백업·기기 이전에서 빠지는 곳). 보내거나 '괜찮아요'를 누르면 지운다.
 */
class CrashStore(context: Context) {
    private val file = File(context.filesDir, "problem/last_crash.txt")

    fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } }.getOrNull()

    fun clear() {
        runCatching { file.delete() }
    }

    /** 앱이 멈추면 기록만 남기고 원래 처리(멈춤 창)로 넘긴다. 기록 실패는 무시한다. */
    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val info = runCatching { ProblemReport.appInfo(context) }.getOrNull()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(ProblemReport.crashText(error, thread.name, info ?: ProblemReport.AppInfo("?", 0, Build.VERSION.SDK_INT, "?"), LocalDateTime.now()))
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
