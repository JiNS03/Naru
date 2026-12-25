/**
 * 대전 버스 도착정보 프록시 (Cloudflare Worker)
 *
 * 왜 필요한가
 * - 공공데이터 인증키를 앱에 넣으면 APK를 풀어서 누구나 꺼낼 수 있다. 키는 여기(서버 비밀 값)에만 둔다.
 * - 원본 XML을 앱이 쓰기 쉬운 작은 JSON으로 바꾼다.
 * - 같은 정류장 요청은 30초 동안 캐시해서 호출 한도(개발계정 하루 10,000건)를 아낀다.
 *
 * - 원본이 실패하거나 하루 한도가 차면 10분 안의 마지막 응답을 stale 표시와 함께 준다.
 *
 * 열어 둔 경로 (모두 GET, 앱 토큰 확인, IP당 호출 제한, 짧은 캐시)
 * - /arrivals?stopId=...   정류장 도착 예정
 *     stopId 5자리: 정류장 표지판 번호(ARS) → getArrInfoByUid
 *     stopId 7자리: 버스정보시스템 정류소ID(BUS_NODE_ID) → getArrInfoByStopID
 * - /routes/{노선ID 8자리}/buses   노선 위 운행 중인 버스 위치 → getBusPosByRtid
 * - /places?q=...   길찾기 도착지용 장소 이름 검색 → 카카오 로컬 키워드 검색 (대전 범위만)
 *     검색어는 한글·영문·숫자·공백과 몇몇 기호만, 30자까지. 그 밖은 400 으로 거절한다.
 *     결과는 이름·주소·분류·좌표만 남기고 길이를 자른다. 카카오 키(KAKAO_REST_KEY)가 없으면 503.
 *
 * 노선 목록과 노선별 정류장 순서는 거의 바뀌지 않아 앱에 내장한다 (tools/bus_network_to_json.py).
 *
 * 원본: 공공데이터포털 15157920 도착정보, 15157895 정류소정보, 15157881 버스 위치정보.
 * 응답 형태와 필드 뜻은 포털 상세 페이지의 명세(2026-12-05 확인)와 실제 응답(proxy/test/fixtures)을 따른다.
 */

