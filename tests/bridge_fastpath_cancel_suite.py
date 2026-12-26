# -*- coding: utf-8 -*-
"""Unit tests for SympyBridge Python fast-path cache hits, SESSION['ans'] updates
without commit, and prompt cancellation via cancel_all().
Run: PYTHONPATH=app/src/main/python python3 tests/bridge_fastpath_cancel_suite.py
"""
import json
import sys
import threading
import time
import sympy as sp

import api
import engine as E

FAIL = []


def ck(name, cond, info=''):
    if cond:
        print('PASS  %s' % name)
    else:
        print('FAIL  %s   %s' % (name, info))
        FAIL.append(name)


def reset_state():
    api._CACHE.clear()
    api._FAILCACHE.clear()
    api.SESSION['angle'] = 'rad'
    api.SESSION['ans'] = sp.Integer(0)


# 1) _CACHE fast path in run_limited returns without creating/starting a Thread
reset_state()
raw_first = api.run_limited('diff', 'x^3', '1', '', '', 10)
res_first = json.loads(raw_first)
ck('cache-first-ok', res_first.get('ok') is True, raw_first[:80])

orig_start = threading.Thread.start
orig_precompute = api.precompute_clean
thread_started = []
precompute_called = []


def forbid_start(self):
    thread_started.append(True)
    raise AssertionError('threading.Thread.start should not be called on cache hit')


def track_precompute():
    precompute_called.append(True)
    return orig_precompute()


threading.Thread.start = forbid_start
api.precompute_clean = track_precompute
try:
    raw_second = api.run_limited('diff', 'x^3', '1', '', '', 10)
finally:
    threading.Thread.start = orig_start
    api.precompute_clean = orig_precompute

ck('cache-fastpath-same-json', raw_second == raw_first)
ck('cache-fastpath-no-thread', len(thread_started) == 0)
ck('cache-fastpath-no-precompute', len(precompute_called) == 0)


# 2) _FAILCACHE fast path in run_limited returns without creating/starting a Thread
reset_state()
bad_q = 'integral sqrt(tan(x^2)) dx'
fail_first = api.run_limited('smart', bad_q, '', '', '', 15)
fail_first_obj = json.loads(fail_first)
ck('failcache-first-not-ok', fail_first_obj.get('ok') is False)

thread_started.clear()
precompute_called.clear()
threading.Thread.start = forbid_start
api.precompute_clean = track_precompute
try:
    fail_second = api.run_limited('smart', bad_q, '', '', '', 15)
finally:
    threading.Thread.start = orig_start
    api.precompute_clean = orig_precompute

ck('failcache-fastpath-same-json', fail_second == fail_first)
ck('failcache-fastpath-no-thread', len(thread_started) == 0)
ck('failcache-fastpath-no-precompute', len(precompute_called) == 0)


# 3) SESSION['ans'] updates on smart cache miss AND smart cache hit without commitAns
reset_state()
r1 = json.loads(api.run_limited('smart', '2 + 3', '', '', '', 10))
ck('smart-miss-ok', r1.get('ok') is True and str(api.SESSION['ans']) == '5', str(api.SESSION['ans']))

r2 = json.loads(api.run_limited('smart', 'ans * 4', '', '', '', 10))
ck('smart-followup-ans-without-commit', r2.get('ok') is True and str(api.SESSION['ans']) == '20', str(api.SESSION['ans']))

# Reset SESSION['ans'] back to 0 so ('smart', '2 + 3', ..., ans='0') hits _CACHE on fast path
api.SESSION['ans'] = sp.Integer(0)
thread_started.clear()
threading.Thread.start = forbid_start
try:
    r1_cached = json.loads(api.run_limited('smart', '2 + 3', '', '', '', 10))
finally:
    threading.Thread.start = orig_start

ck('smart-hit-fastpath-no-thread', len(thread_started) == 0 and r1_cached.get('ok') is True)
ck('smart-hit-updates-session-ans', str(api.SESSION['ans']) == '5', str(api.SESSION['ans']))

r3 = json.loads(api.run_limited('smart', 'ans + 10', '', '', '', 10))
ck('smart-followup-after-cache-hit', r3.get('ok') is True and str(api.SESSION['ans']) == '15', str(api.SESSION['ans']))

