#!/usr/bin/env python3
"""테스트 EC2의 자원·pool·DB 잠금·Redis 지표만 수집. 키·명령 원문·회원 ID 제외."""
from datetime import datetime, timezone
import json
from pathlib import Path
import subprocess
import time
import urllib.request

ROOT = Path(__file__).resolve().parent / 'runtime'
COMPOSE = ['docker', 'compose', '-f', str(ROOT / 'compose.json')]


def cmd(args):
    result = subprocess.run(args, capture_output=True, text=True, timeout=8)
    return result.stdout.strip() if result.returncode == 0 else 'unavailable'


def snapshot():
    """수집 실패도 값으로 기록해 장애·복구 구간의 시간 축 유지."""
    data = {'at': datetime.now(timezone.utc).isoformat(), 'load': Path('/proc/loadavg').read_text().split()[:3]}
    data['memory'] = {line.split(':')[0]: line.split(':')[1].strip()
                      for line in Path('/proc/meminfo').read_text().splitlines()
                      if line.startswith(('MemTotal:', 'MemAvailable:', 'SwapTotal:', 'SwapFree:'))}
    data['containers'] = cmd(['docker', 'stats', '--no-stream', '--format', '{{json .}}'])
    data['states'] = cmd(COMPOSE + ['ps', '--all', '--format', 'json'])
    ids = cmd(COMPOSE + ['ps', '--all', '--quiet']).split()
    data['restarts_oom'] = cmd(['docker', 'inspect', '--format',
        '{{.Name}} {{.RestartCount}} {{.State.OOMKilled}} {{.State.Status}}', *ids]) if ids and ids != ['unavailable'] else 'unavailable'
    mysql_query = ("SHOW GLOBAL STATUS WHERE Variable_name IN ('Threads_running','Threads_connected',"
                   "'Innodb_row_lock_time','Innodb_row_lock_waits','Slow_queries','Aborted_connects');")
    data['mysql'] = cmd(COMPOSE + ['exec', '-T', 'mysql', 'sh', '-c',
                                 'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -N -e "' + mysql_query + '"'])
    redis = cmd(COMPOSE + ['exec', '-T', 'redis', 'sh', '-c',
                           'REDISCLI_AUTH="$REDIS_PASSWORD" exec redis-cli info'])
    data['redis'] = [line for line in redis.splitlines() if line.startswith((
        'connected_clients:', 'used_memory:', 'evicted_keys:', 'rejected_connections:',
        'total_error_replies:', 'instantaneous_ops_per_sec:', 'keyspace_hits:', 'keyspace_misses:'))]
    try:
        with urllib.request.urlopen('http://127.0.0.1:8080/actuator/prometheus', timeout=5) as response:
            metrics = response.read().decode()
        data['backend'] = [line for line in metrics.splitlines() if line.startswith((
            'hikaricp_', 'jvm_gc_pause_seconds', 'jvm_memory_used_bytes', 'process_cpu_usage',
            'system_cpu_usage', 'http_server_requests_seconds', 'process_uptime_seconds'))]
    except Exception:
        data['backend'] = ['unavailable']
    return data


if __name__ == '__main__':
    with (ROOT / 'metrics.ndjson').open('x') as stream:
        while True:
            started = time.monotonic()
            try:
                result = snapshot()
            except Exception:
                result = {'at': datetime.now(timezone.utc).isoformat(), 'error': 'collection failed'}
            stream.write(json.dumps(result) + '\n')
            stream.flush()
            time.sleep(max(1, 10 - (time.monotonic() - started)))
