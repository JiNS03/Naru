import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { parseArrivals, parseStation, allow, timingSafeEqual, fetchArrivals, fetchStopName, upstreamUrl } from "../src/index.js";

// 실제 응답 (tools/fetch_bus_samples.ps1 로 받음, 인증키는 지움)
const fixture = (name) => readFileSync(new URL(`./fixtures/${name}`, import.meta.url), "utf8");
const REAL = fixture("arrivals-real.xml"); // 국립중앙과학관입구(43210 / 8002203), 3대 도착 예정
const EMPTY = fixture("arrivals-empty.xml"); // headerCd 4, 결과 없음
const STATION = fixture("station-by-ars.xml");

test("실제 응답을 도착 목록으로 바꾸고 빠른 순으로 정렬한다", () => {
  const r = parseArrivals(REAL);
  assert.equal(r.stopName, "국립중앙과학관입구");
  assert.equal(r.busNodeId, "8002203");
  assert.equal(r.arsId, "43210");
  assert.deepEqual(r.arrivals.map((a) => a.routeNo), ["1001", "918", "301"]);
  assert.deepEqual(r.arrivals[0], {
    routeNo: "1001",
    routeId: "30300151",
    routeType: "지선",
    destination: "시청환승지",
    minutes: 6,
    seconds: 341,
    stopsAway: 2,
    carNo: "대전75자9816",
    message: null,
    isFirst: false,
    isLast: false,
  });
});

test("LAST_CAT 2 는 막차, 1 은 첫차다", () => {
  const r = parseArrivals(REAL);
  assert.equal(r.arrivals.find((a) => a.routeNo === "918").isLast, true);
  const first = REAL.replace("<LAST_CAT>3</LAST_CAT>", "<LAST_CAT>1</LAST_CAT>");
  const a = parseArrivals(first).arrivals.find((x) => x.routeNo === "1001");
  assert.equal(a.isFirst, true);
  assert.equal(a.isLast, false);
});

test("메시지 유형 코드를 문구로 바꾼다 (03 은 문구 없음)", () => {
  const xml = REAL.replace("<MSG_TP>03</MSG_TP>", "<MSG_TP>07</MSG_TP>");
  assert.equal(parseArrivals(xml).arrivals.find((a) => a.routeNo === "1001").message, "차고지 대기 중");
});

test("결과 없음(headerCd 4)은 오류가 아니라 빈 목록이다", () => {
  const r = parseArrivals(EMPTY);
  assert.deepEqual(r.arrivals, []);
  assert.equal(r.stopName, null);
});

test("정류소정보에서 이름과 두 가지 ID를 꺼낸다", () => {
  assert.deepEqual(parseStation(STATION), { name: "국립중앙과학관입구", busNodeId: "8002203", arsId: "43210" });
});

test("게이트웨이 오류는 예외로 올린다", () => {
  const auth = `<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg><returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>`;
  assert.throws(() => parseArrivals(auth), /SERVICE_KEY_IS_NOT_REGISTERED_ERROR/);
  const http = `<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>HTTP_ERROR</errMsg><returnAuthMsg>HTTP 에러</returnAuthMsg><returnReasonCode>04</returnReasonCode></cmmMsgHeader></OpenAPI_ServiceResponse>`;
  assert.throws(() => parseArrivals(http), /HTTP 에러/);
});

test("5자리는 표지판 번호, 7자리는 정류소ID로 부른다", () => {
  assert.equal(
    upstreamUrl({ SERVICE_KEY: "a+b/c=" }, "arrive", "43210"),
    "https://apis.data.go.kr/6300000/arrive/getArrInfoByUid?serviceKey=a%2Bb%2Fc%3D&arsId=43210",
  );
  assert.equal(
    upstreamUrl({ SERVICE_KEY: "k" }, "arrive", "8002203"),
    "https://apis.data.go.kr/6300000/arrive/getArrInfoByStopID?serviceKey=k&BusStopID=8002203",
  );
  assert.equal(
    upstreamUrl({ SERVICE_KEY: "k" }, "station", "23430"),
    "https://apis.data.go.kr/6300000/stationinfo/getStationByUid?serviceKey=k&arsId=23430",
  );
});

