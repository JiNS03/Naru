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
