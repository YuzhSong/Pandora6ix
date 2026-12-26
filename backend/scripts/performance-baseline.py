"""Local real-HTTP read baseline. Build: mvnw.cmd -DskipTests package.

Run from backend: python scripts/performance-baseline.py
Own loopback process and random file H2 only; no remote target option.
Synthetic SQL read fixtures are NOT workflow or write-throughput evidence.
"""
import concurrent.futures
import base64
import datetime as dt
import hashlib
import json
import math
import os
from pathlib import Path
import platform
import shutil
import socket
import statistics
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
import zipfile

ROOT = Path(__file__).resolve().parents[1]
JAR = ROOT / 'target/backend-0.0.1-SNAPSHOT.jar'


def main():
    if not JAR.is_file():
        raise SystemExit('Build backend first: mvnw.cmd -DskipTests package')
    java = str(Path(os.environ['JAVA_HOME']) / 'bin/java.exe') if os.name == 'nt' and os.environ.get('JAVA_HOME') else shutil.which('java')
    if not java:
        raise SystemExit('Java 21 required')
    run = ROOT / 'target/performance' / str(uuid.uuid4())
    run.mkdir(parents=True)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        port = sock.getsockname()[1]
    origin = f'http://127.0.0.1:{port}'
    dburl = 'jdbc:h2:file:./baseline;DB_CLOSE_ON_EXIT=FALSE;WRITE_DELAY=0'
    bootstrap, password = str(uuid.uuid4()), str(uuid.uuid4())
    env = {**os.environ, 'PANDORA_DB_URL': dburl, 'PANDORA_DB_USER': 'sa',
           'PANDORA_DB_PASSWORD': '', 'PANDORA_BOOTSTRAP_TOKEN': bootstrap,
           'PANDORA_JPUSH_APP_KEY': '', 'PANDORA_JPUSH_MASTER_SECRET': '',
           'PANDORA_DEEPSEEK_API_KEY': '',
           'PANDORA_HANDOFF_KEY': base64.b64encode(os.urandom(32)).decode()}
    server, logs = None, []
    result = {'started_at': dt.datetime.now(dt.timezone.utc).isoformat(),
              'commit': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
              'jar_sha256': hashlib.sha256(JAR.read_bytes()).hexdigest(),
              'environment': {'platform': platform.platform(), 'processor': platform.processor(),
                              'logical_cpus': os.cpu_count(), 'python': platform.python_version(),
                              'java': subprocess.run([java, '-version'], capture_output=True, text=True).stderr,
                              'heap': '-Xms256m -Xmx1024m', 'network': 'loopback HTTP',
                              'database': 'file H2, WRITE_DELAY=0', 'workers': [1, 5, 10],
                              'samples_per_case': 30, 'warmup_per_endpoint': 5},
              'fixture': 'one enterprise, one recipient, approved personal tasks in one month; short synthetic text; SQL expanded from an API-approved task',
              'cases': [], 'completeness': []}

    def save():
        (run / 'results.json').write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')

    def stop():
        nonlocal server
        if server is not None and server.poll() is None:
            server.terminate()
            try:
                server.wait(timeout=15)
            except subprocess.TimeoutExpired:
                server.kill()
                server.wait(timeout=10)
        server = None

    def start():
        nonlocal server
        log = (run / f'server-{len(logs)}.log').open('wb')
        logs.append(log)
        server = subprocess.Popen([java, '-Xms256m', '-Xmx1024m', '-jar', str(JAR),
                                   '--server.address=127.0.0.1', f'--server.port={port}'],
                                  cwd=run, env=env, stdout=log, stderr=subprocess.STDOUT,
                                  creationflags=subprocess.CREATE_NO_WINDOW if os.name == 'nt' else 0)
        deadline = time.monotonic() + 90
        while time.monotonic() < deadline:
            if server.poll() is not None:
                raise RuntimeError(f'Backend exited; inspect {run}')
            try:
                with urllib.request.urlopen(origin + '/health', timeout=2) as response:
                    if json.load(response)['status'] == 'UP':
                        return
            except (OSError, ValueError):
                pass
            time.sleep(.25)
        raise RuntimeError('Backend startup timeout')

    def request(method, path, token=None, body=None, headers=None):
        hdr = {'Content-Type': 'application/json', **(headers or {})}
        if token:
            hdr['Authorization'] = 'Bearer ' + token
        req = urllib.request.Request(origin + '/api/v1' + path, method=method, headers=hdr,
                                     data=None if body is None else json.dumps(body).encode())
        began = time.perf_counter()
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                status, raw = resp.status, resp.read()
        except urllib.error.HTTPError as exc:
            status, raw = exc.code, exc.read()
        elapsed = (time.perf_counter() - began) * 1000
        parsed = json.loads(raw) if raw else {}
        return status, parsed.get('data'), {'ms': round(elapsed, 3), 'status': status, 'bytes': len(raw)}

    def api(method, path, token=None, body=None, headers=None):
        status, data, _ = request(method, path, token, body, headers)
        if status >= 300:
            raise RuntimeError(f'{method} {path}: HTTP {status}')
        return data

    try:
        start()
        domain = 'perf-' + str(uuid.uuid4())
        init = api('POST', '/admin/enterprise-initializations', body={
            'loginDomain': domain, 'name': 'Synthetic performance fixture', 'businessTimezone': 'Asia/Shanghai',
            'adminLoginName': 'admin', 'adminPassword': password, 'adminDisplayName': 'Admin'},
            headers={'X-Bootstrap-Token': bootstrap})

        def login(name):
            return api('POST', '/auth/login', body={'enterpriseDomain': domain, 'loginName': name, 'password': password})['accessToken']

        admin = login('admin')
        department = api('POST', '/admin/org-units', admin,
                         {'name': 'Synthetic department', 'kind': 'DEPARTMENT', 'parentId': init['rootOrgUnitId']})['id']
        team = api('POST', '/admin/org-units', admin,
                   {'name': 'Synthetic team', 'kind': 'TEAM', 'parentId': department})['id']
        def user(name, role, parent=None):
            sequence = 1 if name == 'founder' else 2
            identity = f'11010119900101{sequence:03}'
            weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
            identity += '10X98765432'[sum(int(n)*w for n, w in zip(identity, weights)) % 11]
            return api('POST', '/admin/users', admin, {'loginName': name, 'password': password,
                       'displayName': name, 'orgUnitId': init['rootOrgUnitId'] if role == 'FOUNDER' else team, 'supervisorUserId': parent,
                       'jobTitle': 'Synthetic', 'roles': [role], 'gender': 'MALE',
                       'idNumber': identity, 'phoneNumber': f'1380000000{sequence}'})['id']

        founder_id = user('founder', 'FOUNDER')
        employee_id = user('employee', 'EMPLOYEE', founder_id)
        founder, employee = login('founder'), login('employee')
        # Anchor to server/company today; no hard-coded semester date.
        anchor = api('GET', '/calendar?mode=month&anchorDate=' + dt.date.today().isoformat(), employee)['today']
        task = api('POST', '/tasks', employee, {'kind': 'PERSONAL', 'title': 'Synthetic seed',
                   'description': 'Synthetic read fixture', 'priorityLevel': 3, 'timeKind': 'ALL_DAY',
                   'startDate': anchor, 'endDate': anchor, 'recipientIds': [], 'tagIds': [], 'primaryTagId': None})
        api('POST', '/task-reviews/' + task['reviewId'] + '/decision', founder,
            {'expectedVersion': 0, 'decision': 'APPROVE'})
        stop()
        # Use exactly the H2 version shipped in this artifact, offline only.
        with zipfile.ZipFile(JAR) as jar:
            name = next(n for n in jar.namelist() if n.startswith('BOOT-INF/lib/h2-'))
            h2 = run / 'h2.jar'
            h2.write_bytes(jar.read(name))
        previous = 1
        month_path = f'/calendar?mode=month&anchorDate={anchor}&limit=100'
        for size in (100, 1000, 10000):
            # Build task+assignment together with all SQL constraints enabled.
            sql = f"""
CREATE LOCAL TEMPORARY TABLE fixture_ids AS SELECT CAST(RANDOM_UUID() AS VARCHAR) AS id FROM SYSTEM_RANGE(1,{size-previous});
INSERT INTO task(id,enterprise_id,creator_user_id,task_kind,title,description,priority_level,start_date,end_date,time_kind,review_status,version)
 SELECT f.id,t.enterprise_id,t.creator_user_id,t.task_kind,'Synthetic task','Synthetic read fixture',t.priority_level,t.start_date,t.end_date,t.time_kind,'APPROVED',1 FROM fixture_ids f CROSS JOIN task t WHERE t.id='{task['id']}';
INSERT INTO task_assignment(id,enterprise_id,task_id,recipient_user_id,execution_status,activated_at,version)
 SELECT CAST(RANDOM_UUID() AS VARCHAR),t.enterprise_id,f.id,'{employee_id}','ACTIVE',CURRENT_TIMESTAMP,1 FROM fixture_ids f JOIN task t ON t.id=f.id;
DROP TABLE fixture_ids;
"""
            seed = run / 'seed.sql'
            seed.write_text(sql, encoding='utf-8')
            subprocess.run([java, '-cp', str(h2), 'org.h2.tools.RunScript', '-url', dburl, '-user', 'sa',
                            '-script', str(seed)], cwd=run, check=True, capture_output=True, text=True)
            previous = size
            start()
            endpoints = {'calendar': month_path, 'tasks': '/tasks?scope=mine&limit=100',
                         'statistics': '/statistics', 'dashboard': '/dashboard'}
            for endpoint, path in endpoints.items():
                for _ in range(5):
                    api('GET', path, employee)
                for concurrency in (1, 5, 10):
                    def sample(_):
                        try:
                            _, _, sample_result = request('GET', path, employee)
                            return sample_result
                        except (OSError, ValueError) as exc:
                            return {'ms': 60000, 'status': 0, 'bytes': 0, 'error': type(exc).__name__}
                    began = time.perf_counter()
                    with concurrent.futures.ThreadPoolExecutor(max_workers=concurrency) as pool:
                        samples = list(pool.map(sample, range(30)))
                    wall = time.perf_counter() - began
                    latencies = sorted(s['ms'] for s in samples)
                    row = {'tasks': size, 'endpoint': endpoint, 'concurrency': concurrency,
                           'mean_ms': round(statistics.mean(latencies), 3),
                           'p95_ms': latencies[math.ceil(.95 * len(latencies))-1],
                           'max_ms': max(latencies), 'errors': sum(s['status'] != 200 for s in samples),
                           'requests_per_second': round(len(samples)/wall, 2),
                           'samples': samples}
                    result['cases'].append(row)
                    save()
                    print(f"tasks={size} {endpoint} c={concurrency} mean={row['mean_ms']} p95={row['p95_ms']} errors={row['errors']}", flush=True)
            began = time.perf_counter()
            ids, cursors = set(), set()
            page, pages, bytes_total = None, 0, 0
            path = month_path
            while True:
                status, page, metric = request('GET', path, employee)
                if status != 200:
                    raise RuntimeError('Calendar traversal failed')
                pages += 1
                bytes_total += metric['bytes']
                page_ids = [t['id'] for t in page['tasks']]
                if len(set(page_ids)) != len(page_ids) or ids.intersection(page_ids):
                    raise RuntimeError('Duplicate calendar task')
                ids.update(page_ids)
                if pages == 1:
                    first_count, first_total, first_cursor = len(page_ids), page['totalCount'], bool(page.get('nextCursor'))
                cursor = page.get('nextCursor')
                if cursor is None:
                    break
                if cursor in cursors:
                    raise RuntimeError('Repeated calendar cursor')
                cursors.add(cursor)
                path = month_path + '&cursor=' + urllib.parse.quote(cursor, safe='')
            complete = len(ids) == size and first_total == size
            result['completeness'].append({'tasks': size, 'first_page': first_count, 'total_count': first_total,
                'has_next_cursor': first_cursor, 'unique_loaded': len(ids), 'pages': pages,
                'bytes': bytes_total, 'traversal_ms': round((time.perf_counter()-began)*1000, 3), 'complete': complete})
            save()
            if not complete:
                raise RuntimeError('Calendar count mismatch')
            print(f'Completeness {size}: {len(ids)} tasks in {pages} pages', flush=True)
            stop()
        result['finished_at'] = dt.datetime.now(dt.timezone.utc).isoformat()
        save()
        print(f'Evidence: {run / "results.json"}', flush=True)
    finally:
        stop()
        for log in logs:
            log.close()


if __name__ == '__main__':
    main()
