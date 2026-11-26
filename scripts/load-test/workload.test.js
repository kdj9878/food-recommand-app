import test from 'node:test';
import assert from 'node:assert/strict';
import { loadConfig, validateDataset, requestFor, validRecorded, validNotRecorded } from './workload.js';

const member = (last) => ({ memberId: `11111111-1111-4111-8111-11111111111${last}`, token: 'header.payload.signature' });
const dataset = () => ({ runId: 'a'.repeat(32), expiresAt: 5000,
  members: [member(1), member(2)], withdrawnMember: member(3) });

test('defaults are a small load, HTTPS and local HTTP are accepted', () => {
  assert.deepEqual(loadConfig({ BASE_URL: 'https://test.example' }),
    { baseUrl: 'https://test.example', mode: 'unique', rps: 1, seconds: 60, vus: 100 });
  for (const host of ['localhost', '127.0.0.1', 'host.docker.internal']) {
    assert.equal(loadConfig({ BASE_URL: `http://${host}:8080`, MODE: 'single' }).mode, 'single');
  }
  assert.equal(loadConfig({ BASE_URL: 'https://test.example:443', RPS: '100', MODE: 'duplicate' }).rps, 100);
});

test('reject invalid targets, modes and numeric settings', () => {
  for (const baseUrl of ['', 'http://remote.example', 'https://test.example/path', 'https://user:pass@test.example',
    'https://test.example:0', 'https://test.example:65536']) {
    assert.throws(() => loadConfig({ BASE_URL: baseUrl }));
  }
  assert.throws(() => loadConfig({ BASE_URL: 'https://test.example', MODE: 'unknown' }));
  for (const key of ['RPS', 'VUS', 'DURATION_SECONDS']) {
    for (const value of ['0', '-1', '1.5', 'abc', '9999999999']) {
      assert.throws(() => loadConfig({ BASE_URL: 'https://test.example', [key]: value }));
    }
  }
});

test('dataset validation rejects expired, malformed and duplicate records', () => {
  validateDataset(dataset(), 1000, 60);
  for (const data of [null, {}, { ...dataset(), runId: 'bad' }, { ...dataset(), members: [] },
    { ...dataset(), withdrawnMember: null }, { ...dataset(), expiresAt: 1100 },
    { ...dataset(), members: [member(1), member(1)] }, { ...dataset(), members: [null] },
    { ...dataset(), members: [{ memberId: 'bad', token: 'x.y.z' }] },
    { ...dataset(), members: [{ ...member(1), token: null }] },
    { ...dataset(), members: [{ ...member(1), token: 'bad' }] }]) {
    assert.throws(() => validateDataset(data, 1000, 60));
  }
});

test('unique distributes requests; single keeps one member; duplicate reuses each member condition', () => {
  const data = dataset();
  const a = requestFor(data, 'unique', 0, 'case1');
  const b = requestFor(data, 'unique', 1, 'case1');
  assert.notEqual(a.member.memberId, b.member.memberId);
  assert.notEqual(a.body.query, b.body.query);
  assert.equal(requestFor(data, 'single', 3, 'case1').member.memberId, a.member.memberId);
  assert.notEqual(requestFor(data, 'single', 3, 'case1').body.query, a.body.query);
  const repeat = requestFor(data, 'duplicate', 2, 'case1');
  assert.equal(repeat.member.memberId, a.member.memberId);
  assert.equal(repeat.body.query, requestFor(data, 'duplicate', 0, 'case1').body.query);
  assert.notEqual(repeat.body.query, requestFor(data, 'duplicate', 0, 'case2').body.query);
  assert.equal(a.body.resultCount, 0);
  assert.ok(a.body.query.length <= 100);
});

test('contract checks distinguish valid recorded and consent-blocked responses', () => {
  const recorded = { recorded: true, duplicate: false, searchSessionId: member(1).memberId,
    searchedAt: '2026-11-26T00:00:00Z' };
  assert.equal(validRecorded(recorded), true);
  assert.equal(validRecorded({ ...recorded, duplicate: true }), true);
  for (const body of [null, {}, { ...recorded, duplicate: 1 }, { ...recorded, searchSessionId: null },
    { ...recorded, searchSessionId: 'bad' }, { ...recorded, searchedAt: null }, { ...recorded, searchedAt: 'bad' }]) {
    assert.ok(!validRecorded(body));
  }
  assert.equal(validNotRecorded({ recorded: false, duplicate: false, searchSessionId: null, searchedAt: null }), true);
  for (const body of [null, {}, { recorded: false, duplicate: true },
    { recorded: false, duplicate: false, searchSessionId: 'bad' },
    { recorded: false, duplicate: false, searchSessionId: null, searchedAt: 'bad' }]) {
    assert.ok(!validNotRecorded(body));
  }
});
