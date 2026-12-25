package com.daejeontransit.app.data.bus

import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 버스 정보를 못 받았을 때 화면에 쓸 문구. 예전에는 예외 문구("timeout")가 영어로 그대로 보였다.
 * 앱에서 만든 안내(정류장 번호 형식, 프록시 미설정)는 이미 한국어라 그대로 쓴다.
 */
fun busErrorText(e: Throwable?): String = when (e) {
    null -> "연결할 수 없어요"
    is SocketTimeoutException -> "응답이 늦어요. 잠시 뒤 다시 눌러 주세요."
    is UnknownHostException -> "인터넷 연결을 확인해 주세요."
    is HttpException -> if (e.code() == 503 && isQuotaExceeded(e)) {
        "오늘 버스 정보 조회가 많아 잠시 쉬고 있어요. 10분쯤 뒤 다시 확인해 주세요."
    } else when (e.code()) {
        401 -> "앱 인증이 맞지 않아요. 앱을 최신으로 업데이트해 주세요."
        429 -> "요청이 많아요. 잠시 뒤 다시 눌러 주세요."
        502, 503, 504 -> "버스 정보 서버가 응답하지 않아요. 잠시 뒤 다시 눌러 주세요."
        else -> "버스 정보를 받지 못했어요 (${e.code()})"
    }
    is IOException -> "인터넷 연결을 확인해 주세요."
    is IllegalArgumentException, is IllegalStateException -> e.message ?: "버스 정보를 받지 못했어요"
    else -> "버스 정보를 받지 못했어요"
}

/** 프록시가 원본(공공데이터) 하루 한도 초과로 쉬는 중이라는 답(503 quota_exceeded)인지. 본문은 엿보기만 한다. */
private fun isQuotaExceeded(e: HttpException): Boolean =
    runCatching { e.response()?.errorBody()?.source()?.peek()?.readUtf8()?.contains("quota_exceeded") == true }
        .getOrDefault(false)