const STOP_ID = /^(\d{5}|\d{7})$/;
const ROUTE_PATH = /^\/routes\/(\d{8})\/buses$/;
const CACHE_SECONDS = 30;
const BUS_CACHE_SECONDS = 15; // 버스 위치는 더 자주 바뀐다
const NAME_CACHE_SECONDS = 24 * 60 * 60; // 정류장 이름은 거의 안 바뀐다
const PLACE_CACHE_SECONDS = 24 * 60 * 60; // 장소 검색 결과
/** 장소 검색어: 한글(자모 포함)·영문·숫자·공백과 . · - ( ) & ' 만, 1~30자. 꺾쇠·따옴표·백슬래시·제어 문자는 받지 않는다. */
export const PLACE_QUERY = /^[가-힣ㄱ-ㅎㅏ-ㅣA-Za-z0-9 .·\-()&']{1,30}$/;
/** 대전광역시를 감싸는 사각형 (경도·위도). 검색 범위이자 결과 검증용. */
export const DAEJEON_RECT = { minLng: 127.24, minLat: 36.18, maxLng: 127.56, maxLat: 36.5 };
const PLACE_MAX = 15;
// 원본(공공데이터) 서버가 특정 정류장에서 응답하지 않고 멈출 때가 있다. 이만큼 기다리면 끊고 504 를 준다.
export const UPSTREAM_TIMEOUT_MS = 6000;
/**
 * IP당 분당 호출 수. Cloudflare 호출 제한 기능(wrangler.toml 의 [[ratelimits]], 바인딩 RATE_LIMITER·PLACE_LIMITER)이
 * 있으면 그것을 쓰고(같은 위치의 모든 서버 조각이 함께 센다), 없으면(로컬 테스트 등) 이 격리 안에서만 센다.
 */
const RATE_LIMIT = { windowMs: 60_000, max: 60 };
const PLACE_RATE_LIMIT = { windowMs: 60_000, max: 20 }; // 장소 검색은 카카오 한도를 쓰니 더 적게
const hits = new Map();
const placeHits = new Map();
/** 원본이 실패하면 이 시간 안에 받아 둔 마지막 응답을 'stale' 표시와 함께 준다 (받은 시각 fetchedAt 은 그대로). */
export const STALE_SECONDS = 10 * 60;
/** 원본 하루 한도가 다 찼다는 답을 받으면 이 시간 동안 원본을 부르지 않는다 (한도 초과 상태에서 계속 두드리지 않게). */
export const COOLDOWN_SECONDS = 10 * 60;

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
    const routeMatch = ROUTE_PATH.exec(url.pathname);
    if (url.pathname !== "/arrivals" && url.pathname !== "/places" && !routeMatch) return json({ error: "not_found" }, 404);

    if (!tokenOk(request.headers.get("X-App-Token"), env)) return json({ error: "unauthorized" }, 401);

    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    const isPlace = url.pathname === "/places";
    const ok = isPlace
      ? await rateOk(env.PLACE_LIMITER, ip, placeHits, PLACE_RATE_LIMIT)
      : await rateOk(env.RATE_LIMITER, ip, hits, RATE_LIMIT);
    if (!ok) return json({ error: "rate_limited" }, 429, { "Retry-After": "60" });

    const cache = caches.default;

    if (isPlace) {
      const q = normalizePlaceQuery(url.searchParams.get("q"));
      if (!q) return json({ error: "invalid_query" }, 400);
      if (!String(env.KAKAO_REST_KEY ?? "").trim()) return json({ error: "places_unavailable" }, 503);
      return serve({ cache, ctx, key: `places/${encodeURIComponent(q)}`, ttl: PLACE_CACHE_SECONDS, upstream: "kakao", load: () => fetchPlaces(env, q) });
    }

    if (routeMatch) {
      const routeId = routeMatch[1];
      return serve({ cache, ctx, key: `routes/${routeId}/buses`, ttl: BUS_CACHE_SECONDS, upstream: "bus", load: () => fetchBusPositions(env, routeId) });
    }

    const stopId = url.searchParams.get("stopId") || "";
    if (!STOP_ID.test(stopId)) return json({ error: "invalid_stop_id" }, 400);

    // 캐시 키에는 토큰이나 다른 파라미터를 넣지 않는다.
    return serve({
      cache, ctx, key: `arrivals/${stopId}`, ttl: CACHE_SECONDS, upstream: "bus",
      load: async () => {
        const body = await fetchArrivals(env, stopId);
        // 도착 예정 버스가 없으면 응답에 정류장 이름이 없어서 정류소정보로 채운다.
        if (!body.stopName) body.stopName = await cachedStopName(env, stopId, cache, ctx);
        return body;
      },
    });
  },
};

/**
 * 캐시 → 원본 순서로 답한다.
 * - 짧은 캐시(ttl)에 있으면 그대로. 사용자가 많아도 같은 정류장은 ttl 동안 원본을 한 번만 부른다.
 * - 원본 한도 초과로 쉬는 중이면 원본을 부르지 않는다.
 * - 원본이 실패하면 [STALE_SECONDS] 안의 마지막 응답을 stale: true 로 준다. 없으면 오류 코드만.
 *   fetchedAt(원본을 받은 시각)은 바꾸지 않아서, 앱은 지난 시간만큼 남은 시간을 줄이고 '몇 분 전 정보'로 보여 준다.
 */