# Live cache hit must NOT overwrite SESSION['ans']
api.SESSION['ans'] = sp.Integer(0)
thread_started.clear()
threading.Thread.start = forbid_start
try:
    r_live = json.loads(api.run_limited('live', '2 + 3', '', '', '', 10))
finally:
    threading.Thread.start = orig_start

ck('live-hit-fastpath-no-thread', len(thread_started) == 0 and r_live.get('ok') is True)
ck('live-hit-preserves-session-ans', str(api.SESSION['ans']) == '0', str(api.SESSION['ans']))


# 4) Prompt cancellation via cancel_all() interrupts _ACTIVE and nested _CAPPED workers
reset_state()
orig_internal_run = api._run
started_ev = threading.Event()


def slow_run(kind, a, b, c, d, include_curves=True):
    def inner_work():
        started_ev.set()
        for _ in range(2000):
            time.sleep(0.01)
        return dict(ok=True, title='', steps=[], result='done')
    return E._run_capped(inner_work, 20)


api._run = slow_run
result_box = {}


def runner():
    t0 = time.monotonic()
    result_box['raw'] = api.run_limited('smart', 'slow_cancel_probe_1', '', '', '', 22)
    result_box['elapsed'] = time.monotonic() - t0


worker = threading.Thread(target=runner, daemon=True)
try:
    worker.start()
    ck('cancel-worker-started', started_ev.wait(2.0))
    # Give _CAPPED / _ACTIVE a moment to be active inside loop
    time.sleep(0.05)
    t_cancel = time.monotonic()
    killed = api.cancel_all()
    worker.join(2.0)
    cancel_latency = time.monotonic() - t_cancel
finally:
    api._run = orig_internal_run

ck('cancel-worker-finished', not worker.is_alive())
ck('cancel-killed-positive', killed >= 1, 'killed=%s' % killed)
ck('cancel-prompt-under-1s', cancel_latency < 1.0, 'latency=%.3fs' % cancel_latency)
canceled_obj = json.loads(result_box.get('raw', '{}'))
ck('cancel-returns-stopped-marker', canceled_obj.get('ok') is False and canceled_obj.get('result') == '■', str(canceled_obj))


# 5) Concurrent live-typing, precompute_clean, and cancel_all thread-safety
reset_state()
orig_internal_run = api._run
conc_errors = []


def concurrent_stub_run(kind, a, b, c, d, include_curves=True):
    for _ in range(5):
        time.sleep(0.005)
    return dict(ok=True, title='', steps=[], result='42')


api._run = concurrent_stub_run
try:
    threads = []

    def live_worker(idx):
        try:
            for j in range(12):
                raw = api.run_limited('live', 'live_probe_%d_%d' % (idx, j), '', '', '', 2)
                obj = json.loads(raw)
                if not isinstance(obj, dict):
                    conc_errors.append('non-dict live result')
        except BaseException as exc:
            conc_errors.append('live_worker: %r' % (exc,))

    def smart_worker(idx):
        try:
            for j in range(6):
                raw = api.run_limited('smart', 'smart_probe_%d_%d' % (idx, j), '', '', '', 2)
                obj = json.loads(raw)
                if not isinstance(obj, dict):
                    conc_errors.append('non-dict smart result')
        except BaseException as exc:
            conc_errors.append('smart_worker: %r' % (exc,))

    def cancel_worker():
        try:
            for _ in range(15):
                api.precompute_clean()
                api.cancel_all()
                time.sleep(0.005)
        except BaseException as exc:
            conc_errors.append('cancel_worker: %r' % (exc,))

    for i in range(4):
        threads.append(threading.Thread(target=live_worker, args=(i,), daemon=True))
    for i in range(2):
        threads.append(threading.Thread(target=smart_worker, args=(i,), daemon=True))
    threads.append(threading.Thread(target=cancel_worker, daemon=True))

    for th in threads:
        th.start()
    for th in threads:
        th.join(10.0)
    still_alive = [th for th in threads if th.is_alive()]
finally:
    api._run = orig_internal_run

