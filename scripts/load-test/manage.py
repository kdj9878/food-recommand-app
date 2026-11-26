#!/usr/bin/env python3
"""기존 테스트 EC2 준비·결과 회수·종료. 실제 부하는 생성된 run-k6.sh에서 직접 실행."""
import argparse
import base64
import io
import ipaddress
import json
import os
from pathlib import Path
import re
import shlex
import ssl
import subprocess
import tarfile
import time
import urllib.request

import ssm_run

REPO = Path(__file__).resolve().parents[2]
DEFAULT_WORK = REPO / 'artifacts/load-test-cli/current'
HANDOFF = REPO / 'artifacts/load-test-handoff'
REMOTE = '/opt/recommend-food-load-test'
K6 = 'grafana/k6@sha256:3d8e5c7f1d53ec59408c2ffbd9943602a0985ffcbd4a2430ec00f3ffca89796e'


def aws(service, action, *args):
    """전용 프로필만 사용하며 AWS 응답 원문을 콘솔에 출력하지 않는 경계."""
    result = subprocess.run(['aws', service, action, *args, '--profile', 'recommend-food-load-test',
                             '--region', 'ap-northeast-2', '--output', 'json', '--no-cli-pager'],
                            capture_output=True, text=True)
    if result.returncode:
        code = re.search(r'\(([A-Za-z0-9_.-]+)\)', result.stderr)
        raise RuntimeError(f'AWS {service} {action} 실패: {code.group(1) if code else "SSO 인증 또는 연결 확인 필요"}')
    return json.loads(result.stdout) if result.stdout.strip() else {}


def test_instance(instance_id):
    """테스트 태그·유형 확인 후에만 실행·중지·종료 대상으로 사용."""
    instance = aws('ec2', 'describe-instances', '--instance-ids', instance_id)['Reservations'][0]['Instances'][0]
    if {'Key': 'Environment', 'Value': 'load-test'} not in instance.get('Tags', []) or instance['InstanceType'] != 't3.medium':
        raise ValueError('테스트 인스턴스 확인 실패: 자원을 변경하지 않습니다.')
    return instance


def write_new(path, content):
    with path.open('xb') as stream:
        os.chmod(path, 0o600)
        stream.write(content)


def archive_payload(output):
    """셸 프롬프트와 전송 프레임을 제외한 gzip archive만 복원."""
    match = re.search(rb'BLOB_START\s+([A-Za-z0-9+/=\s]+)\s+BLOB_END', output)
    if not match:
        raise RuntimeError('원격 파일 회수 프레임 확인 실패')
    payload = base64.b64decode(re.sub(rb'\s+', b'', match.group(1)), validate=True)
    with tarfile.open(fileobj=io.BytesIO(payload), mode='r:gz') as archive:
        members = archive.getmembers()
        if any(not m.isfile() or Path(m.name).is_absolute() or '..' in Path(m.name).parts for m in members):
            raise RuntimeError('회수 파일 경로 검증 실패')
    return payload


