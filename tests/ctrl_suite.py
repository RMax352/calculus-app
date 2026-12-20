# Bode / Nyquist / phase portrait class tests (generated cases)
import random, math, json, cmath, re
import api, ctrl
random.seed(24)
fails = 0; n = 0
def bad(*a):
    global fails; fails += 1; print('FAIL', *a)
def run(q):
    return json.loads(api.run_limited('smart', q, '', '', ''))

# 1. Bode / Nyquist on random stable/unstable transfer functions built from known roots
for i in range(120):
    k = random.choice([1, 2, 5, 10, 0.5])
    nz = random.randint(0, 1); npl = random.randint(nz + 1, 3)
    zs = [-random.choice([1, 2, 3, 5]) for _ in range(nz)]
    ps = [random.choice([-1, -2, -3, -5, -10]) for _ in range(npl)]
    if random.random() < .25: ps[0] = random.choice([1, 2])
    num = '*'.join('(s%+d)' % -z for z in zs) or '1'
    den = '*'.join('(s%+d)' % -p for p in ps)
    q = '%s*%s/(%s)' % (k, num, den)
    for kind in ('bode', 'nyquist'):
        n += 1
        r = run(kind + ' ' + q)
        if not r.get('ok'): bad(kind, q, r.get('err_raw')); continue
        st = [s for s in r['sections'] if 'مستقر' in s['title'] or 'الاستقرار' in s['title']]
        if kind == 'bode':
            want = all(p < 0 for p in ps)
            titles = [s['title'] for s in r['sections']]
            ok = ('النظام مستقر' in titles) == want
            if not ok: bad('stability', q, titles)
            pn = [c for c in r['panels']]
            if len(pn) != 2 or len(pn[0]['curves'][0]['points']) != 401: bad('panels', q)
            # magnitude check vs direct evaluation at one point
            w = 1.0
            Hs = k * math.prod(1j * w - z for z in zs) / math.prod(1j * w - p for p in ps)
            pts = r['panels'][0]['curves'][0]['points']
            lw = [p[0] for p in pts]
            j = min(range(len(pts)), key=lambda i: abs(lw[i]))
            wj = 10 ** lw[j]
            Hs = k * math.prod(1j * wj - z for z in zs) / math.prod(1j * wj - p for p in ps)
            if abs(20 * math.log10(abs(Hs)) - pts[j][1]) > 1e-6: bad('mag', q)
            ph = r['panels'][1]['curves'][0]['points'][j][1]
            d = (ph - math.degrees(cmath.phase(Hs)) + 180) % 360 - 180
            if abs(d) > 1e-4: bad('phase', q, ph, math.degrees(cmath.phase(Hs)))
        else:
            c = r['curves']
            up, dn = c[0]['points'], c[1]['points']
            if len(up) != len(dn) or not r.get('equal'): bad('nyq shape', q)
            for a, b in zip(up, dn):
                if a[0] is not None and (abs(a[0] - b[0]) > 1e-12 or abs(a[1] + b[1]) > 1e-12): bad('mirror', q); break
            cl = [s for s in r['sections'] if 'الحلقة المغلقة' in s['title']]
            if not cl: bad('closed loop section', q)
            # closed-loop stability via roots of den + num
            import sympy as sp
            S = sp.Symbol('s')
            e = sp.sympify(q.replace('^', '**'))
            nn, dd = sp.fraction(sp.together(e))
            rts = sp.Poly(sp.expand(nn + dd), S).nroots()
            want = all(complex(x).real < -1e-9 for x in rts)
            if ('الحلقة المغلقة مستقرة' in [s['title'] for s in r['sections']]) != want: bad('cl stability', q)

# 2. margins: known textbook values
r = run('bode 10/(s*(s+1)*(s+10))')
sec = {s['title']: s['latex'] for s in r['sections']}
n += 1
if not (sec.get('هامش الطور', '').startswith('47.4') and sec.get('هامش الكسب', '').startswith('20.83')): bad('margins', sec)

# 3. phase portraits of linear systems: classification vs eigenvalues, equilibrium at origin
TY = {"saddle": "سرج", "center": "مركز", "stable spiral": "حلزوني مستقر", "unstable spiral": "حلزوني غير مستقر", "stable node": "عقدة مستقرة", "unstable node": "عقدة غير مستقرة"}
for i in range(120):
    a, b, c, d = [random.randint(-4, 4) for _ in range(4)]
    det = a * d - b * c; tr = a + d
    if det == 0: continue
    n += 1
    q = "phase x'=%d*x+%d*y; y'=%d*x+%d*y" % (a, b, c, d)
    r = run(q)
    if not r.get('ok'): bad(q, r.get('err_raw')); continue
    if det < 0: want = 'سرج'
    elif tr == 0: want = 'مركز'
    elif tr * tr - 4 * det < 0: want = TY['stable spiral' if tr < 0 else 'unstable spiral']
    else: want = TY['stable node' if tr < 0 else 'unstable node']
    got = [s['title'] for s in r['sections'][1:]]
    if got != [want]: bad(q, got, want)
    # trajectories follow the field: tangent direction of each polyline close to field direction
    cs = r['curves'][:-1]
    for cv in cs[:6]:
        pts = cv['points']; k = pts.index([None, None]) if [None, None] in pts else len(pts)
        for m in range(2, k - 2, 11):
            p0, p1 = pts[m - 1], pts[m + 1]
            tx, ty_ = p1[0] - p0[0], p1[1] - p0[1]
            X, Y = pts[m]
            fx, fy = a * X + b * Y, c * X + d * Y
            nn_, mm_ = math.hypot(tx, ty_), math.hypot(fx, fy)
            if nn_ < 1e-9 or mm_ < 1e-9: continue
            cosv = abs((tx * fx + ty_ * fy) / (nn_ * mm_))
            if cosv < 0.97: bad('tangent', q, cosv); break

# 4. nonlinear systems: equilibria
cases = [("x'=x(1-y); y'=y(x-1)", 2), ("x'=y; y'=-sin(x)", None), ("x'=y; y'=x-x^3", 3), ("x'=x^2+y^2-1; y'=x-y", 2)]
for q, ne in cases:
    n += 1
    r = run('phase ' + q)
    if not r.get('ok'): bad(q, r.get('err_raw')); continue
    if ne is not None and len(r['sections']) - 1 != ne: bad(q, len(r['sections']) - 1, ne)

# 5. errors give short Arabic labels
for q in ['bode x+1', 'bode 5', 'bode s^2/(s+1)', "phase x'=y", 'bode 1/(s+1', 'nyquist 1/(s^11+1)']:
    n += 1
    r = run(q)
    if r.get('ok') or not re.fullmatch(r'[⚠ \u0600-\u06ff]+', r.get('result', '')): bad('err', q, r.get('result'))
import time
for q in ['1/(s+1)^10', '(s+2)/(s^2+2s+5)/(s+3)', '1/(s^3+2s^2+2s+1)', '100/(s^2+0.5s+100)', '1/(s^2)', '1/(s^2+1)', '5*(s+1)^2/((s+2)^4)', 's/(s^2+4)']:
    for kind in ('bode', 'nyquist'):
        n += 1; t0 = time.time(); r = run(kind + ' ' + q)
        if not r.get('ok') or time.time() - t0 > 3: bad('hard', kind, q, r.get('err_raw'), round(time.time() - t0, 1))
print('ctrl cases', n, 'fails', fails)
import sys
sys.exit(1 if fails else 0)
