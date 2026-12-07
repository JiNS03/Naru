package com.daejeontransit.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/*
 * 기기 위치. 위치는 휴대폰 안 계산(가까운 정류장, 길찾기 출발지)에만 쓰고 우리 서버로 보내지 않는다.
 *
 * 정확한 위치(ACCESS_FINE_LOCATION)를 허용하면 GPS·네트워크·통합 위치를 함께 받아 가장 정확한 값을 쓴다.
 * 대략적 위치만 허용하면 안드로이드가 일부러 수 km 단위로 흐린 위치를 준다 (실제와 다른 곳이 찍히는 원인).
 * 실내에서는 새 위치가 15초 넘게 걸리기도 해서(실측), 화면은 남아 있는 위치로 먼저 그리고 새 위치로 고친다.
 */

/** 권한 요청에 쓸 목록. 안드로이드 12부터 사용자가 '정확한 위치'와 '대략적 위치' 중에 고른다. */
val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** 위치 권한이 하나라도 있는지 (대략적이든 정확하든) */
fun hasCoarseLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        hasFineLocation(context)

fun hasFineLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** 최근에 받은 정확한 위치면 기다리지 않고 그대로 써도 된다. */
const val FRESH_AGE_MS = 2 * 60_000L
const val GOOD_ACCURACY_M = 30f
const val USABLE_ACCURACY_M = 150f

fun Location.ageMs(): Long = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000

/** 그대로 믿어도 될 만큼 최근이고 정확한 위치인지 */
fun Location.isTrustworthy(): Boolean = ageMs() <= FRESH_AGE_MS && hasAccuracy() && accuracy <= USABLE_ACCURACY_M

/** 휴대폰에 남아 있는 가장 최근 위치. 기다리지 않고 바로 돌려준다 (오래됐을 수 있음). */
@SuppressLint("MissingPermission")
fun lastKnownLocation(context: Context): Location? {
    if (!hasCoarseLocation(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return lm.getProviders(true).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .minByOrNull { it.ageMs() }
}

/**
 * 새 위치. 쓸 수 있는 위치 공급원을 모두 켜서, 오차 [GOOD_ACCURACY_M] 안의 위치가 오면 바로 돌려주고
 * 아니면 [timeoutMs] 동안 받은 것 중 가장 정확한 위치를 돌려준다. 하나도 못 받으면 null.
 */
@SuppressLint("MissingPermission")
suspend fun freshLocation(context: Context, timeoutMs: Long): Location? {
    if (!hasCoarseLocation(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    if (!LocationManagerCompat.isLocationEnabled(lm)) return null
    val enabled = lm.getProviders(true)
    val fine = hasFineLocation(context)
    val providers = listOfNotNull(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
        if (fine) LocationManager.GPS_PROVIDER else null,
        LocationManager.NETWORK_PROVIDER,
    ).filter { it in enabled }
    if (providers.isEmpty()) return null

    var best: Location? = null
    val listeners = mutableListOf<LocationListenerCompat>()
    val executor = ContextCompat.getMainExecutor(context)
    val request = LocationRequestCompat.Builder(1_000L)
        .setQuality(if (fine) LocationRequestCompat.QUALITY_HIGH_ACCURACY else LocationRequestCompat.QUALITY_BALANCED_POWER_ACCURACY)
        .setMinUpdateIntervalMillis(500L)
        .build()
    try {
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Unit> { cont ->
                fun offer(loc: Location) {
                    val b = best
                    if (b == null || (loc.hasAccuracy() && (!b.hasAccuracy() || loc.accuracy < b.accuracy))) best = loc
                    if (loc.hasAccuracy() && loc.accuracy <= GOOD_ACCURACY_M && cont.isActive) cont.resume(Unit)
                }
                for (p in providers) {
                    val listener = LocationListenerCompat { offer(it) }
                    try {
                        LocationManagerCompat.requestLocationUpdates(lm, p, request, executor, listener)
                        listeners += listener
                    } catch (e: SecurityException) {
                        // 그 공급원은 권한이 없어 건너뛴다.
                    } catch (e: IllegalArgumentException) {
                        // 기기에 없는 공급원
                    }
                }
                if (listeners.isEmpty() && cont.isActive) cont.resume(Unit)
            }
        }
    } finally {
        listeners.forEach { runCatching { LocationManagerCompat.removeUpdates(lm, it) } }
    }
    return best
}
