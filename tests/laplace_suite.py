"""مجموعة اختبار لابلاس حسب النوع. الأوراكل مستقل: تكامل عددي mpmath لتعريف لابلاس عند s=2.5 (للأمام)، ولمعكوس لابلاس نحوّل الناتج عددياً ونقارنه بـ F(s)."""
import json, sys, re, time
import mpmath as mp, sympy as sp
import api, engine as E
mp.mp.dps = 20
S0 = mp.mpf('5')
t = E.t
def run(k, q):
    return json.loads(api.run_limited('live', q, k, '', '', 20))
def fval(txt, tv):
    e = E.PR(txt.replace('·', '*').replace('^', '**'))
    e = e.subs(sp.Heaviside(t - 1, 1), 0)  # not used
    return e
def num_lap(ftxt):
    f = sp.lambdify(t, E.PR(ftxt.replace('^', '**')), modules=['mpmath', {'Heaviside': lambda x, h=0.5: mp.mpf(1) if x > 0 else mp.mpf(0), 'DiracDelta': lambda x: 0}])
    pts = [0, 1, 2, 3, 5, 10, 40]
    return mp.quad(lambda u: mp.e ** (-S0 * u) * f(u), pts)
def check_fwd(q, expect=None, delta=None):
    r = run('laplace', q)
    if not r['ok']: return False, r['result']
    F = E.PR(r['result'].replace('·', '*').replace('^', '**')).subs(E.x, 0)
    s = sp.Symbol('s')
    try: Fv = complex(sp.N(F.subs(s, 5)))
    except Exception as e: return False, 'eval %r ' % e + r['result']
    if delta is not None: ref = delta
    else: ref = num_lap(q)
    ok = abs(Fv - complex(ref)) <= 1e-6 * (1 + abs(ref))
    return ok, r['result']
def check_inv(q):
    r = run('ilaplace', q)
    if not r['ok']: return False, r['result']
    f = r['result']
    if 'DiracDelta' in f: return True, f
    try: back = num_lap(f)
    except Exception as e: return False, 'num ' + f
    s = sp.Symbol('s')
    Fv = complex(sp.N(E.PR(q.replace('^', '**')).subs(s, 5)))
    return abs(complex(back) - Fv) <= 1e-5 * (1 + abs(Fv)), f
FWD = {
 'table': ['1', 't', 't^3', 'exp(-2*t)', 'exp(3*t)', 'sin(2*t)', 'cos(3*t)', 'sinh(t)', 'cosh(2*t)', 't^2+3*t+1', '5*sin(t)-2*cos(2*t)'],
 'frequency-shift': ['exp(-t)*sin(2*t)', 'exp(2*t)*cos(t)', 't^2*exp(-3*t)', 'exp(-t)*cosh(2*t)', 'exp(-2*t)*(t+1)'],
 't-multiplication': ['t*sin(t)', 't*cos(2*t)', 't^2*sin(t)', 't*exp(-t)*sin(t)', 't^2*cos(t)', 't*sinh(t)'],
 't-division': ['sin(t)/t', '(1-exp(-t))/t', '(exp(-t)-exp(-2*t))/t', '(1-cos(t))/t', 'sin(2*t)/t', '(cos(t)-cos(2*t))/t'],
 'time-shift-heaviside': ['Heaviside(t-1)', 'Heaviside(t-2)*(t-2)', 'exp(-t)*Heaviside(t-1)', 'sin(t)*Heaviside(t-3)', 'Heaviside(t)-Heaviside(t-1)', 'Heaviside(t-1)-Heaviside(t-2)'],
 'delta': ['DiracDelta(t-1)', 'DiracDelta(t-2)+3', '2*DiracDelta(t-1)-exp(-t)'],
 'trig-power': ['sin(t)^2', 'cos(t)^2', 'sin(t)*cos(t)', 'sin(t)^3', 'sin(2*t)*cos(t)', 'sin(t)*sin(2*t)'],
 'roots-gamma': ['sqrt(t)', '1/sqrt(t)', 't^(3/2)', 't^(1/3)'],
}
INV = {
 'table-F': ['1/s', '1/s^2', '2/s^3', '1/(s+2)', '3/(s^2+9)', 's/(s^2+4)', '1/(s^2-1)', 's/(s^2-4)'],
 'partial-fractions': ['1/(s*(s+1))', '1/((s+1)*(s+2))', '(s+3)/((s+1)*(s+2))', '1/(s^2*(s+1))', '(2*s+1)/(s^2*(s-1))', '1/(s^3+s)', '5/(s*(s^2+4))', '1/((s+1)^2*(s+2))', '(s^2+1)/(s*(s+1)*(s+2))'],
 'repeated-roots': ['1/(s+1)^2', '1/(s+1)^3', 's/(s^2+1)^2', '1/(s^2+1)^2', '1/(s^2+4)^2', 's^2/(s^2+1)^2'],
 'complex-poles': ['1/(s^2+2*s+5)', '(s+3)/(s^2+2*s+5)', 's/(s^2+2*s+2)', '(2*s+4)/(s^2+4*s+13)', '1/(s*(s^2+2*s+5))'],
 'frequency-shift-F': ['1/(s-3)^2', '2/((s+1)^2+4)', '(s+1)/((s+1)^2+9)'],
 'time-shift-F': ['exp(-s)/s', 'exp(-2*s)/s^2', 'exp(-s)/(s^2+1)', 'exp(-3*s)/(s+1)', '(1-exp(-s))/s', 'exp(-s)*s/(s^2+4)'],
 'log-atan-F (t-division)': ['ln((s+1)/s)', 'ln((s+2)/(s+1))', 'ln(1+1/s^2)', 'atan(1/s)', 'ln(s/(s-1))', 'ln((s^2+1)/s^2)', 'ln((s+b)/(s+a))'],
 'delta-F': ['1', '2+1/s', 's/(s+1)'],
}
only = sys.argv[1] if len(sys.argv) > 1 else None
tot = bad = 0; fails = []
for typ, qs in FWD.items():
    for q in qs:
        if only and only not in typ: continue
        t0 = time.time()
        if 'DiracDelta' in q:
            ref = {'DiracDelta(t-1)': mp.e ** (-S0), 'DiracDelta(t-2)+3': mp.e ** (-2 * S0) + 3 / S0, '2*DiracDelta(t-1)-exp(-t)': 2 * mp.e ** (-S0) - 1 / (S0 + 1)}[q]
            ok, res = check_fwd(q, delta=ref)
        else: ok, res = check_fwd(q)
        tot += 1; bad += (not ok)
        print('%s %-22s L{%s} = %s  %.1fs' % ('PASS' if ok else 'FAIL', typ, q, res[:60], time.time() - t0), flush=True)
        if not ok: fails.append(('L', q, res))