def prepare(work, resume=False):
    state = json.loads((HANDOFF / 'instance.json').read_text())
    instance_id = state['instance_id']
    instance = test_instance(instance_id)
    if instance['State']['Name'] not in (['stopped', 'running'] if resume else ['stopped']):
        raise ValueError('중지된 기존 테스트 인스턴스만 준비할 수 있습니다.')
    if resume:
        previous = json.loads((work / 'state.json').read_text())
        if previous['instance_id'] != instance_id or previous['security_group_id'] != state['security_group_id']:
            raise ValueError('기존 준비 대상 불일치')
        if {p.name for p in work.iterdir()} != {'state.json'}:
            raise ValueError('resume은 상태 파일만 남은 배포 단계 실패에만 사용합니다.')
    elif work.exists():
        raise FileExistsError('기존 결과·키 보존: --workdir에 새로운 경로를 지정하세요.')
    image = json.loads((HANDOFF / 'status.json').read_text())['ecr_image_tag']
    if not re.fullmatch(r'[0-9a-f]{40}', image):
        raise ValueError('배포 이미지 버전 확인 필요')
    account = aws('sts', 'get-caller-identity')['Account']
    if not resume:
        work.mkdir(mode=0o700, parents=True)
    started = False
    try:
        print('1/5 기존 테스트 EC2 재시작', flush=True)
        if instance['State']['Name'] == 'stopped':
            aws('ec2', 'start-instances', '--instance-ids', instance_id)
        started = True
        aws('ec2', 'wait', 'instance-running', '--instance-ids', instance_id)
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            info = aws('ssm', 'describe-instance-information', '--filters', 'Key=InstanceIds,Values=' + instance_id)
            if any(i['PingStatus'] == 'Online' for i in info['InstanceInformationList']):
                break
            time.sleep(3)
        else:
            raise TimeoutError('SSM 온라인 대기 시간 초과')
        instance = test_instance(instance_id)
        address = str(ipaddress.IPv4Address(instance['PublicIpAddress']))
        group_id = state['security_group_id']
        group = aws('ec2', 'describe-security-groups', '--group-ids', group_id)['SecurityGroups'][0]
        if {'Key': 'Environment', 'Value': 'load-test'} not in group.get('Tags', []) or group['IpPermissions']:
            raise ValueError('테스트 보안 그룹의 태그·기존 인바운드 검토 필요')
        local_state = {**state, 'address': address, 'image_tag': image,
                       'volume_ids': [b['Ebs']['VolumeId'] for b in instance['BlockDeviceMappings'] if 'Ebs' in b]}
        if not resume:
            write_new(work / 'state.json', json.dumps(local_state, indent=2).encode())
        elif previous['image_tag'] != image or previous['volume_ids'] != local_state['volume_ids']:
            raise ValueError('기존 이미지·볼륨 불일치')
        buffer = io.BytesIO()
        with tarfile.open(fileobj=buffer, mode='w:gz') as archive:
            for name in ['deploy/load-test-stack.py', 'deploy/load-test-monitor.py', 'scripts/prepare_search_load_test.py']:
                archive.add(REPO / name, arcname=Path(name).name)
        payload = base64.encodebytes(buffer.getvalue()).decode()
        registry = account + '.dkr.ecr.ap-northeast-2.amazonaws.com'
        print('2/5 테스트 전용 설정·TLS·컨테이너·합성 데이터 배포 (수 분 소요)', flush=True)
        script = f'''set -euo pipefail
umask 077
cloud-init status --wait >/dev/null
{'test -f ' + REMOTE + '/runtime/public-metadata.json' if resume else 'test ! -e ' + REMOTE}
{'true' if resume else 'mkdir -m 700 ' + REMOTE}
base64 -d <<'ARCHIVE' | tar -xz -C {REMOTE}
{payload}ARCHIVE
python3 {REMOTE}/load-test-stack.py --root {REMOTE}/runtime --address {address} --registry {registry} --image-tag {image} --fixture-source {REMOTE}/prepare_search_load_test.py {'--resume' if resume else ''}
test ! -e {REMOTE}/runtime/metrics.ndjson
nohup python3 {REMOTE}/load-test-monitor.py >{REMOTE}/runtime/monitor.stderr 2>&1 &
echo $! >{REMOTE}/runtime/monitor.pid
'''
        ssm_run.run(instance_id, script, timeout=1200)
        print('3/5 토큰·테스트 CA를 비공개 파일로 회수', flush=True)
        output = ssm_run.run(instance_id, f'''set -eu
printf '\\nBLOB_START\\n'
tar -cz -C {REMOTE}/runtime bundle/testdata.json tls/ca.crt public-metadata.json | base64
printf '\\nBLOB_END\\n'
''')
        payload = archive_payload(output)
        expected = {'bundle/testdata.json': 'testdata.json', 'tls/ca.crt': 'ca.crt', 'public-metadata.json': 'server.json'}
        with tarfile.open(fileobj=io.BytesIO(payload), mode='r:gz') as archive:
            if {m.name for m in archive.getmembers()} != set(expected):
                raise RuntimeError('회수 파일 목록 불일치')
            for name, destination in expected.items():
                write_new(work / destination, archive.extractfile(name).read())
        print('4/5 로컬 PC IP의 HTTPS 443만 허용', flush=True)
        with urllib.request.urlopen('https://checkip.amazonaws.com', timeout=10) as response:
            client_ip = str(ipaddress.IPv4Address(response.read().decode().strip()))
        permission = [{'IpProtocol': 'tcp', 'FromPort': 443, 'ToPort': 443,
                       'IpRanges': [{'CidrIp': client_ip + '/32', 'Description': 'Local load-test client'}]}]
        aws('ec2', 'authorize-security-group-ingress', '--group-id', group_id, '--ip-permissions', json.dumps(permission))
        print('5/5 인증서·서버 표시 확인', flush=True)
        context = ssl.create_default_context(cafile=str(work / 'ca.crt'))
        with urllib.request.urlopen('https://' + address + '/actuator/health', context=context, timeout=15) as response:
            run_id = json.loads((work / 'testdata.json').read_text())['runId']
            if response.status != 200 or response.headers.get('X-Load-Test-Id') != run_id:
                raise RuntimeError('테스트 대상 표시 불일치')
        write_runner(work, address)
        write_new(work / 'prepared.json', b'{"ready":true}\n')
        print('준비 완료. 부하는 아직 보내지 않았습니다. 아래 명령으로 직접 실행하세요:', flush=True)
        print(f'bash {shlex.quote(str(work / "run-k6.sh"))} unique 1 60')
        print(f'종료: python3 scripts/load-test/manage.py finish --workdir {shlex.quote(str(work))}')
    except BaseException:
        if started:
            print('준비 중단: 테스트 EC2 중지 시도, 기존 키·데이터·파일 보존', flush=True)
            try:
                test_instance(instance_id)
                aws('ec2', 'stop-instances', '--instance-ids', instance_id)
            except Exception:
                print('자동 중지 확인 실패: AWS 콘솔에서 테스트 EC2 상태를 확인하세요.', flush=True)
        raise