ck('concurrent-live-cancel-no-errors', len(conc_errors) == 0, str(conc_errors[:5]))
ck('concurrent-live-cancel-no-deadlock', len(still_alive) == 0, 'alive=%d' % len(still_alive))
with api._LOCK:
    ck('concurrent-live-list-drained', len(api._LIVE) == 0, 'live=%d' % len(api._LIVE))
    ck('concurrent-active-list-drained', len(api._ACTIVE) == 0, 'active=%d' % len(api._ACTIVE))


# 6) Concurrent _FAILCACHE population, eviction, and promotion under _LOCK
reset_state()
orig_internal_run = api._run
fc_errors = []
promote_state = {'fail_first': True}


def failcache_stub_run(kind, a, b, c, d, include_curves=True):
    if a == 'promote_key':
        if promote_state['fail_first']:
            return dict(ok=False, title='err', steps=[], result='fail', check='', error=True)
        return dict(ok=True, title='ok', steps=[], result='7', check='')
    if a.startswith('fail_'):
        return dict(ok=False, title='err', steps=[], result='fail', check='', error=True)
    return dict(ok=True, title='ok', steps=[], result='1', check='')


api._run = failcache_stub_run
try:
    # Seed promote_key into _FAILCACHE first
    r_fail = json.loads(api.run('smart', 'promote_key', '', '', ''))
    ck('failcache-promote-seed-failed', r_fail.get('ok') is False)
    promote_key = api._cache_key('smart', 'promote_key', '', '', '', True)
    with api._LOCK:
        seeded = promote_key in api._FAILCACHE
    ck('failcache-promote-in-failcache', seeded)

    # Flip to succeed and expire timestamp so next run promotes and pops _FAILCACHE under _LOCK
    promote_state['fail_first'] = False
    with api._LOCK:
        api._FAILCACHE[promote_key] = (api._FAILCACHE[promote_key][0], 0.0)

    fc_threads = []

    def fc_writer(idx):
        try:
            for j in range(40):
                q = 'fail_%d_%d' % (idx, j) if (j % 2 == 0) else 'ok_%d_%d' % (idx, j)
                api.run('smart', q, '', '', '')
            if idx == 0:
                api.run('smart', 'promote_key', '', '', '')
        except BaseException as exc:
            fc_errors.append('fc_writer: %r' % (exc,))

    for i in range(4):
        fc_threads.append(threading.Thread(target=fc_writer, args=(i,), daemon=True))
    for th in fc_threads:
        th.start()
    for th in fc_threads:
        th.join(10.0)
    fc_alive = [th for th in fc_threads if th.is_alive()]
finally:
    api._run = orig_internal_run

ck('concurrent-failcache-no-errors', len(fc_errors) == 0, str(fc_errors[:5]))
ck('concurrent-failcache-no-deadlock', len(fc_alive) == 0, 'alive=%d' % len(fc_alive))
with api._LOCK:
    ck('failcache-promoted-to-cache', promote_key in api._CACHE and promote_key not in api._FAILCACHE)


# 7) Concurrent E._run_capped (including nested) and E._kill_compute thread-safety
ck('engine-capped-lock-exists', hasattr(E, '_CAPPED_LOCK'))
cap_errors = []


def cap_worker(idx):
    try:
        for j in range(10):
            if j % 3 == 0:
                def outer():
                    return E._run_capped(lambda: (time.sleep(0.005), idx + j)[1], 1.0)[0]
                E._run_capped(outer, 1.0)
            else:
                E._run_capped(lambda: (time.sleep(0.005), idx * j)[1], 1.0)
    except BaseException as exc:
        cap_errors.append('cap_worker: %r' % (exc,))


def cap_killer():
    try:
        for _ in range(15):
            E._kill_compute()
            time.sleep(0.005)
    except BaseException as exc:
        cap_errors.append('cap_killer: %r' % (exc,))


cap_threads = [threading.Thread(target=cap_worker, args=(i,), daemon=True) for i in range(4)]
cap_threads.append(threading.Thread(target=cap_killer, daemon=True))
for th in cap_threads:
    th.start()
for th in cap_threads:
    th.join(10.0)
cap_alive = [th for th in cap_threads if th.is_alive()]
E._kill_compute()

