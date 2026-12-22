"""حملة اختبار: كل حالة لها اسم وفئة وقيمة متوقعة ومصدر الـoracle. التشغيل: PYTHONPATH=app/src/main/python python3 tests/campaign.py [category]"""
import json, sys, time, signal, re
import mpmath as mp, sympy as sp
import api, engine as E
mp.mp.dps = 25
x = E.x
def run(q):
    api.precompute_clean()  # الحارس بيحاكي الموبايل: أول حساب بعد live يقتل الخيوط اليتيمة
    r = json.loads(api.run('smart', q, '', '', ''))
    if not r.get('ok') and r.get('err_raw'): r['result'] = r['result'] + ' ' + r['err_raw']
    return r
def val(s):
    s = s.replace('≈', '').replace('·', '*').replace('∞', 'oo').replace('^', '**').strip()
    return complex(sp.N(E.PR(s)))
def close(a, b, tol=1e-6): return abs(complex(a) - complex(b)) <= tol * (1 + abs(complex(b)))
CASES = []
def case(cat, name, q, check): CASES.append((cat, name, q, check))
# oracle builders
def definite(fn, lo, hi):  # oracle: mpmath quad
    return lambda r: close(val(r['result']), mp.quad(fn, [lo, hi]))
def indefinite(fexpr):     # oracle: numeric derivative of the answer
    def ck(r):
        F = E.P(r['result'].replace('+ C', '').replace('·', '*'))
        f = sp.lambdify(x, E.P(fexpr), 'mpmath'); Fn = sp.lambdify(x, F, 'mpmath')
        ok = 0
        for p in (0.6, 1.4, 2.3):
            try: d = mp.diff(Fn, p); a = complex(f(p))
            except Exception: continue
            if not close(d, a, 1e-5): return False
            ok += 1
        return ok > 0
    return ck
def num(v): return lambda r: close(val(r['result']), v)
# --- integrals
for n, f in [('sub-exp', 'x*e^(x^2)'), ('parts-xlnx', 'x*ln(x)'), ('parts-exsin', 'e^x*sin(x)'), ('partial', '(x+3)/(x^3+x)'),
             ('trigsub', 'sqrt(1-x^2)'), ('trigpow', 'sin(x)^3*cos(x)^2'), ('weierstrass', '1/(3+5*sin(x))'),
             ('frac-ln', 'x^5*ln(x^2+1)/(x^2+1)^3'), ('frac-ln-x7', 'x^7*ln(x^2+3)/(x^2+3)^4'), ('frac-ln-x9', 'x^9*ln(x^2+1)^3/(x^2+1)^5'),
             ('reduction', '1/(x^2+1)^3'), ('special-erf', 'e^(-x^2)'), ('special-Si', 'sin(x)/x')]:
    case('integral-indefinite', n, 'integral ' + f + ' dx', indefinite(f))
for n, f, lo, hi, fn in [('improper-1/x2', '1/x^2', 1, 'oo', lambda t: 1/t**2), ('gauss', 'e^(-x^2)', '-oo', 'oo', lambda t: mp.e**(-t**2)),
        ('CAS1', 'x^4*e^(-x^2)*ln(1+x^2)/(1+x^4)', 0, 'oo', lambda t: t**4*mp.e**(-t**2)*mp.log(1+t**2)/(1+t**4)),
        ('CAS2-oscillatory', 'e^(-x^2)*cos(x^3)', 0, 'oo', lambda t: mp.e**(-t**2)*mp.cos(t**3)),
        ('HiPER-x^5x', 'x^(5*x)', 2, 1, lambda t: t**(5*t)), ('log-singular', 'ln(x)', 0, 1, mp.log), ('sqrt-singular', '1/sqrt(x)', 0, 1, lambda t: 1/mp.sqrt(t)),
        ('frac-ln-definite', 'x^9*ln(x^2+1)^3/(x^2+1)^5', 2, 3, lambda t: t**9*mp.log(t**2+1)**3/(t**2+1)**5), ('x^x', 'x^x', 0, 1, lambda t: t**t)]:
    L = mp.inf if hi == 'oo' else (-mp.inf if lo == '-oo' else None)
    a = mp.mpf(lo) if lo not in ('-oo', 'oo') else (-mp.inf if lo == '-oo' else mp.inf)
    b = mp.inf if hi == 'oo' else mp.mpf(hi)
    sign = -1 if (a != -mp.inf and b != mp.inf and a > b) else 1
    case('integral-definite', n, 'integral %s from %s to %s dx' % (f, lo, hi), (lambda fn=fn, a=a, b=b, sign=sign: (lambda r: close(val(r['result']), sign * mp.quad(fn, [min(a, b), max(a, b)] if a != -mp.inf else [a, 0, b]))))())
case('integral-definite', 'diverges-1/x', 'integral 1/x from 0 to 1 dx', lambda r: 'متباعد' in r['result'])
case('natlang', 'maclaurin-order', 'maclaurin cos(x) order 4', lambda r: r['ok'] and r['result'].strip()=='x^4/24 - x^2/2 + 1')
case('natlang', 'taylor-no-at', 'taylor sin(x) order 5', lambda r: r['ok'] and r['result'].strip()=='x^5/120 - x^3/6 + x')
case('natlang', 'maclaurin-of-degree', 'maclaurin of e^x degree 3', lambda r: r['ok'] and r['result'].strip()=='x^3/6 + x^2/2 + x + 1')
case('natlang', 'taylor-of-at', 'taylor of ln(x) at 1 order 3', lambda r: r['ok'] and '(x - 1)^3/3' in r['result'])
case('integral-abs', 'indef-abs-x', 'integral of abs(x)', lambda r: r['ok'] and 'x^2/2' in r['result'] and r.get('latex'))
case('integral-abs', 'indef-abs-shift', 'integral of abs(x-1)', lambda r: r['ok'] and 'Piecewise' in r['result'])
case('integral-abs', 'indef-x-abs', 'integral of x*abs(x)', lambda r: r['ok'] and 'x^3/3' in r['result'])
case('integral-abs', 'indef-abs-quad', 'integral of abs(x^2-1)', lambda r: r['ok'] and r['result'].count('x <=')==2)
case('integral-abs', 'indef-sign', 'integral of sign(x)', lambda r: r['ok'] and r.get('latex'))
case('integral-abs', 'indef-abs-sin-no-wrong-periodic', 'integral of abs(sin(x))', lambda r: not r['ok'] or 'Piecewise' not in r['result'])
case('integral-abs', 'indef-plain-still', 'integral of x^2', lambda r: r['result'].strip()=='x^3/3 + C')
case('diffnat', 'diff-ln-abs-no-piecewise', 'd/dx ln(abs(x))', lambda r: r['result'].strip()=='1/x' and 'Piecewise' not in r['result'])
case('diffnat', 'diff-ln-abs-quad', 'd/dx ln(abs(x^2-1))', lambda r: 'Piecewise' not in r['result'] and r['ok'])
case('diffnat', 'diffat-x=3', 'derivative of x^2 at x=3', lambda r: r['ok'] and r['result'].strip()=='6')
case('diffnat', 'diffat-at-no-letters', 'derivative of x^x at 2', lambda r: r['ok'] and '4·ln(2) + 4' in r['result'] and 'a·t' not in r['result'])
case('diffnat', 'diffat-ddx', 'd/dx x^3 at x=2', lambda r: r['ok'] and r['result'].strip()=='12')
case('diffnat', 'diffat-slope', 'slope of x^2 at x=3', lambda r: r['ok'] and r['result'].strip()=='6')
case('diffnat', 'diffat-sin', 'derivative of sin(x) at x=0', lambda r: r['ok'] and r['result'].strip()=='1')
case('diffnat', 'diffat-undefined', 'derivative of sqrt(x) at x=0', lambda r: 'غير معرّفة' in r['result'])
case('diffnat', 'diff-plain-still', 'derivative of x^2', lambda r: r['result'].strip()=='2·x')
case('integral-definite', 'diverges-endpoint-1/ln', 'integral 1/ln(x) from 1 to 2 dx', lambda r: 'متباعد' in r['result'])
case('integral-definite', 'diverges-endpoint-1/(1-x)', 'integral 1/(1-x) from 0 to 1 dx', lambda r: 'متباعد' in r['result'])
case('integral-definite', 'diverges-endpoint-abs-sum', 'integral abs(x)/ln(x)+x^6 from 1 to 2 dx', lambda r: 'متباعد' in r['result'] and '0.e' not in r['result'])
case('integral-definite', 'converges-1/sqrt', 'integral 1/sqrt(x) from 0 to 1 dx', lambda r: r['result'].strip()=='2')
case('integral-definite', 'converges-ln', 'integral ln(x) from 0 to 1 dx', lambda r: r['result'].strip()=='-1')
# --- derivatives
for n, f in [('quotient', 'x^2/(x+1)'), ('chain', 'sin(x^2)*e^(3*x)'), ('log-frac', 'ln(x)/sqrt(x)'), ('power-power', 'x^x'), ('inverse-trig', 'arctan(x)/(1+x^2)')]:
    case('derivative', n, 'd/dx ' + f, (lambda f=f: (lambda r: all(close(val(r['result'].replace('x', '(%s)' % p)) if False else complex(sp.N(E.P(r['result'].replace('·', '*')).subs(x, p))), mp.diff(sp.lambdify(x, E.P(f), 'mpmath'), p), 1e-6) for p in (0.7, 1.9))))())