export async function serve({ cache, ctx, key, ttl, upstream, load }) {
  const freshKey = cacheRequest(key);
  const staleKey = cacheRequest(`stale/${key}`);
  const coolKey = cacheRequest(`cooldown/${upstream}`);
  const hit = await cache.match(freshKey);
  if (hit) return hit;

  if (await cache.match(coolKey)) return (await staleResponse(cache, staleKey)) ?? quotaExceeded();

  let body;
  try {
    body = await load();
  } catch (e) {
    const quota = isQuotaError(e);
    if (quota) ctx.waitUntil(cache.put(coolKey, json({ cooldown: true }, 200, { "Cache-Control": `public, max-age=${COOLDOWN_SECONDS}` })));
    // 원본 오류 문구는 내부 정보라 앱에 넘기지 않는다
    return (await staleResponse(cache, staleKey)) ?? (quota ? quotaExceeded() : upstreamError(e));
  }
  const res = json(body, 200, { "Cache-Control": `public, max-age=${ttl}` });
  const stale = json(body, 200, { "Cache-Control": `public, max-age=${Math.max(ttl, STALE_SECONDS)}` });
  ctx.waitUntil(Promise.all([cache.put(freshKey, res.clone()), cache.put(staleKey, stale)]));
  return res;
}

function cacheRequest(key) {
  return new Request(`https://cache.local/${key}`);
}

async function staleResponse(cache, staleKey) {
  const hit = await cache.match(staleKey);
  if (!hit) return null;
  try {
    const body = await hit.json();
    return json({ ...body, stale: true }, 200, { "Cache-Control": "no-store" });
  } catch {
    return null;
  }
}

function quotaExceeded() {
  return json({ error: "quota_exceeded" }, 503, { "Retry-After": String(COOLDOWN_SECONDS) });
}

/** 공공데이터포털 하루 한도 초과(LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR, 코드 22) 또는 원본 HTTP 429 */
export function isQuotaError(e) {
  return /LIMITED_NUMBER_OF_SERVICE_REQUESTS|upstream HTTP 429/.test(String(e?.message ?? ""));
}

/**
 * 앱 토큰 확인. APP_TOKEN 과, 토큰을 바꾸는 동안만 넣는 APP_TOKEN_NEXT 둘 다 받는다.
 * (새 토큰을 넣은 앱을 배포하고, 사용자들이 업데이트한 뒤 옛 토큰을 지우면 기존 앱이 갑자기 멈추지 않는다)
 * 비밀 값을 PowerShell 파이프로 넣으면 끝에 줄바꿈이 붙을 수 있어 앞뒤 공백을 지우고 비교한다.
 */
export function tokenOk(given, env) {
  const t = String(given ?? "").trim();
  const valid = [env.APP_TOKEN, env.APP_TOKEN_NEXT].map((v) => String(v ?? "").trim()).filter(Boolean);
  let ok = false;
  for (const v of valid) ok = timingSafeEqual(t, v) || ok; // 둘 다 비교해서 걸리는 시간이 같게
  return ok;
}

/** 호출 제한. Cloudflare 바인딩이 있으면 그것으로, 없거나 오류면 격리 안 카운터로. */
export async function rateOk(binding, ip, store, limit) {
  if (binding && typeof binding.limit === "function") {
    try {
      return (await binding.limit({ key: ip })).success === true;
    } catch {
      // 바인딩 오류 때는 아래 카운터로 대신한다
    }
  }
  return allow(ip, Date.now(), store, limit);
}

/**
 * 비밀 값으로 넣은 인증키를 원래 키(Decoding)로 맞춘다.
 * - 붙여 넣을 때 딸려 온 앞뒤 공백·줄바꿈을 지운다.
 * - 포털의 'Encoding' 키(%2B 같은 표기)를 넣었으면 한 번 풀어서, 아래에서 다시 인코딩할 때 두 번 인코딩되지 않게 한다.
 */
export function normalizeServiceKey(raw) {
  const key = String(raw ?? "").trim();
  if (!/%[0-9A-Fa-f]{2}/.test(key)) return key;
  try {
    return decodeURIComponent(key);
  } catch {
    return key;
  }
}