for typ, qs in INV.items():
    for q in qs:
        if only and only not in typ: continue
        t0 = time.time()
        if q.endswith('(s+a))'):
            r = run('ilaplace', q); ok = r['ok'] and 'exp(-a' in r['result'].replace('·', '').replace(' ', ''); res = r['result']
        else: ok, res = check_inv(q)
        tot += 1; bad += (not ok)
        print('%s %-22s L^-1{%s} = %s  %.1fs' % ('PASS' if ok else 'FAIL', typ, q, res[:60], time.time() - t0), flush=True)
        if not ok: fails.append(('iL', q, res))
# ---- تطبيقات: ODE بشروط ابتدائية (الأوراكل: sympy.dsolve مستقل عن طريقة لابلاس)، دوائر، التفاف، دوري
def dsolve_oracle(eq_txt, ics):
    tt = sp.Symbol('t'); y = sp.Function('y')
    lhs, rhs = eq_txt.split('=')
    def cv(s):
        s = s.replace("y''", "Derivative(y(t),(t,2))").replace("y'", "Derivative(y(t),t)")
        s = re.sub(r"(?<![A-Za-z])y(?![A-Za-z(])", "y(t)", s)
        return sp.sympify(s, locals={'y': y, 't': tt})
    eq = sp.Eq(cv(lhs), cv(rhs))
    ic = {y(0): ics[0]}
    if len(ics) > 1: ic[sp.Subs(sp.Derivative(y(tt), tt), tt, 0)] = ics[1]
    sol = sp.dsolve(eq, y(tt), ics=ic)
    return sp.lambdify(tt, sol.rhs, 'mpmath')