# --- limits
for n, f, p, v in [('sinx/x', 'sin(x)/x', '0', 1), ('1-cos', '(1-cos(x))/x^2', '0', 0.5), ('e-limit', '(1+1/x)^x', 'oo', mp.e), ('lhopital', '(e^x-1-x)/x^2', '0', 0.5), ('ln-growth', 'ln(x)/x', 'oo', 0), ('rational-inf', '(3*x^2+1)/(2*x^2-5)', 'oo', 1.5)]:
    case('limit', n, 'limit %s x->%s' % (f, p), num(v))
# --- laplace
for n, f, g in [('t2e-t', 't^2*e^(-t)', lambda s: 2/(s+1)**3), ('sin3t', 'sin(3*t)', lambda s: 3/(s**2+9)), ('shift-cos', 'e^(2*t)*cos(t)', lambda s: (s-2)/((s-2)**2+1))]:
    case('laplace', n, 'laplace ' + f, (lambda g=g: (lambda r: close(complex(sp.N(E.P(r['result'].replace('·', '*')).subs(sp.Symbol('s'), 4))), g(4))))())
for n, f, g in [('sin', '1/(s^2+1)', lambda t: mp.sin(t)), ('damped', '1/(s^2+2*s+5)', lambda t: mp.e**(-t)*mp.sin(2*t)/2), ('partial', '1/(s*(s+1))', lambda t: 1-mp.e**(-t)), ('t3', '6/s^4', lambda t: t**3)]:
    case('inverse-laplace', n, 'ilaplace ' + f, (lambda g=g: (lambda r: close(complex(sp.N(E.P(r['result'].replace('·', '*')).subs(sp.Symbol('t'), 1.7))), g(1.7))))())
# --- equations / ODE
case('equation', 'quadratic', 'x^2-5x+6=0', lambda r: '2' in r['result'] and '3' in r['result'])
case('equation', 'system', 'x+y=5; x-y=1', lambda r: '3' in r['result'] and '2' in r['result'])
case('ode', 'second-order', "y''+3y'+2y=0", lambda r: 'exp' in r['result'])
case('ode', 'first-order', "y'=y", lambda r: 'exp' in r['result'])
# --- matrices / complex / units / misc
case('matrix', 'det', '[[1,2],[3,4]]', lambda r: '-2' in r['result'])
case('complex', 'product', '(1+2*i)*(3-i)', lambda r: close(val(r['result'].replace('i', 'I')), (1+2j)*(3-1j)))
case('units', 'force*length', '5 kN * 3 m', lambda r: '15' in r['result'])
case('series', 'taylor-ex', 'taylor e^x', lambda r: r['ok'])
case('plot', 'sin', 'plot sin(x)', lambda r: r['ok'])
case('empty-slots', 'cos-empty', '\\cos\\left(#?\\right)', lambda r: (not r['ok']) and 'خانة فاضية' in r['result'])
case('empty-slots', 'sin-parens', 'sin()', lambda r: (not r['ok']) and 'محتاجة قيمة' in r['result'])

# --- steps must be real (no "direct symbolic" fallback) for simple rational integrals
def has_steps(r): return len(r['steps']) >= 4 and not any('الحل الرمزي مباشرة' in s['t'] for s in r['steps'])
for n, f in [('2x/(2x+1)^2', '2*x/(2*x+1)^2'), ('(3x+2)/(x^2+4x+8)', '(3*x+2)/(x^2+4*x+8)'), ('1/(x^2-5x+6)', '1/(x^2-5*x+6)'), ('x/(x+1)', 'x/(x+1)'), ('x^3/(x^2+1)', 'x^3/(x^2+1)'), ('(x^2+1)/(x-1)', '(x^2+1)/(x-1)')]:
    case('steps-rational', n, 'integral ' + f + ' dx', (lambda f=f: (lambda r: has_steps(r) and indefinite(f)(r)))())
# --- Z / Fourier transforms (oracle: direct numeric series sum / quad)
def zval(g, zz=3.0): return lambda r: close(complex(sp.N(E.P(r['result'].replace('·', '*')).subs(sp.Symbol('z'), zz))), sum(g(k) * mp.mpf(zz) ** (-k) for k in range(0, 300)))
case('z-transform', '2^n', 'ztrans 2^n', zval(lambda k: 2 ** k))
case('z-transform', 'n*3^n', 'ztrans n*3^n', zval(lambda k: k * 3 ** k, 5.0))
case('z-transform', 'sin(n)', 'ztrans sin(n)', zval(lambda k: mp.sin(k)))
case('z-transform', '2^n*cos(2n)', 'ztrans 2^n*cos(2*n)', zval(lambda k: 2 ** k * mp.cos(2 * k)))
case('inverse-z', 'z/((z-1)(z-2))', 'iztrans z/((z-1)*(z-2))', lambda r: close(complex(sp.N(E.P(r['result'].split('   ')[0].replace('·', '*')).subs(sp.Symbol('n'), 5))), 2 ** 5 - 1))
case('inverse-z', 'z/(z-3)', 'iztrans z/(z-3)', lambda r: close(complex(sp.N(E.P(r['result'].split('   ')[0].replace('·', '*')).subs(sp.Symbol('n'), 4))), 81))
case('fourier-transform', 'gauss', 'ftrans exp(-t^2)', lambda r: 'exp' in r['result'] and 'sqrt(pi)' in r['result'])
case('laplace', 'steps-exist', 'laplace t*sin(2*t)+e^(-t)', lambda r: len(r['steps']) >= 4)

# --- security / robustness (from the external code review)
for n, q in [('os.listdir', "__import__('os').listdir('/')"), ('dunder-class', "().__class__.__bases__"), ('open', "open('/etc/passwd')"),
             ('lambda', "(lambda: 1)()"), ('list-comp', "[c for c in range(3)]"), ('attr-access', "x.__class__"), ('exec', "exec('1')"), ('semicolon', "1;2")]:
    case('security-input', n, q, lambda r: not r['ok'] and 'listdir' not in str(r.get('result')) and 'tmp' not in str(r.get('result')))
for n, q in [('9^9^9', '9^9^9'), ('10**10**10', '10**10**10'), ('big^big', '9999999999^9999999999'), ('factorial', 'factorial(99999999)')]:
    case('hang-guards', n, q, lambda r: not r['ok'])
for n, q in [('(x+1)^5000', '(x+1)^5000'), ('sin^100000', 'sin(x)^100000'), ('x^1e6', 'x^1000000'), ('x**99999999', 'x**99999999'),
             ('int-(x+1)^5000', 'integral (x+1)^5000 dx'), ('diff-sin^100000', 'd/dx sin(x)^100000'), ('limit-x^1e6', 'limit x^1000000 as x->0'),
             ('(x+y)^2**20', '(x+y)^1048576')]:
    case('hang-guards', n, q, lambda r: not r['ok'] and 'الأس' in str(r.get('result')))