ck('concurrent-capped-no-errors', len(cap_errors) == 0, str(cap_errors[:5]))
ck('concurrent-capped-no-deadlock', len(cap_alive) == 0, 'alive=%d' % len(cap_alive))
with E._CAPPED_LOCK:
    ck('concurrent-capped-pruned-clean', all(th.is_alive() for th in E._CAPPED))


# 8) Concurrent E._run_limited under E._kill_compute and cancel_all interrupting api._doit_budget
lim_errors = []


def lim_worker(idx):
    try:
        for j in range(10):
            try:
                E._run_limited(lambda: (time.sleep(0.005), idx + j)[1], 1.0)
            except TimeoutError:
                pass
    except BaseException as exc:
        lim_errors.append('lim_worker: %r' % (exc,))


def lim_killer():
    try:
        for _ in range(15):
            E._kill_compute()
            time.sleep(0.005)
    except BaseException as exc:
        lim_errors.append('lim_killer: %r' % (exc,))


lim_threads = [threading.Thread(target=lim_worker, args=(i,), daemon=True) for i in range(4)]
lim_threads.append(threading.Thread(target=lim_killer, daemon=True))
for th in lim_threads:
    th.start()
for th in lim_threads:
    th.join(10.0)
lim_alive = [th for th in lim_threads if th.is_alive()]
E._kill_compute()

ck('concurrent-run-limited-no-errors', len(lim_errors) == 0, str(lim_errors[:5]))
ck('concurrent-run-limited-no-deadlock', len(lim_alive) == 0, 'alive=%d' % len(lim_alive))
with E._CAPPED_LOCK:
    ck('concurrent-run-limited-pruned-clean', all(th.is_alive() for th in E._CAPPED))

doit_started = threading.Event()
doit_out = {}


class _SlowDoit:
    def doit(self):
        doit_started.set()
        t0_ = time.time()
        while time.time() - t0_ < 5.0:
            time.sleep(0.02)
        return 'finished'


slow_doit_expr = _SlowDoit()


def doit_runner():
    doit_out['val'] = api._doit_budget(slow_doit_expr, secs=5.0)


doit_th = threading.Thread(target=doit_runner, daemon=True)
doit_th.start()
ck('doit-cancel-started', doit_started.wait(2.0))
t_doit0 = time.time()
doit_killed = api.cancel_all()
doit_th.join(2.0)
doit_dt = time.time() - t_doit0
ck('doit-cancel-finished', not doit_th.is_alive())
ck('doit-cancel-killed-positive', doit_killed >= 1, 'killed=%d' % doit_killed)
ck('doit-cancel-prompt', doit_dt < 1.5, 'dt=%.3fs' % doit_dt)
ck('doit-cancel-returns-original', doit_out.get('val') is slow_doit_expr)


# 9) Token-scoped cancel_all(max_token=N) interrupts tokens <= N (including nested _run_capped and _doit_budget)
#    and leaves solves with token > N untouched
reset_state()
orig_internal_run = api._run
tok1_started = threading.Event()
tok2_started = threading.Event()
tok2_release = threading.Event()
tok_results = {}


def token_scoped_stub_run(kind, a, b, c, d, include_curves=True):
    if a == 'tok1_nested':
        class _SlowDoit:
            def doit(self):
                tok1_started.set()
                for _ in range(2000):
                    time.sleep(0.01)
                return sp.Integer(99)
        res_v = api._doit_budget(_SlowDoit(), secs=10)
        return dict(ok=True, title='', steps=[], result=str(res_v))
    if a == 'tok2_nested':
        def inner2():
            tok2_started.set()
            tok2_release.wait(5.0)
            return 'tok2_ok'
        val, err = E._run_capped(inner2, 10)
        return dict(ok=(err is None), title='', steps=[], result=str(val))
    return dict(ok=True, title='', steps=[], result='0')


