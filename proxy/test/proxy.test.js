import { test } from "node:test";
import assert from "node:assert/strict";
import { parseArrivals, allow, timingSafeEqual, fetchArrivals } from "../src/index.js";

// 형식 확인용 가짜 응답 (실제 대전 BIS 응답 구조는 활용신청 후 확인)
const SAMPLE = `<?xml version="1.0" encoding="UTF-8"?>
<ServiceResult>
  <msgHeader><headerCd>0</headerCd><headerMsg>정상</headerMsg></msgHeader>
  <msgBody>
    <itemList><ROUTE_NO>102</ROUTE_NO><DESTINATION>테스트종점</DESTINATION><EXTIME_MIN>14</EXTIME_MIN><STATUS_POS>7</STATUS_POS><STOP_NAME>테스트정류장</STOP_NAME><CAR_REG_NO>대전75자0000</CAR_REG_NO></itemList>
    <itemList><ROUTE_NO>급행1</ROUTE_NO><EXTIME_MIN>1</EXTIME_MIN><STATUS_POS>2</STATUS_POS><LAST_CAT>1</LAST_CAT></itemList>
    <itemList><DESTINATION>노선번호 없음은 버린다</DESTINATION></itemList>
  </msgBody>
</ServiceResult>`;

test("XML을 도착 목록으로 바꾸고 빠른 순으로 정렬한다", () => {
  const r = parseArrivals(SAMPLE);
  assert.equal(r.stopName, "테스트정류장");
  assert.equal(r.arrivals.length, 2);
  assert.deepEqual(r.arrivals[0], {
    routeNo: "급행1", destination: null, minutes: 1, stopsAway: 2, carNo: null, message: null, isLast: true,
  });
  assert.equal(r.arrivals[1].minutes, 14);
  assert.equal(r.arrivals[1].destination, "테스트종점");
});

test("초 단위(TAGO 형식)만 있으면 분으로 바꾼다", () => {
  const xml = `<response><header><resultCode>00</resultCode></header><body><items><item><routeno>5</routeno><arrtime>185</arrtime><arrprevstationcnt>3</arrprevstationcnt></item></items></body></response>`;
  const r = parseArrivals(xml);
  assert.equal(r.arrivals[0].minutes, 3);
  assert.equal(r.arrivals[0].stopsAway, 3);
});

test("게이트웨이 인증 오류는 예외로 올린다", () => {
  const xml = `<OpenAPI_ServiceResponse><cmmMsgHeader><errMsg>SERVICE ERROR</errMsg><returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg></cmmMsgHeader></OpenAPI_ServiceResponse>`;
  assert.throws(() => parseArrivals(xml), /SERVICE_KEY_IS_NOT_REGISTERED_ERROR/);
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

test("인증키를 URL 인코딩해서 원본을 부른다", async () => {
  let called = "";
  const fake = async (url) => { called = url; return new Response(SAMPLE); };
  const r = await fetchArrivals({ SERVICE_KEY: "a+b/c=" }, "8001378", fake);
  assert.match(called, /serviceKey=a%2Bb%2Fc%3D&BusStopID=8001378$/);
  assert.equal(r.stopId, "8001378");
  assert.equal(r.arrivals.length, 2);
});