for n, q, v in [('10!!', '10!!', 3840), ('10 !!', '10 !!', 3840), ('9!!', '9!!', 945), ('(10)!!', '(10)!!', 3840), ('5 !', '5 !', 120), ('3!+2', '3!+2', 8)]:
    case('factorial', n, q, num(v))
for n, q in [('5000!', '5000!'), ('10000!', '10000!'), ('3301!', '3301!'), ('gamma(5001)', 'gamma(5001)')]:
    case('hang-guards', 'fact-cap-' + n, q, lambda r: not r['ok'] and 'مضروب' in str(r.get('result')) + str(r.get('err_raw')))
for n, q in [('2000!', '2000!'), ('3000!', '3000!')]:
    case('factorial', 'big-ok-' + n, q, lambda r: r['ok'] and len(r['result']) > 5000)
for n, q in [('sin(1/x)@0', 'limit sin(1/x) as x->0'), ('cos@oo', 'limit cos(x) as x->oo'), ('sin@oo', 'limit sin(x) as x->oo')]:
    case('limit', 'oscillates-' + n, q, lambda r: r['ok'] and 'AccumBounds' not in r['result'] and r['result'].startswith('\u2204'))
for n, q, v in [('nCr+1', 'nCr(5,2)+1', 11), ('nCr alone', 'nCr(10,3)', 120), ('nPr alone', 'nPr(5,2)', 20), ('nPr*2', 'nPr(5,2)*2', 40),
                ('C+1', 'C(5,2)+1', 11), ('2*P', '2*P(5,2)', 40), ('nCr big', 'nCr(5000,2)', 12497500)]:
    case('comb', n, q, num(v))
for n, q, v in [('choose words', '10 choose 3', 120), ('choose+1', '10 choose 3 + 1', 121), ('2*choose', '2 * 4 choose 2', 12)]:
    case('comb', n, q, num(v))
for n, q, v in [('factorial word', '5 factorial', 120), ('factorial word+2', '5 factorial + 2', 122), ('(factorial)+1', '(3 factorial) + 1', 7)]:
    case('factorial', n, q, num(v))
case('natlang', 'sum from', 'sum 1/n^2 from 1 to oo', lambda r: r['ok'] and 'pi^2/6' in r['result'])
case('natlang', 'sum n=', 'sum n^2 from n=1 to 5', num(55))
case('natlang', 'sum prod', 'prod k from 1 to 5', num(120))
case('natlang', 'taylor order', 'taylor e^x at 0 order 5', lambda r: r['ok'] and 'x^5/120' in r['result'] and 'x^6' not in r['result'])
case('natlang', 'taylor default', 'taylor e^x at 0', lambda r: r['ok'] and 'x^5/120' in r['result'])
case('natlang', 'taylor ln at 1', 'taylor ln(x) at 1 degree 4', lambda r: r['ok'] and '(x - 1)^4/4' in r['result'])
case('natlang', 'integral bounds first', 'integral from 0 to pi sin(x)^2 dx', lambda r: r['ok'] and r['result'] == 'pi/2')
case('natlang', 'integral bounds first 2', 'integral from 0 to 1 x^2 dx', lambda r: r['ok'] and r['result'] == '1/3')
case('series', 'geometric param', 'sum(x^n, n, 0, oo)', lambda r: r['ok'] and r['result'].startswith('1/(1 - x)') and '|x| < 1' in r['result'])
case('series', 'no closed form honest', 'sum(n^n, n, 1, oo)', lambda r: r['result'].startswith('\u2204') and 'للمجموع' in r['result'])
case('subscript', 'a_1+b', 'a_1+b', lambda r: r['ok'] and 'a_1' in r['result'])
case('hang-guards', 'ok-moderate-power', '(x+1)^50', lambda r: r['ok'])
# cases generated by ChatGPT, answers re-checked here by numeric derivative / mpmath (2 of its 4 indefinite answers were WRONG; app is right)
for n, f in [('gpt-pf1', '(3x^2+5x+7)/(x^3+2x^2+x)'), ('gpt-pf2', '(2x^2+5x+4)/((x+1)(x^2+4))'), ('gpt-pf3', '(4x+7)/(x^2+3x+2)'), ('gpt-pf4', '(6x^2+4x+2)/(2x^3+2x^2+2x+1)')]:
    case('integral-indefinite', n, 'integral %s dx' % f, indefinite(f))
case('integral-definite', 'gpt-x2/(x2+1)', 'integral x^2/(x^2+1) from 0 to 1', num(1 - float(mp.pi) / 4))
case('integral-definite', 'gpt-ln(1+x)', 'integral ln(1+x) from 0 to 1', num(2 * float(mp.log(2)) - 1))
case('integral-definite', 'gpt-sin3cos2', 'integral sin(x)^3*cos(x)^2 from 0 to pi/2', num(2 / 15))
case('limit', 'gpt-as-syntax-1', 'limit (e^x-1-x)/x^2 as x->0', num(0.5))
case('limit', 'gpt-as-syntax-2', 'limit (tan(x)-x)/x^3 as x->0', num(1 / 3))
# --- v0.6.12: phone screenshots from the user
case('subscript', 'i2 (NameError Number)', 'i2', lambda r: r['ok'] and '2·i' in r['result'])
case('subscript', 'i2+1', 'i2+1', lambda r: r['ok'])
case('subscript', 'x2', 'x2', lambda r: r['ok'])
case('equation', '6x-2=3', '6x - 2 = 3', lambda r: r['ok'] and '5/6' in r['result'])
case('equation', 'noreal-abs', 'abs(x)=-1', lambda r: 'مفيش حل' in r['result'] and '≈' not in r['result'])
case('equation', 'noreal-sqrt', 'sqrt(x)=-1', lambda r: 'مفيش حل' in r['result'] and '≈' not in r['result'])
case('equation', 'noreal-exp-zero', '2^x=0', lambda r: 'مفيش حل' in r['result'] and '≈' not in r['result'])
case('equation', 'noreal-abs-sum', 'abs(x-1)+abs(x+1)=1', lambda r: 'مفيش حل' in r['result'] and '≈' not in r['result'])
case('equation', 'noreal-recip', '1/x=0', lambda r: 'مفيش حل' in r['result'] and '≈' not in r['result'])
case('equation', 'noreal-exp-neg', 'e^(-x)=0', lambda r: 'مفيش حل' in r['result'] and '≈' not in r['result'])
case('equation', 'cos(x)=x still solved', 'cos(x)=x', lambda r: r['ok'] and '0.739085' in r['result'])
case('equation', 'x^3-2x-5 still solved', 'x^3-2x-5=0', lambda r: r['ok'] and '2.09455' in r['result'])
case('integral-indefinite', 'empty-bounds 5 dx', 'integral 5 dx', lambda r: r['ok'] and '5·x' in r['result'])
case('limit', 'phone 2x/(2x-1)', 'lim x->0 ((2x)/(2x-1))', num(0))
def live(q):
    r = json.loads(api.run_limited('live', q, '', '', '', 5))
    # عزل الحالات: خيط live اتجاوز مهتلّه بينسخ خيوط حساب فرعية (capped) بتفضل شغالة وتسحب المعالج
    # من الحالات اللي بعدها. نكرر القتل لحد ما ميفضلش ولا خيط حي (القتل بينزل شجرة الخيوط بالتدريج).
    import ctypes, threading as _th
    for _round in range(8):
        alive = [t for t in _th.enumerate() if t is not _th.current_thread() and t.is_alive()]
        if not alive: break
        E._kill_compute()
        for t in alive:
            try: ctypes.pythonapi.PyThreadState_SetAsyncExc(ctypes.c_ulong(t.ident), ctypes.py_object(E._Deadline))
            except Exception: pass
            t.join(2)
    return r