def write_runner(work, address):
    script = f'''#!/usr/bin/env bash
set -euo pipefail
umask 077
work={shlex.quote(str(work))}
mkdir -p "$work/results"
result=$(mktemp -d "$work/results/run.XXXXXX")
echo "결과 디렉터리: $result"
docker run --rm --user "$(id -u):$(id -g)" \\
  --mount "type=bind,src={REPO}/scripts/load-test,dst=/scripts,readonly" \\
  --mount "type=bind,src=$work/testdata.json,dst=/data/testdata.json,readonly" \\
  --mount "type=bind,src=$work/ca.crt,dst=/tls/ca.crt,readonly" \\
  --mount "type=bind,src=$result,dst=/output" \\
  -e BASE_URL=https://{address} -e SSL_CERT_FILE=/tls/ca.crt \\
  -e MODE="${{1:-unique}}" -e RPS="${{2:-1}}" -e DURATION_SECONDS="${{3:-60}}" -e VUS="${{VUS:-100}}" \\
  {K6} run /scripts/search-history.js
'''
    write_new(work / 'run-k6.sh', script.encode())


def finish(work):
    if (work / 'finished.json').exists():
        print('이미 결과 회수와 정리를 완료한 실행입니다.')
        return
    state = json.loads((work / 'state.json').read_text())
    instance_id = state['instance_id']
    instance = test_instance(instance_id)
    result_path = work / 'server-results.tar.gz'
    if not result_path.exists():
        if instance['State']['Name'] != 'running':
            raise ValueError('결과 회수에는 실행 중인 테스트 인스턴스가 필요합니다.')
        print('서버 지표·DB 저장 건수 회수', flush=True)
        output = ssm_run.run(instance_id, f'''set -euo pipefail
cd {REMOTE}/runtime
if test -s monitor.pid; then kill "$(cat monitor.pid)" 2>/dev/null || true; fi
docker compose -f compose.json exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -u"$MYSQL_USER" "$MYSQL_DATABASE"' <bundle/verification.sql >database.tsv
docker compose -f compose.json ps --all --format json >containers.json
test -s metrics.ndjson
printf '\\nBLOB_START\\n'
tar -cz metrics.ndjson database.tsv containers.json public-metadata.json monitor.stderr | base64
printf '\\nBLOB_END\\n'
''', timeout=600)
        write_new(result_path, archive_payload(output))
    with tarfile.open(result_path, mode='r:gz') as archive:
        required = {'metrics.ndjson', 'database.tsv', 'containers.json', 'public-metadata.json', 'monitor.stderr'}
        if {m.name for m in archive.getmembers()} != required or archive.getmember('metrics.ndjson').size == 0:
            raise RuntimeError('회수 결과 파일 검증 실패: 인스턴스를 종료하지 않습니다.')
    print('결과 파일 검증 완료. 테스트 EC2 종료', flush=True)
    volumes = state['volume_ids']
    if instance['State']['Name'] != 'terminated':
        aws('ec2', 'terminate-instances', '--instance-ids', instance_id)
    aws('ec2', 'wait', 'instance-terminated', '--instance-ids', instance_id)
    remaining = aws('ec2', 'describe-volumes', '--filters', 'Name=volume-id,Values=' + ','.join(volumes))['Volumes']
    for volume in remaining:
        if volume['State'] != 'available' or {'Key': 'Environment', 'Value': 'load-test'} not in volume.get('Tags', []):
            raise RuntimeError('남은 볼륨 수동 확인 필요')
        aws('ec2', 'delete-volume', '--volume-id', volume['VolumeId'])
        aws('ec2', 'wait', 'volume-deleted', '--volume-ids', volume['VolumeId'])
    try:
        group = aws('ec2', 'describe-security-groups', '--group-ids', state['security_group_id'])['SecurityGroups'][0]
    except RuntimeError as error:
        if 'InvalidGroup.NotFound' not in str(error):
            raise
        group = None
    if group is not None:
        if {'Key': 'Environment', 'Value': 'load-test'} not in group.get('Tags', []):
            raise ValueError('보안 그룹 정리 대상 확인 실패')
        for attempt in range(6):
            try:
                aws('ec2', 'delete-security-group', '--group-id', state['security_group_id'])
                break
            except RuntimeError as error:
                if 'DependencyViolation' not in str(error) or attempt == 5:
                    raise
                time.sleep(5)
    write_new(work / 'finished.json', b'{"instance_terminated":true,"security_group_deleted":true}\n')
    print('결과 보존 및 테스트 EC2·보안 그룹 정리 완료. SSO·IAM 역할은 재사용을 위해 유지.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['prepare', 'resume', 'finish'])
    parser.add_argument('--workdir', type=Path, default=DEFAULT_WORK)
    args = parser.parse_args()
    try:
        if args.action == 'finish':
            finish(args.workdir.resolve())
        else:
            prepare(args.workdir.resolve(), resume=args.action == 'resume')
    except (Exception, KeyboardInterrupt) as error:
        parser.exit(1, f'중단: {error}\n파일과 AWS 상태를 확인하세요. 기존 파일은 자동 삭제하지 않습니다.\n')


if __name__ == '__main__':
    main()
