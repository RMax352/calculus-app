# -*- coding: utf-8 -*-
"""Regression suite for include_curves gating and pre-thread _CACHE/_FAILCACHE lookup in api.py.
Run: PYTHONPATH=app/src/main/python python3 tests/auto_curves_cache_suite.py"""
import json
import sys
import threading
import time
import api

FAIL = []


def ck(name, cond, info=''):
    if cond:
        print('PASS  %s' % name)
    else:
        print('FAIL  %s   %s' % (name, info))
        FAIL.append(name)


# 1) include_curves=False omits curves & shade and reduces payload by >= 48% across diff/int/limit
BENCH_QUERIES = [
    ('diff-sin2', 'd/dx sin(x)^2'),
    ('diff-poly-trig', 'd/dx x^3*sin(x)'),
    ('int-indef', 'integral x^2*sin(x) dx'),
    ('int-def', 'integral x^2 from 0 to 1'),
    ('limit-sinc', 'lim x->0 sin(x)/x'),
]

for label, q in BENCH_QUERIES:
    api._CACHE.clear()
    api._FAILCACHE.clear()
    api.SESSION['ans'] = None
    t0 = time.perf_counter()
    raw_with = api.run_limited('smart', q, '', '', '', 22, include_curves=True)
    dt_with = time.perf_counter() - t0

    api._CACHE.clear()
    api._FAILCACHE.clear()
    api.SESSION['ans'] = None
    t0 = time.perf_counter()
    raw_without = api.run_limited('smart', q, '', '', '', 22, include_curves=False)
    dt_without = time.perf_counter() - t0

    d_with = json.loads(raw_with)
    d_without = json.loads(raw_without)
    reduction = 1.0 - (len(raw_without) / float(len(raw_with)))

    ck(
        'no-curves-' + label,
        d_without.get('ok') is True and 'curves' not in d_without and 'shade' not in d_without,
        'keys=%s' % sorted(d_without.keys()),
    )
    ck(
        'has-curves-default-' + label,
        bool(d_with.get('curves')),
        'curves=%s' % bool(d_with.get('curves')),
    )
    ck(
        'same-result-' + label,
        d_with.get('result') == d_without.get('result'),
        '%r != %r' % (d_with.get('result'), d_without.get('result')),
    )
    ck(
        'payload-reduction-' + label,
        reduction >= 0.48,
        'with=%dB (%.1fms) without=%dB (%.1fms) reduction=%.1f%%'
        % (len(raw_with), dt_with * 1000, len(raw_without), dt_without * 1000, reduction * 100),
    )

# 2) Cache key separates include_curves=False and include_curves=True
api._CACHE.clear()
api._FAILCACHE.clear()
api.SESSION['ans'] = None
r_false = json.loads(api.run_limited('smart', 'd/dx x^3', '', '', '', 22, include_curves=False))
r_true = json.loads(api.run_limited('smart', 'd/dx x^3', '', '', '', 22, include_curves=True))
ck('cache-key-separates-flag', 'curves' not in r_false and bool(r_true.get('curves')))

# 3) Cached api.run_limited returns without spawning threading.Thread or calling json.loads,
#    and still updates SESSION['ans'] for smart queries.
api._CACHE.clear()
api._FAILCACHE.clear()
api.SESSION['ans'] = None
q_cache = 'd/dx x^4'
first_raw = api.run_limited('smart', q_cache, '', '', '', 22, include_curves=False)
api.SESSION['ans'] = None

orig_thread = threading.Thread
orig_loads = json.loads
thread_calls = []
loads_calls = []


def _fail_thread(*args, **kwargs):
    thread_calls.append((args, kwargs))
    raise AssertionError('threading.Thread should not be created on cache hit')


def _fail_loads(*args, **kwargs):
    loads_calls.append((args, kwargs))
    raise AssertionError('json.loads should not be called on cache hit')


threading.Thread = _fail_thread
json.loads = _fail_loads
try:
    second_raw = api.run_limited('smart', q_cache, '', '', '', 22, include_curves=False)
finally:
    threading.Thread = orig_thread
    json.loads = orig_loads

ck('cache-hit-exact-match', second_raw == first_raw)
ck('cache-hit-no-thread', len(thread_calls) == 0, 'thread_calls=%d' % len(thread_calls))
ck('cache-hit-no-json-loads', len(loads_calls) == 0, 'loads_calls=%d' % len(loads_calls))
ck('cache-hit-updates-ans', str(api.SESSION['ans']) == '4*x**3', 'ans=%r' % (api.SESSION['ans'],))

# 4) Cached failure hits _FAILCACHE in run_limited before spawning a thread
api._CACHE.clear()
api._FAILCACHE.clear()
q_fail = 'integral sqrt(tan(x^2)) dx'
fail1 = api.run_limited('smart', q_fail, '', '', '', 22, include_curves=False)
threading.Thread = _fail_thread
json.loads = _fail_loads
try:
    fail2 = api.run_limited('smart', q_fail, '', '', '', 22, include_curves=False)
finally:
    threading.Thread = orig_thread
    json.loads = orig_loads
ck('failcache-hit-no-thread', fail2 == fail1 and len(thread_calls) == 0 and len(loads_calls) == 0)

# 5) ans-dependent queries do not collide when SESSION['ans'] changes
api._CACHE.clear()
api._FAILCACHE.clear()
api.run_limited('smart', '2+2', '', '', '', 22, include_curves=False)
ans_plus_1 = json.loads(api.run_limited('smart', 'ans + 1', '', '', '', 22, include_curves=False))
ans_plus_2 = json.loads(api.run_limited('smart', 'ans + 1', '', '', '', 22, include_curves=False))
ck('ans-query-tracks-session', ans_plus_1.get('result') == '5' and ans_plus_2.get('result') == '6',
   'r1=%r r2=%r' % (ans_plus_1.get('result'), ans_plus_2.get('result')))

# 6) Explicit kind="plot" still returns curves even when include_curves=False
api._CACHE.clear()
plot_res = json.loads(api.run_limited('plot', 'sin(x)', '-6', '6', '', 22, include_curves=False))
ck('explicit-plot-unchanged', plot_res.get('ok') is True and bool(plot_res.get('curves')))

print('---')
if FAIL:
    print('auto_curves_cache_suite FAILED: %d (%s)' % (len(FAIL), ', '.join(FAIL)))
    sys.exit(1)
print('auto_curves_cache_suite ALL GREEN')