# حالات live بتقود نفسها عبر live() (نفس مسار run_limited بتاع الموبايل)؛ بادئة SKIP: تمنع المنفّذ
# من تشغيل الاستعلام مسبقاً عبر run() غير المحدود على الخيط الرئيسي (تشغيل لا يفعله الموبايل أبداً
# وكان يسمّم العملية بحالة مفسّر لاصقة بعد قتل منتصف-الحساب — راجع CHANGELOG beta.9).
case('live', 'live solves equation', 'SKIP:6x-2=3', lambda r: (lambda l: l['ok'] and '5/6' in l['result'])(live('6x-2=3')))
case('live', 'live half-typed returns not-ok (UI ignores it)', 'SKIP:x^2+', lambda r: (lambda l: l['ok'] is False)(live('x^2+')))
case('live', 'live huge exponent no hang', 'SKIP:(x+1)^5000', lambda r: (lambda l: not l['ok'])(live('(x+1)^5000')))
case('live', 'live timeout is silent', 'SKIP:integral sin(x)^50 dx', lambda r: (lambda l: l.get('live_skip') or l['ok'])(live('integral sin(x)^50 dx')))
# --- v0.6.13: auto plots, exact tidy results, live speed
def curves_of(q):
    return json.loads(api.run_limited('live', q, '', '', '', 8))
case('plot', 'auto-plot indefinite (f and F)', 'integral x^2*sin(x) dx', lambda r: len(curves_of('integral x^2*sin(x) dx').get('curves') or []) == 2)
case('plot', 'auto-plot definite shades', 'integral x^2 from 0 to 1', lambda r: (lambda l: len(l.get('curves') or []) == 1 and l.get('shade', {}).get('hi') == 1.0)(curves_of('integral x^2 from 0 to 1')))
case('plot', 'auto-plot derivative (f and f prime)', 'd/dx sin(x)^2', lambda r: len(curves_of('d/dx sin(x)^2').get('curves') or []) == 2)
case('plot', 'auto-plot limit', 'lim x->0 sin(x)/x', lambda r: len(curves_of('lim x->0 sin(x)/x').get('curves') or []) == 1)
case('plot', 'no auto-plot for two variables', 'integral x*y dx', lambda r: not curves_of('integral x*y dx').get('curves'))
case('plot', 'no auto-plot for equations', '6x-2=3', lambda r: not curves_of('6x-2=3').get('curves'))
def _steps_text(r): return ' | '.join(str(st.get('t', st)) for st in r.get('steps', []))
case('plot', 't-variable plot roots+intercept', 'plot t^2-3t', lambda r: 'جذور' in _steps_text(r) and '0 ، 3' in _steps_text(r) and 'f(0) = 0' in _steps_text(r) and 'غير معرّفة' not in _steps_text(r))
case('plot', 'x plot steps unchanged', 'plot x^2-3x', lambda r: 'جذور' in _steps_text(r) and '0 ، 3' in _steps_text(r) and 'f(0) = 0' in _steps_text(r))
case('plot', 't plot still flags real gap', 'plot 1/t', lambda r: 'غير معرّفة عند x = 0' in _steps_text(r))
case('integral-definite', 'exact tidy e result', 'integral x*e^(-x^2) from 0 to 1', lambda r: r['ok'] and 'exp(-1)' in r['result'] and '(1 - E)' not in r['result'] and close(val(r['result']), mp.quad(lambda t: t*mp.e**(-t*t), [0, 1])))
case('integral-definite', 'exact pi/4', 'integral 1/(1+x^2) from 0 to 1', lambda r: r['result'].strip() == 'pi/4')
case('integral-definite', 'exact sqrt(pi)/2', 'integral exp(-x^2) from 0 to oo', lambda r: 'sqrt(pi)/2' in r['result'].replace(' ', ''))
# Ahmed's rule: the integration variable comes from the d__ in the input; every other letter is a
# parameter. Improper integrals with symbolic parameters evaluate under the usual convergence
# assumption (parameters > 0) and the assumption is stated in the steps.
case('integral-param', 'laplace of 1 (dt)', 'integral of e^(-s*t) from 0 to oo dt', lambda r: r['ok'] and r['result'].replace(' ', '') == '1/s')
case('integral-param', 'laplace of t (dt)', 'integral of t*e^(-s*t) from 0 to oo dt', lambda r: r['ok'] and r['result'].replace(' ', '') in ('1/s^2', 's^(-2)'))
case('integral-param', 'gamma integral (dt)', 'integral of e^(-t)t^(alpha-1) from 0 to oo dt', lambda r: r['ok'] and 'gamma(alpha)' in r['result'].replace(' ', ''))
case('integral-param', 'laplace of 1 (dx)', 'integral of e^(-s*x) from 0 to oo dx', lambda r: r['ok'] and r['result'].replace(' ', '') == '1/s')
case('integral-param', 'laplace of 1 (du)', 'integral of e^(-s*u) from 0 to oo du', lambda r: r['ok'] and r['result'].replace(' ', '') == '1/s')
case('integral-param', 'no variable mix-up (no x)', 'integral of e^(-s*t) from 0 to oo dt', lambda r: 'Integral(' not in r['result'] and '(x,' not in r['result'])
case('integral-param', 'assumption stated in steps', 'integral of e^(-s*t) from 0 to oo dt', lambda r: any('s > 0' in str(st) for st in r.get('steps', [])))
case('integral-param', 'divergent stays divergent', 'integral of e^(s*t) from 0 to oo dt', lambda r: 'متباعد' in r['result'])
case('integral-param', 'numeric param unaffected', 'integral of e^(-2*t) from 0 to oo dt', lambda r: r['ok'] and r['result'].strip() == '1/2')
def _defcall(defs, call, fn):
    def chk(r):
        keep = dict(E.DEFS)
        try:
            for d in defs: E.define(d)
            return fn(json.loads(api.run('smart', call)))
        finally:
            E.DEFS.clear(); E.DEFS.update(keep)
    return chk
