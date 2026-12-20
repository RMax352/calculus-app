# Generated-case regression: multi-root display, numeric root check, step segment hygiene, long-result safety.
import json, random, re, sys, itertools
import sympy as sp, api, engine as E
x = E.x; random.seed(7); bad = 0; n = 0; fails = []
MR = 0
def run(t):
    r = api.run_limited('live', t, '', '', '', 40); return json.loads(r) if isinstance(r, str) else r
def poly_str(co):
    return '+'.join('%d*x^%d' % (c, k) for k, c in enumerate(co) if c).replace('+-', '-')
MR = 0
cases = []
for _ in range(40):  # random cubics / quartics / quadratics = const
    deg = random.choice([2, 3, 3, 4]); co = [random.randint(-9, 9) for _ in range(deg)] + [random.randint(1, 9)]
    cases.append((poly_str(co) + '=' + str(random.randint(-9, 9))))
cases += ['9x^(3)-9x=9', 'x^3-x-1=0', 'x^3+x+1=0', 'x^4+1=0', 'x^5-x-1=0', '2x^3-3x^2+5x-7=0', 'x^2+x+1=0', 'x^3=1', 'x^3-3x+1=0']
for c in cases:
    n += 1
    try: d = run(c)
    except Exception as e: bad += 1; fails.append((c, 'EXC ' + str(e)[:60])); continue
    if not d.get('ok'): continue  # unsolvable is allowed; wrong output is not
    res = d.get('result', ''); parts = res.split(' ، ')
    if len(parts) > 1 and d.get('kind') == 'solve':
        rt = d.get('rootsTex'); MR += 1
        if not rt: bad += 1; fails.append((c, 'no rootsTex')); continue
        if len(re.findall(r'[a-z]_\{\d+\} =', rt)) != len(parts): bad += 1; fails.append((c, 'rows')); continue
        L, R = (c.split('=') + ['0'])[:2]; f = E.P(L) - E.P(R)
        for p in parts:
            z = complex(sp.N(api.PR(re.split(r'[=≈]', p, 1)[1]).subs(sp.Symbol('i'), sp.I), 15))
            if abs(complex(f.subs(x, z))) > 1e-6 * max(1, abs(z) ** 5): bad += 1; fails.append((c, 'root residual', str(z))); break
    for s in d.get('steps', []):
        for g in s.get('segs', []):
            if g['k'] == 'm' and re.fullmatch(r'\d+', g['v'].strip()): bad += 1; fails.append((c, 'stray number seg', s['t'][:50]))
            if g['k'] == 'm' and re.search(r'NaN|tilde', g['v']): bad += 1; fails.append((c, 'bad tex', g['v'][:40]))
# integrals parse class: bare-variable powers are never limits
for v in 'xyt':
    for e in ['2', '3', '(2)', '(n)']:
        n += 1; a = api.smart('integral %s^%s e^(%s) d%s' % (v, e, v, v))
        if a['args'][1:] != ('', ''): bad += 1; fails.append(('limits', v, e, a['args']))
print('gen_suite cases', n, 'fails', bad, 'multiroot-checked', MR)
for f in fails[:15]: print(f)
sys.exit(1 if bad else 0)
