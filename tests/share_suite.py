# v0.9: every solution that shows steps must yield clean plain text for "share with steps" (no undefined/empty step text).
import json, random, sys
import api
random.seed(9); fails = []; n = 0; withsteps = 0
def run(t):
    r = api.run_limited('live', t, '', '', '', 40); return json.loads(r) if isinstance(r, str) else r
cases = []
fs = ['sin(x)', 'cos(x)', 'e^x', 'ln(x)', 'x^2', 'tan(x)', 'sqrt(x)', '1/x', 'arctan(x)']
for _ in range(30):
    a, b = random.sample(fs, 2); c = random.randint(2, 9)
    cases.append('d/dx %d*%s*%s' % (c, a, b)); 
for _ in range(20):
    c = random.randint(1, 9); k = random.randint(1, 5); cases.append('integral %d*x^%d dx' % (c, k))
    cases.append('integral x*%s dx' % random.choice(['sin(x)', 'cos(x)', 'e^x']))
for _ in range(20):
    cases.append('%d*x^2+%d*x-%d=0' % (random.randint(1, 5), random.randint(-9, 9), random.randint(1, 9)))
cases += ['limit x->0 sin(x)/x', 'limit x->oo (1+1/x)^x', 'x^3-x-1=0', 'laplace sin(3t)', 'analyze x^3-3x']
for t in cases:
    n += 1
    try: r = run(t)
    except Exception as e: fails.append((t, 'EXC ' + str(e)[:60])); continue
    if not r.get('ok'): continue
    st = r.get('steps') or []
    if not st: continue
    withsteps += 1
    for i, s in enumerate(st):
        txt = s.get('t')
        if txt is None: txt = ' '.join(g.get('v', '') for g in (s.get('segs') or []))
        if not s.get('ar') or not str(txt).strip() or 'undefined' in str(txt) or 'None' in str(txt):
            fails.append((t, i, s.get('ar'), str(txt)[:40])); break
print('cases', n, 'with steps', withsteps, 'fails', len(fails)); [print(f) for f in fails[:10]]
sys.exit(1 if fails else 0)