api._run = token_scoped_stub_run
try:
    def run_tok1():
        tok_results['tok1'] = json.loads(
            api.run_limited('smart', 'tok1_nested', '', '', '', 15, request_token=10)
        )

    def run_tok2():
        tok_results['tok2'] = json.loads(
            api.run_limited('smart', 'tok2_nested', '', '', '', 15, request_token=11)
        )

    t1 = threading.Thread(target=run_tok1, daemon=True)
    t2 = threading.Thread(target=run_tok2, daemon=True)
    t1.start()
    t2.start()
    ck('token-scope-tok1-started', tok1_started.wait(2.0))
    ck('token-scope-tok2-started', tok2_started.wait(2.0))
    time.sleep(0.05)

    # Cancel up to token 10: must interrupt tok1 (token=10) and leave tok2 (token=11) untouched
    killed_tok = api.cancel_all(max_token=10)
    t1.join(2.0)
    ck('token-scope-tok1-stopped', not t1.is_alive())
    ck('token-scope-tok2-still-running', t2.is_alive())
    ck('token-scope-killed-positive', killed_tok >= 1, 'killed=%s' % killed_tok)

    tok2_release.set()
    t2.join(2.0)
    ck('token-scope-tok2-finished', not t2.is_alive())
finally:
    tok2_release.set()
    api._run = orig_internal_run

ck(
    'token-scope-tok1-returned-stopped',
    tok_results.get('tok1', {}).get('ok') is False and tok_results.get('tok1', {}).get('result') == '■',
    str(tok_results.get('tok1')),
)
ck(
    'token-scope-tok2-succeeded',
    tok_results.get('tok2', {}).get('ok') is True and tok_results.get('tok2', {}).get('result') == 'tok2_ok',
    str(tok_results.get('tok2')),
)


# 10) Repeated cache-miss calls reuse bounded worker threads across api.run_limited, E._run_capped, E._run_limited,
#     keep _CAPPED under _CAPPED_LOCK, and preserve zero thread starts on cache hits
reset_state()
orig_internal_run = api._run
top_tids = set()
capped_tids = set()
limited_tids = set()


def pool_reuse_stub(kind, a, b, c, d, include_curves=True):
    top_tids.add(threading.get_ident())
    val1, err1 = E._run_capped(lambda: threading.get_ident(), 2.0)
    if err1 is None:
        capped_tids.add(val1)
    val2 = E._run_limited(lambda: threading.get_ident(), 2.0)
    limited_tids.add(val2)
    return dict(ok=True, title='', steps=[], result=a)


api._run = pool_reuse_stub
try:
    for idx in range(25):
        raw = api.run_limited('smart', 'pool_probe_%d' % idx, '', '', '', 5, request_token=100 + idx)
        obj = json.loads(raw)
        if not obj.get('ok'):
            FAIL.append('pool-reuse-ok-%d' % idx)
finally:
    api._run = orig_internal_run

ck('pool-top-bounded-reuse', 1 <= len(top_tids) <= api._TOP_POOL.max_workers, 'tids=%d' % len(top_tids))
ck('pool-capped-bounded-reuse', 1 <= len(capped_tids) <= E._CAPPED_POOL.max_workers, 'tids=%d' % len(capped_tids))
ck('pool-limited-reuses-capped-pool', 1 <= len(limited_tids) <= E._CAPPED_POOL.max_workers, 'tids=%d' % len(limited_tids))
ck('pool-top-and-capped-disjoint', top_tids.isdisjoint(capped_tids), 'overlap=%s' % (top_tids & capped_tids))

# Verify cache hit after pool warm-up starts zero threads
thread_started.clear()
threading.Thread.start = forbid_start
try:
    cached_probe = json.loads(api.run_limited('smart', 'pool_probe_0', '', '', '', 5, request_token=200))
finally:
    threading.Thread.start = orig_start
ck('pool-cache-hit-ok', cached_probe.get('ok') is True and cached_probe.get('result') == 'pool_probe_0')
ck('pool-cache-hit-zero-thread-starts', len(thread_started) == 0)

with E._CAPPED_LOCK:
    ck('pool-capped-list-drained', len(E._CAPPED) == 0, 'capped=%d' % len(E._CAPPED))
with api._LOCK:
    ck('pool-active-list-drained', len(api._ACTIVE) == 0, 'active=%d' % len(api._ACTIVE))


print('---')
if FAIL:
    print('bridge_fastpath_cancel_suite FAILED: %d (%s)' % (len(FAIL), ', '.join(FAIL)))
    sys.exit(1)
print('bridge_fastpath_cancel_suite ALL GREEN')
