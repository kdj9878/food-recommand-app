/** 대상 origin과 부하 설정 범위를 검증하는 시작 전 계약. */
export function loadConfig(env) {
  const baseUrl = env.BASE_URL || '';
  if (!/^https:\/\/[A-Za-z0-9.-]+(?::[0-9]{1,5})?$/.test(baseUrl) &&
      !/^http:\/\/(localhost|127\.0\.0\.1|host\.docker\.internal)(?::[0-9]{1,5})?$/.test(baseUrl)) {
    throw new Error('BASE_URL must be an HTTPS origin or local HTTP origin');
  }
  const port = baseUrl.match(/:([0-9]+)$/);
  if (port && (Number(port[1]) < 1 || Number(port[1]) > 65535)) throw new Error('Invalid origin port');
  const positive = (name, fallback, max) => {
    const text = env[name] ?? String(fallback);
    if (!/^[1-9][0-9]*$/.test(text) || Number(text) > max) {
      throw new Error(`${name} is outside the supported range`);
    }
    return Number(text);
  };
  const mode = env.MODE || 'unique';
  if (!['unique', 'duplicate', 'single'].includes(mode)) throw new Error('Invalid MODE');
  return {
    baseUrl, mode,
    rps: positive('RPS', 1, 10000),
    seconds: positive('DURATION_SECONDS', 60, 3600),
    vus: positive('VUS', 100, 1000),
  };
}

/** 실행 전체와 종료 대기까지 토큰이 유효하고 회원 풀이 올바른지 확인. */
export function validateDataset(data, nowSeconds, seconds) {
  if (!data || !/^[a-f0-9]{32}$/.test(data.runId) ||
      !Number.isInteger(data.expiresAt) || data.expiresAt < nowSeconds + seconds + 120 ||
      !Array.isArray(data.members) || !data.members.length || !data.withdrawnMember) {
    throw new Error('Invalid or expiring test dataset; generate a fresh bundle');
  }
  const records = [...data.members, data.withdrawnMember];
  const ids = new Set();
  for (const record of records) {
    if (!record || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(record.memberId) ||
        typeof record.token !== 'string' || record.token.split('.').length !== 3 || ids.has(record.memberId)) {
      throw new Error('Invalid or duplicate test member');
    }
    ids.add(record.memberId);
  }
}

/** 순번으로 회원 분산. single은 한 회원의 서로 다른 검색, duplicate는 회원별 반복 검색. */
export function requestFor(data, mode, iteration, caseId) {
  const member = data.members[mode === 'single' ? 0 : iteration % data.members.length];
  const suffix = mode === 'duplicate' ? 'repeat' : String(iteration);
  return {
    member,
    body: { query: `lt-${data.runId}-${caseId}-${suffix}`, resultCount: 0 },
  };
}

/** 정상 저장·중복 응답의 공개 계약. 응답 본문을 로그에 남기지 않는 검증용 판정. */
export function validRecorded(body) {
  return body?.recorded === true && typeof body.duplicate === 'boolean' &&
    typeof body.searchSessionId === 'string' &&
    /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(body.searchSessionId) &&
    typeof body.searchedAt === 'string' && Number.isFinite(Date.parse(body.searchedAt));
}

/** 철회 회원의 미저장 응답 계약. */
export function validNotRecorded(body) {
  return body?.recorded === false && body.duplicate === false &&
    body.searchSessionId === null && body.searchedAt === null;
}