/** 원본 주소. arrive·station 은 5자리면 표지판 번호(arsId), 7자리면 정류소ID(BusStopID). buspos 는 세 번째 인자가 노선ID. */
export function upstreamUrl(env, service, stopId) {
  const root = env.UPSTREAM_ROOT || "https://apis.data.go.kr/6300000";
  const key = `serviceKey=${encodeURIComponent(normalizeServiceKey(env.SERVICE_KEY))}`;
  const byArs = stopId.length === 5;
  if (service === "arrive") {
    const op = byArs ? (env.ARRIVE_BY_ARS_OPERATION || "getArrInfoByUid") : (env.ARRIVE_OPERATION || "getArrInfoByStopID");
    return `${root}/arrive/${op}?${key}&${byArs ? "arsId" : "BusStopID"}=${stopId}`;
  }
  if (service === "station") {
    const op = byArs ? "getStationByUid" : "getStationByStopID";
    return `${root}/stationinfo/${op}?${key}&${byArs ? "arsId" : "BusStopID"}=${stopId}`;
  }
  if (service === "buspos") {
    return `${root}/busposinfo/getBusPosByRtid?${key}&busRouteId=${stopId}`;
  }
  throw new Error(`unknown service ${service}`);
}

export async function fetchArrivals(env, stopId, fetchImpl = fetch) {
  if (!env.SERVICE_KEY) throw new Error("SERVICE_KEY is not set");
  const r = await fetchImpl(upstreamUrl(env, "arrive", stopId), { cf: { cacheTtl: 0 }, signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS) });
  if (!r.ok) throw new Error(`upstream HTTP ${r.status}`);
  const xml = await r.text();
  return { stopId, fetchedAt: Date.now(), ...parseArrivals(xml) };
}

/** 검색어 앞뒤 공백을 지우고 연속 공백을 하나로. 허용 문자가 아니면 null. */
export function normalizePlaceQuery(raw) {
  const q = String(raw ?? "").normalize("NFC").replace(/\s+/g, " ").trim();
  return PLACE_QUERY.test(q) ? q : null;
}

/** 카카오 로컬 키워드 검색 (대전 사각형 안). 키는 서버 비밀 값으로만 둔다. */
export async function fetchPlaces(env, q, fetchImpl = fetch) {
  const r0 = DAEJEON_RECT;
  const u = new URL(env.KAKAO_LOCAL_URL || "https://dapi.kakao.com/v2/local/search/keyword.json");
  u.searchParams.set("query", q);
  u.searchParams.set("rect", `${r0.minLng},${r0.minLat},${r0.maxLng},${r0.maxLat}`);
  u.searchParams.set("size", String(PLACE_MAX));
  const r = await fetchImpl(u.toString(), {
    headers: { Authorization: `KakaoAK ${String(env.KAKAO_REST_KEY).trim()}` },
    cf: { cacheTtl: 0 },
    signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
  });
  if (!r.ok) throw new Error(`upstream HTTP ${r.status}`);
  return { query: q, places: parsePlaces(await r.json()) };
}

/** 카카오 응답에서 이름·주소·분류·좌표만 남긴다. 대전 밖이거나 좌표가 이상한 것은 버린다. */
export function parsePlaces(data) {
  const docs = Array.isArray(data?.documents) ? data.documents : [];
  const r0 = DAEJEON_RECT;
  const clip = (v, n) => String(v ?? "").replace(/[\u0000-\u001f\u007f<>]/g, "").trim().slice(0, n);
  const out = [];
  for (const d of docs) {
    const lng = Number(d?.x);
    const lat = Number(d?.y);
    const name = clip(d?.place_name, 60);
    if (!name || !Number.isFinite(lat) || !Number.isFinite(lng)) continue;
    if (lat < r0.minLat || lat > r0.maxLat || lng < r0.minLng || lng > r0.maxLng) continue;
    out.push({
      name,
      address: clip(d?.road_address_name || d?.address_name, 80),
      category: clip(d?.category_group_name, 30),
      lat: Math.round(lat * 1e6) / 1e6,
      lng: Math.round(lng * 1e6) / 1e6,
    });
    if (out.length >= PLACE_MAX) break;
  }
  return out;
}

/** 정류소정보에서 정류장 이름을 가져온다. 도착 예정 버스가 없을 때만 쓴다. */
export async function fetchStopName(env, stopId, fetchImpl = fetch) {
  const r = await fetchImpl(upstreamUrl(env, "station", stopId), { cf: { cacheTtl: 0 }, signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS) });
  if (!r.ok) throw new Error(`upstream HTTP ${r.status}`);
  return parseStation(await r.text()).name;
}

