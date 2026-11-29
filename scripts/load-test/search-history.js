import http from 'k6/http';
import exec from 'k6/execution';
import { Counter, Rate } from 'k6/metrics';
import { loadConfig, validateDataset, requestFor, validRecorded, validNotRecorded } from './workload.js';

const config = loadConfig(__ENV);
// 회원 수가 작으므로 VU별 데이터 복사 허용, 서명키는 부하 발생기에 전달하지 않는 구성
const data = JSON.parse(open(__ENV.DATA_FILE || '/data/testdata.json'));
const failures = new Rate('load_failure');
const requests = new Counter('load_requests');
const stored = new Counter('new_sessions');
const duplicates = new Counter('duplicate_responses');
const clientErrors = new Counter('http_client_errors');
const serverErrors = new Counter('http_server_errors');
const networkErrors = new Counter('network_errors');
const notRecorded = new Counter('not_recorded');
const preflightPassed = new Counter('preflight_passed');

export const options = {
  scenarios: { searches: {
    executor: 'constant-arrival-rate', rate: config.rps, timeUnit: '1s',
    duration: `${config.seconds}s`, preAllocatedVUs: config.vus, maxVUs: config.vus,
    gracefulStop: '30s',
  } },
  thresholds: {
    load_failure: ['rate<0.01', { threshold: 'rate<0.05', abortOnFail: true, delayAbortEval: '30s' }],
    'http_req_duration{phase:load}': ['p(95)<=500'],
    dropped_iterations: ['count==0'],
  },
  systemTags: ['status', 'method', 'name', 'scenario', 'error_code'],
  summaryTrendStats: ['avg', 'min', 'med', 'p(95)', 'p(99)', 'max'],
  insecureSkipTLSVerify: false,
};

function post(member, body, phase) {
  return http.post(`${config.baseUrl}/api/me/food-searches`, JSON.stringify(body), {
    headers: { Authorization: `Bearer ${member.token}`, 'Content-Type': 'application/json' },
    tags: { name: 'POST food-searches', phase }, redirects: 0, timeout: '10s',
  });
}

function json(response) {
  try { return response.json(); } catch { return null; }
}

/** 테스트 서버 표시 확인 후 전체 회원의 인증·동의와 철회·잘못된 토큰·요청 경계 검증. */
export function setup() {
  console.log('[사전 검증] 데이터·토큰 및 테스트 대상 확인');
  validateDataset(data, Date.now() / 1000, config.seconds);
  const health = http.get(`${config.baseUrl}/actuator/health`, {
    redirects: 0, timeout: '10s', tags: { name: 'GET test health', phase: 'preflight' },
  });
  if (health.status !== 200 || health.headers['X-Load-Test-Id'] !== data.runId) {
    throw new Error(`Test target marker missing or health check failed (HTTP ${health.status})`);
  }
  const caseId = Date.now().toString(36);
  const probe = { query: `lt-${data.runId}-${caseId}-probe`, resultCount: 0 };
  console.log(`[사전 검증] 정상 회원 0/${data.members.length}`);
  for (const [index, member] of data.members.entries()) {
    const res = post(member, probe, 'preflight');
    if (res.status !== 200 || !validRecorded(json(res))) {
      throw new Error(`Member preflight failed (member ${index + 1}/${data.members.length}, HTTP ${res.status}, responseContract=${validRecorded(json(res))})`);
    }
    if ((index + 1) % 10 === 0 || index + 1 === data.members.length) {
      console.log(`[사전 검증] 정상 회원 ${index + 1}/${data.members.length}`);
    }
  }
  console.log('[사전 검증] 동의 철회·인증 거부·잘못된 요청 확인');
  const denied = post(data.withdrawnMember, probe, 'preflight');
  if (denied.status !== 200 || !validNotRecorded(json(denied))) throw new Error('Withdrawal preflight failed');
  if (post({ token: 'invalid-test-token' }, probe, 'preflight').status !== 401) {
    throw new Error('Authentication rejection preflight failed');
  }
  if (post(data.members[0], { ...probe, resultCount: -1 }, 'preflight').status !== 400) {
    throw new Error('Validation preflight failed');
  }
  validateDataset(data, Date.now() / 1000, config.seconds);
  preflightPassed.add(1);
  for (const metric of [requests, stored, duplicates, clientErrors, serverErrors, networkErrors, notRecorded]) metric.add(0);
  console.log(`[본 부하 시작] 모드=${config.mode} · 목표=${config.rps} RPS · ${config.seconds}초`);
  return { caseId };
}

/** iteration당 저장 API 1회. 미저장·계약 위반·HTTP 실패를 모두 실패율에 포함. */
export default function run(context) {
  const request = requestFor(data, config.mode, exec.scenario.iterationInTest, context.caseId);
  const response = post(request.member, request.body, 'load');
  const body = json(response);
  requests.add(1);
  if (response.status === 0) networkErrors.add(1);
  else if (response.status >= 500) serverErrors.add(1);
  else if (response.status >= 400) clientErrors.add(1);
  if (body?.recorded === false) notRecorded.add(1);
  const valid = response.status === 200 && response.headers['X-Load-Test-Id'] === data.runId && validRecorded(body);
  failures.add(!valid);
  if (valid) {
    if (body.duplicate) duplicates.add(1);
    else stored.add(1);
  }
  const sequence = exec.scenario.iterationInTest + 1;
  if (sequence === 1 || sequence % (config.rps * 5) === 0) {
    console.log(`[본 부하] 예약 요청 ${sequence}/${config.rps * config.seconds} · HTTP ${response.status} · 응답검증=${valid ? '성공' : '실패'}`);
  }
}

/** 토큰·회원 ID·응답 본문을 제외한 실행 조건과 집계 지표만 결과 파일에 저장. */
export function handleSummary(summary) {
  const count = summary.metrics.load_requests?.values.count ?? 0;
  const passed = (summary.metrics.preflight_passed?.values.count ?? 0) > 0;
  const rate = count > 0 ? summary.metrics.load_failure?.values.rate ?? null : null;
  const thresholdsPassed = count > 0 && Object.values(summary.metrics).every(metric =>
    Object.values(metric.thresholds || {}).every(threshold => threshold.ok));
  const status = !passed ? 'preflight_failed' : count === 0 ? 'no_load_requests' :
    thresholdsPassed ? 'thresholds_passed' : 'thresholds_failed';
  const result = { runId: data.runId, mode: config.mode, targetRps: config.rps,
    durationSeconds: config.seconds, memberCount: data.members.length, status,
    preflightPassed: passed, loadExecuted: count > 0, loadFailureRate: rate, metrics: summary.metrics };
  const duration = summary.metrics['http_req_duration{phase:load}']?.values;
  const terminal = !passed ? '[실행 실패] 사전 검증 실패 · 본 부하 미실행\n' :
    `[실행 결과] ${status} · 본 부하 요청 ${count}건 · 실패율 ${rate === null ? '미측정' : (rate * 100).toFixed(2) + '%'}\n` +
    `p95=${duration?.['p(95)']?.toFixed(2) ?? '미측정'}ms · dropped_iterations=${summary.metrics.dropped_iterations?.values.count ?? 0}\n`;
  return {
    [__ENV.SUMMARY_FILE || '/output/summary.json']: JSON.stringify(result, null, 2),
    stdout: terminal,
  };
}
