#!/usr/bin/env python3
"""운영 요약의 매일 09:00 Asia/Seoul systemd 타이머 설치. 기존 환경 파일 보존."""
import argparse
import importlib.util
import os
from pathlib import Path
import subprocess
import sys
from zoneinfo import ZoneInfo

NAME = 'recommend-food-operations-report'


def configuration(sender, recipient, region, batch_zone, metadata_zone='UTC'):
    """주소·리전·메타데이터 기준 시간대를 검증한 비밀값 없는 환경 설정."""
    spec = importlib.util.spec_from_file_location('operations_report', Path(__file__).with_name('daily-operations-report.py'))
    report = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(report)
    report.email_address(sender)
    report.email_address(recipient)
    ZoneInfo(batch_zone)
    ZoneInfo(metadata_zone)
    if not report.re.fullmatch(r'[a-z]{2}(?:-[a-z]+)+-\d+', region or ''):
        raise ValueError('리전 확인 필요')
    return f'AWS_REGION={region}\nOPS_REPORT_FROM_EMAIL={sender}\nOPS_REPORT_TO_EMAIL={recipient}\nOPS_REPORT_BATCH_TIME_ZONE={batch_zone}\nOPS_REPORT_METADATA_TIME_ZONE={metadata_zone}\n'


def preserve_or_create(path, content, mode):
    """기존 파일은 같은 내용일 때만 재사용. 값 변경·덮어쓰기는 운영자 별도 수정."""
    if path.exists():
        if path.read_text() != content:
            raise ValueError('기존 설정이 다릅니다. 대상 파일을 검토·수정한 뒤 재시도하세요.')
        return
    path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    with open(path, 'x', encoding='utf-8', opener=lambda p, flags: os.open(p, flags, mode)) as stream:
        stream.write(content)


def install(directory, config_file, sender, recipient, region, batch_zone, metadata_zone='UTC'):
    """기존 설정과 전용 unit을 보존하며 타이머 활성화. 밀린 예약은 즉시 실행될 수 있음."""
    content = configuration(sender, recipient, region, batch_zone, metadata_zone)
    script = Path(__file__).with_name('daily-operations-report.py').resolve()
    config = str(config_file.resolve())
    if any(character.isspace() or character in '\\"' for character in config):
        raise ValueError('환경 파일 경로에 공백·따옴표·역슬래시 사용 불가')
    executable = str(script).replace('\\', '\\\\').replace('"', '\\"')
    service = f'''[Unit]
Description=Meochuri daily operations email
After=docker.service network-online.target
Wants=network-online.target
StartLimitIntervalSec=1h
StartLimitBurst=3

[Service]
Type=oneshot
EnvironmentFile={config}
Environment=AWS_CONFIG_FILE=/dev/null AWS_SHARED_CREDENTIALS_FILE=/dev/null AWS_PAGER=
ExecStart=/usr/bin/python3 "{executable}" --send
StateDirectory={NAME}
StateDirectoryMode=0700
UMask=0077
TimeoutStartSec=240
Restart=on-failure
RestartSec=5m
NoNewPrivileges=true
PrivateTmp=true
ProtectHome=true
ProtectSystem=strict
'''
    timer = f'''[Unit]
Description=Meochuri operations report at 09:00 Asia/Seoul

[Timer]
OnCalendar=*-*-* 09:00:00 Asia/Seoul
AccuracySec=1s
Persistent=true
Unit={NAME}.service

[Install]
WantedBy=timers.target
'''
    # 기존 설정 충돌은 unit 설치·활성화 전에 확인
    files = [(config_file, content, 0o600), (directory / f'{NAME}.service', service, 0o644),
             (directory / f'{NAME}.timer', timer, 0o644)]
    for path, text, _ in files:
        if path.exists() and path.read_text() != text:
            raise ValueError('기존 운영 요약 설정이 다릅니다. 보존한 파일을 먼저 확인하세요.')
    for path, text, mode in files:
        preserve_or_create(path, text, mode)
    subprocess.run(['systemctl', 'daemon-reload'], check=True, capture_output=True)
    subprocess.run(['systemctl', 'enable', '--now', f'{NAME}.timer'], check=True, capture_output=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('install', 'disable'))
    parser.add_argument('--from-email', default=os.environ.get('OPS_REPORT_FROM_EMAIL'))
    parser.add_argument('--to-email', default=os.environ.get('OPS_REPORT_TO_EMAIL'))
    parser.add_argument('--region', default=os.environ.get('AWS_REGION', 'ap-northeast-2'))
    parser.add_argument('--batch-time-zone', default=os.environ.get('OPS_REPORT_BATCH_TIME_ZONE', 'UTC'),
                        help='기존 설정 호환용 메타데이터 시간대 fallback. 배치 예약은 Asia/Seoul 고정')
    parser.add_argument('--metadata-time-zone', default=os.environ.get('OPS_REPORT_METADATA_TIME_ZONE', 'UTC'))
    parser.add_argument('--unit-directory', type=Path, default=Path('/etc/systemd/system'))
    parser.add_argument('--config-file', type=Path, default=Path('/etc/recommend-food/operations-report.env'))
    args = parser.parse_args()
    try:
        if args.action == 'disable':
            if (args.unit_directory / f'{NAME}.timer').exists():
                subprocess.run(['systemctl', 'disable', '--now', f'{NAME}.timer'], check=True, capture_output=True)
            print('운영 요약 예약 중지. 환경 파일·발송 기록 보존.')
        else:
            install(args.unit_directory, args.config_file, args.from_email, args.to_email, args.region, args.batch_time_zone, args.metadata_time_zone)
            print('운영 요약 타이머 설정 완료: 매일 09:00 Asia/Seoul')
    except Exception:
        print('운영 요약 설치 실패: 주소·기존 설정·systemd 권한을 확인하세요.', file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
