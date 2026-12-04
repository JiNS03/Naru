/**
 * 대전 버스 도착정보 프록시 (Cloudflare Worker)
 *
 * 왜 필요한가
 * - 공공데이터 인증키를 앱에 넣으면 APK를 풀어서 누구나 꺼낼 수 있다. 키는 여기(서버 비밀 값)에만 둔다.
 * - 원본 XML을 앱이 쓰기 쉬운 작은 JSON으로 바꾼다.
 * - 같은 정류장 요청은 30초 동안 캐시해서 호출 한도(개발계정 하루 10,000건)를 아낀다.
 *
 * 열어 둔 경로는 GET /arrivals?stopId=1234567 하나뿐이다.
 */

const STOP_ID = /^\d{7}$/;
const CACHE_SECONDS = 30;
const RATE_LIMIT = { windowMs: 60_000, max: 60 }; // IP당 분당 60회 (격리 단위 best-effort)
const hits = new Map();

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method !== "GET") return json({ error: "method_not_allowed" }, 405);
    if (url.pathname !== "/arrivals") return json({ error: "not_found" }, 404);

    if (!env.APP_TOKEN || !timingSafeEqual(request.headers.get("X-App-Token") || "", env.APP_TOKEN)) {
      return json({ error: "unauthorized" }, 401);
    }

    const ip = request.headers.get("CF-Connecting-IP") || "unknown";
    if (!allow(ip, Date.now())) return json({ error: "rate_limited" }, 429);

    const stopId = url.searchParams.get("stopId") || "";
    if (!STOP_ID.test(stopId)) return json({ error: "invalid_stop_id" }, 400);

    // 캐시 키에는 토큰이나 다른 파라미터를 넣지 않는다.
    const cacheKey = new Request(`https://cache.local/arrivals/${stopId}`);
    const cache = caches.default;
    const cached = await cache.match(cacheKey);
    if (cached) return cached;

    let body;
    try {
      body = await fetchArrivals(env, stopId);
    } catch (e) {
      return json({ error: "upstream_failed", detail: String(e.message || e).slice(0, 200) }, 502);
    }
    const res = json(body, 200, { "Cache-Control": `public, max-age=${CACHE_SECONDS}` });
    ctx.waitUntil(cache.put(cacheKey, res.clone()));
    return res;
  },
};

export async function fetchArrivals(env, stopId, fetchImpl = fetch) {
  if (!env.SERVICE_KEY) throw new Error("SERVICE_KEY is not set");
  const base = env.UPSTREAM_BASE || "https://apis.data.go.kr/6300000/arrive";
  const op = env.ARRIVE_OPERATION || "getArrInfoByStopID";
  const upstream = `${base}/${op}?serviceKey=${encodeURIComponent(env.SERVICE_KEY)}&BusStopID=${stopId}`;
  const r = await fetchImpl(upstream, { cf: { cacheTtl: 0 } });
  if (!r.ok) throw new Error(`upstream HTTP ${r.status}`);
  const xml = await r.text();
  return { stopId, fetchedAt: Date.now(), ...parseArrivals(xml) };
}

/**
 * 원본 XML → { stopName, arrivals[] }.
 * 대전 BIS 응답의 정확한 필드 이름은 실제 응답을 받아 보고 FIELD 목록을 맞춘다.
 * 여러 표기(대문자·카멜·국토부 TAGO 형식)를 순서대로 찾아본다.
 */
const FIELD = {
  routeNo: ["ROUTE_NO", "routeNo", "routeno"],
  destination: ["DESTINATION", "destination", "ROUTE_END_NM"],
  minutes: ["EXTIME_MIN", "extimeMin"],
  seconds: ["EXTIME_SEC", "extimeSec", "arrtime"],
  stopsAway: ["STATUS_POS", "statusPos", "arrprevstationcnt"],
  carNo: ["CAR_REG_NO", "carRegNo", "vehicleno"],
  message: ["MSG_TP_NM", "msgTpNm"],
  last: ["LAST_CAT", "lastCat"],
  stopName: ["STOP_NAME", "stopName", "nodenm"],
};

export function parseArrivals(xml) {
  checkHeader(xml);
  const items = blocks(xml, "itemList").concat(blocks(xml, "item"));
  let stopName = null;
  const arrivals = [];
  for (const it of items) {
    const routeNo = pick(it, FIELD.routeNo);
    if (!routeNo) continue;
    stopName = stopName || pick(it, FIELD.stopName);
    const min = toInt(pick(it, FIELD.minutes));
    const sec = toInt(pick(it, FIELD.seconds));
    arrivals.push({
      routeNo,
      destination: pick(it, FIELD.destination),
      minutes: min ?? (sec != null ? Math.floor(sec / 60) : null),
      stopsAway: toInt(pick(it, FIELD.stopsAway)),
      carNo: pick(it, FIELD.carNo),
      message: pick(it, FIELD.message),
      isLast: pick(it, FIELD.last) === "1",
    });
  }
  arrivals.sort((a, b) => (a.minutes ?? 1e9) - (b.minutes ?? 1e9));
  return { stopName, arrivals };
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
  return m ? decode(m[1].trim()) : null;
}

function pick(xml, names) {
  for (const n of names) {
    const v = tag(xml, n);
    if (v != null && v !== "") return v;
  }
  return null;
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
      ...headers,
    },
  });
}