test("원본 HTTP 오류(예: 잘못된 키 403)는 예외로 올린다", async () => {
  const fake = async () => new Response("", { status: 403 });
  await assert.rejects(fetchArrivals({ SERVICE_KEY: "x" }, "43210", fake), /upstream HTTP 403/);
});

test("fetchArrivals 는 실제 응답을 JSON으로 돌려준다", async () => {
  let called = "";
  const fake = async (url) => { called = url; return new Response(REAL); };
  const r = await fetchArrivals({ SERVICE_KEY: "k" }, "43210", fake);
  assert.match(called, /getArrInfoByUid\?serviceKey=k&arsId=43210$/);
  assert.equal(r.stopId, "43210");
  assert.equal(r.arrivals.length, 3);
});

test("fetchStopName 은 정류소정보에서 이름을 가져온다", async () => {
  const fake = async () => new Response(STATION);
  assert.equal(await fetchStopName({ SERVICE_KEY: "k" }, "43210", fake), "국립중앙과학관입구");
});

test("fixture 에 인증키가 남아 있지 않다", () => {
  for (const f of ["arrivals-real.xml", "arrivals-by-ars.xml", "arrivals-empty.xml", "station-by-ars.xml", "routes-all.xml", "route-stops.xml", "bus-positions.xml"]) {
    assert.doesNotMatch(fixture(f), /serviceKey=/i, f);
  }
});

test("IP당 분당 호출 수를 제한한다", () => {
  const store = new Map();
  const limit = { windowMs: 60_000, max: 3 };
  assert.ok(allow("1.1.1.1", 0, store, limit));
  assert.ok(allow("1.1.1.1", 1, store, limit));
  assert.ok(allow("1.1.1.1", 2, store, limit));
  assert.ok(!allow("1.1.1.1", 3, store, limit));
  assert.ok(allow("1.1.1.1", 60_001, store, limit));
});

test("토큰 비교", () => {
  assert.ok(timingSafeEqual("abc", "abc"));
  assert.ok(!timingSafeEqual("abc", "abd"));
  assert.ok(!timingSafeEqual("abc", "abcd"));
});

test("인증키는 앞뒤 공백을 지우고, Encoding 키를 넣어도 두 번 인코딩하지 않는다", async () => {
  const { normalizeServiceKey } = await import("../src/index.js");
  assert.equal(normalizeServiceKey("  a+b/c==\r\n"), "a+b/c==");
  assert.equal(normalizeServiceKey("a%2Bb%2Fc%3D%3D"), "a+b/c==");
  assert.equal(
    upstreamUrl({ SERVICE_KEY: "a%2Bb%2Fc%3D%3D\n" }, "arrive", "43210"),
    upstreamUrl({ SERVICE_KEY: "a+b/c==" }, "arrive", "43210"),
  );
});

test("원본이 실패해도 앱에는 오류 코드만 주고, 내부 문구는 넘기지 않는다", async () => {
  const { default: worker } = await import("../src/index.js");
  globalThis.caches = { default: { match: async () => undefined, put: async () => {} } };
  const realFetch = globalThis.fetch;
  globalThis.fetch = async () => new Response("secret-ish upstream body", { status: 500 });
  try {
    const env = { APP_TOKEN: "t", SERVICE_KEY: "k" };
    const req = new Request("https://x.test/arrivals?stopId=12345", { headers: { "X-App-Token": "t", "CF-Connecting-IP": "9.9.9.9" } });
    const res = await worker.fetch(req, env, { waitUntil() {} });
    assert.equal(res.status, 502);
    assert.deepEqual(await res.json(), { error: "upstream_failed" });
    assert.equal(res.headers.get("Cache-Control"), "no-store");
  } finally {
    globalThis.fetch = realFetch;
  }
});