async function cachedStopName(env, stopId, cache, ctx) {
  const key = new Request(`https://cache.local/stop-name/${stopId}`);
  const hit = await cache.match(key);
  if (hit) return (await hit.json()).name;
  let name = null;
  try {
    name = await fetchStopName(env, stopId);
  } catch {
    return null; // 이름을 못 받아도 도착 정보는 보여 준다
  }
  const res = json({ name }, 200, { "Cache-Control": `public, max-age=${NAME_CACHE_SECONDS}` });
  ctx.waitUntil(cache.put(key, res));
  return name;
}

/** 노선 타입 (명세: 1 급행, 2 간선, 3 지선, 4 외곽, 5 마을, 6 첨단) */
const ROUTE_TYPE = { 1: "급행", 2: "간선", 3: "지선", 4: "외곽", 5: "마을", 6: "첨단" };

/**
 * 메시지 유형 (명세: 01 도착, 02 출발, 03 몇분후 도착, 04 교차로 통과, 06 진입중, 07 차고지 운행대기중).
 * 03 은 남은 분으로 충분해서 문구를 붙이지 않는다.
 */
const MESSAGE = { "01": "곧 도착", "02": "출발", "04": "교차로 통과", "06": "진입 중", "07": "차고지 대기 중" };

/**
 * 원본 XML → { stopName, busNodeId, arsId, arrivals[] }. 빠른 순으로 정렬한다.
 * STOP_NAME 은 명세에 "최근 통과 정류소 명칭"으로 적혀 있지만, 실제 응답(fixtures/arrivals-real.xml)에서는
 * 버스마다 LAST_STOP_ID 가 달라도 STOP_NAME 이 모두 조회한 정류장 이름이라 정류장 이름으로 쓴다.
 */
export function parseArrivals(xml) {
  checkHeader(xml);
  let stopName = null;
  let busNodeId = null;
  let arsId = null;
  const arrivals = [];
  for (const it of blocks(xml, "itemList")) {
    const routeNo = tag(it, "ROUTE_NO");
    if (!routeNo) continue;
    stopName = stopName || tag(it, "STOP_NAME");
    busNodeId = busNodeId || tag(it, "BUS_NODE_ID");
    arsId = arsId || tag(it, "BUS_STOP_ID");
    const min = toInt(tag(it, "EXTIME_MIN"));
    const sec = toInt(tag(it, "EXTIME_SEC"));
    const lastCat = tag(it, "LAST_CAT");
    arrivals.push({
      routeNo,
      routeId: tag(it, "ROUTE_CD"),
      routeType: ROUTE_TYPE[toInt(tag(it, "ROUTE_TP"))] ?? null,
      destination: tag(it, "DESTINATION"),
      minutes: min ?? (sec != null ? Math.floor(sec / 60) : null),
      seconds: sec,
      stopsAway: toInt(tag(it, "STATUS_POS")),
      carNo: tag(it, "CAR_REG_NO"),
      message: MESSAGE[tag(it, "MSG_TP")] ?? null,
      isFirst: lastCat === "1",
      isLast: lastCat === "2",
    });
  }
  arrivals.sort((a, b) => (a.seconds ?? (a.minutes ?? 1e9) * 60) - (b.seconds ?? (b.minutes ?? 1e9) * 60));
  return { stopName, busNodeId, arsId, arrivals };
}

export async function fetchBusPositions(env, routeId, fetchImpl = fetch) {
  if (!env.SERVICE_KEY) throw new Error("SERVICE_KEY is not set");
  const r = await fetchImpl(upstreamUrl(env, "buspos", routeId), { cf: { cacheTtl: 0 }, signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS) });
  if (!r.ok) throw new Error(`upstream HTTP ${r.status}`);
  return { routeId, fetchedAt: Date.now(), buses: parseBusPositions(await r.text()) };
}

/**
 * 버스 위치 XML → [{ nodeId, arsId, dir, plateNo }]
 * BUS_NODE_ID 는 버스가 마지막으로 지난(또는 서 있는) 정류소. DIR 은 명세상 0 상행, 1 하행.
 * 차량 좌표는 쓰지 않는다 (정류장 목록 위에 표시하므로 필요 없음).
 */