_DL = ['L(t)=integral of t*e^(-s*t) from 0 to oo dt']
_DM = ['M(f)=integral of f*e^(-s*t) from 0 to oo dt']
case('call-def', 'algebra 1-arg numeric', '1+1', _defcall(['Q(z)=z^3+1'], 'Q(2)', lambda r: r['ok'] and r['result'] == '9'))
case('call-def', 'greek name', '1+1', _defcall(['Δ(w)=w^2+1'], 'Δ(3)', lambda r: r['ok'] and r['result'] == '10'))
case('call-def', 'two-arg mixed exprs', '1+1', _defcall(['K2(u,v)=u*v+u'], 'K2(t^2,sin(t))', lambda r: r['ok'] and 'sin(t)' in r['result'] and 't^2' in r['result']))
case('call-def', 'three-arg numeric', '1+1', _defcall(['P3(a,b,c)=a+b*c'], 'P3(1,2,3)', lambda r: r['ok'] and r['result'] == '7'))
case('call-def', 'laplace dummy t^2', '1+1', _defcall(_DL, 'L(t^2)', lambda r: r['ok'] and r['result'].replace(' ', '') == '2/s^3'))
case('call-def', 'laplace dummy sin', '1+1', _defcall(_DL, 'L(sin(t))', lambda r: r['ok'] and r['result'].replace(' ', '') == '1/(s^2+1)'))
case('call-def', 'laplace dummy numeric', '1+1', _defcall(_DL, 'L(3)', lambda r: r['ok'] and r['result'].replace(' ', '') == '3/s'))
case('call-def', 'laplace param form', '1+1', _defcall(_DM, 'M(t^2)', lambda r: r['ok'] and r['result'].replace(' ', '') == '2/s^3'))
case('call-def', 'nested user call', '1+1', _defcall(_DL + ['N(t)=L(t)+1'], 'N(t^2)', lambda r: r['ok'] and r['result'].replace(' ', '') == '1+2/s^3'))
case('call-def', 'diff body', '1+1', _defcall(['D3(x)=diff(x^3,x)'], 'D3(2)', lambda r: r['ok'] and r['result'] == '12'))
case('call-def', 'sum body numeric', '1+1', _defcall(['S1(n)=SERIES|k|1|n|k'], 'S1(10)', lambda r: r['ok'] and r['result'] == '55'))
case('call-def', 'sum body symbolic', '1+1', _defcall(['S1(n)=SERIES|k|1|n|k'], 'S1(n)', lambda r: r['ok'] and r['result'].replace(' ', '') == 'n·(n+1)/2'))
case('call-def', 'limit body', '1+1', _defcall(['H2(x)=lim u->0 sin(u)/u'], 'H2(5)', lambda r: r['ok'] and r['result'] == '1'))
case('plot', 'user-def t plot roots+intercept', '1+1', _defcall(['G(t)=t^2-3t'], 'plot G(t)', lambda r: 'جذور' in _steps_text(r) and '0 ، 3' in _steps_text(r) and 'f(0) = 0' in _steps_text(r) and 'غير معرّفة' not in _steps_text(r)))
case('call-def', 'reserved C rejected', 'C(t)=t^2', lambda r: not r['ok'] and 'محجوز' in r['result'] and 'nCr' in r['result'])
case('call-def', 'reserved lowercase c rejected', 'c(t)=t^2', lambda r: not r['ok'] and 'محجوز' in r['result'])
case('call-def', 'reserved P rejected', 'P(t)=t^2', lambda r: not r['ok'] and 'محجوز' in r['result'] and 'nPr' in r['result'])
case('call-def', 'reserved lowercase p rejected', 'p(t)=t^2', lambda r: not r['ok'] and 'محجوز' in r['result'])
case('call-def', 'nCr intact after rejection', '1+1', lambda r: (lambda d: d['result'] == '120')(json.loads(api.run('smart', 'C(10,3)'))))
case('call-def', 'routine reserved C rejected', 'routine C(x): x+1', lambda r: not r['ok'] and 'محجوز' in r['result'])
case('call-def', 'kernel-only fallback', '1+1', _defcall(['K(t)=integral of e^(-s*t) from 0 to oo dt'], 'K(t^2)', lambda r: r['ok'] and r['result'].replace(' ', '') == '1/s'))
case('call-def', 'gamma-style def', '1+1', _defcall(['Γ(α)=integral of e^(-t)*t^(α-1) from 0 to oo dt'], 'Γ(5)', lambda r: r['ok'] and r['result'] == '24'))
case('call-def', 'no dump on call', '1+1', _defcall(_DL, 'L(t^2)', lambda r: 'Integral(' not in r['result']))
case('call-def', 'no raw piecewise', '1+1', _defcall(_DL, 'L(t^2)', lambda r: 'Piecewise' not in r['result'] and 'arg(s)' not in r['result'] and 'Piecewise' not in str(r.get('steps', ''))))
case('call-def', 'steps show substitution', '1+1', _defcall(_DL, 'L(t^2)', lambda r: any('استدعاء الدالة' in str(st) for st in r.get('steps', []))))
def _defcall_num(defs, call, expect_fn, subs):
    def chk(r):
        keep = dict(E.DEFS)
        try:
            for d in defs: E.define(d)
            rr = json.loads(api.run('smart', call))
            if not rr['ok'] or 'Integral(' in rr['result']:
                return False
            ev = E.PR(rr['result'].replace('·', '*').replace('^', '**'))
            return abs(complex(sp.N(ev.subs(subs))) - complex(expect_fn())) < 1e-9
        finally:
            E.DEFS.clear(); E.DEFS.update(keep)
    return chk
def _defcall_step(defs, call, needle):
    def chk(r):
        keep = dict(E.DEFS)
        try:
            for d in defs: E.define(d)
            rr = json.loads(api.run('smart', call))
            return any(needle in str(st.get('t', st) if isinstance(st, dict) else st) for st in rr.get('steps') or [])
        finally:
            E.DEFS.clear(); E.DEFS.update(keep)
    return chk
_s5 = {E.sp.Symbol('s'): E.sp.Rational(5)}
case('call-def', 'laplace linear combo value', '1+1', _defcall_num(_DL, 'L(t+e^(2t)-5)', lambda: 1/25 + 1/3 - 1, _s5))
case('call-def', 'laplace linear combo condition s>2', '1+1', _defcall_step(_DL, 'L(t+e^(2t)-5)', 's > 2'))
case('call-def', 'laplace exp e3t value', '1+1', _defcall_num(_DL, 'L(e^(3t))', lambda: 1/2, _s5))
case('call-def', 'laplace exp e3t condition s>3', '1+1', _defcall_step(_DL, 'L(e^(3t))', 's > 3'))
case('call-def', 'laplace t*exp(a*t) value', '1+1', _defcall_num(_DL, 'L(t*e^(a*t))', lambda: 1/(5-E.sp.Rational(3,2))**2, {E.sp.Symbol('s'): E.sp.Rational(5), E.sp.Symbol('a'): E.sp.Rational(3,2)}))
case('call-def', 'laplace t*exp(a*t) condition s>a', '1+1', _defcall_step(_DL, 'L(t*e^(a*t))', 's > a'))
case('call-def', 'laplace cos2t value', '1+1', _defcall_num(_DL, 'L(cos(2t))', lambda: 5/29, _s5))
case('call-def', 'laplace constant', '1+1', _defcall_num(_DL, 'L(5)', lambda: 1, _s5))
case('call-def', 'laplace cubic poly value', '1+1', _defcall_num(_DL, 'L(t^3-2*t+1)', lambda: 6/625 - 2/25 + 1/5, _s5))
def _defcall_nostep(defs, call, needle):
    def chk(r):
        keep = dict(E.DEFS)
        try:
            for d in defs: E.define(d)
            rr = json.loads(api.run('smart', call))
            return not any(needle in str(st.get('t', st) if isinstance(st, dict) else st) for st in rr.get('steps') or [])
        finally:
            E.DEFS.clear(); E.DEFS.update(keep)
    return chk
case('call-def', 'no blanket s>0 phrasing on combo', '1+1', _defcall_nostep(_DL, 'L(t+e^(2t)-5)', 'بافتراض s > 0 (شرط التقارب)'))
case('call-def', 'unevaluable call says so clearly', '1+1', _defcall(_DL, 'L(gamma(t))', lambda r: 'مقدرتش' in r['result'] and 'Integral(' not in r['result'] and any('تعذّر' in str(st.get('t', st) if isinstance(st, dict) else st) for st in r.get('steps') or [])))
case('integral-param', 'combo exp condition s>2', 'integral of (t+e^(2t)-5)*e^(-s*t) from 0 to oo dt', lambda r: r['ok'] and 'Integral(' not in r['result'] and any('s > 2' in str(st) for st in r.get('steps') or []))
def _replay_chk(r):
    keep = dict(E.DEFS)
    try:
        api.run('defs', json.dumps(_DL))
        return json.loads(api.run('smart', 'L(t^2)'))['result'].replace(' ', '') == '2/s^3'
    finally:
        E.DEFS.clear(); E.DEFS.update(keep)
case('call-def', 'restart replay', '1+1', _replay_chk)
def _shadow_chk(r):
    keep = dict(E.DEFS)
    try:
        E.define('Gam(w)=w^2')
        a = json.loads(api.run('smart', 'Gam(3)'))['result']
        api.run('smart', 'delete Gam')
        b = json.loads(api.run('smart', 'gamma(3)'))['result']
        return a == '9' and b == '2'
    finally:
        E.DEFS.clear(); E.DEFS.update(keep)
case('call-def', 'shadow and restore', '1+1', _shadow_chk)
case('live', 'live typical latency under 2s (desktop)', 'SKIP:integral x^2*sin(x) dx', lambda r: (lambda t0, l: time.time() - t0 < 2 and l['ok'])(time.time(), curves_of('integral x^2*sin(x) dx')))
case('security-units', 'eval-escape', '__import__("os")', lambda r: not r['ok'])
case('security-units', 'attr', '5 m.__class__', lambda r: not r['ok'])
case('undefined', '1/0', '1/0', lambda r: 'zoo' not in r['result'] and 'غير معرّف' in r['result'])
case('undefined', 'ln0', 'ln(0)', lambda r: 'zoo' not in r['result'])
case('undefined', 'int-diverge', 'integral 1/x from -1 to 1 dx', lambda r: 'nan' not in r['result'])
case('undefined', 'parens-only', '(((((', lambda r: not r['ok'] and 'free_symbols' not in r['result'])
def _ans(val, expect):
    def run_():
        E.SESSION['ans'] = E.P(val); return run('smart', 'Ans+1')
    return run_, expect
class _AnsCase:
    pass
def ans_check(r):
    E.SESSION['ans'] = E.P('10'); a = json.loads(api.run('smart', 'Ans+1'))['result']
    E.SESSION['ans'] = E.P('100'); b = json.loads(api.run('smart', 'Ans+1'))['result']
    E.SESSION['ans'] = None
    return a == '11' and b == '101'
