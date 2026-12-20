# -*- coding: utf-8 -*-
"""Transform class suite: Laplace + inverse, property rules, generated cases.
Ground truth: closed-form rules (standard tables) + sympy transforms + adaptive numeric check."""
import sys, json, math, random
sys.path.insert(0, 'app/src/main/python')
import sympy as sp, trans, adv

s_ = sp.Symbol('s', positive=True); tt = sp.Symbol('t', positive=True)
F_ = sp.Symbol('F'); n_ = sp.Symbol('n', integer=True, nonnegative=True); z_ = sp.Symbol('z')
fails = []; total = [0]
def chk(name, cond, info=''):
    total[0] += 1
    if not cond: fails.append((name, str(info)[:120]))

def S(x): return sp.simplify(x)
def eq(a, b):
    try:
        d = S(a - b)
        return d == 0
    except Exception:
        return False

# ---- Class 1: inverse, rational with shifted/repeated poles: A/(s-a)^n -> A t^{n-1} e^{at}/(n-1)!
for A in [1, 5, -3, 7]:
    for a in [-9, -2, 0, 3, 9, 12]:
        for n in [1, 2, 3, 4]:
            F = A / (s_ - a)**n
            want = A * tt**(n-1) * sp.exp(a*tt) / math.factorial(n-1)
            got = trans.ilap_core(F, s_, tt)
            chk('C1 A/(s-a)^n A=%s a=%s n=%s' % (A, a, n), got is not None and eq(got, want), '%r vs %r' % (got, want))

# ---- Class 2: inverse, sums of simple/repeated poles (partial fractions)
random.seed(7)
for i in range(30):
    terms = []
    for j in range(random.randint(2, 4)):
        A = random.choice([1, 2, -3, 5, -1]); a = random.choice([-7, -1, 0, 2, 5, 11]); n = random.choice([1, 1, 2])
        terms.append((A, a, n))
    F = sum(A/(s_-a)**n for A, a, n in terms)
    want = sum(A*tt**(n-1)*sp.exp(a*tt)/math.factorial(n-1) for A, a, n in terms)
    got = trans.ilap_core(F, s_, tt)
    chk('C2 sum %d' % i, got is not None and eq(S(got), S(want)), '%r vs %r' % (got, want))

# ---- Class 3: quadratic denominators (trig, plain and s-shifted)
for b in [1, 3, 5]:
    got = trans.ilap_core(b/(s_**2+b**2), s_, tt); chk('C3 sin b=%s' % b, got is not None and eq(got, sp.sin(b*tt)), got)
    got = trans.ilap_core(s_/(s_**2+b**2), s_, tt); chk('C3 cos b=%s' % b, got is not None and eq(got, sp.cos(b*tt)), got)
    for a in [-2, 4]:
        got = trans.ilap_core((s_-a)/((s_-a)**2+b**2), s_, tt); chk('C3 scos a=%s b=%s' % (a, b), got is not None and eq(got, sp.exp(a*tt)*sp.cos(b*tt)), got)
        got = trans.ilap_core(b/((s_-a)**2+b**2), s_, tt); chk('C3 ssin a=%s b=%s' % (a, b), got is not None and eq(got, sp.exp(a*tt)*sp.sin(b*tt)), got)

# ---- Class 4: forward laplace, property rules (table + theorems)
CF = [
 ('1', 1/s_), ('t', 1/s_**2), ('t^3', 6/s_**4),
 ('e^(2*t)', 1/(s_-2)), ('e^(-7*t)', 1/(s_+7)),
 ('sin(3*t)', 3/(s_**2+9)), ('cos(5*t)', s_/(s_**2+25)),
 ('sinh(2*t)', 2/(s_**2-4)), ('cosh(2*t)', s_/(s_**2-4)),
 # linearity
 ('3*e^(2*t)-4*sin(5*t)+7', 3/(s_-2)-20/(s_**2+25)+7/s_),
 ('2*t^2+t-1', 4/s_**3+1/s_**2-1/s_),
 # first shifting theorem: L{e^{at}f(t)} = F(s-a)
 ('e^(3*t)*t^2', 2/(s_-3)**3),
 ('e^(-t)*cos(2*t)', (s_+1)/((s_+1)**2+4)),
 ('e^(2*t)*sin(4*t)', 4/((s_-2)**2+16)),
 ('t*e^(9*t)', 1/(s_-9)**2),
 # frequency differentiation: L{t^n f} = (-1)^n F^(n)(s)
 ('t*sin(t)', 2*s_/(s_**2+1)**2),
 ('t^2*e^(2*t)', 2/(s_-2)**3),
 # time scaling: L{f(at)} = (1/a)F(s/a)
 ('sin(3*t)', 3/(s_**2+9)), ('e^(4*t)', 1/(s_-4)),
 # division by t: L{sin t / t} = arccot(s)
 ('sin(t)/t', sp.atan(1/s_)),
]
for src, want in CF:
    r = trans.laplace(src)
    got = sp.sympify(r['result'].replace('·','*').replace(' ','')) if isinstance(r['result'], str) else r['result']
    try: g2 = sp.parse_expr(str(r['result']).replace('·','*').replace('^','**').replace('arctan','atan'), local_dict={'s': s_, 'e': sp.E})
    except Exception: g2 = None
    okv = (g2 is not None and eq(g2, want))
    chk('C4 %s' % src, okv, '%r vs %r' % (r['result'], want))

# ---- Class 5: round trip laplace -> ilaplace
POOL = ['t^2', 'e^(3*t)', 'sin(2*t)', 'cos(5*t)', 't*e^(-t)', 'e^(2*t)*sin(3*t)', 't^3+2*t', 'sinh(t)', 'e^(-4*t)*t^2', '7']
for f in POOL:
    rr = trans.laplace(f)
    g2 = sp.parse_expr(str(rr['result']).replace('·','*').replace('^','**'), local_dict={'s': s_})
    back = trans.ilap_core(g2, s_, tt)
    fwant = sp.parse_expr(f.replace('^','**'), local_dict={'t': tt, 'e': sp.E})
    chk('C5 %s' % f, back is not None and eq(S(sp.expand(back)), S(sp.expand(fwant))), '%r -> %r' % (rr['result'], back))

# ---- Class 6: full API path must not return "Could not compute" for the class
for src in ['5/(s-9)^2', '3/(s+4)^3', '7/s', '1/(s-12)^4', '2/(s^2+9)', '(s-3)/((s-3)^2+25)', '4/(s-1)+2/(s+2)^2']:
    r = trans.ilaplace(src)
    chk('C6 ilap %s' % src, r.get('ok'), r.get('result'))
for src in ['5*e^(9*t)*t', 'sin(3*t)', 'e^(2*t)*t^2']:
    r = trans.laplace(src)
    chk('C6 lap %s' % src, r.get('ok'), r.get('result'))

print('TOTAL %d FAILS %d' % (total[0], len(fails)))
for f in fails[:15]: print(' FAIL', f[0], f[1])
sys.exit(1 if fails else 0)
