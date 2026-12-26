"""Isolated real-HTTP NFR checks. No remote target option; Python 3 + Java 21.

Run from backend after packaging: python scripts/nfr-verification.py
Evidence/database/logs live under target/nfr/<random UUID>.
"""
import base64
from concurrent.futures import ThreadPoolExecutor
import ctypes
from ctypes import wintypes
import datetime as dt
import hashlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import math
import os
from pathlib import Path
import platform
import shutil
import socket
import statistics
import subprocess
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
JAR = ROOT / 'target/backend-0.0.1-SNAPSHOT.jar'


def digest(data):
    return hashlib.sha256(data).hexdigest()


def port():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        return sock.getsockname()[1]


def working_set(pid):
    """Read Windows working set (RSS), not JVM live heap."""
    class Counters(ctypes.Structure):
        _fields_ = [('cb', wintypes.DWORD), ('PageFaultCount', wintypes.DWORD)] + [
            (name, ctypes.c_size_t) for name in ('PeakWorkingSetSize', 'WorkingSetSize',
             'QuotaPeakPagedPoolUsage', 'QuotaPagedPoolUsage', 'QuotaPeakNonPagedPoolUsage',
             'QuotaNonPagedPoolUsage', 'PagefileUsage', 'PeakPagefileUsage')]
    if os.name != 'nt':
        return None
    kernel = ctypes.WinDLL('kernel32', use_last_error=True)
    kernel.OpenProcess.restype = wintypes.HANDLE
    kernel.OpenProcess.argtypes = [wintypes.DWORD, wintypes.BOOL, wintypes.DWORD]
    kernel.CloseHandle.argtypes = [wintypes.HANDLE]
    memory = ctypes.WinDLL('psapi').GetProcessMemoryInfo
    memory.argtypes = [wintypes.HANDLE, ctypes.POINTER(Counters), wintypes.DWORD]
    handle = kernel.OpenProcess(0x0400 | 0x0010, False, pid)
    if not handle:
        raise ctypes.WinError(ctypes.get_last_error())
    try:
        counters = Counters()
        counters.cb = ctypes.sizeof(counters)
        if not memory(handle, ctypes.byref(counters), counters.cb):
            raise ctypes.WinError(ctypes.get_last_error())
        return counters.WorkingSetSize
    finally:
        kernel.CloseHandle(handle)