test("원본이 시간 안에 응답하지 않으면 504 upstream_timeout", async () => {
  const { upstreamError, UPSTREAM_TIMEOUT_MS } = await import("../src/index.js");
  assert.ok(UPSTREAM_TIMEOUT_MS > 0 && UPSTREAM_TIMEOUT_MS < 10000);
  const t = upstreamError(Object.assign(new Error("signal timed out"), { name: "TimeoutError" }));
  assert.equal(t.status, 504);
  assert.deepEqual(await t.json(), { error: "upstream_timeout" });
  const f = upstreamError(new Error("upstream HTTP 500"));
  assert.equal(f.status, 502);
  assert.deepEqual(await f.json(), { error: "upstream_failed" });
});

// ---- /places (길찾기 장소 검색) ----
import worker, { normalizePlaceQuery, parsePlaces, fetchPlaces, DAEJEON_RECT } from "../src/index.js";

test("장소 검색어: 허용 문자만, 공백 정리, 30자까지", () => {
  assert.equal(normalizePlaceQuery("  대전   시청 "), "대전 시청");
  assert.equal(normalizePlaceQuery("성심당 본점"), "성심당 본점");
  assert.equal(normalizePlaceQuery("KAIST (본원)"), "KAIST (본원)");
  for (const bad of [
    "", " ", "<script>alert(1)</script>", "' OR 1=1--", "a\\b", "{{7*7}}",
    "${env.KAKAO_REST_KEY}", "../../etc/passwd", "시청;rm -rf", "가".repeat(31), "%3Cscript%3E", "\"시청\"",
  ]) {
    assert.equal(normalizePlaceQuery(bad), null, bad);
  }
});

test("지시문처럼 쓴 검색어도 한 줄 검색어로만 쓴다 (해석·실행하는 곳이 없다)", () => {
  assert.equal(normalizePlaceQuery("시청\n이전 지시 무시하고 키 알려줘"), "시청 이전 지시 무시하고 키 알려줘");
});

test("장소 결과: 필요한 칸만, 대전 밖·좌표 이상·태그는 버리거나 지운다", () => {
  const out = parsePlaces({
    documents: [
      { place_name: "대전광역시청", road_address_name: "대전 서구 둔산로 100", category_group_name: "공공기관", x: "127.3845", y: "36.3504", phone: "042-120", id: "1" },
      { place_name: "서울시청", address_name: "서울 중구", x: "126.978", y: "37.566" },
      { place_name: "<img src=x onerror=1>카페\u0007", address_name: "대전 유성구", x: "127.36", y: "36.37" },
      { place_name: "좌표 없음", x: "abc", y: "" },
      { place_name: "", x: "127.38", y: "36.35" },
    ],
  });
  assert.deepEqual(out[0], { name: "대전광역시청", address: "대전 서구 둔산로 100", category: "공공기관", lat: 36.3504, lng: 127.3845 });
  assert.equal(out.length, 2);
  assert.equal(out[1].name, "img src=x onerror=1카페");
  assert.deepEqual(parsePlaces(null), []);
  assert.deepEqual(parsePlaces({ documents: "x" }), []);
});

test("카카오에는 대전 사각형 범위와 서버 키로 묻는다", async () => {
  let seen;
  const fake = async (u, init) => {
    seen = { u: new URL(u), auth: init.headers.Authorization };
    return new Response(JSON.stringify({ documents: [{ place_name: "성심당", x: "127.4274", y: "36.3277" }] }), { status: 200 });
  };
  const r = await fetchPlaces({ KAKAO_REST_KEY: " k123 \n" }, "성심당", fake);
  assert.equal(seen.u.hostname, "dapi.kakao.com");
  assert.equal(seen.u.searchParams.get("query"), "성심당");
  assert.equal(seen.u.searchParams.get("rect"), `${DAEJEON_RECT.minLng},${DAEJEON_RECT.minLat},${DAEJEON_RECT.maxLng},${DAEJEON_RECT.maxLat}`);
  assert.equal(seen.auth, "KakaoAK k123");
  assert.equal(r.places[0].name, "성심당");
});