case('state', 'ans-cache', '1+1', ans_check)
def deg_check(r):
    E.SESSION['angle'] = 'deg'
    try:
        v = [json.loads(api.run('smart', q))['result'] for q in ('sin(30)', 'sin(15+15)', 'sin(2*15)', 'asin(0.5)', 'cos(60)', 'tan(45)')]
    finally: E.SESSION['angle'] = 'rad'
    return v[:3] == ['1/2'] * 3 and v[3].startswith('30') and v[4] == '1/2' and v[5] == '1'
case('state', 'deg-mode', '1+1', deg_check)

# --- adversarial / robustness (second code review)
def _roots_ok(poly, r):
    import re as _re
    vals = []
    for m in _re.finditer(r'≈\s*(-?[0-9.]+(?:e-?\d+)?)(?:\s*(\+|−|-)\s*([0-9.]+(?:e-?\d+)?)\s*·?\s*i)?', r['result']):
        v = complex(m.group(1))
        if m.group(2):
            im = float(m.group(3)) * (1 if m.group(2) == '+' else -1)
            v = complex(float(m.group(1)), im)
        vals.append(v)
    deg = int(sp.degree(E.P(poly), E.x))
    return len(vals) > 0 and all(abs(sp.N(E.P(poly).subs(E.x, v))) < 1e-6 * max(1, abs(v)) ** deg for v in vals)
case('adversarial', 'x^7-x-1 numeric fallback', 'x^7-x-1=0', lambda r: r['ok'] and _roots_ok('x^7-x-1', r))
case('adversarial', 'x^20-3x+1 numeric fallback', 'x^20-3*x+1=0', lambda r: r['ok'] and _roots_ok('x^20-3*x+1', r))
case('adversarial', 'C(1e9,5e8) rejected fast', 'C(1000000000,500000000)', lambda r: not r['ok'])
case('adversarial', '0.1*3-0.3 is 0', '0.1*3-0.3', lambda r: r['result'] == '0')
case('adversarial', '1e400*1e400', '1e400*1e400', lambda r: not r['ok'])
case('adversarial', '(-8)^(1/3) both roots', '(-8)^(1/3)', lambda r: '-2' in r.get('check', '') and 'مركب' in r.get('check', ''))
case('adversarial', 'e^1000 has decimal', 'e^1000', lambda r: 'e+434' in str(r.get('decimal')))
case('adversarial', 'sqrt2^sqrt2 has decimal', 'sqrt(2)^sqrt(2)', lambda r: str(r.get('decimal', '')).startswith('1.6325269'))
case('adversarial', '200*5%', '200*5%', lambda r: r['result'] == '10')
case('adversarial', 'taylor f a n order', 'taylor sin(x) 0 7', lambda r: 'x^7/5040' in r['result'])
case('adversarial', 'very long string', 'x+' * 2000 + '1', lambda r: not r['ok'])
case('adversarial', 'unbalanced', '((((((x', lambda r: True)
case('adversarial', 'unbalanced-close (rejected since v0.6.23, Ahmed 3:06)', 'x+1))))', lambda r: (not r['ok']) and r['result'].startswith('⚠ الأقواس'))
case('adversarial', 'html-injection', '<img src=x onerror=alert(1)>', lambda r: not r['ok'])
case('adversarial', 'unicode junk', '\u202e\u0000x', lambda r: True)
case('adversarial', 'huge digits', '9' * 3000 + '+1', lambda r: not r['ok'])
case('adversarial', 'nested', '(' * 300 + 'x' + ')' * 300, lambda r: True)
# --- v0.6.14 : DEG-mode integrals, terse steps, transforms live
def _no_prose(r):
    for s in r.get('steps', []):
        if not any(g['k'] == 'm' for g in s['segs']) and not re.search(r'[=∫→≈^√′∑]', s['t']): return False
        if len(s['t']) > 150 and not any(g['k'] == 'm' for g in s['segs']): return False
    return not re.search(r'مفيش صيغة|فاستخدمنا|جرّب|المحرك', json.dumps(r, ensure_ascii=False))
def _steps_ok(r):
    for s in r['steps']:
        for g in s['segs']:
            if g['k'] == 'm' and (not g['v'].strip() or g['v'].strip() in ('≈', '=') or 'NaN' in g['v'] or '\\text{' in g['v'] and 'NaN' in g['v']): return False
        if 'F(' in s['t'] and not any('F(' in g['v'] for g in s['segs'] if g['k'] == 'm'): return False
    return True
def _deg_int(r):
    e = 180 * (1 - mp.cos(mp.pi ** 2 / 180)) / mp.pi
    return close(val(r['result']), e) and not r['result'].startswith('≈')
case('deg-v0.6.14', 'DEG int sin 0..pi exact', 'DEG:integral sin(x) from 0 to pi', _deg_int)
case('deg-v0.6.14', 'DEG int sin 0..180 = 360/pi', 'DEG:integral sin(x) from 0 to 180', lambda r: r['result'].replace(' ', '') == '360/pi')
case('deg-v0.6.14', 'DEG step1 proper limits', 'DEG:integral sin(x) from 0 to pi', lambda r: r['steps'][0]['segs'][0]['v'].startswith('\\int_{0}^{\\pi}') and 'pi^{2}' not in r['steps'][0]['segs'][0]['v'] and 'frac{\\pi x}{180}' in r['steps'][0]['segs'][0]['v'])
case('deg-v0.6.14', 'DEG steps no empty/NaN', 'DEG:integral sin(x) from 0 to pi', _steps_ok)
case('deg-v0.6.14', 'DEG steps no prose', 'DEG:integral sin(x) from 0 to pi', _no_prose)
case('deg-v0.6.14', 'DEG last step has value', 'DEG:integral sin(x) from 0 to pi', lambda r: re.search(r'0\.0861', r['steps'][-1]['segs'][-1]['v']) is not None)
case('deg-v0.6.14', 'RAD int sin 0..pi = 2', 'integral sin(x) from 0 to pi', lambda r: r['result'] == '2')
case('deg-v0.6.14', 'numeric fallback no prose', 'integral x*sin(x)/(1+x^2) from 0 to 3', lambda r: _no_prose(r) and _steps_ok(r) and r['result'].startswith('≈'))
case('deg-v0.6.14', 'limit 0/0 no NaN', 'lim x->0 sin(x)/x', _steps_ok)
case('deg-v0.6.14', 'DEG lim sin x / x = pi/180', 'DEG:lim x->0 sin(x)/x', lambda r: r['result'].replace(' ', '') == 'pi/180')
case('deg-v0.6.14', 'error is a short label', 'sin(', lambda r: (not r['ok']) and r['result'].startswith('⚠ ') and r.get('err_raw') and len(json.loads(api.run('smart','sin(','','',''))['result']) <= 20)
case('deg-v0.6.14', 'DEG Ans reparse ok', 'DEG:sin(30)', lambda r: r['result'] in ('1/2', '0.5'))
case('deg-v0.6.14', 'DEG diff sin', 'DEG:d/dx sin(x)', lambda r: 'pi' in r['result'] and 'cos' in r['result'])
def _live_tr(q, kind):
    return lambda r: True
def _live_transform(r):
    return r['ok'] and not r.get('live_skip') and 's' in r['result']
case('deg-v0.6.14', 'live laplace', 'LIVE:laplace|t^2*exp(-t)', _live_transform)
case('deg-v0.6.14', 'live ilaplace', 'LIVE:ilaplace|1/(s^2+2*s+5)', lambda r: r['ok'] and 'sin' in r['result'])
def _tchk(r, exp_):
    import sympy as sp
    got = E.PR(r['result'].replace('·','*').replace('^','**').replace('Heaviside(t - 1)','1'))
    d = sp.simplify(got - E.PR(exp_)); return d == 0 or abs(complex(sp.N(d.subs(E.t, 1.7)))) < 1e-9