class Backend:
    def __init__(self, run):
        self.run = run
        self.active = run / 'source'
        self.active.mkdir()
        self.port = port()
        self.origin = f'http://127.0.0.1:{self.port}'
        self.java = str(Path(os.environ['JAVA_HOME']) / 'bin/java.exe') if os.name == 'nt' and os.environ.get('JAVA_HOME') else shutil.which('java')
        self.jcmd = str(Path(self.java).with_name('jcmd.exe' if os.name == 'nt' else 'jcmd'))
        self.bootstrap, self.password = str(uuid.uuid4()), str(uuid.uuid4())
        self.env = {**os.environ, 'PANDORA_BOOTSTRAP_TOKEN': self.bootstrap,
                    'PANDORA_DB_USER': 'sa', 'PANDORA_DB_PASSWORD': '',
                    'PANDORA_HANDOFF_KEY': base64.b64encode(os.urandom(32)).decode(),
                    'PANDORA_JPUSH_APP_KEY': '', 'PANDORA_JPUSH_MASTER_SECRET': '',
                    'PANDORA_DEEPSEEK_API_KEY': ''}
        self.process = None
        self.logs = []

    def start(self, directory=None):
        if directory:
            self.active = directory
        env = {**self.env,
               'PANDORA_DB_URL': f'jdbc:h2:file:{self.active.as_posix()}/database;DB_CLOSE_ON_EXIT=FALSE;WRITE_DELAY=0',
               'PANDORA_CONTRACT_ATTACHMENT_DIRECTORY': str(self.active / 'attachments')}
        log = (self.run / f'server-{len(self.logs)}.log').open('wb')
        self.logs.append(log)
        self.process = subprocess.Popen([self.java, '-Xms256m', '-Xmx1024m', '-jar', str(JAR),
            '--server.address=127.0.0.1', f'--server.port={self.port}',
            '--management.endpoints.web.exposure.include=health,shutdown',
            '--management.endpoint.shutdown.access=unrestricted'],
            env=env, cwd=self.active, stdout=log, stderr=subprocess.STDOUT,
            creationflags=subprocess.CREATE_NO_WINDOW if os.name == 'nt' else 0)
        deadline = time.monotonic() + 90
        while time.monotonic() < deadline:
            if self.process.poll() is not None:
                raise RuntimeError('Backend exited; inspect isolated logs')
            try:
                with urllib.request.urlopen(self.origin + '/health', timeout=2) as resp:
                    if json.load(resp)['status'] == 'UP':
                        return
            except (OSError, ValueError):
                pass
            time.sleep(.25)
        raise RuntimeError('Backend start timeout')

    def stop(self, graceful=False):
        if self.process is None or self.process.poll() is not None:
            return
        if graceful:
            req = urllib.request.Request(self.origin + '/actuator/shutdown', method='POST', data=b'{}',
                                         headers={'Content-Type': 'application/json'})
            with urllib.request.urlopen(req, timeout=10) as resp:
                assert resp.status == 200, 'Graceful shutdown endpoint failed'
            self.process.wait(timeout=45)
            assert self.process.returncode == 0, 'Graceful shutdown exited abnormally'
        else:
            self.process.kill()
            self.process.wait(timeout=10)

    def raw(self, method, path, token=None, body=None, headers=None, origin=None, timeout=15):
        hdr = dict(headers or {})
        if token:
            hdr['Authorization'] = 'Bearer ' + token
        if isinstance(body, dict):
            body = json.dumps(body).encode()
            hdr['Content-Type'] = 'application/json'
        req = urllib.request.Request((origin or self.origin) + '/api/v1' + path,
                                     method=method, headers=hdr, data=body)
        began = time.perf_counter()
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                status, raw = resp.status, resp.read()
        except urllib.error.HTTPError as exc:
            status, raw = exc.code, exc.read()
        return status, raw, round((time.perf_counter()-began)*1000, 3)

    def api(self, method, path, token=None, body=None, expected=200, headers=None, **kwargs):
        status, raw, _ = self.raw(method, path, token, body, headers, **kwargs)
        assert status == expected, f'{method} {path}: expected {expected}, got {status}'
        if not raw:
            return None
        parsed = json.loads(raw)
        return parsed.get('data') if status < 400 else parsed.get('error')


