#!/usr/bin/env python3
"""새 테스트 EC2 내부에서만 격리된 스택·데이터·TLS 생성. 기존 경로 덮어쓰기 금지."""
import argparse
import base64
from datetime import datetime, timezone
import importlib.util
import ipaddress
import json
from pathlib import Path
import secrets
import re
import subprocess
import uuid


def command(*args, input=None):
    result = subprocess.run(args, input=input, text=True, capture_output=True)
    if result.returncode:
        raise RuntimeError(f"Command failed: {args[0]} {args[1] if len(args) > 1 else ''}")
    return result.stdout


def synthetic_sso():
    """외부 로그인에 사용할 수 없는 테스트 식별자와 새 EC 키 구성."""
    pem = command('openssl', 'genpkey', '-algorithm', 'EC', '-pkeyopt', 'ec_paramgen_curve:P-256')
    key = ''.join(pem.splitlines()[1:-1])
    return ('APPLE_CLIENT_ID=load-test.invalid\nAPPLE_TEAM_ID=LOADTEST00\nAPPLE_KEY_ID=LOADTEST00\n'
            f'APPLE_PRIVATE_KEY={key}\n')


def configure(root, address, registry, image_tag, fixture_source):
    """테스트 전용 새 경로와 무작위 키 사용. 운영 Secret 접근 없는 구성."""
    ipaddress.IPv4Address(address)
    if not registry.endswith('.dkr.ecr.ap-northeast-2.amazonaws.com'):
        raise ValueError('Seoul ECR registry required')
    root.mkdir(mode=0o700, exist_ok=False)
    spec = importlib.util.spec_from_file_location('fixture', fixture_source)
    fixture = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(fixture)
    fixture.prepare(root / 'bundle', 100, '2026-09-01', datetime.now(timezone.utc))
    run_id = json.loads((root / 'bundle/testdata.json').read_text())['runId']

    def write(name, text):
        path = root / name
        with path.open('x') as stream:
            path.chmod(0o600)
            stream.write(text)

    db_password = secrets.token_hex(32)
    redis_password = secrets.token_hex(32)
    common = (synthetic_sso() + f'DB_USERNAME=recommend_food\nDB_PASSWORD={db_password}\nREDIS_PASSWORD={redis_password}\n'
              'HISTORY_USAGE_CONSENT_POLICY_VERSION=2026-09-01\n'
              'APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v1\n'
              f'APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1={base64.b64encode(secrets.token_bytes(32)).decode()}\n')
    write('mysql.env', f'MYSQL_DATABASE=food-recommend-service\nMYSQL_USER=recommend_food\nMYSQL_PASSWORD={db_password}\n'
          f'MYSQL_ROOT_PASSWORD={secrets.token_hex(32)}\nTZ=Asia/Seoul\n')
    write('redis.env', f'REDIS_PASSWORD={redis_password}\n')
    write('backend.env', common + 'GOOGLE_SERVER_CLIENT_ID=load-test.invalid\nFOOD_IMAGES_BASE_URL=https://load-test.invalid\n')
    disabled = ['APPLE_CREDENTIAL_REENCRYPTION', 'APPLE_TOKEN_REVOCATION', 'MEMBER_TOMBSTONE_RETENTION',
                'MEMBER_REFRESH_TOKEN_RETENTION', 'MUKBANG_COLLECTION', 'MUKBANG_SEARCH_RESULT_RETENTION',
                'FOOD_SEARCH_HISTORY_RETENTION', 'FOOD_RECOMMENDATION_QUALITY_AGGREGATION',
                'FOOD_RECOMMENDATION_QUALITY_RETENTION', 'FOOD_SEARCH_PREFERENCE_AGGREGATION']
    write('batch.env', common + ''.join(f'{name}_ENABLED=false\n' for name in disabled))
    tls = root / 'tls'
    tls.mkdir(mode=0o700)
    command('openssl', 'req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '1',
            '-keyout', str(tls / 'ca.key'), '-out', str(tls / 'ca.crt'), '-subj', '/CN=Load Test CA',
            '-addext', 'basicConstraints=critical,CA:TRUE', '-addext', 'keyUsage=critical,keyCertSign,cRLSign')
    command('openssl', 'req', '-new', '-newkey', 'rsa:2048', '-nodes', '-keyout', str(tls / 'server.key'),
            '-out', str(tls / 'server.csr'), '-subj', '/CN=Load Test Server')
    write('tls/extensions', f'subjectAltName=IP:{address}\nbasicConstraints=CA:FALSE\nextendedKeyUsage=serverAuth\n')
    command('openssl', 'x509', '-req', '-in', str(tls / 'server.csr'), '-CA', str(tls / 'ca.crt'),
            '-CAkey', str(tls / 'ca.key'), '-CAcreateserial', '-days', '1', '-sha256',
            '-extfile', str(tls / 'extensions'), '-out', str(tls / 'server.crt'))
    for path in tls.iterdir():
        path.chmod(0o600)
    write('nginx.conf', f'''server {{
  listen 443 ssl;
  server_name _;
  ssl_certificate /etc/nginx/tls/server.crt;
  ssl_certificate_key /etc/nginx/tls/server.key;
  ssl_protocols TLSv1.2 TLSv1.3;
  ssl_session_cache shared:SSL:10m;
  ssl_session_timeout 1d;
  ssl_session_tickets off;
  add_header X-Load-Test-Id "{run_id}" always;
  location = /actuator/health {{ proxy_pass http://backend:8080; }}
  location ~* "^/actuator(?:/|;|$)" {{ return 404; }}
  location / {{
    proxy_pass http://backend:8080;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_connect_timeout 5s;
    proxy_read_timeout 30s;
  }}
}}
''')
    logs = {'driver': 'json-file', 'options': {'max-size': '10m', 'max-file': '5'}}
    def service(image, memory):
        return {'image': image, 'restart': 'unless-stopped', 'mem_limit': memory, 'logging': logs}
    mysql = service('mysql:8.4', '1g')
    mysql.update(env_file=['mysql.env'], volumes=['mysql-data:/var/lib/mysql'],
                 command=['--character-set-server=utf8mb4', '--collation-server=utf8mb4_unicode_ci',
                          '--innodb-buffer-pool-size=512M', '--max-connections=100'],
                 healthcheck={'test': ['CMD-SHELL', 'MYSQL_PWD="$$MYSQL_ROOT_PASSWORD" mysqladmin ping -h 127.0.0.1 -uroot --silent'],
                              'interval': '5s', 'timeout': '3s', 'retries': 30})
    redis = service('redis:7.4', '256m')
    redis.update(env_file=['redis.env'], volumes=['redis-data:/data'],
                 command=['sh', '-c', 'exec redis-server --appendonly yes --appendfsync everysec --requirepass "$$REDIS_PASSWORD" --maxmemory 192mb --maxmemory-policy allkeys-lru'])
    db_url = 'jdbc:mysql://mysql:3306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8'
    backend = service(f'{registry}/recommend-food-backend:{image_tag}', '1g')
    backend.update(env_file=['backend.env', 'bundle/backend-auth.env'],
                   environment={'SPRING_PROFILES_ACTIVE': 'prod', 'DB_URL': db_url, 'REDIS_HOST': 'redis'},
                   ports=['127.0.0.1:8080:8080'], depends_on={'mysql': {'condition': 'service_healthy'}, 'redis': {'condition': 'service_started'}},
                   healthcheck={'test': ['CMD', 'wget', '-q', '--spider', 'http://localhost:8080/actuator/health'],
                                'interval': '5s', 'timeout': '3s', 'retries': 36, 'start_period': '40s'})
    batch = service(f'{registry}/recommend-food-batch:{image_tag}', '1g')
    batch.update(env_file=['batch.env'], environment={'SPRING_PROFILES_ACTIVE': 'prod', 'DB_URL': db_url, 'REDIS_HOST': 'redis'},
                 ports=['127.0.0.1:8081:8081'], depends_on={'backend': {'condition': 'service_healthy'}},
                 healthcheck={'test': ['CMD', 'wget', '-q', '--spider', 'http://localhost:8081/actuator/health'],
                              'interval': '5s', 'timeout': '3s', 'retries': 36, 'start_period': '40s'})
    nginx = service('nginx:1.28-alpine', '128m')
    nginx.update(ports=['443:443'], volumes=['./nginx.conf:/etc/nginx/conf.d/default.conf:ro', './tls:/etc/nginx/tls:ro'],
                 depends_on={'backend': {'condition': 'service_healthy'}})
    compose = {'name': 'food-load-test', 'services': {'mysql': mysql, 'redis': redis, 'backend': backend, 'batch': batch, 'nginx': nginx},
               'volumes': {'mysql-data': {}, 'redis-data': {}}}
    write('compose.json', json.dumps(compose, indent=2) + '\n')
    write('public-metadata.json', json.dumps({'runId': run_id, 'imageTag': image_tag, 'historicalSessions': 100000,
                                            'batchSchedulersEnabled': False}) + '\n')