case('transform-theorems', 'ilaplace ln((s+b)/(s+a))', 'LIVE:ilaplace|ln((s+b)/(s+a))', lambda r: r['ok'] and 'exp(-a' in r['result'].replace(' ','').replace('·','') and 'exp(-b' in r['result'].replace(' ','').replace('·',''))
case('transform-theorems', 'ilaplace ln(s+1)-ln(s+2)', 'LIVE:ilaplace|ln(s+1)-ln(s+2)', lambda r: r['ok'] and _tchk(r,'(exp(-2*t)-exp(-t))/t'))
case('transform-theorems', 'ilaplace ln(1+1/s^2)', 'LIVE:ilaplace|ln(1+1/s^2)', lambda r: r['ok'] and _tchk(r,'2*(1-cos(t))/t'))
case('transform-theorems', 'ilaplace atan(1/s)', 'LIVE:ilaplace|atan(1/s)', lambda r: r['ok'] and _tchk(r,'sin(t)/t'))
case('transform-theorems', 'ilaplace exp(-2*s)/s', 'LIVE:ilaplace|exp(-2*s)/s', lambda r: r['ok'] and 'Heaviside(t - 2)' in r['result'])
case('transform-theorems', 'ilaplace exp(-s)/(s^2+1)', 'LIVE:ilaplace|exp(-s)/(s^2+1)', lambda r: r['ok'] and 'sin(t - 1)' in r['result'] and 'Heaviside(t - 1)' in r['result'])
case('transform-theorems', 'ilaplace 1/(s*(s+1))', 'LIVE:ilaplace|1/(s*(s+1))', lambda r: r['ok'] and _tchk(r,'1-exp(-t)'))
case('transform-theorems', 'ilaplace 1/(s+1)^2', 'LIVE:ilaplace|1/(s+1)^2', lambda r: r['ok'] and _tchk(r,'t*exp(-t)'))
case('transform-theorems', 'ilaplace s/(s^2+1)^2', 'LIVE:ilaplace|s/(s^2+1)^2', lambda r: r['ok'] and _tchk(r,'t*sin(t)/2'))
case('transform-theorems', 'ilaplace 1', 'LIVE:ilaplace|1', lambda r: r['ok'] and 'DiracDelta' in r['result'])
case('transform-theorems', 'laplace (1-exp(-t))/t', 'LIVE:laplace|(1-exp(-t))/t', lambda r: r['ok'] and r['result'].replace(' ','') in ('ln(1+1/s)','log(1+1/s)'))
case('transform-theorems', 'laplace sin(t)/t', 'LIVE:laplace|sin(t)/t', lambda r: r['ok'] and 'atan' in r['result'] or 'arctan' in r['result'])
case('transform-theorems', 'laplace t*sin(t)', 'LIVE:laplace|t*sin(t)', lambda r: r['ok'] and r['result'].replace(' ','').startswith('2·s/'))
case('transform-theorems', 'laplace t^2*exp(-3*t)', 'LIVE:laplace|t^2*exp(-3*t)', lambda r: r['ok'] and r['result'].replace(' ','')=='2/(s+3)^3')
case('transform-theorems', 'laplace exp(-t)*Heaviside(t-1)', 'LIVE:laplace|exp(-t)*Heaviside(t-1)', lambda r: r['ok'] and 'exp(' in r['result'])
case('transform-theorems', 'laplace Heaviside(t-2)', 'LIVE:laplace|Heaviside(t-2)', lambda r: r['ok'] and r['result'].replace(' ','')=='exp(-2·s)/s')
case('transform-theorems', 'laplace DiracDelta(t-1)', 'LIVE:laplace|DiracDelta(t-1)', lambda r: r['ok'] and r['result']=='exp(-s)')
def _steps_titles(r): return all(not re.search(r'[\u0600-\u06FF]{4,} [\u0600-\u06FF]{3,} [\u0600-\u06FF]{3,}', s['t']) or any(g['k']=='m' for g in s['segs']) for s in r['steps'])
case('transform-theorems', 'steps named rule (divide by t)', 'LIVE:laplace|(1-exp(-t))/t', lambda r: any('القسمة على t' in s['t'] for s in r['steps']))
case('transform-theorems', 'steps named rule (ln inverse)', 'LIVE:ilaplace|ln((s+b)/(s+a))', lambda r: any('اللوغاريتم' in s['t'] for s in r['steps']))
class TO(Exception): pass
def h(*a): raise TO()
signal.signal(signal.SIGALRM, h)
# --- v0.40.1: weekly feedback bug classes (matrix eval, Gamma, laplace no-transform, typed integrals, piecewise, integral of user call)
case('matrix', 'bare MAT eval', 'MAT[[1,2],[3,4]]', lambda r: r['ok'] and '1' in r['result'] and '4' in r['result'])
case('matrix', 'MAT add', 'MAT[[1,2],[3,4]]+MAT[[5,6],[7,8]]', lambda r: r['ok'] and '6' in r['result'] and '12' in r['result'])
case('matrix', 'MAT mul', 'MAT[[1,2],[3,4]]*MAT[[5,6],[7,8]]', lambda r: r['ok'] and '19' in r['result'] and '50' in r['result'])
case('matrix', 'MATRIX pipe prefix', 'MATRIX|[[1,2],[3,4]]', lambda r: r['ok'] and '1' in r['result'])
case('matrix', 'scalar times MAT', '2*MAT[[1,2],[3,4]]', lambda r: r['ok'] and '8' in r['result'])
case('gamma', 'Gamma numeric', 'Gamma(5)', lambda r: r['ok'] and r['result'] == '24')
case('gamma', 'Gamma half', 'Gamma(1/2)', lambda r: r['ok'] and close(val(r['result']), mp.sqrt(mp.pi)))
case('gamma', 'Gamma symbolic kept', 'Gamma(n)', lambda r: r['ok'] and 'gamma' in r['result'].lower())
case('laplace', 'tan no transform', 'laplace tan(t)', lambda r: r['ok'] and 'مفيش تحويل لابلاس' in r['result'])
case('laplace', 't*tan no transform', 'laplace t*tan(t)', lambda r: r['ok'] and 'مفيش تحويل لابلاس' in r['result'])
case('integral-definite', 'the-prefix typed', 'the integral of x^2 from 0 to 1', num(sp.Rational(1, 3)))
case('integral-definite', 'bounds with var=', 'integral of x^2 from x=0 to x=1', num(sp.Rational(1, 3)))
case('call-def', 'integral of user call dt', '1+1', _defcall(_DL, 'integral L(t^2) dt', lambda r: r['ok'] and r['result'].replace(' ', '') == '2·t/s^3+C'.replace(' ', '')))
case('call-def', 'product with user call', '1+1', _defcall(_DL, 'integral x*L(1) dx', lambda r: r['ok'] and r['result'].replace(' ', '') == 'x^2/(2·s)+C'.replace(' ', '')))
case('piecewise', 'cases define and eval', '1+1', _defcall([r'f(x) = \begin{cases} x^2 & x>0 \\ -x & x<=0 \end{cases}'], 'f(2)', lambda r: r['ok'] and r['result'] == '4'))
case('piecewise', 'cases otherwise row', '1+1', _defcall([r'g(x) = \begin{cases} x^2 & x>0 \\ -x \end{cases}'], 'g(-3)', lambda r: r['ok'] and r['result'] == '3'))


# ---- ans: Ans after matrix results, empty Ans, cache-hit Ans (Dec 4 class) ----
def _anscase(seq, last, chk):
    def f(r):
        E.SESSION['ans'] = None
        try:
            for q in seq: json.loads(api.run('smart', q))
            return chk(json.loads(api.run('smart', last)))
        finally: E.SESSION['ans'] = None
    return f