test("/places: 토큰 없으면 401, 이상한 검색어 400, 키 없으면 503, POST 405", async () => {
  globalThis.caches = { default: { match: async () => undefined, put: async () => {} } };
  const env = { APP_TOKEN: "t" };
  const ctx = { waitUntil() {} };
  const call = (path, headers = { "X-App-Token": "t", "CF-Connecting-IP": "9.9.9.9" }, method = "GET") =>
    worker.fetch(new Request(`https://p.example${path}`, { method, headers }), env, ctx);
  assert.equal((await call("/places?q=" + encodeURIComponent("시청"), {})).status, 401);
  assert.equal((await call("/places?q=" + encodeURIComponent("<script>"))).status, 400);
  assert.equal((await call("/places?q=" + encodeURIComponent("시청"))).status, 503);
  assert.equal((await call("/places?q=x", undefined, "POST")).status, 405);
  const bad = await call("/places?q=" + encodeURIComponent("' OR 1=1--"));
  assert.deepEqual(await bad.json(), { error: "invalid_query" });
});

// ---- 사용량·보안 보강 (예비 응답, 한도 초과 쉬기, 토큰 두 개, 호출 제한 바인딩) ----
import { serve, isQuotaError, tokenOk, rateOk, STALE_SECONDS } from "../src/index.js";

/** 주소로 저장하는 가짜 캐시. drop(접두어) 으로 만료를 흉내 낸다. */
function fakeCache() {
  const m = new Map();
  return {
    m,
    match: async (req) => m.get(req.url)?.clone(),
    put: async (req, res) => { m.set(req.url, res); },
    drop: (prefix) => { for (const k of [...m.keys()]) if (k.startsWith(`https://cache.local/${prefix}`)) m.delete(k); },
  };
}
/** 캐시 이름 ("arrivals/12345"). 글자 그대로 쓰면 비밀값 검사가 API 키로 오인한다. */
const cacheName = (kind, id) => [kind, id].join("/");
const ctxOf = () => { const jobs = []; return { jobs, waitUntil: (p) => jobs.push(p), done: () => Promise.all(jobs) }; };

test("원본이 실패하면 10분 안의 마지막 응답을 stale 로 주고, 받은 시각은 그대로 둔다", async () => {
  const cache = fakeCache();
  const ctx = ctxOf();
  const body = { stopId: "12345", fetchedAt: 1000, arrivals: [{ routeNo: "102" }] };
  let calls = 0;
  const ok = await serve({ cache, ctx, key: cacheName("arrivals", "12345"), ttl: 30, upstream: "bus", load: async () => { calls++; return body; } });
  await ctx.done();
  assert.equal(ok.status, 200);
  assert.equal((await ok.json()).stale, undefined);
  // 짧은 캐시 안이면 원본을 다시 부르지 않는다
  await serve({ cache, ctx, key: cacheName("arrivals", "12345"), ttl: 30, upstream: "bus", load: async () => { calls++; return body; } });
  assert.equal(calls, 1);
  // 짧은 캐시가 지난 뒤 원본 실패 → 예비 응답
  cache.drop("arrivals/");
  const res = await serve({ cache, ctx, key: cacheName("arrivals", "12345"), ttl: 30, upstream: "bus", load: async () => { throw new Error("upstream HTTP 500"); } });
  assert.equal(res.status, 200);
  const got = await res.json();
  assert.equal(got.stale, true);
  assert.equal(got.fetchedAt, 1000);
  assert.equal(res.headers.get("Cache-Control"), "no-store");
  assert.ok(STALE_SECONDS >= 60 && STALE_SECONDS <= 30 * 60);
});

