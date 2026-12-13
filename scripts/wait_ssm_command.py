"""SSM 명령을 재전송하지 않고 최종 상태까지 대기. 조회·대기 실패는 결과 미확정으로 구분."""
import argparse
import json
import os
import re
import subprocess
import time


QUERY = ('{Status:Status,StatusDetails:StatusDetails,ResponseCode:ResponseCode,'
         'Output:StandardOutputContent,Error:StandardErrorContent}')
RUNNING = {'Pending', 'InProgress', 'Delayed', 'Cancelling'}
FAILED = {'Failed', 'Cancelled', 'TimedOut'}


def uncertain(reason, last):
    """서버 실행 중단·재전송 없이 결과 미확정 종료 코드 2 반환."""
    print('SSM 배포 결과 미확정: ' + reason + '. 서버 최종 상태 확인 전 재배포하지 마세요.', flush=True)
    if last is not None:
        print(json.dumps(last, ensure_ascii=False), flush=True)
    return 2


def wait(command_id, instance_id, timeout_seconds=1200, poll_seconds=5):
    """단일 AWS-RunShellScript 명령의 성공 0·서버 실패 1·결과 미확정 2 반환."""
    if timeout_seconds <= 0 or poll_seconds <= 0:
        raise ValueError('대기 상한과 조회 간격은 양수여야 합니다.')
    deadline = time.monotonic() + timeout_seconds
    last = None
    previous = None
    while True:
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            return uncertain('완료 대기 상한 초과', last)
        try:
            result = subprocess.run(
                ['aws', 'ssm', 'get-command-invocation', '--command-id', command_id,
                 '--instance-id', instance_id, '--query', QUERY, '--output', 'json', '--no-cli-pager',
                 '--cli-connect-timeout', '5', '--cli-read-timeout', '10'],
                capture_output=True, text=True, timeout=min(20, remaining),
                env=dict(os.environ, AWS_MAX_ATTEMPTS='1', AWS_PAGER='', AWS_CLI_AUTO_PROMPT='off'),
            )
        except subprocess.TimeoutExpired:
            # 개별 조회 지연은 전체 상한 안에서 재조회하며 원격 명령은 그대로 유지
            result = None
        except OSError:
            return uncertain('AWS CLI 실행 불가', last)
        if result is not None:
            if result.returncode:
                error = re.search(r'An error occurred \(([A-Za-z0-9_]+)\)', result.stderr)
                # 접수 직후 결과가 아직 보이지 않는 SSM eventual consistency 허용
                if not error or error[1] != 'InvocationDoesNotExist':
                    return uncertain('상태 조회 실패' + (' (' + error[1] + ')' if error else ''), last)
            else:
                try:
                    invocation = json.loads(result.stdout)
                except json.JSONDecodeError:
                    return uncertain('잘못된 상태 조회 응답', last)
                if (not isinstance(invocation, dict) or not isinstance(invocation.get('Status'), str)
                        or invocation['Status'] not in RUNNING | FAILED | {'Success'}):
                    return uncertain('알 수 없는 명령 상태', last)
                last = {key: invocation.get(key) for key in ('Status', 'StatusDetails', 'ResponseCode', 'Output', 'Error')}
                status = invocation['Status']
                if status != previous:
                    print('SSM 명령 상태: ' + status, flush=True)
                    previous = status
                if status == 'Success':
                    if type(invocation.get('ResponseCode')) is not int or invocation['ResponseCode'] != 0:
                        return uncertain('성공 상태와 종료 코드 불일치', last)
                    return 0
                if status in FAILED:
                    print('SSM 서버 명령 실패: ' + status, flush=True)
                    print(json.dumps(last, ensure_ascii=False), flush=True)
                    return 1
        remaining = deadline - time.monotonic()
        if remaining > 0:
            time.sleep(min(poll_seconds, remaining))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--command-id', required=True)
    parser.add_argument('--instance-id', required=True)
    parser.add_argument('--timeout-seconds', type=int, default=1200)
    args = parser.parse_args()
    if args.timeout_seconds <= 0:
        parser.error('--timeout-seconds는 양수여야 합니다.')
    return wait(args.command_id, args.instance_id, args.timeout_seconds)


if __name__ == '__main__':
    raise SystemExit(main())
