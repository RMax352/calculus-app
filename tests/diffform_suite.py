# differential-form ODE class: M dA + N dB = 0 in many placements and variable pairs
import json, re, random, itertools, api
import sympy as sp
random.seed(11)
PAIRS = [('x','y'), ('t','x'), ('t','y'), ('x','z'), ('t','z'), ('y','z')]
import sys
if len(sys.argv) > 1: PAIRS = [PAIRS[int(sys.argv[1])]]
def T(I, D):
    a, b, c = random.randint(1, 5), random.randint(1, 5), random.randint(1, 4)
    return [
      ("sep",  "(%d*%s-%d)"%(a,I,b), "(%d*%s-%d)"%(c,D,a), 'sep'),
      ("exact","(2*%s*%s+%d)"%(I,D,a), "(%s^2+%d)"%(I,b), 'exact'),
      ("lin",  "(%s+%d)"%(I,a), "(%d*%s-%d)"%(b,D,c), 'lin'),
      ("homog","(%s+%s)"%(I,D), "%s"%I, 'homog'),
      ("sep2", "%d*%s"%(a,D), "%d*%s"%(b,I), 'sep2'),
    ]
def build(I, D, CI, CD, form, sign):
    # equation CI dI + sign*CD dD = 0 , pieces placed in several styles
    sg = '-' if sign < 0 else '+'
    if form == 0: return "%s d%s %s %s d%s = 0" % (CI, I, sg, CD, D)
    if form == 1: return "d%s%s %s d%s%s = 0" % (I, CI, sg, D, CD)
    if form == 2: return "%sd%s%s%sd%s=0" % (CI, I, sg, CD, D)
    if form == 3: return "d%s%s=%sd%s%s" % (I, CI, '-' if sign > 0 else '', D, CD) if False else "%s d%s %s %s d%s = 0" % (CD, D, '+' if sign>0 else '-', CI, I)
    if form == 4: return "d%s/d%s = %s(%s)/(%s)" % (D, I, '-' if sign>0 else '', CI, CD)
    return "%s d%s %s %s d%s = 0" % (CI, I, sg, CD, D)
def expr(s):
    s = re.sub(r'(?<![A-Za-z])i(?![A-Za-z])','I',s.replace('·','*').replace('^','**'))
    return sp.sympify(s, locals={k: sp.Symbol(k) for k in 'xyzt'})
n = bad = unsupp = 0
for I, D in PAIRS:
    for rep in range(1):
        for name, CI, CD, _ in T(I, D):
            for form in range(5):
                for sign in (1, -1):
                    q = build(I, D, CI, CD, form, sign)
                    # coefficient meaning for the check:  CI*dI + sign*CD*dD = 0  -> dD/dI = -CI/(sign*CD) ; form 4/3 chosen consistent
                    if form == 3: sI, sD = (1 if sign > 0 else -1), 1; Mi = sp.Integer(sI) * expr(CI); Md = expr(CD)
                    elif form == 4: Mi = expr(CI) * (1 if sign > 0 else -1); Md = expr(CD)
                    else: Mi = expr(CI); Md = sign * expr(CD)
                    if form in (1, 2) and not (CI.startswith('(') and CD.startswith('(')): continue
                    n += 1
                    try: r = json.loads(api.run_limited('smart', q, '', '', ''))
                    except Exception as e: r = dict(ok=False, result=str(e))
                    if not r.get('ok'):
                        unsupp += 1; bad += 1; print('FAIL', q, r.get('result')); continue
                    ok = True
                    res_text = r.get('result', '')
                    if f"{D}({I})" in res_text or re.search(rf'\b{D}\s*\(\s*{I}\s*\)', res_text):
                        ok = False
                    parts = [p for p in re.split(r'\s*،\s*', res_text) if p.strip()]
                    if not parts:
                        ok = False
                    for p in parts:
                        if not ok:
                            break
                        m = re.match(r'^\s*([xyzt])\s*=\s*(.*)$', p)
                        if m and m.group(1) == D:
                            e = expr(m.group(2)); Is, Ds = sp.Symbol(I), sp.Symbol(D)
                            # dD/dI = -Mi/Md
                            res = sp.diff(e, Is) * Md.subs(Ds, e) + Mi.subs(Ds, e)
                            vals = []
                            for pt in (1.3, 2.1, 0.7):
                                sub = {Is: pt, sp.Symbol('C1'): 0.37}
                                r2 = res.subs(sub); r2 = r2.subs({q_: 0.9 for q_ in r2.free_symbols})
                                try: vals.append(abs(complex(sp.N(r2))))
                                except Exception: vals.append(9)
                            if max(vals) > 1e-6: ok = False; break
                            continue
                        if name in ('sep', 'lin', 'sep2'):
                            ok = False; break
                        m_imp = re.match(r'^\s*(.+?)\s*=\s*C1?\s*$', p)
                        if m_imp:
                            G = expr(m_imp.group(1)); Is, Ds = sp.Symbol(I), sp.Symbol(D)
                            if Ds not in G.free_symbols: ok = False; break
                            # G(I, D) = C => G_I + G_D * dD/dI = 0 => G_I * Md - G_D * Mi = 0
                            res = sp.diff(G, Is) * Md - sp.diff(G, Ds) * Mi
                            vals = []
                            for pt in (1.3, 2.1, 0.7):
                                sub = {Is: pt, Ds: 1.7}
                                r2 = res.subs(sub); r2 = r2.subs({q_: 0.9 for q_ in r2.free_symbols})
                                try: vals.append(abs(complex(sp.N(r2))))
                                except Exception: vals.append(9)
                            if max(vals) > 1e-6: ok = False; break
                            continue
                        ok = False; break
                    if not ok: bad += 1; print('WRONG', q, '=>', r['result'])
print('diffform_suite cases', n, 'fails', bad)
sys.exit(1 if bad else 0)