export function parseBusPositions(xml) {
  checkHeader(xml);
  const out = [];
  for (const it of blocks(xml, "itemList")) {
    const nodeId = tag(it, "BUS_NODE_ID");
    if (!nodeId) continue;
    out.push({
      nodeId,
      arsId: tag(it, "BUS_STOP_ID"),
      dir: toInt(tag(it, "DIR")),
      plateNo: tag(it, "PLATE_NO"),
    });
  }
  return out;
}

/** 정류소정보 XML → { name, busNodeId, arsId } */
export function parseStation(xml) {
  checkHeader(xml);
  const it = blocks(xml, "itemList")[0];
  if (!it) return { name: null, busNodeId: null, arsId: null };
  return { name: tag(it, "BUSSTOP_NM"), busNodeId: tag(it, "BUS_NODE_ID"), arsId: tag(it, "ARO_BUSSTOP_ID") };
}

function checkHeader(xml) {
  // 공공데이터포털 게이트웨이 오류 (예: SERVICE_KEY_IS_NOT_REGISTERED_ERROR)
  const gw = tag(xml, "returnAuthMsg") || tag(xml, "errMsg");
  if (gw && !/NORMAL/i.test(gw)) throw new Error(gw);
  const code = tag(xml, "headerCd") || tag(xml, "resultCode");
  const msg = tag(xml, "headerMsg") || tag(xml, "resultMsg");
  // 대전 BIS는 headerCd 0, 공공데이터 표준은 resultCode 00 이 정상. 4(결과 없음)도 정상으로 본다.
  if (code != null && !["0", "00", "4", "04"].includes(code)) throw new Error(`upstream ${code} ${msg || ""}`.trim());
}

function blocks(xml, name) {
  const re = new RegExp(`<${name}>([\\s\\S]*?)</${name}>`, "g");
  const out = [];
  let m;
  while ((m = re.exec(xml))) out.push(m[1]);
  return out;
}

function tag(xml, name) {
  const m = new RegExp(`<${name}>([\\s\\S]*?)</${name}>`).exec(xml);
  if (!m) return null;
  // 원본 값에 앞뒤 공백이 붙어 온다 (예: ROUTE_NO " 33-1", ROUTE_TP "3  "). 빈 값은 없는 것으로 본다.
  const v = decode(m[1]).trim();
  return v === "" ? null : v;
}

function toInt(v) {
  if (v == null) return null;
  const n = parseInt(v, 10);
  return Number.isFinite(n) ? n : null;
}

function decode(s) {
  return s
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&amp;/g, "&");
}

export function allow(ip, now, store = hits, limit = RATE_LIMIT) {
  const rec = store.get(ip);
  if (!rec || now - rec.start >= limit.windowMs) {
    store.set(ip, { start: now, count: 1 });
    if (store.size > 5000) store.clear(); // 메모리 보호
    return true;
  }
  rec.count += 1;
  return rec.count <= limit.max;
}

export function timingSafeEqual(a, b) {
  const enc = new TextEncoder();
  const x = enc.encode(a);
  const y = enc.encode(b);
  let diff = x.length ^ y.length;
  for (let i = 0; i < Math.max(x.length, y.length); i++) diff |= (x[i] || 0) ^ (y[i] || 0);
  return diff === 0;
}

function json(body, status = 200, headers = {}) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "X-Content-Type-Options": "nosniff",
      "Referrer-Policy": "no-referrer",
      // 오류 응답은 캐시하지 않는다 (성공 응답은 아래에서 짧은 캐시로 덮어쓴다).
      "Cache-Control": status === 200 ? "no-cache" : "no-store",
      ...headers,
    },
  });
}

/** 원본 실패 응답. 시간 초과는 504, 그 밖은 502. 내부 오류 문구는 넘기지 않는다. */
export function upstreamError(e) {
  const timedOut = e && (e.name === "TimeoutError" || e.name === "AbortError");
  return timedOut ? json({ error: "upstream_timeout" }, 504) : json({ error: "upstream_failed" }, 502);
}
