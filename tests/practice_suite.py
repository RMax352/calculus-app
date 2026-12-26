import time, re, sympy as sp, api, engine as E, adv as A, json
ARABIC_RE = re.compile(r'[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]')
bad = 0; n = 0; slow = 0
def exp_text(topic, expr):
    f = A.P(expr.split('@')[0])
    if topic == 'diff': return A.S(sp.diff(f, E.x))
    if topic == 'int': return A.S(sp.integrate(f, E.x))
    if topic == 'solve': return ', '.join(A.S(a) for a in sp.solve(f, E.x))
    return A.S(sp.limit(f, E.x, A.P(expr.partition('@')[2] or '0')))
for topic in ['diff', 'int', 'limit', 'solve']:
    for lv in '123':
        for _ in range(12):
            n += 1; t0 = time.time()
            p = A.practice(topic + ':' + lv)
            if not (p.get('problem') and p['topic'] == topic and p['level'] == int(lv)): bad += 1; print('FAIL shape', topic, lv); continue
            good = exp_text(p['topic'], p['expr'])
            c = A.check_answer(p['topic'], p['expr'], good)
            w = A.check_answer(p['topic'], p['expr'], '12345.5')
            if not c['correct']: bad += 1; print('FAIL right-rejected', topic, lv, p['expr'], good)
            if w['correct']: bad += 1; print('FAIL wrong-accepted', topic, lv, p['expr'])
            if topic == 'solve' and ('،' in c.get('expected', '') or '،' in w.get('expected', '')):
                bad += 1; print('FAIL arabic-comma-expected', topic, lv, c.get('expected'))
            if time.time() - t0 > 8: slow += 1

# Parse error, hint, reveal, and zero-Arabic checks across all 4 topics
sample_exprs = {
    'diff': '3*x^2+2*x',
    'int': 'x*sin(x)',
    'limit': '(x^2-4)/(x-2)@2',
    'solve': 'x**2 - x - 6',
}
for topic, expr in sample_exprs.items():
    for malformed in ['2x+', 'sin(', '', '1, 2+']:
        n += 1
        err_direct = A.check_answer(topic, expr, malformed)
        err_api = json.loads(api.run('check', topic, expr, malformed))
        for label, res in (('direct', err_direct), ('api', err_api)):
            if res.get('ok') is not False or res.get('error') is not True or res.get('correct') is not False:
                bad += 1; print('FAIL parse-error-shape', label, topic, repr(malformed), res)
            for k in ('result', 'errorMessage', 'errorPt', 'errorEn'):
                val = str(res.get(k) or '')
                if not val.strip() or ARABIC_RE.search(val):
                    bad += 1; print('FAIL parse-error-text', label, topic, repr(malformed), k, repr(val))

    n += 1
    h = json.loads(api.run('practice_hint', topic, expr))
    if not h.get('ok'):
        bad += 1; print('FAIL hint-ok', topic, h)
    for k in ('hintPt', 'hintEn', 'result'):
        val = str(h.get(k) or '')
        if not val.strip() or ARABIC_RE.search(val):
            bad += 1; print('FAIL hint-text', topic, k, repr(val))

    n += 1
    rev = json.loads(api.run('practice_reveal', topic, expr))
    if not rev.get('ok') or not rev.get('expected') or ARABIC_RE.search(str(rev.get('expected'))):
        bad += 1; print('FAIL reveal', topic, rev)
    if topic == 'solve' and ', ' not in rev.get('expected', ''):
        bad += 1; print('FAIL reveal-solve-comma', rev)

r = json.loads(api.run_limited('practice', 'diff:3', '', '', ''))
if not r.get('ok') or not r.get('problem'): bad += 1; print('FAIL api route')
print('practice_suite cases', n, 'fails', bad, 'slow', slow)
import sys
sys.exit(1 if bad else 0)
