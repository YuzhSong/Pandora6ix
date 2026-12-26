"""Reproduce the current Android journal retry HTTP sequence in an isolated DB.

This is a protocol reproduction, not a claim that a device UI was operated.
Uses the same create -> DAILY_JOURNAL_EXISTS -> append-with-new-key sequence
as MainActivity and JournalRepository on the tested revision.
"""
import datetime as dt
import importlib.util
import json
from pathlib import Path
import threading
import uuid
from http.server import ThreadingHTTPServer

spec = importlib.util.spec_from_file_location('nfr', Path(__file__).with_name('nfr-verification.py'))
nfr = importlib.util.module_from_spec(spec)
spec.loader.exec_module(nfr)


def main():
    run = nfr.ROOT / 'target/nfr-journal' / str(uuid.uuid4())
    run.mkdir(parents=True)
    backend = nfr.Backend(run)
    proxy = None
    try:
        backend.start()
        domain = 'journal-nfr-' + str(uuid.uuid4())
        init = backend.api('POST', '/admin/enterprise-initializations', body={
            'loginDomain': domain, 'name': 'Synthetic journal test', 'businessTimezone': 'Asia/Shanghai',
            'adminLoginName': 'admin', 'adminPassword': backend.password, 'adminDisplayName': 'Synthetic admin'},
            expected=201, headers={'X-Bootstrap-Token': backend.bootstrap})
        def login(name):
            return backend.api('POST', '/auth/login', body={'enterpriseDomain': domain,
                'loginName': name, 'password': backend.password})['accessToken']
        admin = login('admin')
        backend.api('POST', '/admin/users', admin, {'loginName': 'founder', 'password': backend.password,
            'displayName': 'Synthetic founder', 'orgUnitId': init['rootOrgUnitId'], 'supervisorUserId': None,
            'jobTitle': 'Synthetic', 'roles': ['FOUNDER'], 'gender': 'MALE',
            'idNumber': '11010119900101001X', 'phoneNumber': '13800000001'}, 201)
        actor = login('founder')
        today = backend.api('GET', '/calendar?mode=day&anchorDate=' + dt.date.today().isoformat(), actor)['today']
        title = 'Synthetic retry content'
        def body():
            return {'workDate': today, 'entries': [{'clientEntryKey': str(uuid.uuid4()), 'content': title}],
                    'tagIds': None, 'primaryTagId': None}
        nfr.FaultProxy.backend_origin = backend.origin
        nfr.FaultProxy.mode = 'after'
        nfr.FaultProxy.forwarded.clear()
        proxy = ThreadingHTTPServer(('127.0.0.1', 0), nfr.FaultProxy)
        threading.Thread(target=proxy.serve_forever, daemon=True).start()
        try:
            backend.raw('POST', '/work-logs', actor, body(), origin=f'http://127.0.0.1:{proxy.server_port}')
        except OSError:
            pass
        else:
            raise AssertionError('Expected response loss')
        assert nfr.FaultProxy.forwarded.wait(timeout=5)
        error = backend.api('POST', '/work-logs', actor, body(), expected=409)
        assert error['code'] == 'DAILY_JOURNAL_EXISTS'
        journal_id = error['existingJournalId']
        journal = backend.api('GET', '/work-logs/' + journal_id, actor)
        assert len(journal['entries']) == 1 and journal['workDate'] == today
        # Exact retry fallback: newly generated clientEntryKey appends rather than
        # recognizing the earlier acknowledged-to-server / unacknowledged-to-client entry.
        backend.api('PATCH', '/work-logs/' + journal_id, actor, {
            'expectedVersion': journal['version'],
            'upsertEntries': [{'clientEntryKey': str(uuid.uuid4()), 'content': title}],
            'tagIds': [], 'primaryTagId': None})
        final = backend.api('GET', '/work-logs/' + journal_id, actor)
        duplicate_count = sum(entry['content'] == title for entry in final['entries'])
        assert duplicate_count == 2, 'Expected the observed client retry duplication to reproduce'
        result = {'finding': 'NET-JOURNAL-RETRY', 'status': 'reproduced',
            'method': 'real HTTP + response-loss proxy; equivalent to current Android client request sequence; no device UI automation',
            'initial_entries': 1, 'entries_after_one_retry': len(final['entries']),
            'identical_content_entries': duplicate_count, 'expected_if_retry_were_deduplicated': 1,
            'requirement_passed': False,
            'source': ['MainActivity.kt journal create/fallback append path', 'JournalRepository.kt create/patch without stable request key'],
            'jar_sha256': nfr.digest(nfr.JAR.read_bytes())}
        (run / 'results.json').write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
        print('REPRODUCED: one journal entry becomes two after committed-response-loss retry.', flush=True)
        print(f'Evidence: {run / "results.json"}', flush=True)
    finally:
        if proxy:
            proxy.shutdown()
            proxy.server_close()
        backend.stop()
        for log in backend.logs:
            log.close()


if __name__ == '__main__':
    main()
