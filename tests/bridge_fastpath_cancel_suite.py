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


print('---')
if FAIL:
    print('bridge_fastpath_cancel_suite FAILED: %d (%s)' % (len(FAIL), ', '.join(FAIL)))
    sys.exit(1)
print('bridge_fastpath_cancel_suite ALL GREEN')
