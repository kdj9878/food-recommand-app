(() => {
  'use strict';
  const form = document.getElementById('deletion-form');
  const confirmation = document.getElementById('confirm-deletion');
  const button = document.getElementById('delete-account');
  const status = document.getElementById('status');
  const signIn = document.getElementById('google-sign-in');
  let credential = null;
  let pending = false;

  /** 본인 확인·삭제 확인과 진행 상태에 따른 삭제 버튼 활성화. */
  function updateButton() {
    button.disabled = !credential || !confirmation.checked || pending;
    signIn.inert = pending;
  }

  /** Google 응답의 ID Token을 현재 페이지 메모리에만 보관. */
  function authenticated(response) {
    if (pending) return;
    credential = typeof response.credential === 'string' && response.credential ? response.credential : null;
    confirmation.checked = false;
    status.textContent = credential
      ? 'Google 계정 확인을 마쳤습니다. 삭제 범위를 확인하고 삭제 버튼을 누르세요.'
      : 'Google 본인 확인을 완료하지 못했습니다. 다시 시도해 주세요.';
    updateButton();
  }

  confirmation.addEventListener('change', updateButton);
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    if (!credential || !confirmation.checked || pending) return;
    pending = true;
    updateButton();
    status.textContent = '계정 삭제를 처리하고 있습니다. 창을 닫지 마세요.';
    try {
      const response = await fetch('/account-deletion/google', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'omit',
        cache: 'no-store',
        signal: AbortSignal.timeout(20000),
        body: JSON.stringify({ idToken: credential, confirmDeletion: true }),
      });
      if (response.status !== 204) throw new Error('Deletion was not completed');
      credential = null;
      confirmation.checked = false;
      status.textContent = '계정 삭제 요청을 처리했습니다. 해당 Google 계정의 메추리 계정이 있었다면 탈퇴가 완료되었습니다.';
    } catch {
      credential = null;
      confirmation.checked = false;
      status.textContent = '삭제 완료를 확인하지 못했습니다. Google 본인 확인 후 다시 시도하거나 고객지원으로 문의해 주세요.';
    } finally {
      pending = false;
      updateButton();
    }
  });

  const googleId = window.google?.accounts?.id;
  const clientId = document.querySelector('meta[name="google-client-id"]').content;
  if (!googleId || !clientId) {
    status.textContent = 'Google 본인 확인을 준비하지 못했습니다. 페이지를 새로고침하거나 고객지원으로 문의해 주세요.';
    return;
  }
  try {
    googleId.initialize({ client_id: clientId, callback: authenticated, auto_select: false });
    googleId.renderButton(signIn, { theme: 'outline', size: 'large' });
    status.textContent = '메추리에 가입한 Google 계정으로 본인 확인을 진행하세요.';
  } catch {
    status.textContent = 'Google 본인 확인을 준비하지 못했습니다. 페이지를 새로고침하거나 고객지원으로 문의해 주세요.';
  }
})();
