# -*- coding: utf-8 -*-
"""قشرة اختبارات: (1) نفس المدخل الفاشل ميتكررش بنفس المحاولة، (2) مفيش صندوق ناتج فاضي.
التشغيل: PYTHONPATH=app/src/main/python python3 tests/failcache_suite.py"""
import json, time, sys
import api

FAIL = []
def ck(name, cond, info=''):
    if cond:
        print('PASS  %s' % name)
    else:
        print('FAIL  %s   %s' % (name, info)); FAIL.append(name)

def run(q):
    return json.loads(api.run('smart', q, '', '', ''))

# 1) مدخل فاشل: أول مرة بيحسب، تاني مرة نفس الرسالة بالظبط وبسرعة
api._FAILCACHE.clear(); api._CACHE.clear()
q = 'integral sqrt(tan(x^2)) dx'
api.precompute_clean(); t0 = time.time(); a = run(q); t1 = time.time() - t0
api.precompute_clean(); t0 = time.time(); b = run(q); t2 = time.time() - t0
ck('fail-first-run-real', t1 > 0.05, 't1=%.3f' % t1)
ck('fail-same-json', a == b)
ck('fail-second-fast', t2 < 0.05, 't2=%.3f' % t2)
ck('fail-not-ok', a.get('ok') is False)

# 2) مدخل ناجح ميتأثرش: بيتخزن في _CACHE ومش في _FAILCACHE
q2 = 'integral sqrt(tan(x)) dx'
api.precompute_clean(); c = run(q2)
ck('ok-result', c.get('ok') is True, str(c.get('result'))[:60])
ck('ok-not-in-failcache', all('sqrt(tan(x)) dx' != k[1] for k in api._FAILCACHE), str(list(api._FAILCACHE.keys()))[:80])

# 3) مفيش صندوق فاضي: أي مدخل غلط أو غير مدعوم لازم يرجع نص مش فاضي
bad = ['', ' ', 'integral', 'sqrt(', 'foo(2)', 'beta(', 'integral sqrt(tan(x^2)) dx', 'Gamma(',
       'integral 1/(x^4+1) from', 'diff f(x),x=0', 'begincases x+1 \\\\ x+2 endcases', 'beta(1,2,3)']
empty = []
for q in bad:
    try:
        r = run(q)
    except Exception as e:
        empty.append((q, 'EXC %s' % e)); continue
    if not (isinstance(r.get('result'), str) and r['result'].strip()):
        empty.append((q, repr(r.get('result'))))
ck('no-empty-result-box', not empty, str(empty)[:200])

# 4) رسالة "مفيش دالة أولية" واضحة مش "تعذّر الحساب"
r = run('integral sqrt(tan(x^2)) dx')
ck('nonelem-label-explicit', r['result'].startswith('\u2204'), r['result'])

# 5) تخزين المتغيرات والمعادلات أحادية الحرف الناجحة ما تدخلش _FAILCACHE أبداً
api._FAILCACHE.clear(); api._CACHE.clear()
api.E.SESSION['vars'] = {}
r_a1 = run('a = 5')
r_a2 = run('a = a + 1')
r_eq = run('v = 3*t + 1')
ck('assign-self-ref-once', r_a1.get('ok') is True and r_a2.get('ok') is True and r_a2.get('result') == 'a = 6', str(r_a2.get('result')))
ck('assign-not-in-cache', all(k[1] not in ('a = 5', 'a = a + 1') for k in api._CACHE), str(list(api._CACHE.keys()))[:80])
ck('single-letter-eq-in-cache', r_eq.get('ok') is True and any(k[1] == 'v = 3*t + 1' for k in api._CACHE), str(list(api._CACHE.keys()))[:80])
ck('assign-and-eq-not-in-failcache', len(api._FAILCACHE) == 0, str(list(api._FAILCACHE.keys()))[:80])

print('---')
if FAIL:
    print('failcache_suite FAILED: %d' % len(FAIL)); sys.exit(1)
print("failcache_suite ALL GREEN 12 checks")