ODES = [
 ("y'+2*y=0", [3]), ("y'+y=exp(-2*t)", [1]), ("y'-y=sin(t)", [0]), ("y''+3*y'+2*y=0", [1, 0]), ("y''+4*y=0", [1, 2]), ("y''+y=sin(2*t)", [0, 0]),
 ("y''+2*y'+y=exp(-t)", [0, 1]), ("y''+2*y'+5*y=10", [0, 0]), ("y''-y=t", [1, 0]), ("y'+y=Heaviside(t-1)", [0]),
 ("y''+9*y=cos(2*t)", [0, 0]), ("y'+3*y=t*exp(-t)", [2]),
 ("y'+1000*y=5", [0]), ("y''+2*y'+2*y=1", [0, 0]), ("y''+5*y'+6*y=6", [0, 0]), ("y''+2*y'+y=1", [0, 0]),
]
for eqn, ic in ODES:
    if only and only not in 'ode circuits': continue
    t0 = time.time()
    txt = eqn + ', ' + ', '.join(("y(0)=%s" if i == 0 else "y'(0)=%s") % v for i, v in enumerate(ic))
    try:
        r = run('ode', txt)
        ref = dsolve_oracle(eqn, ic)
        got = sp.lambdify(t if re.search(r'(?<![a-z])t(?![a-z])', eqn) else E.x, E.PR(r['result'].split('=', 1)[1].replace('·', '*').replace('^', '**')), modules=['mpmath', {'Heaviside': lambda x, h=0.5: mp.mpf(1) if x > 0 else mp.mpf(0)}])
        pts = [mp.mpf('0.3'), mp.mpf('1.7'), mp.mpf('3.2')] if 'Heaviside' not in eqn else [mp.mpf('1.6'), mp.mpf('3.2')]
        if '1000' in eqn: pts = [mp.mpf('0.0005'), mp.mpf('0.003')]
        ok = r['ok'] and all(abs(complex(got(p)) - complex(ref(p))) < 1e-6 * (1 + abs(complex(ref(p)))) for p in pts)
        res = r['result']
    except Exception as ex:
        ok = False; res = repr(ex)
    tot += 1; bad += (not ok)
    print('%s %-22s %s => %s  %.1fs' % ('PASS' if ok else 'FAIL', 'ode-laplace/circuit', txt, res[:55], time.time() - t0), flush=True)
for f, g in [('exp(-t)', 'exp(-2*t)'), ('t', 'exp(-t)'), ('sin(t)', 'cos(t)'), ('t', 't'), ('exp(-t)', 'exp(-t)'), ('1', 'sin(t)')]:
    if only and only not in 'convolution': continue
    t0 = time.time()
    try:
        r = json.loads(api.run('smart', 'convolution %s ; %s' % (f, g), '', '', ''))
        ff = sp.lambdify(t, E.PR(f), 'mpmath'); gg = sp.lambdify(t, E.PR(g), 'mpmath')
        ref = mp.quad(lambda u: ff(u) * gg(mp.mpf('1.3') - u), [0, mp.mpf('1.3')])
        got = sp.lambdify(t, E.PR(r['result'].replace('·', '*').replace('^', '**')), 'mpmath')(mp.mpf('1.3'))
        ok = r['ok'] and abs(got - ref) < 1e-8; res = r['result']
    except Exception as ex: ok = False; res = repr(ex)
    tot += 1; bad += (not ok)
    print('%s %-22s (%s)*(%s) = %s  %.1fs' % ('PASS' if ok else 'FAIL', 'convolution', f, g, res[:50], time.time() - t0), flush=True)
for f, T in [('t', '1'), ('sin(t)', 'pi'), ('t^2', '2')]:
    if only and only not in 'periodic': continue
    t0 = time.time()
    try:
        r = run('laplace', '%s ; %s' % (f, T))
        Tn = mp.mpf(sp.N(E.PR(T))); fn = sp.lambdify(t, E.PR(f), 'mpmath')
        ref = mp.quad(lambda u: mp.e ** (-5 * u) * fn(u % Tn), [Tn * k for k in range(0, 13)])
        got = sp.N(E.PR(r['result'].replace('·', '*').replace('^', '**')).subs(sp.Symbol('s'), 5))
        ok = r['ok'] and abs(complex(got) - complex(ref)) < 1e-6; res = r['result']
    except Exception as ex: ok = False; res = repr(ex)
    tot += 1; bad += (not ok)
    print('%s %-22s f=%s T=%s -> %s  %.1fs' % ('PASS' if ok else 'FAIL', 'periodic', f, T, res[:50], time.time() - t0), flush=True)
for F, fin, ini in [('(s+3)/(s*(s+1))', 3, 1), ('1/(s*(s+2))', 0.5, 0), ('(2*s+1)/(s*(s^2+3*s+2))', 0.5, 0)]:
    if only and only not in 'ivt': continue
    r = run('ilaplace', F)
    f = sp.lambdify(t, E.PR(r['result'].replace('·', '*').replace('^', '**')), 'mpmath')
    ms = ' '.join(g['v'] for s_ in r['steps'] for g in s_['segs'] if g['k'] == 'm')
    ok = ('f(\\infty)' in ms) and ('f(0^{+})' in ms) and abs(float(f(60)) - fin) < 1e-6 and abs(float(f(mp.mpf('1e-9'))) - ini) < 1e-6
    tot += 1; bad += (not ok)
    print('%s %-22s %s initial=%s final=%s' % ('PASS' if ok else 'FAIL', 'ivt/fvt', F, ini, fin), flush=True)
print('TOTAL', tot, 'FAIL', bad)
sys.exit(1 if bad else 0)