class FaultProxy(BaseHTTPRequestHandler):
    mode = 'pass'
    backend_origin = None
    forwarded = threading.Event()

    def log_message(self, *_):
        pass

    def do_GET(self):
        self.forward()

    def do_POST(self):
        self.forward()

    def forward(self):
        if self.mode == 'before':
            self.close_connection = True
            return
        if self.mode == 'delay':
            time.sleep(.6)
        size = int(self.headers.get('Content-Length', '0'))
        body = self.rfile.read(size) if size else None
        hdr = {k: v for k, v in self.headers.items() if k.lower() not in ('host', 'connection', 'content-length')}
        req = urllib.request.Request(self.backend_origin + self.path, method=self.command, headers=hdr, data=body)
        try:
            with urllib.request.urlopen(req, timeout=15) as resp:
                status, raw = resp.status, resp.read()
        except urllib.error.HTTPError as exc:
            status, raw = exc.code, exc.read()
        self.forwarded.set()
        if self.mode == 'after':
            self.close_connection = True
            return
        try:
            self.send_response(status)
            self.send_header('Content-Type', 'application/json')
            self.send_header('Content-Length', str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            pass


def main():
    assert JAR.is_file(), 'Build backend first'
    run = ROOT / 'target/nfr' / str(uuid.uuid4())
    run.mkdir(parents=True)
    backend = Backend(run)
    proxy = None
    result = {'started_at': dt.datetime.now(dt.timezone.utc).isoformat(),
              'commit': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
              'jar_sha256': digest(JAR.read_bytes()), 'platform': platform.platform(),
              'java_heap': '-Xms256m -Xmx1024m', 'checks': [], 'stability': {}}

    def save():
        (run / 'results.json').write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')

    def check(name, details=None):
        result['checks'].append({'name': name, 'passed': True, 'details': details or {}})
        save()
        print('PASS ' + name, flush=True)

    def snapshot():
        return {p.relative_to(backend.active).as_posix(): digest(p.read_bytes())
                for p in backend.active.rglob('*') if p.is_file() and not p.name.endswith('.lock.db')}

    try:
        backend.start()
        domain = 'nfr-' + str(uuid.uuid4())
        def initialize(domain_name):
            return backend.api('POST', '/admin/enterprise-initializations', body={
                'loginDomain': domain_name, 'name': 'Synthetic NFR tenant', 'businessTimezone': 'Asia/Shanghai',
                'adminLoginName': 'admin', 'adminPassword': backend.password, 'adminDisplayName': 'Synthetic admin'},
                expected=201, headers={'X-Bootstrap-Token': backend.bootstrap})

        init = initialize(domain)
        def login(name, target=domain):
            return backend.api('POST', '/auth/login', body={'enterpriseDomain': target,
                'loginName': name, 'password': backend.password})['accessToken']

        admin = login('admin')
        department = backend.api('POST', '/admin/org-units', admin,
            {'name': 'Synthetic department', 'kind': 'DEPARTMENT', 'parentId': init['rootOrgUnitId']}, 201)['id']
        team = backend.api('POST', '/admin/org-units', admin,
            {'name': 'Synthetic team', 'kind': 'TEAM', 'parentId': department}, 201)['id']
        def user(name, sequence, role, supervisor=None):
            identity = f'11010119900101{sequence:03}'
            identity += '10X98765432'[sum(int(n)*w for n, w in zip(identity, [7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2])) % 11]
            return backend.api('POST', '/admin/users', admin, {'loginName': name, 'password': backend.password,
                'displayName': name, 'orgUnitId': init['rootOrgUnitId'] if role == 'FOUNDER' else team,
                'supervisorUserId': supervisor, 'jobTitle': 'Synthetic', 'roles': [role], 'gender': 'MALE',
                'idNumber': identity, 'phoneNumber': f'1380000000{sequence}'}, 201)['id']

        founder_id = user('founder', 1, 'FOUNDER')
        employee_id = user('employee', 2, 'EMPLOYEE', founder_id)
        peer_id = user('peer', 3, 'EMPLOYEE', founder_id)
        founder, employee, peer = login('founder'), login('employee'), login('peer')
        other_domain = 'other-' + str(uuid.uuid4())
        other_init = initialize(other_domain)
        other_admin = login('admin', other_domain)
        backend.api('POST', '/admin/users', other_admin, {'loginName': 'foreignfounder',
            'password': backend.password, 'displayName': 'Foreign synthetic founder',
            'orgUnitId': other_init['rootOrgUnitId'], 'supervisorUserId': None, 'jobTitle': 'Synthetic',
            'roles': ['FOUNDER'], 'gender': 'MALE', 'idNumber': '11010119900101001X',
            'phoneNumber': '13800000001'}, 201)
        other_founder = login('foreignfounder', other_domain)
        today = backend.api('GET', '/calendar?mode=month&anchorDate=' + dt.date.today().isoformat(), employee)['today']

        def command(title):
            return {'kind': 'PERSONAL', 'title': title, 'description': 'Synthetic NFR text',
                    'priorityLevel': 3, 'timeKind': 'ALL_DAY', 'startDate': today, 'endDate': today,
                    'recipientIds': [], 'tagIds': [], 'primaryTagId': None}

        def create(title, key=None):
            return backend.api('POST', '/tasks', employee, command(title), 201,
                               headers={'Idempotency-Key': key} if key else None)

        def approve(task):
            return backend.api('POST', '/task-reviews/' + task['reviewId'] + '/decision', founder,
                               {'expectedVersion': 0, 'decision': 'APPROVE'})

        task = create('Persisted synthetic task')
        approve(task)
        task_path = '/tasks/' + task['id']
        backend.api('GET', '/admin/users', employee, expected=403)
        backend.api('GET', task_path, expected=401)
        backend.api('GET', task_path, peer, expected=404)
        backend.api('GET', task_path, other_admin, expected=403)
        backend.api('GET', task_path, other_founder, expected=404)
        check('SEC-01 unauthenticated/admin/peer/cross-tenant task access rejected')

        # Valid tiny PNG fixture; no production photograph.
        png = base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jY1cAAAAASUVORK5CYII=')
        avatar_path = '/users/' + employee_id + '/avatar'
        backend.api('PUT', avatar_path, employee, {'dataUrl': 'data:image/png;base64,' + base64.b64encode(png).decode()}, 204)
        backend.api('PUT', avatar_path, peer, {'dataUrl': 'data:image/png;base64,' + base64.b64encode(png).decode()}, 403)
        backend.api('GET', avatar_path, other_admin, expected=404)
        assert backend.raw('GET', avatar_path, employee)[1] == png
        check('SEC-02 avatar write restricted and cross-tenant reads hidden')

        contract = backend.api('POST', '/crm/contracts', admin, {'employeeUserId': employee_id,
            'title': 'Synthetic contract', 'startDate': today, 'endDate': today, 'notes': 'Synthetic'}, 201)
        contract_path = '/crm/contracts/' + contract['id']
        pdf = b'%PDF-1.4\nSynthetic NFR fixture\n%%EOF\n'
        boundary = 'nfr-' + uuid.uuid4().hex
        multipart = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="synthetic.pdf"\r\nContent-Type: application/pdf\r\n\r\n'.encode()
                     + pdf + f'\r\n--{boundary}--\r\n'.encode())
        contract = backend.api('PUT', contract_path + '/attachment?version=0', admin, multipart,
                              headers={'Content-Type': 'multipart/form-data; boundary=' + boundary})
        backend.api('GET', contract_path, peer, expected=404)
        backend.api('GET', contract_path + '/attachment', other_admin, expected=404)
        backend.api('GET', contract_path + '/attachment', expected=401)
        assert backend.raw('GET', contract_path + '/attachment', employee)[1] == pdf
        check('SEC-03 private contract attachment owner access and tenant isolation')

        # Real concurrent HTTP: one pending task, same expectedVersion, two distinct edits.
        pending = create('Concurrent synthetic task')
        pending_path = '/tasks/' + pending['id']
        barrier = threading.Barrier(2)
        def edit(title):
            body = command(title)
            body.pop('kind')
            body.pop('recipientIds')
            body['expectedVersion'] = 0
            barrier.wait(timeout=10)
            return backend.raw('PATCH', pending_path, employee, body)[0]
        with ThreadPoolExecutor(max_workers=2) as pool:
            statuses = list(pool.map(edit, ('Concurrent A', 'Concurrent B')))
        assert sorted(statuses) == [200, 409], statuses
        current = backend.api('GET', pending_path, employee)
        assert current['version'] == 1 and current['title'] in ('Concurrent A', 'Concurrent B')
        check('CON-01 simultaneous edits have one winner and one version conflict', {'statuses': statuses})
        barrier = threading.Barrier(5)
        duplicate_key = str(uuid.uuid4())
        def duplicate(_):
            barrier.wait(timeout=10)
            return create('Duplicate button clicks', duplicate_key)['id']
        with ThreadPoolExecutor(max_workers=5) as pool:
            ids = list(pool.map(duplicate, range(5)))
        assert len(set(ids)) == 1
        check('CON-02 five concurrent same-key creates return one task', {'requests': 5, 'unique_ids': len(set(ids))})

        FaultProxy.backend_origin = backend.origin
        proxy = ThreadingHTTPServer(('127.0.0.1', 0), FaultProxy)
        threading.Thread(target=proxy.serve_forever, daemon=True).start()
        proxy_origin = f'http://127.0.0.1:{proxy.server_port}'
        def expect_transport_failure(method, path, body=None, headers=None, timeout=2):
            try:
                backend.raw(method, path, employee, body, headers, origin=proxy_origin, timeout=timeout)
            except (OSError, TimeoutError):
                return
            raise AssertionError('Expected a network failure')

        FaultProxy.mode = 'before'
        expect_transport_failure('POST', '/tasks', command('Disconnected request'), {'Idempotency-Key': str(uuid.uuid4())})
        check('NET-01 disconnect before forwarding produces transport failure')
        FaultProxy.mode = 'delay'
        expect_transport_failure('GET', '/me', timeout=.1)
        time.sleep(.8)  # bounded fault delay, outside the measured soak
        FaultProxy.mode = 'pass'
        backend.api('GET', '/me', employee, origin=proxy_origin)
        check('NET-02 delayed response times out and same session recovers')
        FaultProxy.mode = 'after'
        FaultProxy.forwarded.clear()
        retry_key = str(uuid.uuid4())
        headers = {'Idempotency-Key': retry_key}
        expect_transport_failure('POST', '/tasks', command('Lost response retry'), headers)
        assert FaultProxy.forwarded.wait(timeout=5)
        FaultProxy.mode = 'pass'
        retried = backend.api('POST', '/tasks', employee, command('Lost response retry'), 201, headers, origin=proxy_origin)
        again = backend.api('POST', '/tasks', employee, command('Lost response retry'), 201, headers, origin=proxy_origin)
        assert retried['id'] == again['id']
        created_rows = backend.api('GET', '/tasks?scope=created&limit=100', employee)['items']
        assert sum(row['title'] == 'Lost response retry' for row in created_rows) == 1
        check('NET-03 committed create response lost; retry yields exactly one task')

        def verify_persisted():
            assert backend.api('GET', task_path, employee)['title'] == 'Persisted synthetic task'
            assert backend.raw('GET', avatar_path, employee)[1] == png
            assert backend.raw('GET', contract_path + '/attachment', employee)[1] == pdf
            assert backend.api('GET', '/me', login('employee'))['id'] == employee_id

        backend.stop(graceful=True)
        backend.start()
        verify_persisted()
        check('REC-01 graceful backend restart preserves task/avatar/contract and login')
        backend.stop()
        backend.start()
        verify_persisted()
        check('REC-02 forced process termination after acknowledged writes preserves data')
        backend.stop(graceful=True)
        source = backend.active
        before = snapshot()
        backup = run / 'backup'
        shutil.copytree(source, backup)
        assert before == {p.relative_to(backup).as_posix(): digest(p.read_bytes()) for p in backup.rglob('*') if p.is_file()}
        backend.start(source)
        after_backup_task = create('Created after backup')
        backend.stop(graceful=True)
        restored = run / 'restored'
        shutil.copytree(backup, restored)
        backend.start(restored)
        verify_persisted()
        backend.api('GET', '/tasks/' + after_backup_task['id'], employee, expected=404)
        check('REC-03 independent cold backup restore matches file hashes and API bytes',
              {'files': len(before), 'backup_bytes': sum(p.stat().st_size for p in backup.rglob('*') if p.is_file()),
               'avatar_sha256': digest(png), 'contract_sha256': digest(pdf), 'post_backup_task_absent': True})

        # Warm up before a fixed five-minute workload, with five independent user sessions.
        tokens = [login('employee') for _ in range(5)]
        paths = ['/calendar?mode=month&anchorDate=' + today + '&limit=100', '/tasks?limit=100',
                 '/dashboard', '/statistics', task_path]
        for path in paths:
            backend.api('GET', path, employee)
        def heap(command):
            completed = subprocess.run([backend.jcmd, str(backend.process.pid), command],
                                       capture_output=True, text=True, timeout=20)
            assert completed.returncode == 0, 'jcmd failed'
            return completed.stdout.split('\n', 1)[-1].strip()
        heap('GC.run')
        heap_before = heap('GC.heap_info')
        disk_before = sum(p.stat().st_size for p in restored.rglob('*') if p.is_file())
        started = time.monotonic()
        deadline = started + 300
        resource_samples, responses = [], []
        monitor_stop = threading.Event()
        def monitor():
            while not monitor_stop.is_set():
                resource_samples.append({'elapsed_s': round(time.monotonic()-started, 2),
                                         'working_set_bytes': working_set(backend.process.pid)})
                monitor_stop.wait(5)
        thread = threading.Thread(target=monitor, daemon=True)
        thread.start()
        def worker(worker_number):
            rows = []
            index = worker_number
            while time.monotonic() < deadline:
                began = time.monotonic()
                path = paths[index % len(paths)]
                try:
                    status, raw, ms = backend.raw('GET', path, tokens[worker_number])
                    valid = status == 200 and 'data' in json.loads(raw)
                    rows.append({'elapsed_s': round(time.monotonic()-started, 3), 'path_index': index % len(paths),
                                 'status': status, 'ms': ms, 'bytes': len(raw), 'valid': valid})
                except (OSError, ValueError) as exc:
                    rows.append({'status': 0, 'valid': False, 'error': type(exc).__name__})
                index += 1
                time.sleep(max(0, .25-(time.monotonic()-began)))
            return rows
        try:
            with ThreadPoolExecutor(max_workers=5) as pool:
                for rows in pool.map(worker, range(5)):
                    responses.extend(rows)
        finally:
            monitor_stop.set()
            thread.join(timeout=10)
        measured_seconds = round(time.monotonic()-started, 3)
        heap('GC.run')
        heap_after = heap('GC.heap_info')
        errors = sum(not row['valid'] for row in responses)
        latency = sorted(row['ms'] for row in responses if 'ms' in row)
        result['stability'] = {'seconds': measured_seconds, 'workers': 5, 'distinct_sessions': 5,
            'distinct_users': 1, 'task_scale': 'small API-created fixture; not the 10000-task performance dataset',
            'target_requests_per_second': 20, 'requests': len(responses), 'errors': errors,
            'mean_ms': round(statistics.mean(latency), 3), 'p95_ms': latency[math.ceil(.95*len(latency))-1],
            'max_ms': max(latency), 'disk_before_bytes': disk_before,
            'disk_after_bytes': sum(p.stat().st_size for p in restored.rglob('*') if p.is_file()),
            'heap_after_gc_before': heap_before, 'heap_after_gc_after': heap_after,
            'resources': resource_samples, 'responses': responses}
        save()
        assert measured_seconds >= 300 and errors == 0 and backend.process.poll() is None
        check('STAB-01 five-minute mixed read workload has no failed responses or process exit',
              {'seconds': measured_seconds, 'requests': len(responses), 'errors': errors})
        result['finished_at'] = dt.datetime.now(dt.timezone.utc).isoformat()
        save()
        print(f'Evidence: {run / "results.json"}', flush=True)
    except Exception as exc:
        result['failure'] = {'type': type(exc).__name__, 'message': str(exc)}
        save()
        raise
    finally:
        if proxy:
            proxy.shutdown()
            proxy.server_close()
        backend.stop()
        for log in backend.logs:
            log.close()


if __name__ == '__main__':
    main()
