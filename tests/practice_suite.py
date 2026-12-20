import time, sympy as sp, api, engine as E, adv as A, json
bad = 0; n = 0; slow = 0
def exp_text(topic, expr):
    f = A.P(expr.split('@')[0])
    if topic == 'diff': return A.S(sp.diff(f, E.x))
    if topic == 'int': return A.S(sp.integrate(f, E.x))
    if topic == 'solve': return ' ، '.join(A.S(a) for a in sp.solve(f, E.x))
    return A.S(sp.limit(f, E.x, A.P(expr.partition('@')[2] or '0')))
for topic in ['diff', 'int', 'limit', 'solve']:
    for lv in '123':
        for _ in range(12):
            n += 1; t0 = time.time()
            p = A.practice(topic + ':' + lv)
            if not (p.get('problem') and p['topic'] == topic and p['level'] == int(lv)): bad += 1; print('FAIL shape', topic, lv); continue
            good = exp_text(p['topic'], p['expr']).replace(' ، ', ', ')
            c = A.check_answer(p['topic'], p['expr'], good)
            w = A.check_answer(p['topic'], p['expr'], '12345.5')
            if not c['correct']: bad += 1; print('FAIL right-rejected', topic, lv, p['expr'], good)
            if w['correct']: bad += 1; print('FAIL wrong-accepted', topic, lv, p['expr'])
            if time.time() - t0 > 8: slow += 1
r = json.loads(api.run_limited('practice', 'diff:3', '', '', '')); 
if not r.get('ok') or not r.get('problem'): bad += 1; print('FAIL api route')
print('practice_suite cases', n, 'fails', bad, 'slow', slow)
import sys
sys.exit(1 if bad else 0)
