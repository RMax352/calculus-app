# -*- coding: utf-8 -*-
"""Fourier + Z-transform generated class suite. Ground truth: standard closed-form pairs."""
import sys, math
sys.path.insert(0, 'app/src/main/python')
import sympy as sp, adv

x = sp.Symbol('x'); w = sp.Symbol('w', real=True); n = sp.Symbol('n', integer=True, nonnegative=True); z = sp.Symbol('z')
fails = []; total = [0]
def chk(name, cond, info=''):
    total[0] += 1
    if not cond: fails.append((name, str(info)[:140]))
def eq(a, b):
    try: return sp.simplify(a - b) == 0
    except Exception: return False

# ---- Fourier forward pairs, convention F(w) = ∫ f(t) e^{-i w t} dt
FF = []
for a in [1, 2, 5]:
    FF.append(('e^(-%d*abs(t))' % a, 2*a/(a**2+w**2)))
    FF.append(('1/(%d+t^2)' % (a*a), (sp.pi/a)*sp.exp(-a*sp.Abs(w))))
FF.append(('e^(-t^2/2)', sp.sqrt(2*sp.pi)*sp.exp(-w**2/2)))
FF.append(('e^(-2*t^2)', sp.sqrt(sp.pi/2)*sp.exp(-w**2/8)))
FF.append(('e^(-3*abs(t))*cos(2*t)', 6/(9+(w-2)**2)/2 + 6/(9+(w+2)**2)/2))  # freq shift
for src, want in FF:
    r = adv.fourier_transform(src)
    got = sp.parse_expr(str(r['result']).replace('·','*').replace('^','**'), local_dict={'w': w, 'e': sp.E})
    chk('F fwd %s' % src, eq(got, want), '%r vs %r' % (got, want))

# ---- Fourier inverse must invert forward (factor check: f recovered, not 2π f)
for a in [1, 3]:
    r = adv.fourier_transform('1/(%d+w^2)' % (a*a), inverse=True)
    got = sp.parse_expr(str(r['result']).replace('·','*').replace('^','**'), local_dict={'x': x, 'e': sp.E})
    want = sp.exp(-a*sp.Abs(x))/(2*a)
    chk('F inv 1/(a^2+w^2) a=%d' % a, eq(got, want), '%r vs %r' % (got, want))
r = adv.fourier_transform('2/(1+w^2)', inverse=True)
got = sp.parse_expr(str(r['result']).replace('·','*').replace('^','**'), local_dict={'x': x, 'e': sp.E})
chk('F inv -> e^-|t|', eq(got, sp.exp(-sp.Abs(x))), '%r' % got)

# ---- Z forward pairs
ZF = [('2^n', z/(z-2)), ('(-3)^n', z/(z+3)), ('(1/2)^n', z/(z-sp.Rational(1,2))),
      ('1', z/(z-1)), ('n', z/(z-1)**2), ('n^2', z*(z+1)/(z-1)**3),
      ('n*2^n', 2*z/(z-2)**2),
      ('sin(n/2)', z*sp.sin(sp.Rational(1,2))/(z**2-2*z*sp.cos(sp.Rational(1,2))+1)),
      ('cos(n/3)', z*(z-sp.cos(sp.Rational(1,3)))/(z**2-2*z*sp.cos(sp.Rational(1,3))+1)),
      ('2^n+3*n-1', z/(z-2)+3*z/(z-1)**2-z/(z-1))]
for src, want in ZF:
    r = adv.ztransform(src)
    got = sp.parse_expr(str(r['result']).replace('·','*').replace('^','**'), local_dict={'z': z, 'n': n, 'e': sp.E})
    chk('Z fwd %s' % src, eq(sp.together(got), sp.together(want)), '%r vs %r' % (got, want))

# ---- Z inverse pairs
ZI = [('z/(z-3)', '3^n'), ('z/(z-1)^2', 'n'), ('z/((z-1)*(z-2))', '2^n-1'),
      ('1', 'KroneckerDelta(n,0)'), ('z/(z+2)', '(-2)^n'), ('2*z/(z-1/2)', '2*(1/2)^n')]
for src, want in ZI:
    r = adv.ztransform(src, inverse=True)
    txt = str(r['result']).split('   ')[0]
    got = sp.parse_expr(txt.replace('·','*').replace('^','**'), local_dict={'n': n, 'z': z, 'KroneckerDelta': sp.KroneckerDelta})
    wq = sp.parse_expr(want.replace('^','**'), local_dict={'n': n, 'KroneckerDelta': sp.KroneckerDelta})
    chk('Z inv %s' % src, eq(got, wq), '%r vs %r' % (got, wq))

print('TOTAL %d FAILS %d' % (total[0], len(fails)))
for f in fails[:15]: print(' FAIL', f[0], f[1])

# ---- Z properties class ----
import random
random.seed(7)
def ZP(txt):
    txt = str(txt).split(' (n')[0].strip()
    return sp.parse_expr(txt.replace('\u00b7','*').replace('^','**'),
        local_dict={'z': z, 'n': n, 'e': sp.E, 'pi': sp.pi, 'Abs': sp.Abs})
# Z1: bases (negative = alternating, fractional, positive): a^n <-> z/(z-a)
for a in [-4,-3,-2,-1,sp.Rational(-1,2),sp.Rational(1,2),sp.Rational(1,3),2,3,4]:
    r = adv.ztransform('(%s)^n' % a)
    chk('Z fwd a=%s' % a, eq(ZP(r['result']), z/(z-a)), r['result'])
    r = adv.ztransform('z/(z-(%s))' % a, inverse=True)
    chk('Z inv a=%s' % a, eq(ZP(r['result']), a**n), r['result'])
# Z2: multiply-by-n property: n*a^n <-> a*z/(z-a)^2, both directions
for a in [-3,-2,2,3,sp.Rational(1,2)]:
    r = adv.ztransform('n*(%s)^n' % a)
    chk('Z fwd n*a^n a=%s' % a, eq(ZP(r['result']), a*z/(z-a)**2), r['result'])
    r = adv.ztransform('(%s)*z/(z-(%s))^2' % (a,a), inverse=True)
    chk('Z inv a*z/(z-a)^2 a=%s' % a, eq(ZP(r['result']), n*a**n), r['result'])
# Z3: repeated unit pole z/(z-1)^k
for k, wq in [(2, n), (3, n*(n-1)/2)]:
    r = adv.ztransform('z/(z-1)^%d' % k, inverse=True)
    chk('Z inv 1/(z-1)^%d' % k, eq(ZP(r['result']), wq), r['result'])
# Z4: linearity combos c1*a^n + c2*b^n
for _ in range(8):
    a=random.choice([-3,-2,2,3]); b=random.choice([-2,-1,2,4]); c1=random.randint(1,4); c2=random.randint(1,3)
    r = adv.ztransform('%d*(%s)^n + %d*(%s)^n' % (c1,a,c2,b))
    chk('Z lin %d*(%s)^n+%d*(%s)^n' % (c1,a,c2,b),
        eq(sp.together(ZP(r['result'])), sp.together(c1*z/(z-a)+c2*z/(z-b))), r['result'])
# Z5: n^2 <-> z(z+1)/(z-1)^3
r = adv.ztransform('n^2')
chk('Z fwd n^2', eq(ZP(r['result']), z*(z+1)/(z-1)**3), r['result'])
print('GRAND TOTAL', total[0], 'FAILS', len(fails))
for f in fails: print(' FAIL', f[0], f[1])
sys.exit(1 if fails else 0)
