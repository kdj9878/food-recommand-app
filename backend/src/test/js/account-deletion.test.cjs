const { test } = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const vm = require('node:vm');
const source = readFileSync(resolve(__dirname, '../../main/resources/static/account-deletion.js'), 'utf8');

function page({ sdk = true, clientId = 'public-test-client', initializationFails = false } = {}) {
  const elements = Object.fromEntries(['deletion-form', 'confirm-deletion', 'delete-account', 'status', 'google-sign-in']
    .map(id => [id, { checked: false, disabled: true, textContent: '', listeners: {},
      addEventListener(name, callback) { this.listeners[name] = callback; } }]));
  const calls = [];
  let settings;
  let request = async () => ({ status: 204 });
  vm.runInNewContext(source, {
    document: { getElementById: id => elements[id], querySelector: () => ({ content: clientId }) },
    window: { google: sdk ? { accounts: { id: {
      initialize(options) { if (initializationFails) throw new Error('SDK failed'); settings = options; }, renderButton() {},
    } } } : undefined },
    fetch(...args) { calls.push(args); return request(...args); },
    AbortSignal,
  }, { filename: resolve(__dirname, '../../main/resources/static/account-deletion.js') });
  return { elements, calls, settings,
    authenticate(value = 'synthetic-id-token') { settings.callback({ credential: value }); },
    confirm() { elements['confirm-deletion'].checked = true; elements['confirm-deletion'].listeners.change(); },
    submit() { return elements['deletion-form'].listeners.submit({ preventDefault() {} }); },
    respond(callback) { request = callback; } };
}

test('Google sign-in alone never deletes; explicit confirmation is required', async () => {
  const p = page();
  assert.equal(p.settings.auto_select, false);
  await p.submit();
  p.authenticate();
  await p.submit();
  assert.equal(p.calls.length, 0);
  assert.equal(p.elements['delete-account'].disabled, true);
  p.confirm();
  assert.equal(p.elements['delete-account'].disabled, false);
  await p.submit();
  assert.equal(p.calls.length, 1);
  const [url, options] = p.calls[0];
  assert.equal(url, '/account-deletion/google');
  assert.equal(options.method, 'POST');
  assert.equal(options.credentials, 'omit');
  assert.equal(options.cache, 'no-store');
  assert.deepEqual(JSON.parse(options.body), { idToken: 'synthetic-id-token', confirmDeletion: true });
  assert.match(p.elements.status.textContent, /탈퇴가 완료/);
  assert.equal(p.elements['delete-account'].disabled, true);
  await p.submit();
  assert.equal(p.calls.length, 1);
});

test('changing Google account resets deletion confirmation', async () => {
  const p = page(); p.authenticate(); p.confirm(); p.authenticate('another-token');
  assert.equal(p.elements['confirm-deletion'].checked, false);
  await p.submit();
  assert.equal(p.calls.length, 0);
});

test('duplicate submit while the request is pending sends only once', async () => {
  const p = page(); let complete;
  p.respond(() => new Promise(resolve => { complete = resolve; }));
  p.authenticate(); p.confirm(); const pending = p.submit(); await p.submit();
  assert.equal(p.calls.length, 1); assert.equal(p.elements['delete-account'].disabled, true);
  p.authenticate('another-account-while-pending');
  assert.match(p.elements.status.textContent, /처리하고/);
  assert.equal(p.elements['google-sign-in'].inert, true);
  complete({ status: 204 }); await pending;
  assert.equal(p.elements['google-sign-in'].inert, false);
});

for (const result of [401, 500, 200, 'network']) {
  test(`failed deletion (${result}) never claims completion and requires fresh proof`, async () => {
    const p = page();
    p.respond(async () => { if (result === 'network') throw new Error('private server details'); return { status: result }; });
    p.authenticate(); p.confirm(); await p.submit();
    assert.match(p.elements.status.textContent, /삭제 완료를 확인하지 못/);
    assert.doesNotMatch(p.elements.status.textContent, /private server details/);
    p.confirm(); await p.submit(); assert.equal(p.calls.length, 1);
  });
}

test('empty proof cannot enable deletion', async () => {
  const p = page();
  for (const invalid of ['', null, 42]) { p.authenticate(invalid); p.confirm(); await p.submit(); }
  assert.equal(p.calls.length, 0); assert.equal(p.elements['delete-account'].disabled, true);
});

test('blocked Google SDK or missing client configuration leaves deletion disabled', async () => {
  for (const options of [{ sdk: false }, { clientId: '' }, { initializationFails: true }]) {
    const p = page(options); p.confirm(); await p.submit();
    assert.equal(p.calls.length, 0); assert.match(p.elements.status.textContent, /준비하지 못/);
    assert.equal(p.elements['delete-account'].disabled, true);
  }
});
