import json, random, re, sys, time, sympy as sp, api, engine as E
x = E.x; random.seed(11); bad = 0; n = 0
fs = ['x^3-3x', 'x^2-4', 'x^4-2x^2', '1/(x-1)', 'x^2/(x^2+1)', 'ln(x)', 'sqrt(x)', 'x*e^(-x)', 'x^3+x', 'sin(x)', '(x^2-1)/(x^2+1)', 'e^x/(1+e^x)', 'abs(x)', '1/x']
for _ in range(14):
    a, b, c, d = [random.randint(-5, 5) for _ in range(4)]
    fs.append(f'{a or 1}*x^3+({b})*x^2+({c})*x+({d})')
    fs.append(f'x^2/(x+{random.randint(1,4)})')
for t in fs:
    n += 1; t0 = time.time()
    r = api.run_limited('smart', 'analyze ' + t, '', '', '', 40); r = json.loads(r) if isinstance(r, str) else r
    if time.time() - t0 > 20: bad += 1; print('SLOW', t); continue
    if not r.get('ok') or not r.get('result'): bad += 1; print('NOT OK', t, str(r.get('result'))[:60]); continue
    f = E.P(t)
    # extrema check: each reported local extremum value must beat its neighbours numerically
    for m in re.finditer(r'x=([^:]+): (عظمى|صغرى) محلية', r['result']):
        try:
            q = sp.N(E.P(m.group(1)), 15); fq = sp.N(f.subs(x, q))
            for h in (1e-3, -1e-3):
                fn = sp.N(f.subs(x, q + h))
                if (m.group(2) == 'عظمى' and fn > fq + 1e-9) or (m.group(2) == 'صغرى' and fn < fq - 1e-9): raise ValueError('not extremum')
        except ValueError: bad += 1; print('BAD EXTREMUM', t, m.group(0))
        except Exception: pass
    # range check: sampled values must lie inside the stated range text bounds (finite lower/upper)
    rm = re.search(r'المدى: ([^|]+)', r['result'])
    if rm:
        ivs = re.findall(r'([\[(])\s*([^,\[\]()]+?), ([^,\[\]()]+?)([\])])', rm.group(1))
        def inside(val):
            for lb, lo, hi, rb in ivs:
                lov = -1e18 if '∞' in lo else float(sp.N(E.P(lo))); hiv = 1e18 if '∞' in hi else float(sp.N(E.P(hi)))
                if (val > lov or (val == lov and lb == '[')) and (val < hiv or (val == hiv and rb == ']')): return True
                if abs(val - lov) < 1e-9 or abs(val - hiv) < 1e-9: return True
            return False
        for v in [-7.3, -2.1, -0.5, 0.3, 1.7, 3.9, 8.2]:
            try:
                val = complex(sp.N(f.subs(x, v)))
                if abs(val.imag) > 1e-9 or val.real != val.real: continue
                if ivs and not inside(val.real): bad += 1; print('OUT OF RANGE', t, v, val, rm.group(1))
            except Exception: pass
print('analyze_suite cases', n, 'fails', bad)
sys.exit(1 if bad > 0 else 0)