def history_sql(dataset):
    """명시한 합성 회원당 과거 검색 1,000건을 추가하는 MySQL SQL."""
    ids = ','.join(f"UNHEX('{uuid.UUID(m['memberId']).hex}')" for m in dataset['members'])
    if not ids:
        raise ValueError('Historical fixture needs members')
    return f'''SET SESSION time_zone='+00:00';
INSERT INTO food_search_sessions
 (id,category_codes,condition_fingerprint,cuisine_type_codes,member_id,normalized_query,query,result_count,searched_at,tag_codes)
WITH load_digits(n) AS (
 SELECT 0 UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
)
SELECT UUID_TO_BIN(UUID()),'',SHA2(CONCAT(HEX(p.id),a.n,b.n,c.n),256),'',p.id,
 'historical synthetic','historical synthetic',0,
 TIMESTAMP('2026-11-01 00:00:00') + INTERVAL (a.n*100+b.n*10+c.n) MINUTE,''
FROM member_profiles p CROSS JOIN load_digits a CROSS JOIN load_digits b CROSS JOIN load_digits c
WHERE p.id IN ({ids});
SELECT COUNT(*) FROM food_search_sessions;
'''


def resume_configuration(root, address, image_tag):
    """기존 키·데이터 보존. 누락 SSO 항목만 추가하고 새 IP 인증서 발급."""
    ipaddress.IPv4Address(address)
    metadata = json.loads((root / 'public-metadata.json').read_text())
    dataset = json.loads((root / 'bundle/testdata.json').read_text())
    if metadata['imageTag'] != image_tag or metadata['runId'] != dataset['runId']:
        raise ValueError('Existing deployment identity mismatch')
    if dataset['expiresAt'] <= datetime.now(timezone.utc).timestamp() + 600:
        raise ValueError('Existing tokens expired or expire within 10 minutes; preserve bundle and diagnose')
    fields = {'APPLE_CLIENT_ID', 'APPLE_TEAM_ID', 'APPLE_KEY_ID', 'APPLE_PRIVATE_KEY'}
    addition = None
    for name in ['backend.env', 'batch.env']:
        path = root / name
        present = {line.partition('=')[0] for line in path.read_text().splitlines()} & fields
        if present and present != fields:
            raise ValueError('Partial existing SSO settings require review')
        if not present:
            if addition is None:
                addition = synthetic_sso()
            with path.open('a') as stream:
                stream.write('\n' + addition)
    tls = root / 'tls'
    certificate = tls / f'server-{address}.crt'
    if not certificate.exists():
        extensions = tls / f'extensions-{address}'
        if not extensions.exists():
            with extensions.open('x') as stream:
                stream.write(f'subjectAltName=IP:{address}\nbasicConstraints=CA:FALSE\nextendedKeyUsage=serverAuth\n')
            extensions.chmod(0o600)
        command('openssl', 'x509', '-req', '-in', str(tls / 'server.csr'), '-CA', str(tls / 'ca.crt'),
                '-CAkey', str(tls / 'ca.key'), '-CAcreateserial', '-days', '1', '-sha256',
                '-extfile', str(extensions), '-out', str(certificate))
        certificate.chmod(0o600)
    nginx = root / 'nginx.conf'
    original = nginx.read_text()
    updated, count = re.subn(r'ssl_certificate /etc/nginx/tls/server[^;]*;',
                            f'ssl_certificate /etc/nginx/tls/{certificate.name};', original)
    if count != 1:
        raise ValueError('Existing test TLS configuration requires review')
    if updated != original:
        nginx.write_text(updated)