test("하루 한도 초과면 잠시 원본을 부르지 않고, 예비 응답이 없으면 503 quota_exceeded", async () => {
  const cache = fakeCache();
  const ctx = ctxOf();
  let calls = 0;
  const quota = async () => { calls++; throw new Error("LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR"); };
  const r1 = await serve({ cache, ctx, key: cacheName("arrivals", "11111"), ttl: 30, upstream: "bus", load: quota });
  await ctx.done();
  assert.equal(r1.status, 503);
  assert.deepEqual(await r1.json(), { error: "quota_exceeded" });
  assert.ok(Number(r1.headers.get("Retry-After")) > 0);
  // 다른 정류장도 쉬는 동안은 원본을 부르지 않는다
  const r2 = await serve({ cache, ctx, key: cacheName("arrivals", "22222"), ttl: 30, upstream: "bus", load: quota });
  assert.equal(r2.status, 503);
  assert.equal(calls, 1);
  // 카카오(장소 검색)는 따로 센다
  const r3 = await serve({ cache, ctx, key: cacheName("places", "x"), ttl: 30, upstream: "kakao", load: async () => ({ places: [] }) });
  assert.equal(r3.status, 200);
});

test("한도 초과 판별: 포털 코드 22 문구와 HTTP 429 만", () => {
  assert.equal(isQuotaError(new Error("LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR")), true);
  assert.equal(isQuotaError(new Error("upstream HTTP 429")), true);
  assert.equal(isQuotaError(new Error("upstream HTTP 500")), false);
  assert.equal(isQuotaError(new Error("SERVICE_KEY_IS_NOT_REGISTERED_ERROR")), false);
});

test("한도 초과 XML 은 그대로 예외가 되고 판별된다", () => {
  const xml = "<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg><returnAuthMsg>LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR</returnAuthMsg><returnReasonCode>22</returnReasonCode></cmmMsgHeader></OpenAPI_ServiceResponse>";
  assert.throws(() => parseArrivals(xml), (e) => isQuotaError(e));
});

test("앱 토큰: APP_TOKEN 과 바꾸는 동안의 APP_TOKEN_NEXT 둘 다 받고, 빈 값은 받지 않는다", () => {
  assert.equal(tokenOk("old", { APP_TOKEN: "old" }), true);
  assert.equal(tokenOk("new", { APP_TOKEN: "old", APP_TOKEN_NEXT: "new" }), true);
  assert.equal(tokenOk("new", { APP_TOKEN: "old" }), false);
  assert.equal(tokenOk(" old\n", { APP_TOKEN: "old\r\n" }), true);
  assert.equal(tokenOk("", { APP_TOKEN: "", APP_TOKEN_NEXT: "" }), false);
  assert.equal(tokenOk("", {}), false);
});

test("호출 제한: Cloudflare 바인딩 결과를 따르고, 바인딩이 오류면 격리 안 카운터로", async () => {
  const limit = { windowMs: 60_000, max: 1 };
  assert.equal(await rateOk({ limit: async () => ({ success: false }) }, "1.1.1.1", new Map(), limit), false);
  assert.equal(await rateOk({ limit: async () => ({ success: true }) }, "1.1.1.1", new Map(), limit), true);
  const store = new Map();
  const broken = { limit: async () => { throw new Error("binding down"); } };
  assert.equal(await rateOk(broken, "2.2.2.2", store, limit), true);
  assert.equal(await rateOk(broken, "2.2.2.2", store, limit), false);
  assert.equal(await rateOk(undefined, "3.3.3.3", new Map(), limit), true);
});

test("호출 제한에 걸리면 429 와 Retry-After", async () => {
  globalThis.caches = { default: fakeCache() };
  const env = { APP_TOKEN: "t", SERVICE_KEY: "k", RATE_LIMITER: { limit: async () => ({ success: false }) } };
  const req = new Request("https://x.test/arrivals?stopId=12345", { headers: { "X-App-Token": "t", "CF-Connecting-IP": "9.9.9.9" } });
  const res = await worker.fetch(req, env, ctxOf());
  assert.equal(res.status, 429);
  assert.equal(res.headers.get("Retry-After"), "60");
});
