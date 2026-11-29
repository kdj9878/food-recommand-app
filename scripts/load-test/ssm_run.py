"""SSM 셸에서 명령 echo·history를 끄고 스크립트를 실행하는 로컬 전송 도구."""
import base64
import os
import pty
import re
import select
import subprocess
import termios
import time
import uuid


def run(target, script, timeout=600, profile='recommend-food-load-test'):
    """원격 stdout만 메모리로 반환. 원격 키·토큰 회수 결과를 콘솔에 출력하지 않는 계약."""
    master, slave = pty.openpty()
    attrs = termios.tcgetattr(slave)
    attrs[3] &= ~termios.ECHO
    termios.tcsetattr(slave, termios.TCSANOW, attrs)
    process = subprocess.Popen(['aws', 'ssm', 'start-session', '--target', target,
                                '--profile', profile, '--region', 'ap-northeast-2'],
                               stdin=slave, stdout=slave, stderr=slave, close_fds=True)
    os.close(slave)
    nonce = uuid.uuid4().hex
    buffer = bytearray()
    deadline = time.monotonic() + timeout

    def send(data):
        encoded = data.encode()
        while encoded:
            sent = os.write(master, encoded[:2048])
            encoded = encoded[sent:]

    def receive(pattern):
        while time.monotonic() < deadline:
            match = re.search(pattern, buffer)
            if match:
                return match
            if process.poll() is not None:
                raise RuntimeError('SSM session ended before script completion')
            if select.select([master], [], [], 1)[0]:
                try:
                    block = os.read(master, 65536)
                except OSError:
                    raise RuntimeError('SSM transport closed') from None
                buffer.extend(block)
                if len(buffer) > 20_000_000:
                    raise RuntimeError('SSM output limit exceeded')
        raise TimeoutError('SSM command timed out')

    try:
        receive(rb'(sh-[0-9.]+[$#]|\$ |# )')
        send("stty -echo; unset HISTFILE; set +o history; printf '\\n%s%s\\n' 'READY_' '" + nonce + "'\n")
        receive(('READY_' + nonce).encode())
        buffer.clear()
        payload = base64.encodebytes(script.encode()).decode()
        send("base64 -d <<'LOAD_TEST_PAYLOAD' | sudo bash\n" + payload +
             "LOAD_TEST_PAYLOAD\nstatus=$?; printf '\\n%s%s:%s\\n' 'DONE_' '" + nonce + "' \"$status\"\n")
        done = receive(('DONE_' + nonce + r':([0-9]+)').encode())
        output = bytes(buffer[:done.start()])
        if int(done.group(1)):
            raise RuntimeError('Remote script failed with status ' + done.group(1).decode())
        return output
    finally:
        if process.poll() is None:
            try:
                send('stty echo; exit\n')
                process.wait(timeout=5)
            except (OSError, subprocess.TimeoutExpired):
                process.terminate()
        os.close(master)