def deploy(root, registry, resume=False, fixture_source=None):
    """Backend Flyway의 신규 스키마 생성 후 합성 테스트 데이터만 추가."""
    compose = ['docker', 'compose', '-f', str(root / 'compose.json')]
    password = command('aws', 'ecr', 'get-login-password', '--region', 'ap-northeast-2')
    command('docker', 'login', '--username', 'AWS', '--password-stdin', registry, input=password)
    command(*compose, 'pull')
    command(*compose, 'up', '-d', '--wait', '--wait-timeout', '240')
    if resume:
        command(*compose, 'restart', 'nginx')
    mysql = compose + ['exec', '-T', 'mysql', 'sh', '-c',
                       'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -u"$MYSQL_USER" "$MYSQL_DATABASE"']
    dataset = json.loads((root / 'bundle/testdata.json').read_text())
    if resume:
        ids = ','.join(f"UNHEX('{uuid.UUID(m['memberId']).hex}')" for m in
                       [*dataset['members'], dataset['withdrawnMember']])
        counts = command(*mysql, input=f'SELECT COUNT(*),SUM(id IN ({ids})) FROM member_profiles;').strip().splitlines()[-1].split()
        if counts[0] == '0':
            command(*mysql, input=(root / 'bundle/fixtures.sql').read_text())
        elif counts != [str(len(dataset['members']) + 1)] * 2:
            raise RuntimeError('Existing member fixture requires review')
        source = fixture_source or Path(__file__).resolve().parents[1] / 'scripts/prepare_search_load_test.py'
        spec = importlib.util.spec_from_file_location('fixture_recovery', source)
        fixture = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(fixture)
        command(*mysql, input=fixture.required_consents_sql(dataset,
                datetime.fromtimestamp(dataset['issuedAt'], timezone.utc)))
        count = command(*mysql, input='SELECT COUNT(*) FROM food_search_sessions;').strip().splitlines()[-1]
        if count == '0':
            count = command(*mysql, input=history_sql(dataset)).strip().splitlines()[-1]
    else:
        command(*mysql, input=(root / 'bundle/fixtures.sql').read_text())
        count = command(*mysql, input=history_sql(dataset)).strip().splitlines()[-1]
    if count != '100000':
        raise RuntimeError('Historical fixture count mismatch')
    print('Stack healthy; 100 active members, 1 withdrawn member, 100000 historical sessions', flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', required=True, type=Path)
    parser.add_argument('--address', required=True)
    parser.add_argument('--registry', required=True)
    parser.add_argument('--image-tag', required=True)
    parser.add_argument('--fixture-source', required=True, type=Path)
    parser.add_argument('--resume', action='store_true')
    args = parser.parse_args()
    if args.resume:
        resume_configuration(args.root, args.address, args.image_tag)
    else:
        configure(args.root, args.address, args.registry, args.image_tag, args.fixture_source)
    deploy(args.root, args.registry, args.resume, args.fixture_source)