_M = 'MAT[[1,2],[3,4]]'
_rs = lambda r: r.get('result', '').replace(' ', '')
case('ans', 'matrix Ans*2', '1+1', _anscase([_M], 'Ans*2', lambda r: r['ok'] and _rs(r) == '[[2,4];[6,8]]'))
case('ans', 'matrix Ans+MAT', '1+1', _anscase([_M], 'Ans+MAT[[1,0],[0,1]]', lambda r: r['ok'] and _rs(r) == '[[2,2];[3,5]]'))
case('ans', 'matrix Ans^2', '1+1', _anscase([_M], 'Ans^2', lambda r: r['ok'] and _rs(r) == '[[7,10];[15,22]]'))
case('ans', 'matrix Ans^-1', '1+1', _anscase([_M], 'Ans^-1', lambda r: r['ok'] and _rs(r) == '[[-2,1];[3/2,-1/2]]'))
case('ans', 'matrix det(Ans)', '1+1', _anscase([_M], 'det(Ans)', lambda r: r['ok'] and r['result'] == '-2'))
case('ans', 'matrix Ans alone', '1+1', _anscase([_M], 'Ans', lambda r: r['ok'] and _rs(r) == '[[1,2];[3,4]]'))
case('ans', 'empty Ans*2 errors', '1+1', _anscase([], 'Ans*2', lambda r: not r['ok'] and 'A·n·s' not in r['result'] and 'Ans' in r['result']))
case('ans', 'empty Ans+1 errors', '1+1', _anscase([], 'Ans+1', lambda r: not r['ok'] and 'Ans' in r['result']))
case('ans', 'cache-hit sets Ans', '1+1', _anscase(['2+3', '4+4', '2+3'], 'Ans*10', lambda r: r['ok'] and r['result'] == '50'))
case('ans', 'cache-hit matrix sets Ans', '1+1', _anscase([_M, 'Ans^2', _M], 'Ans^-1', lambda r: r['ok'] and _rs(r) == '[[-2,1];[3/2,-1/2]]'))
case('ans', 'scalar Ans still ok', '1+1', _anscase(['2+3'], 'Ans*2', lambda r: r['ok'] and r['result'] == '10'))


# --- v0.41.2 weekly failure review (Dec 3-9): المدخلات نفسها من شيت الملاحظات والفئات اللي وراها
for n, f in [('tanrad-sqrt', 'sqrt(tan(x))'), ('tanrad-inv', '1/sqrt(tan(x))'), ('tanrad-cbrt', 'tan(x)^(1/3)'),
             ('tanrad-2x', 'sqrt(tan(2x))'), ('tanrad-cot', 'sqrt(cot(x))'), ('tanrad-ratio', 'sqrt(tan(x))/(1+tan(x))')]:
    case('integral-indefinite', n, 'integral ' + f + ' dx', indefinite(f))
case('integral-indefinite', 'tanrad-nonelem honest', 'integral sqrt(tan(x^2)) dx',
     lambda r: (not r['ok']) and r['result'].startswith('\u2204'))
case('integral-indefinite', 'sheet rational 8+x/8-x', 'integral ((8+x)/(8-x)) dx', indefinite('(8+x)/(8-x)'))
case('beta-fn', 'beta 2,3', 'beta(2,3)', lambda r: r['ok'] and r['result'] == '1/12')
case('beta-fn', 'beta 1,1', 'beta(1,1)', lambda r: r['ok'] and r['result'] == '1')
case('beta-fn', 'beta half third', 'beta(1/2,1/3)', lambda r: r['ok'] and 'gamma' in r['result'] and '4.2065' in str(r.get('decimal', '')))
case('beta-fn', 'beta symbolic', 'beta(p,q)', lambda r: r['ok'] and 'gamma(p)' in r['result'] and 'gamma(q)' in r['result'])
case('beta-fn', 'Beta capital', 'Beta(2,3)', lambda r: r['ok'] and r['result'] == '1/12')
case('beta-fn', 'beta numeric args', 'beta(0.5,0.3333)', lambda r: r['ok'] and r['result'].startswith('4.2068'))
case('beta-fn', 'beta not a word', 'beta + 1', lambda r: r['ok'] and 'beta' in r['result'])


# --- تكامل عددي بخطوات (شبه المنحرف + سمبسون)
def _steps(r):
    out = []
    for s in (r.get('steps') or []):
        out.append(s.get('t', '') if isinstance(s, dict) else str(s))
    return '\n'.join(out)

case('integral-numeric', 'num x^2 n=4', 'integral 0 to 1 x^2 dx n=4',
     lambda r: r['ok'] and '0.34375' in r['result'] and '1/3' in r['result'])
case('integral-numeric', 'num table rows', 'integral 0 to 1 x^2 dx n=4',
     lambda r: r['ok'] and 'جدول القيم' in _steps(r) and 'f(0.75) = 0.5625' in _steps(r))
case('integral-numeric', 'num trap formula', 'integral 0 to 1 x^2 dx n=4',
     lambda r: r['ok'] and 'قاعدة شبه المنحرف' in _steps(r) and '0.0625 + 0.25 + 0.5625' in _steps(r))
case('integral-numeric', 'num simpson sin', 'integral 0 to pi sin(x) dx n=6',
     lambda r: r['ok'] and '2.00086' in r['result'] and 'المضبوط = 2' in r['result'])
case('integral-numeric', 'num 1/x ln2', 'integral 1 to 2 1/x dx n=4',
     lambda r: r['ok'] and '0.697024' in r['result'] and '0.693254' in r['result'] and 'ln(2)' in r['result'])
case('integral-numeric', 'num odd n simpson even', 'integral 0 to 1 x^2 dx n=3',
     lambda r: r['ok'] and 'n = 4' in _steps(r) and '0.333333' in r['result'])
case('integral-numeric', 'num reversed bounds', 'integral 1 to 0 x dx n=2',
     lambda r: r['ok'] and '-0.5' in r['result'])
case('integral-numeric', 'num no closed form', 'integral from 0 to 1 of sqrt(tan(x^2)) dx with n=4',
     lambda r: r['ok'] and 'شبه المنحرف' in r['result'] and 'المضبوط' not in r['result'])
case('integral-numeric', 'num arabic', 'تكامل x^2 من 0 إلى 1 n=4',
     lambda r: r['ok'] and '0.34375' in r['result'])
case('integral-numeric', 'num n=0 falls back to 4', 'integral 0 to 1 x^2 dx n=0',
     lambda r: r['ok'] and '0.34375' in r['result'] and 'n = 4' in _steps(r))
case('integral-numeric', 'num of-form', 'integral 0 to 1 of sqrt(x) dx numerical n=8',
     lambda r: r['ok'] and '0.663079' in r['result'])
case('integral-numeric', 'num keyword no n', 'integral 0 to 1 x^2 dx trapezoid',
     lambda r: r['ok'] and 'n = 4' in _steps(r) and '0.34375' in r['result'])
case('integral-numeric', 'num plain definite unchanged', 'integral 0 to 1 x^2 dx',
     lambda r: r['ok'] and r['result'] == '1/3')
case('integral-numeric', 'num cubic exact by simpson', 'integral 0 to 2 x^3 dx n=4',
     lambda r: r['ok'] and '4.25' in r['result'] and 'سمبسون ≈ 4' in r['result'])

only = sys.argv[1].split(',') if len(sys.argv) > 1 else None
rows = []; stats = {}
import os as _os
_namefilter = _os.environ.get('CASE')
for cat, name, q, ck in CASES:
    if only and cat not in only: continue
    if _namefilter and _namefilter not in name and cat != 'live': continue
    t = time.time(); st = 'PASS'; note = ''
    signal.alarm(25)
    try:
        if q.startswith('DEG:'):
            E.SESSION['angle'] = 'deg'; q = q[4:]
        if q.startswith('SKIP:'):
            r = {'ok': True, 'result': ''}  # حالة ذاتية القيادة: الـlambda تنفّذ عبر مسار live نفسه
        elif q.startswith('LIVE:'):
            k_, a_ = q[5:].split('|', 1); r = json.loads(api.run_limited('live', a_, k_, '', '', 8))
        else: r = run(q)
        if not ck(r): st = 'FAIL'; note = str(r.get('result'))[:70]
    except TO: st = 'TIMEOUT'
    except Exception as ex: st = 'ERROR'; note = repr(ex)[:70]
    finally: signal.alarm(0); E.SESSION['angle'] = 'rad'
    stats.setdefault(cat, [0, 0]); stats[cat][0] += st == 'PASS'; stats[cat][1] += 1
    print('%-8s %-20s %-18s %5.1fs %s' % (st, cat, name, time.time() - t, note), flush=True)
print('---'); [print('%-22s %d/%d' % (k, v[0], v[1])) for k, v in stats.items()]
sys.exit(1 if any(v[0] < v[1] for v in stats.values()) else 0)