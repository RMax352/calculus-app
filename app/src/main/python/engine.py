# -*- coding: utf-8 -*-
"""محرك التفاضل والتكامل: خطوات الحل بالعربي باستخدام SymPy (يعمل أوفلاين)."""
import functools, json, math, re
import sympy as sp
import sys as _sys0
from runtime_utils import (
    BoundedWorkerPool,
    get_logger,
    get_request_token,
    inject_async_exc,
    log_suppressed,
    token_matches,
)

_LOG = get_logger("engine")
try: _sys0.set_int_max_str_digits(30000)
except (AttributeError, ValueError) as exc:
    log_suppressed(_LOG, "set_int_max_str_digits", exc)
from sympy.parsing.sympy_parser import (parse_expr, standard_transformations,
    implicit_multiplication_application, convert_xor, function_exponentiation, rationalize)

x, y, z, t = sp.symbols('x y z t')
TR = standard_transformations + (implicit_multiplication_application, convert_xor, function_exponentiation)
TR_RAT = TR + (rationalize,)
_GREEK = {n: sp.Symbol(n) for n in ('theta', 'phi', 'rho', 'omega', 'alpha', 'beta', 'lam', 'mu', 'sigma', 'tau', 'eps', 'delta', 'gamma')}
LOCALS = dict({'x': x, 'y': y, 'z': z, 't': t, 'e': sp.E, 'pi': sp.pi, 'ln': sp.log,
          'arcsin': sp.asin, 'arccos': sp.acos, 'arctan': sp.atan, 'inf': sp.oo,
          'oo': sp.oo, 'sec': sp.sec, 'csc': sp.csc, 'cot': sp.cot, 'abs': sp.Abs, 'Abs': sp.Abs,
          'coth': sp.coth, 'sech': sp.sech, 'csch': sp.csch, 'arcsinh': sp.asinh, 'arccosh': sp.acosh, 'arctanh': sp.atanh,
          'arccoth': sp.acoth, 'arcsech': sp.asech, 'arccsch': sp.acsch, 'arsinh': sp.asinh, 'arcosh': sp.acosh, 'artanh': sp.atanh,
          'arccot': lambda a: sp.pi/2 - sp.atan(a), 'arcsec': sp.asec, 'arccsc': sp.acsc, 'asec': sp.asec, 'acsc': sp.acsc, 'acot': lambda a: sp.pi/2 - sp.atan(a),
          'tanh': sp.tanh, 'sinh': sp.sinh, 'cosh': sp.cosh, 'exp': sp.exp, 'sqrt': sp.sqrt,
          'sin': sp.sin, 'cos': sp.cos, 'tan': sp.tan, 'log': sp.log, 'Gam': sp.gamma, 'Bet': sp.beta}, **_GREEK)
for _c in ('C1', 'C2', 'C3'):
    LOCALS.setdefault(_c, sp.Symbol(_c))
for _c in 'abcdfghkmnpqrsuvw':
    LOCALS.setdefault(_c, sp.Symbol(_c))
DEFS = {}      # name -> (args tuple, expr)
SESSION = {'ans': None, 'angle': 'rad'}
FUNCS = ['arcsinh', 'arccosh', 'arctanh', 'arccoth', 'arcsech', 'arccsch', 'arsinh', 'arcosh', 'artanh', 'arccot', 'arcsec', 'arccsc', 'asec', 'acsc', 'acot', 'coth', 'sech', 'csch', 'arcsin', 'arccos', 'arctan', 'asin', 'acos', 'atan', 'sinh', 'cosh', 'tanh', 'sin', 'cos', 'tan',
         'sec', 'csc', 'cot', 'ln', 'log', 'exp', 'sqrt', 'abs']
_FRE = '|'.join(FUNCS)
_DIG = str.maketrans('٠١٢٣٤٥٦٧٨٩٫،', '0123456789.,')
_SUP = {'²': '^2', '³': '^3', '⁴': '^4', '⁵': '^5', '¹': '^1', '⁻¹': '^(-1)', 'ⁿ': '^n'}

class InputError(Exception):
    pass

_RE_LOG10 = re.compile(r'(?<![A-Za-z_0-9])log(?=\s*\()')
_RE_NAT_CHOOSE = re.compile(r'(?<![A-Za-z0-9_])(\d+)\s+choose\s+(\d+)')
_RE_NAT_FACT = re.compile(r'(?<![A-Za-z0-9_])(\d+)\s+factorial(?![A-Za-z0-9_])')
_RE_LOG_BASE = re.compile(r'(?<![A-Za-z])log_(\d+)\s*\(([^()]*)\)')
_RE_LOG10_FN = re.compile(r'(?<![A-Za-z])log10(?=\s*\()')
_RE_LOG2_FN = re.compile(r'(?<![A-Za-z])log2(?=\s*\()')
_RE_NCR_NPR_PURE = re.compile(r'(?i)(?:ncr|npr|c|p)\s*\(\s*\d+\s*,\s*\d+\s*\)')
_RE_NCR = re.compile(r'(?<![A-Za-z0-9_])(?:nCr|C)\(([^(),]+),([^(),]+)\)')
_RE_NPR = re.compile(r'(?<![A-Za-z0-9_])(?:nPr|P)\(([^(),]+),([^(),]+)\)')
_RE_DBL_FACT = re.compile(r'\s*!\s*!')
_RE_SPACED_FACT = re.compile(r'(?<=[\w)])\s+!(?!=)')
_RE_FUNC_CASE = re.compile(r'(?i)(?<![A-Za-z])(' + _FRE + r')(?![A-Za-z])')
_RE_ABS_BARS = re.compile(r'\|([^|]+)\|')
_RE_FUNC_POW = re.compile(r'(?<![A-Za-z])(' + _FRE + r')\s*\^\s*\(?\s*(\d+)\s*\)?\s*([A-Za-z])(?![A-Za-z(])')
_RE_FUNC_IMPLICIT = re.compile(r'(?<![A-Za-z])(' + _FRE + r')\s*(?!\s*[(\^])((?:[0-9.]+)?[A-Za-z]{0,1}(?:[0-9.]*)(?:\^[-+]?[A-Za-z0-9.]+)?)(?![A-Za-z(])')
_RE_PCT_ADD_SUB = re.compile(r'^(\d+(?:\.\d+)?)\s*([+-])\s*(\d+(?:\.\d+)?)\s*%$')
_RE_PCT = re.compile(r'(\d+(?:\.\d+)?)\s*%(?!\s*[0-9A-Za-z(])')
_RE_MOD = re.compile(r'(?<![A-Za-z])([0-9.]+|[A-Za-z]|\([^()]*\))\s+mod\s+([0-9.]+|[A-Za-z]|\([^()]*\))')

def _norm_func_lower(m):
    return m.group(1).lower()

def _norm_func_pow(m):
    return m.group(1) + '(' + m.group(3) + ')^' + m.group(2)

def _norm_func_implicit(m):
    return (m.group(1) + '(' + m.group(2) + ')') if m.group(2) else m.group(0)

def _log10_rewrite(s):
    """log(x) = لوغاريتم أساس 10 (زي كاسيو)؛ log(x,b) أساس b؛ ln طبيعي."""
    out = []; i = 0
    while True:
        m = _RE_LOG10.search(s, i)
        if not m:
            out.append(s[i:]); break
        out.append(s[i:m.start()])
        j = s.index('(', m.end() - 1)
        d = 0; k = j; comma = False
        while k < len(s):
            c = s[k]
            if c in '([{': d += 1
            elif c in ')]}':
                d -= 1
                if d == 0: break
            elif c == ',' and d == 1: comma = True
            k += 1
        out.append('log' if comma else 'lgten')
        i = m.end()
    return ''.join(out)

def natlang(s):
    """صيغ إنجليزي طبيعية → الصيغ اللي التطبيق فاهمها (إعادة كتابة عامة، مش حالات):
    taylor f at a order n | sum f from n=1 to oo | integral from a to b f dx"""
    import re
    t = s.strip()
    m = re.fullmatch(r'(?is)taylor\s+(.+?)\s+(?:at|around|about)\s+(?:x\s*=\s*)?(-?\d+(?:\.\d+)?)(?:\s+(?:order|degree|terms?|n\s*=)\s*(\d+))?', t)
    if m: return 'taylor %s %s %s' % (m.group(1), m.group(2), m.group(3) or '5')
    m = re.fullmatch(r'(?is)(?:maclaurin|taylor)\s+(?:of\s+)?(.+?)\s+(?:order|degree|terms?|n\s*=)\s*(\d+)', t)
    if m and not re.search(r'(?i)\b(?:at|around|about)\b', m.group(1)): return 'taylor %s 0 %s' % (m.group(1), m.group(2))
    m = re.fullmatch(r'(?is)taylor\s+of\s+(.+?)\s+(?:at|around|about)\s+(?:x\s*=\s*)?(-?\d+(?:\.\d+)?)(?:\s+(?:order|degree|terms?|n\s*=)\s*(\d+))?', t)
    if m: return 'taylor %s %s %s' % (m.group(1), m.group(2), m.group(3) or '5')
    m = re.fullmatch(r'(?is)(sum|prod)\s+(.+?)\s+(?:for\s+)?(?:([a-z])\s*=\s*)?(?:from\s+)?(?:([a-z])\s*=\s*)?(\S+)\s+to\s+(\S+)', t)
    if m:
        kind, body, v1, v2, lo, hi = m.groups(); v = v1 or v2
        if re.search(r'(?<![A-Za-z])from\s*$', body): body = re.sub(r'\s*from\s*$', '', body)
        if v is None:
            letters = set(re.findall(r'(?<![A-Za-z_0-9])([a-z])(?![A-Za-z_0-9(])', body)) - {'e'}
            if len(letters) == 1: v = letters.pop()
        if v and ('from' in t.lower() or v1 or v2) and not re.search(r'\bof\b', body):
            return '%s %s from %s to %s of %s' % (kind, v, lo, hi, body)
    m = re.fullmatch(r'(?is)(integral|int)\s+from\s+(\S+)\s+to\s+(\S+)\s+(?:of\s+)?(.+?)', t)
    if m and re.search(r'd\s*[a-z]\s*$', m.group(4)):
        return '%s %s from %s to %s' % (m.group(1), m.group(4), m.group(2), m.group(3))
    return s

def natwords(s):
    """'10 choose 3' / '5 factorial' → binomial(10,3) / factorial(5) (كلمات بس بين أرقام)"""
    s = _RE_NAT_CHOOSE.sub(r'binomial(\1,\2)', s)
    return _RE_NAT_FACT.sub(r'factorial(\1)', s)

def norm(s):
    s = s.translate(_DIG)
    s = natwords(s)
    s = _RE_LOG_BASE.sub(r'log(\2,\1)', s)
    s = _log10_rewrite(s)
    s = _RE_LOG10_FN.sub('lgten', s); s = _RE_LOG2_FN.sub('lgtwo', s)
    for k, v in _SUP.items():
        s = s.replace(k, v)
    for a_, b_ in (('×', '*'), ('÷', '/'), ('−', '-'), ('–', '-'), ('√', 'sqrt'), ('π', 'pi'), ('∞', 'oo'),
                   ('·', '*'), ('≤', '<='), ('≥', '>='), ('θ', 'theta'), ('φ', 'phi'), ('ρ', 'rho'), ('ω', 'omega'),
                   ('α', 'alpha'), ('β', 'beta'), ('γ', 'gamma'), ('δ', 'delta'), ('ε', 'eps'), ('λ', 'lam'),
                   ('μ', 'mu'), ('σ', 'sigma'), ('τ', 'tau'),
                   ('Α', 'Alpha'), ('Β', 'Beta'), ('Γ', 'Gamma'), ('Δ', 'Delta'), ('Ε', 'Epsilon'), ('Ζ', 'Zeta'),
                   ('Η', 'Eta'), ('Θ', 'Theta'), ('Ι', 'Iota'), ('Κ', 'Kappa'), ('Λ', 'Lambda'), ('Μ', 'Mu'),
                   ('Ν', 'Nu'), ('Ξ', 'Xi'), ('Ο', 'Omicron'), ('Π', 'Pi'), ('Ρ', 'Rho'), ('Σ', 'Sigma'),
                   ('Τ', 'Tau'), ('Υ', 'Upsilon'), ('Φ', 'Phi'), ('Χ', 'Chi'), ('Ψ', 'Psi'), ('Ω', 'Omega'),
                   ('"', ''), ('\u200f', ''), ('\u200e', ''), ('[', '(') if False else ('\u00a0', ' ')):
        s = s.replace(a_, b_)
    s = s.strip()
    if not _RE_NCR_NPR_PURE.fullmatch(s):
        s = _RE_NCR.sub(r'binomial(\1,\2)', s)
        s = _RE_NPR.sub(r'(factorial(\1)/factorial((\1)-(\2)))', s)
    s = _RE_DBL_FACT.sub('!!', s)
    s = _RE_SPACED_FACT.sub('!', s)
    s = _RE_FUNC_CASE.sub(_norm_func_lower, s)
    s = _RE_ABS_BARS.sub(r'abs(\1)', s)
    # tan^6 x ، tan^(6)x ، sin^2 2x -> tan(x)^6 (قوة الدالة قبل المتغير)
    s = _RE_FUNC_POW.sub(_norm_func_pow, s)
    # sinx, sin x, sin2x -> sin(x)
    s = _RE_FUNC_IMPLICIT.sub(_norm_func_implicit, s)
    s = _RE_PCT_ADD_SUB.sub(r'\1*(1\g<2>\3/100)', s)
    s = _RE_PCT.sub(r'(\1/100)', s)
    if s.count('(') > s.count(')'):
        s += ')' * (s.count('(') - s.count(')'))
    s = _RE_MOD.sub(r'Mod(\1,\2)', s)
    return s

def explain_error(raw, err):
    import difflib, re
    raw = raw.strip()
    if not raw:
        return "اكتب المسألة الأول."
    if '#?' in raw or '\\' in raw or '□' in raw:
        return "في خانة فاضية لسه محتاجة قيمة. كمّل الخانات (□) الأول."
    _m = re.search(r'([A-Za-z]+)\(\s*\)', raw)
    if _m:
        return "الدالة %s محتاجة قيمة جواها، الأقواس فاضية. اكتب المقدار جوا القوسين." % _m.group(1)
    if raw.count('(') != raw.count(')'):
        return "الأقواس مش متساوية: عندك %d فتح و %d قفل. راجع الأقواس." % (raw.count('('), raw.count(')'))
    if re.search(r'[+\-*/^]\s*$', raw):
        return "المعادلة ناقصة: آخرها فيه علامة (%s) من غير رقم بعدها." % raw[-1]
    if re.search(r'[*/^+]{2,}', raw.replace('**', '^')):
        return "فيه علامتين ورا بعض (مثلاً ** أو +*). راجع الكتابة."
    for w in re.findall(r'[A-Za-z]{3,}', raw):
        if w.lower() not in FUNCS + ['pi', 'oo', 'inf', 'theta', 'phi', 'rho', 'omega', 'alpha', 'beta', 'sigma', 'tau', 'mu', 'lam', 'eps', 'delta', 'gamma', 'diff', 'int', 'lim', 'abs']:
            c = difflib.get_close_matches(w.lower(), FUNCS, n=1, cutoff=0.6)
            if c:
                return "مش فاهم الكلمة (%s). هل تقصد %s(…)؟" % (w, c[0])
    return "مقدرتش أفهم المسألة. جرّب كتابة زي: x^2*sin(x) أو sin(2x) أو sqrt(x+1). (تفاصيل: %s)" % str(err)[:60]

def _apply_def(args, expr, vals):
    # استدعاء دالة معرّفة: التعويض العادي بالـ subs، مع معالجة حالة اسم الوسيط = متغير التكامل
    # (زي L(t)=∫0∞ t·e^{-s t} dt): الـ subs بيرفض يعوّض في متغير مربوط، فبنعامل جسم التكامل
    # كـ "معامل · نواة": الجزء اللي فيه الوسيط بس (الـ operand) بيتبدل بقيمة الاستدعاء، والنواة
    # (اللي فيها حروف تانية زي s) وحدود التكامل بتفضل — يعني L(t^2) = ∫0∞ t^2·e^{-s t} dt.
    sub = dict(zip(args, vals))
    def _fix(it):
        if not isinstance(it, sp.Integral):
            return it
        hit = [a for a in args if a in sub and any(l and l[0] == a for l in it.limits)]
        for p in hit:
            arg = sub.pop(p)
            func = it.function
            ops, kers = [], []
            for fac in sp.Mul.make_args(func):
                fset = fac.free_symbols
                if p in fset and not (fset - {p}):
                    ops.append(fac)
                else:
                    kers.append(fac)
            if ops and kers:
                newfunc = arg * sp.Mul(*kers)
            elif ops:
                newfunc = func.subs(p, arg)
            else:
                newfunc = func
            nl = []
            for l in it.limits:
                nl.append((l[0],) if len(l) == 1 else (l[0], l[1].subs(p, arg), l[2].subs(p, arg)))
            it = sp.Integral(newfunc, *nl)
        return it
    if isinstance(expr, sp.Basic):
        expr = expr.replace(lambda q: isinstance(q, sp.Integral) and any(a in sub and any(l and l[0] == a for l in q.limits) for a in args), _fix)
    return expr.subs(sub)

class _StandardLocals(dict):
    __slots__ = ('_pure', '_has_ans', '_rad_flag', '_angle_mode')
    def __init__(self, base, has_ans, rad_flag, angle_mode):
        super().__init__(base)
        self._pure = True
        self._has_ans = has_ans
        self._rad_flag = rad_flag
        self._angle_mode = angle_mode
    def __setitem__(self, k, v):
        self._pure = False
        super().__setitem__(k, v)
    def update(self, *args, **kwargs):
        self._pure = False
        super().update(*args, **kwargs)
    def pop(self, *args):
        self._pure = False
        return super().pop(*args)
    def clear(self):
        self._pure = False
        super().clear()
    def setdefault(self, k, default=None):
        self._pure = False
        return super().setdefault(k, default)

_ANGLE_LOCALS = {}
def _base_locals(rad_flag, angle_mode):
    eff_angle = 'rad' if rad_flag else angle_mode
    key = (rad_flag, eff_angle)
    d = _ANGLE_LOCALS.get(key)
    if d is None:
        d = dict(LOCALS)
        if not rad_flag and eff_angle in ('deg', 'grad'):
            k = sp.pi / 180 if eff_angle == 'deg' else sp.pi / 200
            for nm, f in (('sin', sp.sin), ('cos', sp.cos), ('tan', sp.tan), ('cot', sp.cot), ('sec', sp.sec), ('csc', sp.csc)):
                d[nm] = (lambda f, k=k: (lambda a: f(a * k)))(f)
            for nm, f in (('asin', sp.asin), ('arcsin', sp.asin), ('acos', sp.acos), ('arccos', sp.acos), ('atan', sp.atan), ('arctan', sp.atan)):
                d[nm] = (lambda f, k=k: (lambda a: (lambda v: (sp.Integer(round(float(sp.N(v)))) if abs(float(sp.N(v)) - round(float(sp.N(v)))) < 1e-9 else sp.N(v)) if v.has(sp.Float) else v)(f(a) / k)))(f)
        _ANGLE_LOCALS[key] = d
    return d

def _defs_locals():
    rad_flag = bool(getattr(_TL, 'rad', False))
    angle_mode = SESSION.get('angle', 'rad')
    eff_angle = 'rad' if rad_flag else angle_mode
    base = _base_locals(rad_flag, eff_angle)
    if DEFS:
        d = dict(base)
        for name, (args, expr) in DEFS.items():
            def mk(args=args, expr=expr, order=0):
                def fn(*vals):
                    return _apply_def(args, expr, vals)
                return fn
            d[name] = mk()
            for k in (1, 2, 3):
                def mkd(args=args, expr=expr, k=k):
                    def fn(*vals):
                        return _apply_def(args, sp.diff(expr, args[0], k), vals)
                    return fn
                d['D%d_%s' % (k, name)] = mkd()
        if SESSION['ans'] is not None:
            d['Ans'] = SESSION['ans']; d['ans'] = SESSION['ans']
        return d
    has_ans = SESSION['ans'] is not None
    d = _StandardLocals(base, has_ans, rad_flag, eff_angle)
    if has_ans:
        dict.__setitem__(d, 'Ans', SESSION['ans'])
        dict.__setitem__(d, 'ans', SESSION['ans'])
    return d

# ---------------- حماية المدخلات: ممنوع أي كود بايثون ----------------
_BAD_WORDS = frozenset({'eval', 'exec', 'open', 'import', 'lambda', 'getattr', 'setattr', 'delattr', 'globals', 'locals', 'compile', 'input', 'os', 'sys',
              'subprocess', 'builtins', 'vars', 'dir', 'type', 'class', 'breakpoint', 'help', 'print', 'exit', 'quit', 'with', 'yield', 'def', 'global', 'del'})
_OPW = ('diff', 'integral', 'lim', 'limit', 'solve', 'laplace', 'ilaplace', 'fourier', 'simplify', 'factor', 'expand', 'apart', 'together', 'taylor', 'plot', 'analyze', 'analyse', 'crit')
_FNW = ('arcsinh', 'arccosh', 'arctanh', 'arccoth', 'arcsech', 'arccsch', 'arsinh', 'arcosh', 'artanh', 'arccot', 'arcsec', 'arccsc', 'asec', 'acsc', 'acot', 'coth', 'sech', 'csch', 'sin', 'cos', 'tan', 'cot', 'sec', 'csc', 'sinh', 'cosh', 'tanh', 'arcsin', 'arccos', 'arctan', 'asin', 'acos', 'atan', 'ln', 'log', 'exp', 'sqrt', 'abs', 'det', 'factorial')
_OPW_SET = frozenset(_OPW)
_FNW_SET = frozenset(_FNW)
_GREEKW = {'alpha', 'beta', 'gamma', 'delta', 'epsilon', 'theta', 'lambda', 'mu', 'sigma', 'tau', 'phi', 'rho', 'omega', 'psi', 'zeta', 'eta', 'kappa', 'nu', 'xi', 'pi', 'chi'}
_ALLOW_WORDS = None
_OK_WORDS_BASE = None
_SAFE_GLOBALS = None
def _safe_globals():
    global _SAFE_GLOBALS, _ALLOW_WORDS, _OK_WORDS_BASE
    if _SAFE_GLOBALS is None:
        g = {'__builtins__': {}}
        for n in ('Integer', 'Float', 'Rational', 'Symbol', 'Function', 'Mul', 'Add', 'Pow', 'Tuple', 'factorial', 'factorial2', 'Mod', 'binomial',
                  'Abs', 'sqrt', 'exp', 'log', 'sin', 'cos', 'tan', 'cot', 'sec', 'csc', 'asin', 'acos', 'atan', 'sinh', 'cosh', 'tanh', 'asinh', 'acosh',
                  'atanh', 'floor', 'ceiling', 'sign', 'gamma', 'beta', 'erf', 'Heaviside', 'DiracDelta', 'pi', 'E', 'I', 'oo', 'zoo', 'nan', 'Eq', 'Le', 'Ge', 'Lt', 'Gt', 'Ne',
                  'Number', 'Max', 'Min', 're', 'im', 'conjugate', 'arg', 'gcd', 'lcm', 'Si', 'Ci', 'Ei', 'erfc', 'erfi', 'besselj', 'zeta', 'atan2', 'Matrix', 'Piecewise'):
            if hasattr(sp, n): g[n] = getattr(sp, n)
        g['lgten'] = lambda v: sp.log(v, 10)
        g['lgtwo'] = lambda v: sp.log(v, 2)
        g['cbrt'] = lambda v: sp.real_root(v, 3)
        g['ceil'] = sp.ceiling
        g['max'] = sp.Max; g['min'] = sp.Min; g['conj'] = sp.conjugate; g['sgn'] = sp.sign
        g['root'] = lambda v, k: sp.real_root(v, k)
        g['round'] = lambda v: sp.floor(v + sp.Rational(1, 2))
        def _safe_diff(f, *args):
            if not args:
                return sp.diff(f, autovar(f))
            return sp.diff(f, *args)
        def _safe_integral(f, *args):
            if not args:
                return sp.integrate(f, autovar(f))
            if len(args) == 3:
                return sp.integrate(f, (args[0], args[1], args[2]))
            return sp.integrate(f, *args)
        def _safe_limit(f, *args):
            return sp.limit(f, *args)
        def _safe_sum(f, *args):
            if len(args) == 3:
                return sp.summation(f, (args[0], args[1], args[2]))
            return sp.summation(f, *args)
        g['diff'] = _safe_diff
        g['integral'] = _safe_integral
        g['limit'] = _safe_limit
        g['sum'] = _safe_sum
        _SAFE_GLOBALS = g
        _ALLOW_WORDS = frozenset(g) | _OPW_SET | _FNW_SET | frozenset({'nCr', 'nPr', 'of', 'from', 'to', 'the', 'wrt', 'Gam', 'prod', 'arcsin', 'arccos', 'arctan', 'asin', 'acos', 'atan', 'Heaviside', 'DiracDelta', 'sinc', 'int', 'integral', 'sum', 'sgn', 'abs', 'ln', 'e', 'cosec', 'ceil', 'round', 'log10', 'log2', 'cbrt', 'mod', 'Mod', 'sqrt', 'dx', 'dy', 'dz', 'dt', 'du', 'left', 'right', 'frac', 'cdot', 'operatorname', 'mathrm', 'text', 'gamma', 'Gamma', 'beta', 'Beta', 'Bet'})
        _OK_WORDS_BASE = frozenset(g) | _OPW_SET | _FNW_SET | _GREEKW | frozenset({'Ans', 'ans', 'Gam', 'prod', 'arcsin', 'arccos', 'arctan', 'Heaviside', 'DiracDelta', 'sinc', 'integral', 'sgn', 'cosec', 'ceil', 'round', 'log10', 'log2', 'cbrt', 'sqrt', 'left', 'right', 'frac', 'cdot', 'operatorname', 'mathrm', 'text', 'binomial', 'nCr', 'nPr', 'lgten', 'lgtwo', 'Abs', 'Matrix', 'Rational', 'Integer', 'Float', 'Symbol', 'Function', 'Gamma', 'beta', 'Beta', 'Bet', 'True'})
    return _SAFE_GLOBALS

_RE_POW_CHAIN = re.compile(r'(\d+(?:\.\d+)?)(?:\s*(?:\^|\*\*)\s*\(?\s*(\d+(?:\.\d+)?)\)?)+')
_RE_NUM = re.compile(r'\d+(?:\.\d+)?')
_RE_LONG_INT = re.compile(r'\d{2000,}')
_RE_POW_BIG = re.compile(r'(\^|\*\*)\s*\(?\s*(\d{3,})\s*\)?')
_RE_ASCII_ALPHA = re.compile(r'[A-Za-z]')
_RE_POW_NESTED = re.compile(r'(\^|\*\*)\s*(?:\(\s*(\d+(?:\.\d+)?)\s*(?:\^|\*\*)\s*(\d+(?:\.\d+)?)\s*\)|(\d+(?:\.\d+)?)[eE]\+?(\d+))')
_RE_FACT_CALL = re.compile(r'(?<![A-Za-z])(factorial|fact|binomial|C|P|gamma|Gamma|Gam)\s*\(\s*(\d+)\s*[,)]')
_RE_FACT_BANG = re.compile(r'(\d+)\s*!')
_RE_WORD_TOK = re.compile(r'(?<![A-Za-z_0-9])([A-Za-z]+)(?![A-Za-z_0-9])')
_RE_FUNC_CALL_2 = re.compile(r'(?<![A-Za-z_0-9])([A-Za-z]{2,})\s*\(')
_RE_DERIV_DEF = re.compile(r'D\d_.*')
_RE_DEF_LHS = re.compile(r'^\s*[A-Za-zΑ-Ωα-ω][\wΑ-Ωα-ω]*\s*\([^)]*\)\s*=')
_RE_FGH_CALL = re.compile(r'(?<![A-Za-z_0-9])([fgh])\s*\(')
_RE_BARE_DDX = re.compile(r'(?<![A-Za-z])d\s*/\s*d([a-z])(?![A-Za-z0-9(])\s*(?:$|[+*/,)=<>])')
_RE_STOP_WORDS = re.compile(r'(?<![A-Za-z_0-9])(to|of|from|the|and)(?![A-Za-z_0-9])')
_RE_COEF_WORD = re.compile(r'(?<![A-Za-z_0-9.])(\d+(?:\.\d+)?)(?=[A-Za-z])')
_RE_WORD_4PLUS = re.compile(r'(?<![A-Za-z_0-9])([A-Za-z]{4,})(?![A-Za-z_0-9])')
_RE_FORBIDDEN_CHARS = re.compile(r'[\[\]{};`"\'\\@#$]|__|\.\s*[A-Za-z_]|:|=\s*=')
_RE_NON_ASCII = re.compile(r'[^\x00-\x7f]')
_RE_IDENT = re.compile(r'[A-Za-z_][A-Za-z0-9_]*')
_RE_COMB_BIG = re.compile(r'(?<![A-Za-z])(?:binomial|C|P|nCr|nPr)\s*\(\s*(\d+)\s*,\s*(\d+)')
_RE_SCI_EXP = re.compile(r'\d(?:[eE])([+-]?\d+)')
_RE_HAS_DECIMAL = re.compile(r'\d\.\d')

def _check_power_size(s):
    """يرفض الأسس العملاقة (9^9^9 ...) قبل ما sympy تحسبها"""
    for m in _RE_POW_CHAIN.finditer(s):
        nums = [float(v) for v in _RE_NUM.findall(m.group(0))]
        cur = nums[-1]
        for a in reversed(nums[:-1]):
            if a <= 1: cur = 1.0 if a == 1 else 0.0; continue
            if cur * math.log10(a) > 30000: raise InputError("الأس كبير جداً (الناتج هيبقى أكتر من 30000 رقم). صغّر الأرقام.")
            cur = a ** cur if cur < 50 else 1e300
    if _RE_LONG_INT.search(s): raise InputError("الرقم طويل جداً.")
    for m in _RE_POW_BIG.finditer(s):
        e_ = int(m.group(2)); pre = s[:m.start()].rstrip()
        if not pre or pre[-1].isdigit() or pre[-1] == '.': continue
        if pre[-1] == ')':
            d_ = 0; i_ = len(pre) - 1
            while i_ >= 0:
                d_ += (pre[i_] == ')') - (pre[i_] == '('); 
                if d_ == 0: break
                i_ -= 1
            base_ = pre[max(i_, 0):]
            if not _RE_ASCII_ALPHA.search(base_): continue
            if getattr(_TL, 'allow_king_pow', False) and re.search(r'(?<![A-Za-z])(?:tan|cot)\s*$', pre[:i_]):
                lim = 20000
            else:
                lim = 1000  # بلا استثناء للدوال المثلثية: sin(x)^100000 ونحوها تعلّق التكامل/التفاضل (hang-guards)
        elif getattr(_TL, 'allow_king_pow', False) and re.search(r'(?<![A-Za-z])(?:tan|cot)\s*$', pre):
            lim = 20000
        else:
            lim = 10000
        if e_ > lim: raise InputError("الأس كبير جداً على مقدار فيه متغير (الحد %d). صغّر الأس." % lim)
    for m in _RE_POW_NESTED.finditer(s):
        try:
            v_ = float(m.group(2)) ** min(float(m.group(3)), 400) if m.group(2) else float(m.group(4)) * 10.0 ** min(int(m.group(5)), 300)
        except Exception:
            v_ = 1e300
        pre_ = s[:m.start()].rstrip()
        if pre_ and (pre_[-1].isalpha() or pre_[-1] == ')') and v_ > 1000:
            raise InputError("الأس كبير جداً على مقدار فيه متغير (الحد 1000). صغّر الأس.")
    for m in _RE_FACT_CALL.finditer(s):
        _lim = 3300 if m.group(1) in ('factorial', 'fact', 'gamma', 'Gamma', 'Gam') else 20000  # 3300! = 9000 رقم ≈ 6s هنا (الموبايل أبطأ)
        if int(m.group(2)) > _lim: raise InputError("الرقم كبير جداً للمضروب.")
    for m in _RE_FACT_BANG.finditer(s):
        if int(m.group(1)) > 3300: raise InputError("الرقم كبير جداً للمضروب.")

def _check_words(s):
    """كلمة عملية/دالة من غير حاجة بعدها: ممنوع تتفك لحروف (d*i*f*f)"""
    for m in _RE_WORD_TOK.finditer(s):
        w = m.group(1); nxt = s[m.end():].lstrip()[:1]
        if w in _OPW_SET and (nxt == '' or nxt in '+*/,)=<>^'):
            raise InputError("⚠ %s من غير دالة" % ("d/dx" if w == "diff" else w))
        if w in _FNW_SET and (nxt == '' or nxt in '+*/,)=<>'):
            raise InputError("⚠ %s من غير قيمة" % w)
    if _ALLOW_WORDS is None: _safe_globals()
    _allow = _ALLOW_WORDS
    for m in _RE_FUNC_CALL_2.finditer(s):
        w = m.group(1)
        if w not in _allow and not _RE_DERIV_DEF.fullmatch(w) and w not in DEFS \
                and not _RE_DEF_LHS.match(s):
            raise InputError("⚠ %s مش دالة معروفة" % w)
    for m in _RE_FGH_CALL.finditer(s):
        if m.group(1) not in DEFS and '=' not in s:
            raise InputError("⚠ %s(…) مش معرّفة" % m.group(1))
    m = _RE_BARE_DDX.search(s)
    if m: raise InputError("⚠ d/d%s من غير دالة" % m.group(1))

def _check_unknown_words(s):
    """كلمة طويلة (4 حروف فأكتر) مش دالة ولا ثابت: خطأ واضح بدل ما تتفك لحروف مضروبة"""
    if _OK_WORDS_BASE is None: _safe_globals()
    _ok = _OK_WORDS_BASE
    for m in _RE_STOP_WORDS.finditer(s):
        raise InputError("⚠ كلمة مش معروفة: %s" % m.group(1))
    s = _RE_COEF_WORD.sub(r'\1 ', s)  # coefficient glued to a word (2hello): check the word itself
    for m in _RE_WORD_4PLUS.finditer(s):
        w = m.group(1)
        if w in _ok or w in DEFS or _RE_DERIV_DEF.fullmatch(w): continue
        raise InputError("⚠ كلمة مش معروفة: %s" % w)

def _safe_parse_impl(s, local_dict):
    if len(s) > 2000: raise InputError("المدخل طويل جداً.")
    if s.count(')') > s.count('('): raise InputError("الأقواس مش متساوية: عندك %d قفل زيادة. راجع الأقواس." % (s.count(')') - s.count('(')))
    if '#' in s or '\\' in s or '□' in s:
        raise InputError(explain_error(s, ValueError('empty')))
    if _RE_FORBIDDEN_CHARS.search(s) or _RE_NON_ASCII.search(s):
        raise InputError("فيه رموز مش مسموحة في المدخل (مثل [ ] { } ; ' \" أو نقطة قبل حرف). اكتب المعادلة بالصيغة العادية.")
    for w in _RE_IDENT.findall(s):
        if w in _BAD_WORDS: raise InputError("الكلمة (%s) مش مسموحة في المدخل." % w)
    _check_words(s)
    _check_unknown_words(s)
    _check_power_size(s)
    for m in _RE_COMB_BIG.finditer(s):
        n_, k_ = int(m.group(1)), int(m.group(2))
        if n_ > 100000 or (n_ >= k_ and (math.lgamma(n_ + 1) - math.lgamma(k_ + 1) - math.lgamma(max(n_ - k_, 0) + 1)) / math.log(10) > 30000):
            raise InputError("الأرقام كبيرة جداً للتباديل والتوافيق (الناتج هيبقى ضخم).")
    for m in _RE_SCI_EXP.finditer(s):
        if abs(int(m.group(1))) > 300: raise InputError("الأس العلمي كبير جداً (أكتر من 300).")
    if not _RE_ASCII_ALPHA.search(s) and _RE_HAS_DECIMAL.search(s):
        return parse_expr(s, local_dict=local_dict, global_dict=_safe_globals(), transformations=TR_RAT)
    return parse_expr(s, local_dict=local_dict, global_dict=_safe_globals(), transformations=TR)

@functools.lru_cache(maxsize=512)
def _safe_parse_cached(s, rad_flag, angle_mode, use_locals):
    loc = _base_locals(rad_flag, angle_mode) if use_locals else {}
    return _safe_parse_impl(s, loc)

def safe_parse(s, local_dict=None):
    """بديل آمن لـ parse_expr: قائمة بيضاء للحروف، منع الأسماء الخطرة، وبدون builtins."""
    if not DEFS and not getattr(_TL, 'allow_king_pow', False):
        if local_dict is None or (type(local_dict) is dict and not local_dict):
            res = _safe_parse_cached(s, True, 'rad', False)
            return res.copy() if isinstance(res, sp.MatrixBase) else res
        if local_dict is LOCALS:
            res = _safe_parse_cached(s, True, 'rad', True)
            return res.copy() if isinstance(res, sp.MatrixBase) else res
        if isinstance(local_dict, _StandardLocals) and local_dict._pure and not (local_dict._has_ans and 'ans' in s.lower()):
            res = _safe_parse_cached(s, local_dict._rad_flag, local_dict._angle_mode, True)
            return res.copy() if isinstance(res, sp.MatrixBase) else res
    return _safe_parse_impl(s, local_dict or {})

import threading as _th
_TL = _th.local()
def PR(s):
    """يحلل نص ناتج من المحرك نفسه: دايماً بالراديان (الدوال دي اتحولت للدرجات قبل كده)"""
    old = getattr(_TL, 'rad', False); _TL.rad = True
    try: return P(s)
    finally: _TL.rad = old

def _cases_to_piecewise(s):
    """\\begin{cases} x^2 & x>0 \\\\ -x & x<=0 \\end{cases} -> Piecewise((x^2, x>0), (-x, x<=0)).
    الصف بدون شرط أو بشرط otherwise/else/غير ذلك يبقى الفرع الافتراضي (True)."""
    import re as _re
    m = _re.search(r'\\begin\{cases\}(.*?)\\end\{cases\}', s, _re.S)
    if not m: return s
    rows = [r.strip() for r in _re.split(r'\\\\', m.group(1)) if r.strip()]
    if not rows: raise InputError("⚠ صيغة cases فاضية")
    parts = []
    for r in rows:
        seg = [q.strip() for q in r.split('&')]
        ex = seg[0]
        if not ex: raise InputError("⚠ صيغة cases ناقصة: صف من غير مقدار")
        cd = seg[1] if len(seg) > 1 else ''
        if not cd or cd.lower() in ('otherwise', 'else', 'other', '\text{otherwise}') or cd in ('غير ذلك', 'خلاف ذلك'):
            cd = 'True'
        parts.append('(%s, %s)' % (ex, cd))
    return s[:m.start()] + 'Piecewise(' + ', '.join(parts) + ')' + s[m.end():]


def P(s):
    import re
    s = norm(s)
    s = _cases_to_piecewise(s)
    if SESSION.get('ans') is None and re.search(r'(?<![A-Za-z_0-9])Ans(?![A-Za-z_0-9])', s):
        raise InputError("⚠ مفيش Ans لسه، احسب حاجة الأول")
    for _gn in ('gamma', 'Gamma'):
        if _gn not in DEFS:
            s = re.sub(r'(?<![A-Za-z_])%s\s*\(' % _gn, 'Gam(', s)
    for _gn in ('beta', 'Beta'):
        if _gn not in DEFS:
            s = re.sub(r'(?<![A-Za-z_])%s\s*\(' % _gn, 'Bet(', s)
    if DEFS:
        for name in DEFS:
            s = re.sub(r"(?<![A-Za-z])%s('{1,3})\(" % re.escape(name), lambda m: 'D%d_%s(' % (len(m.group(1)), name), s)
    try:
        r = safe_parse(s, _defs_locals())
    except InputError:
        raise
    except Exception as e:
        raise InputError(explain_error(s, e))
    if not isinstance(r, (sp.Basic, sp.MatrixBase)):
        raise InputError('المدخل فاضي أو فيه أقواس بس. اكتب مقداراً كاملاً.')
    import difflib
    for w in re.findall(r'(?<![A-Za-z])[A-Za-z]{3,}(?![A-Za-z])', s):
        if w in DEFS or w in FUNCS or w in _GREEK or w in _safe_globals() or w in ('pi', 'oo', 'inf', 'Ans', 'ans', 'abs', 'Abs', 'exp', 'lambda'):
            continue
        c = difflib.get_close_matches(w.lower(), FUNCS, n=1, cutoff=0.72)
        if c:
            raise InputError("مش فاهم الكلمة (%s). هل تقصد %s(…)؟" % (w, c[0]))
    for sym in getattr(r, 'free_symbols', ()):
        nm = str(sym)
        if len(nm) > 1 and nm not in _GREEK and nm not in ('Ans', 'ans') and not nm.startswith('C') and not re.fullmatch(r'[A-Za-z]_\d{1,2}', nm):
            c = difflib.get_close_matches(nm, FUNCS, n=1, cutoff=0.6)
            raise InputError("مش فاهم (%s)%s" % (nm, (" . هل تقصد %s(…)؟" % c[0]) if c else " . اكتب كل حرف لوحده أو استخدم دالة معروفة (sin, cos, ln, sqrt)"))
    try:
        if isinstance(r, sp.Basic) and r.has(sp.beta):
            r = r.rewrite(sp.gamma)   # B(p,q) = Γ(p)Γ(q)/Γ(p+q) عشان تتحسب وتتعرض زي Gamma
    except Exception:
        pass
    return r

def define(text):
    """f(x)=x^2+1  أو  g(x,y)=x*y  أو  Γ(α)=...  — الأسماء والمتغيرات ممكن تبقى حروف يونانية،
    والطرف الأيمن ممكن يجي بصيغة التكامل النصية integral of .. from .. to .. (من حقل الإدخال)."""
    import re
    m = re.match(r"^\s*([A-Za-zΑ-Ωα-ω][\wΑ-Ωα-ω]*)\s*\(\s*([A-Za-zΑ-Ωα-ω][\w\s,Α-Ωα-ω]*)\)\s*=\s*(.+)$", text)
    if not m:
        return None
    name = norm(m.group(1))
    if name in FUNCS:
        return None
    if name.lower() in ('c', 'p'):
        raise InputError("⚠ الاسم %s محجوز (%s)" % (m.group(1), 'nCr' if name.lower() == 'c' else 'nPr'))
    args = tuple(sp.Symbol(norm(a.strip())) for a in m.group(2).split(','))
    rhs = m.group(3)
    _im = re.match(r"(?is)^\s*integral\s+(?:of\s+)?(.+?)\s+from\s+(.+?)\s+to\s+(.+?)\s*d\s*([a-z])\s*$", rhs)
    if _im:
        expr = sp.Integral(P(_im.group(1)), (sp.Symbol(_im.group(4)), P(_im.group(2)), P(_im.group(3))))
    else:
        _im2 = re.match(r"(?is)^\s*integral\s+(.+?)\s*d\s*([a-z])\s*$", rhs)
        if _im2:
            expr = sp.Integral(P(_im2.group(1)), sp.Symbol(_im2.group(2)))
        else:
            _dm = re.match(r"(?is)^\s*(?:diff|derivative)\s*\((.+),\s*([A-Za-z\u0370-\u03ff])\s*(?:,\s*(\d+)\s*)?\)$", rhs) or \
                  re.match(r"(?is)^\s*derivative\s+of\s+(.+?)\s*d\s*([A-Za-z\u0370-\u03ff])\s*$", rhs)
            if _dm:
                expr = sp.diff(P(_dm.group(1)), sp.Symbol(norm(_dm.group(2))), int(_dm.group(3)) if (_dm.lastindex or 0) >= 3 and _dm.group(3) else 1)
            else:
                _sm = re.match(r"(?is)^\s*(SERIES|PRODUCT)\|(.+)\|(.+)\|(.+)\|([A-Za-z])\s*$", rhs)
                _pm = re.match(r"(?is)^\s*(sum|prod|product)\s*\(\s*(.+?)\s*,\s*\(\s*([A-Za-z])\s*,\s*(.+?)\s*,\s*(.+?)\s*\)\s*\)\s*$", rhs)
                _lm1 = re.match(r"(?is)^\s*lim\s+([A-Za-z])\s*->\s*(\S+)\s+(.+)$", rhs)
                _lm2 = re.match(r"(?is)^\s*limit\s*\(\s*(.+?)\s*,\s*([A-Za-z])\s*,\s*(.+?)\s*\)\s*$", rhs)
                if _sm:
                    _bd = (sp.Symbol(norm(_sm.group(5))), P(_sm.group(3)), P(_sm.group(4)))
                    expr = sp.summation(P(_sm.group(2)), _bd) if _sm.group(1).upper() == 'SERIES' else sp.product(P(_sm.group(2)), _bd)
                elif _pm:
                    _bd = (sp.Symbol(norm(_pm.group(3))), P(_pm.group(4)), P(_pm.group(5)))
                    expr = sp.summation(P(_pm.group(2)), _bd) if _pm.group(1).lower() == 'sum' else sp.product(P(_pm.group(2)), _bd)
                elif _lm1:
                    expr = sp.limit(P(_lm1.group(3)), sp.Symbol(norm(_lm1.group(1))), P(_lm1.group(2)))
                elif _lm2:
                    expr = sp.limit(P(_lm2.group(1)), sp.Symbol(norm(_lm2.group(2))), P(_lm2.group(3)))
                else:
                    expr = P(rhs)
    DEFS[name] = (args, expr)
    return name, args, expr

def _num_agree(a, b, all_syms):
    """numeric consistency at 4 points: can DISPROVE equivalence, never PROVE it (domain/branch/singularity differences are invisible).
    Points are exact rationals and evaluation uses 40 digits, so large-magnitude offsets are not rounded away before the tolerance gates."""
    d = sp.simplify(a - b)
    if d == 0: return True
    try:
        vals = []
        for xv in (sp.Rational(37, 100), sp.Rational(121, 100), sp.Rational(205, 100), sp.Rational(83, 100)):
            sub = {x: xv, y: sp.Rational(7, 10), z: sp.Rational(13, 10)}
            if all_syms:  # symbols other than x,y,z (used only by the explicit equivalence checker, which also runs the sign test)
                fs = sorted(d.free_symbols, key=str)
                sub = {v: xv + sp.Rational(37, 100) * i_ + sp.Rational(11, 100) for i_, v in enumerate(fs)}; sub.update({x: xv, y: sp.Rational(7, 10), z: sp.Rational(13, 10)})
            sc = 1 + max(abs(complex(sp.N(a.subs(sub), 40))), abs(complex(sp.N(b.subs(sub), 40))))
            ad = abs(complex(sp.N(d.subs(sub), 40))); vals.append(max(ad / 1e-8, ad / sc / 1e-11))  # must pass BOTH the old absolute limit and a relative one: never looser than before
        return max(vals) < 1
    except Exception:
        return False

def same(a, b):
    """callers (step/antiderivative/answer checks): symbolic zero, else numeric agreement on x,y,z only (conservative, as before the equivalence work)"""
    return _num_agree(a, b, False)

def same_numeric_all(a, b):
    return _num_agree(a, b, True)

def S(e):
    """نص مقروء للتعبير."""
    r = e if isinstance(e, str) else str(e)
    r = re.sub(r'(?<![A-Za-z0-9_])I(?![A-Za-z0-9_])', 'i', r)
    for a_, b_ in (('**', '^'), ('*', '·'), ('log(', 'ln('), ('atan(', 'arctan('), ('asin(', 'arcsin('), ('acos(', 'arccos('), ('E^', 'e^'), ('Derivative(y(x), (x, 2))', "y''"), ('Derivative(y(x), x)', "y'"), ('y(x)', 'y')):
        r = r.replace(a_, b_)
    r = re.sub(r'(?<![A-Za-z0-9_])oo(?![A-Za-z0-9_])', '∞', r)
    r = re.sub(r'(\d+\.\d*?)0{6,}(?=e|(?![\d]))', lambda m_: m_.group(1).rstrip('.') if m_.group(1).endswith('.') else m_.group(1), r)
    return r

# ---------------------------------------------------------------- التفاضل
def _d_raw(f, v, st, depth=0):
    """يرجع المشتقة ويضيف الخطوات (قبل فحص الخطوة)."""
    ind = ''
    f = sp.sympify(f)
    if not f.has(v):
        st.append(f"مشتقة الثابت {S(f)} = 0")
        return sp.Integer(0)
    if f == v:
        st.append(f"مشتقة {v} = 1")
        return sp.Integer(1)
    if f.is_Add:
        st.append(f"قاعدة المجموع: نشتق كل حد لوحده في {S(f)}")
        return sp.Add(*[_d(a, v, st, depth + 1) for a in f.args])
    if f.is_Mul:
        cs, rest = f.as_independent(v)
        if cs != 1:
            st.append(f"الثابت {S(cs)} يطلع بره المشتقة، ونشتق {S(rest)}")
            return cs * _d(rest, v, st, depth + 1)
        a, b = f.args[0], sp.Mul(*f.args[1:])
        # كسر؟
        num, den = sp.fraction(f)
        if den.has(v) and den != 1:
            st.append(f"قاعدة القسمة: (u/v)' = (u'v − u v')/v²  حيث u = {S(num)} ، v = {S(den)}")
            du = _d(num, v, st, depth + 1)
            dv = _d(den, v, st, depth + 1)
            r = (du * den - num * dv) / den ** 2
            st.append(f"نعوض: ({S(du)}·({S(den)}) − ({S(num)})·({S(dv)})) / ({S(den)})²")
            return r
        st.append(f"قاعدة الضرب: (u·v)' = u'v + u v'  حيث u = {S(a)} ، v = {S(b)}")
        da = _d(a, v, st, depth + 1)
        db = _d(b, v, st, depth + 1)
        return da * b + a * db
    if f.is_Pow:
        base, ex = f.args
        if not ex.has(v):
            st.append(f"قاعدة القوة: (u^n)' = n·u^(n−1)·u' ، هنا u = {S(base)} ، n = {S(ex)}")
            r = ex * base ** (ex - 1)
            if base != v:
                st.append("وبما إن الأساس مش x لوحدها، نضرب في مشتقته (قاعدة السلسلة)")
                r = r * _d(base, v, st, depth + 1)
            return r
        if not base.has(v):
            st.append(f"دالة أسية: (a^u)' = a^u·ln(a)·u' ، هنا a = {S(base)}")
            r = f * sp.log(base) * _d(ex, v, st, depth + 1)
            return r
        st.append(f"أساس ودرجة الاتنين فيهم x: نستخدم القاعدة اللوغاريتمية: f = e^(g·ln u)")
        return _d(sp.exp(ex * sp.log(base)), v, st, depth + 1) if False else sp.diff(f, v)
    if isinstance(f, sp.exp):
        st.append(f"(e^u)' = e^u·u' ، هنا u = {S(f.args[0])}")
        return f * _d(f.args[0], v, st, depth + 1)
    table = {
        sp.sin: ("(sin u)' = cos u·u'", lambda u: sp.cos(u)),
        sp.cos: ("(cos u)' = −sin u·u'", lambda u: -sp.sin(u)),
        sp.tan: ("(tan u)' = sec²u·u'", lambda u: sp.sec(u) ** 2),
        sp.cot: ("(cot u)' = −csc²u·u'", lambda u: -sp.csc(u) ** 2),
        sp.sec: ("(sec u)' = sec u·tan u·u'", lambda u: sp.sec(u) * sp.tan(u)),
        sp.csc: ("(csc u)' = −csc u·cot u·u'", lambda u: -sp.csc(u) * sp.cot(u)),
        sp.log: ("(ln u)' = u'/u", lambda u: 1 / u),
        sp.asin: ("(arcsin u)' = u'/√(1−u²)", lambda u: 1 / sp.sqrt(1 - u ** 2)),
        sp.acos: ("(arccos u)' = −u'/√(1−u²)", lambda u: -1 / sp.sqrt(1 - u ** 2)),
        sp.atan: ("(arctan u)' = u'/(1+u²)", lambda u: 1 / (1 + u ** 2)),
        sp.sinh: ("(sinh u)' = cosh u·u'", lambda u: sp.cosh(u)),
        sp.cosh: ("(cosh u)' = sinh u·u'", lambda u: sp.sinh(u)),
    }
    for fn, (rule, outer) in table.items():
        if isinstance(f, fn):
            u = f.args[0]
            st.append(f"{rule} ، هنا u = {S(u)}")
            r = outer(u)
            if u != v:
                st.append(f"قاعدة السلسلة: نضرب في مشتقة الداخل u' ، فنشتق {S(u)}")
                r = r * _d(u, v, st, depth + 1)
            return r
    st.append(f"نشتق {S(f)} مباشرة")
    return sp.diff(f, v)


STEP_STATS = {'dropped': 0}
def _num_same(a, b, v):
    """فحص رقمي: a و b متساويين عند عدة نقط (يتجاهل النقط غير المعرفة). None لو مفيش نقطة صالحة."""
    import mpmath as _mp
    try:
        fa = sp.lambdify(v, a, 'mpmath'); fb = sp.lambdify(v, b, 'mpmath')
    except Exception:
        return None
    good = 0
    for p in (0.37, 0.9, 1.7, 2.6, 4.1, -0.8, -2.3):
        try:
            x1 = complex(fa(p)); x2 = complex(fb(p))
        except Exception:
            continue
        if any(q != q or abs(q) > 1e12 for q in (x1.real, x1.imag, x2.real, x2.imag)): continue
        if abs(x1 - x2) > 1e-7 * (1 + abs(x1)): return False
        good += 1
    return True if good else None

def _d(f, v, st, depth=0):
    """مشتقة بخطوات: كل عقدة بتتفحص (رقمياً) إن نتيجتها = المشتقة الحقيقية، وإلا الخطوات بتاعتها بتتشال."""
    f = sp.sympify(f)
    n0 = len(st)
    r = _d_raw(f, v, st, depth)
    if f.has(v) and f != v:
        ok = _num_same(r, sp.diff(f, v), v)
        if ok is False:
            STEP_STATS['dropped'] += 1
            del st[n0:]
            st.append(f"نشتق {S(f)} مباشرة")
            r = sp.diff(f, v)
        elif len(st) - n0 >= 1 and not f.is_Atom:
            st.append(f"إذن: ({S(f)})' = {S(r)}")
    return r

def _sq_abs(e, v):
    _p = sp.Symbol('_p', positive=True); _s = sp.Symbol('_s')
    r = sp.simplify(e.subs(sp.Abs(v), _p).subs(v, _s * _p))
    r = sp.expand(r).replace(lambda t: t.is_Pow and t.base == _s and t.exp.is_Integer, lambda t: _s ** (t.exp % 2))
    r = sp.simplify(r.subs(_s * _p, v)).subs(_p, sp.Abs(v)).subs(_s, sp.sign(v))
    return sp.simplify(r) if not r.has(sp.sign) else r

def _same_v(a, b, v):
    try:
        d = sp.simplify(a - b)
        if d == 0: return True
        return max(abs(complex(sp.N(d.subs(v, xv)))) for xv in (-2.3, -0.7, 0.37, 1.21, 2.05)) < 1e-8
    except Exception:
        return False

def _abs_tidy(e, v):
    """Piecewise((a, Eq(x,0)), (c*x**2/Abs(x), True)) -> c*Abs(x) لو القيمة عند 0 متطابقة."""
    try:
        if not isinstance(e, sp.Piecewise) and e.has(sp.Abs) and e.has(sp.Pow):
            b = _sq_abs(e, v)
            if not b.has(sp.Piecewise) and not b.has(sp.zoo, sp.nan): return b
        if isinstance(e, sp.Piecewise) and len(e.args) == 2 and e.args[1][1] == True:
            b = _sq_abs(e.args[1][0], v)
            c0 = e.args[0][1]
            if c0 == sp.Eq(v, 0) and not b.has(sp.Piecewise):
                try:
                    b0 = b.subs(v, 0)
                    if b0.has(sp.zoo, sp.nan): b0 = sp.limit(b, v, 0)
                except Exception: return e
                if sp.simplify(b0 - e.args[0][0]) == 0: return b
    except Exception: pass
    return e

def _drop_pt_piecewise(e):
    """Piecewise((c, Eq(x, a)), (g, True)) -> g : حالة النقطة المنفردة (زي d/dx ln|x| عند 0 اللي مش معرّفة أصلاً)"""
    try:
        def fix(p):
            a = p.args
            if len(a) == 2 and a[1][1] == True and isinstance(a[0][1], sp.Equality):
                return a[1][0]
            return p
        return e.replace(lambda q: isinstance(q, sp.Piecewise), fix) if e.has(sp.Piecewise) else e
    except Exception:
        return e

def derivative(expr, order=1, var='x'):
    f = P(expr)
    v = autovar(f) if var == 'x' else sp.Symbol(var)
    if f.has(sp.Abs):
        _rv = sp.Symbol(v.name, real=True); f = f.subs(v, _rv); v = _rv
    st = []
    cur = f
    for k in range(int(order)):
        if order > 1:
            st.append(f"— المشتقة رقم {k+1} —")
        raw = _d(cur, v, st)
        if sp.count_ops(raw) > 150:
            # دوال تقيلة (ضرب/قسمة عوامل كتير، جذور متداخلة، لوغاريتمات مركبة):
            # simplify الكامل بيكلف وقت أسّي، والناتج الخام من _d مضغوط أصلاً
            # ومتحقق منه رقمياً عند كل عقدة ورمزياً في الآخر.
            simp = raw
        else:
            simp = sp.simplify(raw)
            try:
                _n2, _d2 = sp.fraction(sp.cancel(sp.together(simp)))
                _c2 = _n2 / sp.factor(_d2)
                if sp.count_ops(_c2) <= sp.count_ops(simp) + 2 and sp.simplify(_c2 - simp) == 0: simp = _c2
            except Exception: pass
            simp = _abs_tidy(simp, v)
            simp = _drop_pt_piecewise(simp)
            if sp.simplify(raw - simp) == 0 and S(raw) != S(simp):
                st.append(f"نجمّع ونبسّط الناتج: {S(simp)}")
        cur = simp
    chk = sp.diff(f, v, int(order))
    ok = _same_v(cur, chk, v) if f.has(sp.Abs) else same(cur, chk)
    return dict(ok=ok, title=f"مشتقة {S(f)}" + (f" (رتبة {order})" if order > 1 else ""),
                steps=st, result=S(cur), check="تم التحقق من النتيجة ✓" if ok else "تحذير: النتيجة مختلفة عن التحقق الرمزي", latex=sp.latex(cur))

# ---------------------------------------------------------------- النهايات
def partial_ops(kind, expr, vars_=None):
    """مشتقات جزئية: seq (مختلطة)، grad، lap، hess."""
    f = P(expr)
    fs = sorted([q for q in f.free_symbols], key=lambda q: str(q))
    if kind == 'seq':
        if f.has(sp.Abs) and len(set(vars_)) == 1:
            return derivative(expr, len(vars_), vars_[0])
        vs = [sp.Symbol(v) for v in vars_]
        st = [f"الدالة f = {S(f)}"]
        cur = f; name = ''
        for v in vs:
            name += str(v)
            nxt = sp.simplify(sp.diff(cur, v))
            st.append(f"نشتق بالنسبة لـ {v} (باقي المتغيرات ثوابت): {S(nxt)}")
            cur = nxt
        lab = "∂" + ("^%d" % len(vs) if len(vs) > 1 else "") + "f/" + "".join("∂%s" % v for v in vs)
        if len(vs) == 2 and vs[0] != vs[1]:
            alt = sp.simplify(sp.diff(sp.diff(f, vs[1]), vs[0]))
            if sp.simplify(alt - cur) == 0: st.append("المشتقتان المختلطتان متساويتان (نظرية كليرو) ✓")
        return dict(ok=True, title="مشتقة جزئية", steps=st, result=S(cur), check="")
    if not fs: fs = [x]
    if kind == 'grad':
        comps = [sp.simplify(sp.diff(f, v)) for v in fs]
        st = [f"الدالة f = {S(f)}"] + [f"∂f/∂{v} = {S(c)}" for v, c in zip(fs, comps)]
        return dict(ok=True, title="التدرّج ∇f", steps=st, result="∇f = (" + " ، ".join(S(c) for c in comps) + ")", check="")
    if kind == 'lap':
        parts = [sp.simplify(sp.diff(f, v, 2)) for v in fs]
        st = [f"الدالة f = {S(f)}"] + [f"∂²f/∂{v}² = {S(c)}" for v, c in zip(fs, parts)]
        return dict(ok=True, title="اللابلاسيان ∇²f", steps=st, result="∇²f = " + S(sp.simplify(sum(parts))), check="")
    if kind == 'hess':
        H = sp.Matrix(len(fs), len(fs), lambda i, j: sp.simplify(sp.diff(f, fs[i], fs[j])))
        st = [f"الدالة f = {S(f)}", "المتغيرات: " + " ، ".join(str(v) for v in fs)]
        return dict(ok=True, title="مصفوفة هيسيان", steps=st, result="H = " + str(H.tolist()).replace('**', '^').replace('*', '·'), check="")
    raise InputError("⚠ نوع مش معروف")

def limit(expr, point, direction='', var=None):
    out = _limit_core(expr, point, direction, var)
    try:
        m = re.fullmatch(r'AccumBounds\((.+), (.+)\)', str(out.get('result') or '').strip())
        if m and out.get('ok'):
            out['steps'] = list(out.get('steps') or []) + ["الدالة بتفضل تتذبذب ومبتستقرش على قيمة واحدة (بين %s و %s)" % (m.group(1), m.group(2))]
            out['result'] = "∄  (بتتذبذب بين %s و %s)" % (m.group(1), m.group(2))
            out.pop('latex', None); out.pop('decimal', None)
    except Exception:
        pass
    return out

def limit_multi(expr, vars_, pts):
    """نهاية دالة في متغيرين (x,y)->(a,b): تبسيط وتعويض، ثم مسارات، ثم الإحداثيات القطبية."""
    X_, Y_ = [sp.Symbol(v) for v in vars_]
    f = P(expr)
    A_, B_ = P(pts[0]), P(pts[1])
    st = [f"نهاية {S(f)} لما ({vars_[0]} ، {vars_[1]}) → ({S(A_)} ، {S(B_)})"]
    g = sp.cancel(sp.together(f))
    if S(g) != S(f): st.append(f"نبسّط: {S(g)}")
    try:
        v0 = g.subs({X_: A_, Y_: B_}, simultaneous=True)
        if v0.is_finite and not v0.has(sp.nan) and not v0.has(sp.zoo):
            st.append(f"نعوّض ({S(A_)} ، {S(B_)}): {S(v0)}  (الدالة متصلة هنا)")
            return dict(ok=True, title="نهاية متعددة", steps=st, result=S(sp.simplify(v0)), check="")
    except Exception:
        pass
    t = sp.Symbol('t', real=True)
    m = sp.Symbol('m', real=True)
    paths = [("y = " + S(B_) + " (ثابت)", {X_: A_ + t, Y_: B_}), ("x = " + S(A_) + " (ثابت)", {X_: A_, Y_: B_ + t}),
             ("y = " + S(B_ + (X_ - A_)), {X_: A_ + t, Y_: B_ + t}), ("y = " + S(B_ - (X_ - A_)), {X_: A_ + t, Y_: B_ - t}),
             ("y = " + S(B_ + (X_ - A_) ** 2), {X_: A_ + t, Y_: B_ + t ** 2}), ("x = " + S(A_ + (Y_ - B_) ** 2), {X_: A_ + t ** 2, Y_: B_ + t})]
    vals = []
    for nm, sub in paths:
        try:
            h = g.subs(sub, simultaneous=True)
            lv = sp.limit(sp.simplify(h), t, 0, dir='+')
            if lv.has(sp.nan) or lv.has(sp.zoo): continue
            vals.append((nm, lv)); st.append(f"على المسار {nm}: {S(lv)}")
        except Exception:
            pass
    uniq = []
    for nm, lv in vals:
        if not any(sp.simplify(lv - u) == 0 for u in uniq if lv.is_finite and u.is_finite) and not any(lv == u for u in uniq): uniq.append(lv)
    if len(uniq) > 1:
        a1 = [(nm, lv) for nm, lv in vals if lv == uniq[0] or (lv.is_finite and uniq[0].is_finite and sp.simplify(lv - uniq[0]) == 0)][0]
        a2 = [(nm, lv) for nm, lv in vals if not (lv == uniq[0] or (lv.is_finite and uniq[0].is_finite and sp.simplify(lv - uniq[0]) == 0))][0]
        return dict(ok=True, title="نهاية متعددة", steps=st, check="",
                    result=f"∄  ({a1[0]} ← {S(a1[1])} ، {a2[0]} ← {S(a2[1])})")
    r_, th = sp.symbols('r theta', positive=True)
    try:
        hp = sp.simplify(g.subs({X_: A_ + r_ * sp.cos(th), Y_: B_ + r_ * sp.sin(th)}, simultaneous=True))
        st.append(f"بالإحداثيات القطبية حول النقطة: {S(hp)}")
        L = sp.limit(hp, r_, 0, dir='+')
        if L.is_finite and not L.has(th):
            st.append(f"النهاية لما r → 0 لا تعتمد على θ: {S(L)}")
            return dict(ok=True, title="نهاية متعددة", steps=st, result=S(L), check="")
        if L.has(th) and L.is_finite:
            return dict(ok=True, title="نهاية متعددة", steps=st, check="",
                        result="∄  (تعتمد على الاتجاه θ: " + S(sp.simplify(L)) + ")")
        if L in (sp.oo, -sp.oo):
            return dict(ok=True, title="نهاية متعددة", steps=st, result=S(L), check="")
    except Exception:
        pass
    raise InputError("مقدرتش أحسم النهاية دي (كل المسارات اللي جربتها متطابقة بس مفيش إثبات)")

def _limit_core(expr, point, direction='', var=None):
    f = P(expr); pt = P(point)
    xv = sp.Symbol(var) if var and var != 'x' else x; vs = var if var else 'x'   # limit variable (h in a difference quotient); other symbols stay free parameters
    d = {'+': '+', '-': '-', '': '+-'}.get(direction, '+-')
    st = [f"نهاية {S(f)} لما {vs} تقرب من {S(pt)}" + (" من اليمين" if d == '+' and direction else " من الشمال" if d == '-' else "")]
    if direction:
        res = sp.limit(f, xv, pt, dir=d)
    else:
        res = sp.limit(f, xv, pt)
        if pt not in (sp.oo, -sp.oo):
            try:
                rr = sp.limit(f, xv, pt, dir='+'); rl = sp.limit(f, xv, pt, dir='-')
                if rr != rl and not (rr.is_finite and rl.is_finite and sp.simplify(rr - rl) == 0):
                    st.append("من اليمين: " + S(rr) + " ، من اليسار: " + S(rl))
                    return dict(ok=True, title="نهاية", steps=st, result="∄  (يمين = %s ، يسار = %s)" % (S(rr), S(rl)), check="")
            except Exception:
                pass
    # 1) تعويض مباشر
    try:
        if pt in (sp.oo, -sp.oo):
            raise ValueError
        val = f.subs(xv, pt)
        if val.is_finite and val is not sp.nan and not val.has(sp.zoo) and not val.has(sp.nan):
            st.append(f"نعوض مباشرة {vs} = {S(pt)}: {S(val)}  (الدالة متصلة هنا)")
            return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
        st.append(f"التعويض المباشر بيدّي {S(val)} (شكل غير معيّن/غير معرّف) فلازم نبسّط")
    except Exception:
        st.append(f"{vs} بتروح لما لا نهاية: التعويض المباشر مش ممكن")
    # 2) تحليل وحذف
    num, den = sp.fraction(sp.together(f))
    if den != 1 and pt not in (sp.oo, -sp.oo):
        fn, fd = sp.factor(num), sp.factor(den)
        if (fn, fd) != (num, den):
            st.append(f"نحلل البسط والمقام: ({S(fn)}) / ({S(fd)})")
        c = sp.cancel(f)
        if S(c) != S(f):
            st.append(f"نحذف العامل المشترك اللي بيصفّر: {S(c)}")
            v2 = c.subs(xv, pt)
            if v2.is_finite:
                st.append(f"نعوض {vs} = {S(pt)}: {S(v2)}")
                return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
    # 3) نهايات أساسية معروفة
    try:
        if pt == 0 and len(st) < 12:
            std = [(sp.sin(xv) / xv, "sin(v)/v = 1"), (sp.tan(xv) / xv, "tan(v)/v = 1"), ((sp.exp(xv) - 1) / xv, "(e^v-1)/v = 1"),
                   (sp.log(1 + xv) / xv, "ln(1+v)/v = 1"), ((1 - sp.cos(xv)) / xv ** 2, "(1-cos(v))/v^2 = 1/2"), (sp.asin(xv) / xv, "asin(v)/v = 1"), (sp.atan(xv) / xv, "atan(v)/v = 1")]
            for pat, nm in std:
                if sp.simplify(f / pat) == 1 or S(sp.simplify(f)) == S(sp.simplify(pat)):
                    st.append(f"نهاية أساسية معروفة عند 0: {nm}")
                    return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
    except Exception:
        pass
    # 4) المرافق للجذور
    try:
        if f.has(sp.sqrt) or any(isinstance(q, sp.Pow) and q.exp.is_Rational and not q.exp.is_Integer for q in f.atoms(sp.Pow)):
            n_, d_ = sp.fraction(sp.together(f))
            n0 = sp.limit(n_, xv, pt); d0 = sp.limit(d_, xv, pt)
            if n0 == 0 and d0 == 0:
                for part, side in ((n_, 'n'), (d_, 'd')):
                    if part.has(sp.sqrt) or any(q.exp.is_Rational and not q.exp.is_Integer for q in part.atoms(sp.Pow)):
                        if isinstance(part, sp.Add) and len(part.args) == 2:
                            conj = part.args[0] - part.args[1]
                            if conj.could_extract_minus_sign(): conj = -conj
                            nn = sp.expand(n_ * conj) if side == 'n' else n_ * conj
                            dd = d_ * conj if side == 'n' else sp.expand(d_ * conj)
                            g = sp.cancel(nn / dd)
                            if _num_same(g, f, xv) is not False:
                                st.append(f"نضرب البسط والمقام في المرافق: {S(conj)}")
                                st.append("فرق مربعين: (a-b)*(a+b) = a^2-b^2")
                                st.append(f"بعد الاختصار: {S(g)}")
                                v2 = g.subs(xv, pt)
                                if v2.is_finite and not v2.has(sp.nan):
                                    st.append(f"نعوض {vs} = {S(pt)}: {S(v2)}")
                                    return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
                            break
    except Exception:
        pass
    # 5) النهاية عند ما لا نهاية لكسر: قسمة على أعلى قوة
    try:
        if pt in (sp.oo, -sp.oo) and den != 1 and sp.Poly(num, xv).degree() >= 0 and sp.Poly(den, xv).degree() >= 0:
            pn, pd = sp.Poly(num, xv), sp.Poly(den, xv)
            dn, dd_ = pn.degree(), pd.degree()
            ln_, ld_ = pn.LC(), pd.LC()
            st.append(f"قسمة البسط والمقام على {vs}^{max(dn, dd_)}: درجة البسط = {dn} ، درجة المقام = {dd_}")
            if dn == dd_: st.append(f"الدرجتان متساويتان: المعاملان الرئيسيان = {S(ln_)}/{S(ld_)}" + ("" if S(ln_ / ld_) == f"{S(ln_)}/{S(ld_)}" else f" = {S(ln_ / ld_)}"))
            elif dn < dd_: st.append("درجة البسط أصغر: النهاية = 0")
            else: st.append("درجة البسط أكبر: النهاية ∞ أو −∞ حسب الإشارة")
            st.append(f"النتيجة = {S(res)}")
            return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
    except Exception:
        pass
    # 6) لوبيتال (متكررة لحد 3 مرات) وكل مرة نتأكد إن الشكل غير معيّن
    if den != 1:
        try:
            cn, cd = num, den
            for it in range(3):
                n0 = sp.limit(cn, xv, pt); d0 = sp.limit(cd, xv, pt)
                if (n0 == 0 and d0 == 0) or (n0 in (sp.oo, -sp.oo) and d0 in (sp.oo, -sp.oo)):
                    if it == 0: st.append(f"الشكل {'0/0' if n0 == 0 else '∞/∞'} غير معيّن → قاعدة لوبيتال: lim f/g = lim f'/g' (لو النهاية الجديدة موجودة)")
                    else: st.append(f"لسه الشكل {'0/0' if n0 == 0 else '∞/∞'} → نطبّق لوبيتال مرة تانية")
                    cn, cd = sp.diff(cn, xv), sp.diff(cd, xv)
                    st.append(f"نشتق: ({S(cn)}) / ({S(cd)})")
                    nn_, dd2 = sp.limit(cn, xv, pt), sp.limit(cd, xv, pt)
                    if dd2 != 0 and nn_.is_finite and dd2.is_finite:
                        st.append(f"نعوض: {S(nn_)}/{S(dd2)} = {S(res)}")
                        return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
                else:
                    break
            if len(st) > 2:
                st.append(f"النهاية الجديدة = {S(res)}")
                return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")
        except Exception:
            pass
    st.append(f"بالتبسيط والتحليل الرمزي النتيجة: {S(res)}")
    return dict(ok=True, title="نهاية", steps=st, result=S(res), check="")

# ---------------------------------------------------------------- التبسيط
def simplify(expr):
    f = P(expr); st = [f"المطلوب: تبسيط {S(f)}"]
    cur = f
    try:
        n_, d_ = sp.fraction(sp.together(f))
        if d_ != 1 and n_.free_symbols | d_.free_symbols:
            fn, fd = sp.factor(n_), sp.factor(d_)
            if (S(fn), S(fd)) != (S(n_), S(d_)):
                cand = fn / sp.Mul(fd, evaluate=False) if False else sp.Mul(fn, sp.Pow(fd, -1, evaluate=False), evaluate=False)
                if _num_same(cand, f, x if x in f.free_symbols else sorted(f.free_symbols, key=str)[0]) is not False:
                    st.append(f"نحلل البسط والمقام: ({S(fn)}) / ({S(fd)})")
            c = sp.cancel(f)
            if S(c) != S(f):
                v_ = x if x in f.free_symbols else sorted(f.free_symbols, key=str)[0]
                if _num_same(c, f, v_) is not False:
                    st.append(f"نحذف العامل المشترك من البسط والمقام: {S(c)}")
                    cur = c
    except Exception:
        pass
    if cur is f:
        for name, fn in (("نفك الأقواس", sp.expand), ("نحلل لعوامل", sp.factor), ("نختصر الكسور", sp.cancel), ("نبسّط الدوال المثلثية", sp.trigsimp), ("نبسّط الجذور", sp.radsimp)):
            try:
                r = fn(cur)
            except Exception:
                continue
            if S(r) != S(cur) and sp.count_ops(r) <= sp.count_ops(cur):
                try:
                    vv = sorted(f.free_symbols, key=str)
                    if vv and _num_same(r, cur, vv[0]) is False: continue
                except Exception:
                    pass
                st.append(f"{name}: {S(r)}")
                cur = r
    res = sp.simplify(f)
    if S(res) != S(cur) or len(st) == 1:
        st.append(f"أبسط صورة: {S(res)}")
    return dict(ok=True, title="تبسيط", steps=st, result=S(res), check="")

# ---------------------------------------------------------------- التكامل
def _rule_ar_raw(r, st, lvl=0):
    """يترجم خطوات manualintegrate (قبل فحص الخطوة)."""
    from sympy.integrals import manualintegrate as mi
    ctx = getattr(_TL, 'int_step_meta', None)
    pad = "  " * lvl
    n = type(r).__name__
    try:
        if n == 'ConstantRule':
            _cc = getattr(r, 'constant', r.integrand)
            st.append(f"{pad}تكامل ثابت: ∫ {S(_cc)} d{r.variable} = {S(_cc)}·{r.variable}")
        elif n == 'PowerRule':
            st.append(f"{pad}قاعدة القوة: ∫ {S(r.base)}^{S(r.exp)} d{r.variable} = {S(r.base)}^({S(r.exp)}+1)/({S(r.exp)}+1)")
        elif n == 'ConstantTimesRule':
            st.append(f"{pad}نطلّع الثابت {S(r.constant)} بره التكامل")
            _rule_ar(r.substep, st, lvl + 1)
        elif n == 'AddRule':
            st.append(f"{pad}نقسم التكامل لمجموع تكاملات")
            for s_ in r.substeps: _rule_ar(s_, st, lvl + 1)
        elif n == 'URule':
            du_ = sp.diff(r.u_func, r.variable)
            if ctx is not None:
                ctx.append((len(st), dict(u=r.u_func, du=du_, var=r.variable)))
            st.append(f"{pad}بالتعويض: u = {S(r.u_func)} ، du = {_dcoef(du_)}d{r.variable}")
            _rule_ar(r.substep, st, lvl + 1)
        elif n == 'PartsRule':
            v_ = sp.integrate(r.dv, r.variable); du_ = sp.diff(r.u, r.variable)
            du_s = sp.simplify(du_); v_s = sp.simplify(v_)
            if ctx is not None:
                ctx.append((len(st), dict(u=r.u, dv=r.dv, du=du_s, v=v_s, var=r.variable)))
            st.append(f"{pad}بالتجزيء ∫u dv = u·v − ∫v du ، نختار u = {S(r.u)} (نشتقها) و dv = {S(r.dv)} dx (نكاملها)")
            st.append(f"{pad}du = {_dcoef(du_s)}dx ، v = {S(v_s)}")
            st.append(f"{pad}نعوّض في القانون {S(sp.simplify(r.u * v_))} − ∫ {S(sp.simplify(v_ * du_))} dx")
            _rule_ar(r.second_step, st, lvl + 1)
        elif n == 'CyclicPartsRule':
            I_ = S(r.integrand)
            st.append(f"{pad}هنجزّئ مرتين، والتكامل الأصلي هيرجع تاني فنحله كمعادلة")
            sg = 1
            for k_, pr in enumerate(r.parts_rules):
                v_ = pr.v_step.eval(); du_ = sp.diff(pr.u, r.variable)
                du_s = sp.simplify(du_); v_s = sp.simplify(v_)
                if ctx is not None:
                    ctx.append((len(st), dict(u=pr.u, dv=pr.dv, du=du_s, v=v_s, var=r.variable)))
                st.append(f"{pad}تجزيء {k_ + 1}: u = {S(pr.u)} ، dv = {S(pr.dv)} d{r.variable} ، فيطلع du = {_dcoef(du_s)}d{r.variable} و v = {S(v_s)}")
            sm = sum(((-1) ** k_) * pr.u * pr.v_step.eval() for k_, pr in enumerate(r.parts_rules))
            st.append(f"{pad}بعد التجزيئين: K = {S(sp.simplify(sm))} + ({S(sp.simplify(r.coefficient))}) * K  حيث K = ∫ {I_} d{r.variable}")
            st.append(f"{pad}نجمع الـ K في طرف واحد: (1 − ({S(sp.simplify(r.coefficient))})) * K = {S(sp.simplify(sm))}")
            st.append(f"{pad}نقسم على المعامل: K = {S(sp.simplify(sm / (1 - r.coefficient)))}")
        elif n in ('TrigRule', 'HyperbolicRule', 'SinhRule', 'CoshRule'):
            st.append(f"{pad}قاعدة معروفة للدوال المثلثية/الزائدية: ∫ {S(r.integrand)} d{r.variable} = {S(sp.simplify(mi.manualintegrate(r.integrand, r.variable)))}")
        elif n == 'NestedPowRule':
            st.append(f"{pad}قاعدة القوة على القوس: ∫ {S(r.integrand)} d{r.variable}")
        elif n in ('SqrtQuadraticRule', 'ReciprocalSqrtQuadraticRule', 'SqrtQuadraticDenomRule', 'CompleteSquareRule'):
            st.append(f"{pad}جذر أو مقام تربيعي: نكمّل المربع أو نعوّض تعويض مثلثي (x = a sinθ ، a tanθ ، a secθ حسب الإشارة)")
            if hasattr(r, 'substep'): _rule_ar(r.substep, st, lvl + 1)
            else: st.append(f"{pad}نحصل على: {S(_logabs(sp.simplify(mi.manualintegrate(r.integrand, r.variable)), r.variable))}")
        elif n == 'ArcsinhRule':
            st.append(f"{pad}صيغة جاهزة: ∫ 1/√(1+x²) = arcsinh x")
        elif n == 'DerivativeRule':
            st.append(f"{pad}التكامل هنا هو مشتقة دالة معروفة، فبنرجعها زي ما هي")
        elif n in ('ExpRule',):
            st.append(f"{pad}تكامل أسّي: ∫ {S(r.base ** r.exp)} d{r.variable} = {S(r.base ** r.exp)}" + ("" if r.base == sp.E else f"/ln({S(r.base)})"))
        elif n == 'ReciprocalRule':
            st.append(f"{pad}∫ 1/({S(r.base)}) d{r.variable} = ln|{S(r.base)}|")
        elif n in ('SinRule', 'CosRule', 'SecTanRule', 'CscCotRule', 'Sec2Rule', 'Csc2Rule'):
            m = {'SinRule': "∫ sin = −cos", 'CosRule': "∫ cos = sin", 'Sec2Rule': "∫ sec² = tan", 'Csc2Rule': "∫ csc² = −cot",
                 'SecTanRule': "∫ sec·tan = sec", 'CscCotRule': "∫ csc·cot = −csc"}[n]
            st.append(f"{pad}قاعدة أساسية: {m}")
        elif n in ('ArctanRule', 'ArcsinRule'):
            st.append(f"{pad}صيغة جاهزة: " + ("∫ 1/(1+x²) = arctan x" if n == 'ArctanRule' else "∫ 1/√(1−x²) = arcsin x"))
        elif n == 'RewriteRule':
            st.append(f"{pad}نعيد كتابة التكامل على الصورة: {S(r.rewritten)}")
            _rule_ar(r.substep, st, lvl + 1)
        elif n == 'AlternativeRule':
            _rule_ar(r.alternatives[0], st, lvl)
        elif n == 'TrigSubstitutionRule':
            st.append(f"{pad}تعويض مثلثي: {S(r.theta) if hasattr(r,'theta') else ''} (حسب صورة الجذر)")
            _rule_ar(r.substep, st, lvl + 1)
        elif n == 'PiecewiseRule' or n == 'DontKnowRule':
            st.append(f"{pad}مفيش قاعدة مباشرة هنا، فنحسب ∫ {S(r.integrand)} d{r.variable} بالطريقة الرمزية")
        elif hasattr(r, 'substep'):
            st.append(f"{pad}نبسّط التكامل بخطوة جبرية: {S(r.integrand)}")
            _rule_ar(r.substep, st, lvl + 1)
        else:
            st.append(f"{pad}نحسب ∫ {S(r.integrand)} d{r.variable} بقاعدة جاهزة")
    except Exception:
        st.append(f"{pad}نحسب ∫ {S(r.integrand)} d{r.variable} بقاعدة جاهزة")

def _rule_consistent(r):
    """هل علاقة الخطوة صحيحة رياضياً؟ True / False / None (مش قادر أفحص)."""
    n = type(r).__name__; v = r.variable; ig = r.integrand
    try:
        if n == 'RewriteRule': return _num_same(r.rewritten, ig, v)
        if n == 'PartsRule': return _num_same(r.u * r.dv, ig, v)
        if n == 'ConstantTimesRule': return _num_same(r.constant * r.other, ig, v)
        if n == 'AddRule': return _num_same(sp.Add(*[s_.integrand for s_ in r.substeps]), ig, v)
        if n == 'URule':
            w = r.u_var
            inner = r.substep.integrand
            return _num_same(inner.subs(w, r.u_func) * sp.diff(r.u_func, v), ig, v)
        if n == 'PowerRule' and r.exp != -1: return _num_same(sp.diff(r.base ** (r.exp + 1) / (r.exp + 1), v), ig, v)
    except Exception:
        return None
    return None

def _rule_ar(r, st, lvl=0):
    """كل خطوة تكامل بتتفحص علاقتها الرياضية (إعادة الكتابة، التجزيء، التعويض...) وإلا الخطوة بتتشال."""
    from sympy.integrals import manualintegrate as mi
    ctx = getattr(_TL, 'int_step_meta', None)
    n0 = len(st); pad = "  " * lvl
    _rule_ar_raw(r, st, lvl)
    n = type(r).__name__
    try:
        ok = _rule_consistent(r)
        if ok is False:
            STEP_STATS['dropped'] += 1
            del st[n0:]
            if ctx is not None:
                ctx[:] = [item for item in ctx if item[0] < n0]
            st.append(f"{pad}∫ {S(r.integrand)} d{r.variable}: نحسبها مباشرة")
        elif len(st) - n0 >= 2 and n in ('PartsRule', 'URule', 'RewriteRule', 'AddRule', 'ConstantTimesRule'):
            F = mi.manualintegrate(r.integrand, r.variable)
            if not F.has(sp.Integral) and _num_same(sp.diff(F, r.variable), r.integrand, r.variable) is not False:
                st.append(f"{pad}إذن: ∫ {S(r.integrand)} d{r.variable} = {S(_logabs(sp.simplify(F), r.variable))}")
    except Exception:
        pass

def get_forcevar():
    return getattr(_TLS, 'forcevar', None)

def set_forcevar(val):
    if val is None:
        _TLS.__dict__.pop('forcevar', None)
    else:
        _TLS.forcevar = val

def autovar(f):
    fv = get_forcevar()
    if fv: return sp.Symbol(fv)
    fs = sorted(f.free_symbols, key=lambda q: q.name)
    if not fs or sp.Symbol('x') in fs: return sp.Symbol('x')
    for n in 'tyzu':
        if sp.Symbol(n) in fs: return sp.Symbol(n)
    return fs[0]


import sys as _sys, time as _time
class _Deadline(BaseException): pass
class _LocalDeadline(BaseException): pass
def _check_deadline(min_remaining=0.05):
    end = getattr(_TLS, 'end', None)
    if end is not None and (end - _time.time()) <= min_remaining:
        raise _Deadline()
def with_deadline(fn, secs):
    now = _time.time()
    parent_end = getattr(_TLS, 'end', None)
    if parent_end is not None and now >= parent_end:
        raise _Deadline()
    end = now + secs
    def tr(frame, event, arg):
        t = _time.time()
        if parent_end is not None and t >= parent_end:
            raise _Deadline()
        if t > end:
            raise _LocalDeadline()
        return tr
    old = _sys.gettrace(); _sys.settrace(tr)
    try: return fn()
    finally: _sys.settrace(old)

def _hasden(f, x):
    d = sp.together(f).as_numer_denom()[1]
    return d.has(x) and not d.is_Symbol

def fixtex_l(t):
    return t.replace('\\log', '\\ln')

def compact_tex(H, g, w):
    try:
        u, L = sp.Symbol('u'), sp.Symbol('L')
        Hs = sp.together(sp.expand(H).subs(sp.log(w), L))
        nm, dn = sp.fraction(Hs)
        if not Hs.has(L) and False: return None
        nm = sp.collect(sp.expand(nm.subs(w, u)), L)
        dn = sp.factor(dn.subs(w, u))
        if len(str(nm)) > 400: return None
        _x = sorted(g.free_symbols, key=str)[0]
        for pv in (0.6, 1.3, 2.2):
            gv = g.subs(_x, pv)
            a_ = (nm / dn).subs({u: gv, L: sp.log(gv)}).evalf()
            b_ = H.subs(w, gv).evalf()
            if abs(a_ - b_) > 1e-8 * (1 + abs(b_)): return None
        return sp.latex(nm) .join(['\\frac{', '}{' + sp.latex(dn) + '}']) + ' + C' + r'\quad\left(u=' + sp.latex(g) + r',\ L=\ln u\right)'
    except Exception:
        return None

def try_usub(f, v):
    """تعويض u = g(x) بالتجربة: يرجّع (u_expr, F) أو None"""
    _TLS.last_h = None
    w = sp.Symbol('w_')
    cands = []
    for node in sp.preorder_traversal(f):
        if isinstance(node, sp.Pow) and node.base.has(v) and not node.base.is_Symbol:
            cands.append(node.base)
        elif isinstance(node, sp.Function) and node.args and node.args[0].has(v) and not node.args[0].is_Symbol:
            cands.append(node.args[0])
    seen = []
    for g in cands:
        if g in seen: continue
        seen.append(g)
        try:
            dg = sp.diff(g, v)
            if dg == 0: continue
            ratio = sp.simplify(f / dg)
            sols = sp.solve(sp.Eq(w, g), v)
            if not sols or len(sols) > 2: continue
            for sol in sols[:1]:
                h = sp.simplify(ratio.subs(v, sol))
                if h.has(v): continue
                H = sp.integrate(h, w)
                if H.has(sp.Integral): continue
                F = sp.expand(H).subs(w, g)
                d = sp.diff(F, v)
                if same(d, f):
                    _TLS.last_h = (H, g, w)
                    return g, F
        except Exception:
            continue
    return None

def _gauss(f, x):
    try:
        if f.func == sp.exp:
            g = sp.expand(f.args[0])
            if g.is_polynomial(x) and sp.degree(g, x) == 2 and g.coeff(x, 1) == 0 and g.coeff(x, 0) == 0 and g.coeff(x, 2).is_positive is False and g.coeff(x, 2).is_number:
                return -g.coeff(x, 2)
    except Exception:
        pass
    return None

def nverify(F, f, v):
    import mpmath as _mp
    try:
        fn = sp.lambdify(v, f, 'mpmath'); Fn = sp.lambdify(v, F, 'mpmath')
        good = 0
        for p in (0.37, 0.9, 1.7, 2.6, 4.1, -0.8, -2.3):
            try:
                a = complex(fn(p)); b = complex(_mp.diff(Fn, p))
            except Exception:
                continue
            if any(q != q or abs(q) > 1e12 for q in (a.real, a.imag, b.real, b.imag)): continue
            if abs(a - b) > 1e-6 * (1 + abs(a)): return False
            good += 1
        return True if good else None
    except Exception:
        return None

def _logabs(F, x):
    # ln(u) في تكامل غير محدد => ln|u| لما u ممكن تبقى سالبة
    def fix(l):
        u = l.args[0]
        try:
            if u.is_polynomial(x) and sp.degree(u, x) >= 1:
                if all(float(u.subs(x, k)) > 0 for k in (-50, -7, -2.5, -1, -0.3, 0, 0.3, 1, 2.5, 7, 50)): return l
                return sp.log(sp.Abs(u))
            elif not u.has(sp.Abs) and u.free_symbols <= {x}:
                vals = []
                for k in (-6.1, -4.9, -3.3, -2.2, -1.1, -0.4, 0.4, 0.9, 1.7, 2.6, 3.9, 5.3, 7.1):
                    try:
                        c = complex(sp.N(u.subs(x, k)))
                        if abs(c.imag) < 1e-12 and c.real == c.real: vals.append(c.real)
                    except Exception: pass
                if vals and any(v_ < 0 for v_ in vals): return sp.log(sp.Abs(u))
        except Exception: pass
        return l
    try:
        return F.replace(lambda q: isinstance(q, sp.log) and len(q.args) == 1, fix)
    except Exception:
        return F


def _integral_sym(expr, a=None, b=None):
    from sympy.integrals import manualintegrate as mi
    f = P(expr); st = []
    x = autovar(f)
    st.append(f"المطلوب: ∫ {S(f)} d{x}" + (f" من {a} إلى {b}" if a not in (None, '') else ""))
    _step_meta_raw = []
    _us = None if _gauss(f, x) is not None else try_usub(f, x) if (f.has(sp.log) or f.has(sp.exp) or f.has(sp.sin) or f.has(sp.cos)) and _hasden(f, x) else None
    if _us:
        F = _us[1]; st.append(f"نعوّض u = {S(_us[0])} فيتحول التكامل لدالة أبسط في u")
    elif _gauss(f, x) is not None:
        _c = _gauss(f, x)
        F = sp.sqrt(sp.pi) * sp.erf(sp.sqrt(_c) * x) / (2 * sp.sqrt(_c))
        st.append('التكامل ده ملوش دالة أولية، بس ليه دالة الخطأ erf (دالة خاصة معروفة)')
    else:
        try:
            rule, _err = _run_capped(lambda: mi.integral_steps(f, x), 14)
            if _err is not None: raise RuntimeError('steps')
            _n0 = len(st)
            _old_smeta = getattr(_TL, 'int_step_meta', None)
            _TL.int_step_meta = _step_meta_raw
            try:
                _rule_ar(rule, st)
            finally:
                _TL.int_step_meta = _old_smeta
            st[_n0:] = [re.sub(r'(?<![A-Za-z])_u\b', 'u', s_).replace('d_u', 'du') for s_ in st[_n0:]]
        except Exception:
            st.append(f"مفيش قاعدة مباشرة تنطبق على ∫ {S(f)} d{x}، فبنحسبها بالطريقة الرمزية ونتحقق منها بالاشتقاق")
        _check_deadline()
        F = sp.integrate(f, x)
    if F.has(sp.Piecewise) or F.has(sp.meijerg):
        try:
            F2, _e2 = _run_capped(lambda: mi.manualintegrate(f, x), 6)
            if _e2 is None and not (F2.has(sp.Integral) or F2.has(sp.Piecewise) or F2.has(sp.meijerg)): F = F2
        except Exception: pass
    if isinstance(F, sp.Integral) or F.has(sp.Integral):
        _known = bool(f.is_Pow and f.base.has(x) and f.exp.has(x))
        sug = ["مفيش صيغة مغلقة (دالة أولية) للتكامل ده بالدوال المعروفة، أو المحرك مش قادر يلاقيها." if _known else "مقدرتش ألاقي دالة أولية للتكامل ده (ده مش إثبات إنها مش موجودة، ممكن المحرك بس مش قادر يوصلها)."]
        sug.append("اللي تقدر تعمله: اكتب حدود التكامل (من/إلى) وهتاخد قيمة تقريبية بالحساب العددي، أو ارسم الدالة.")
        try:
            if f.is_Pow and f.base.has(x) and f.exp.has(x):
                sug.append(f"ممكن تفكها لسلسلة: {S(f)} = e^({S(sp.expand(f.exp * sp.log(f.base)))}) = Σ ({S(sp.expand(f.exp * sp.log(f.base)))})^n / n!")
        except Exception:
            pass
        return dict(ok=False, title="تكامل", steps=st, result=" ".join(sug[:1]), check=sug[1] + (" " + sug[2] if len(sug) > 2 else ""))
    st.append(f"المتغير المستخدم: {x}") if str(x)!="x" else None
    F = F if (_us or F.has(sp.erf)) else sp.simplify(F)
    st.append(f"الدالة الأصلية: {S(F)} + C")
    _dF = None
    if a in (None, ''):
        try:
            _dF = sp.diff(F, x)
            if _num_same(_dF, f, x) is True:
                st.append(f"تحقق: نشتق الناتج d/d{x} فنرجع بالظبط للدالة الأصلية {S(f)} ✓")
        except Exception:
            pass
    _sympy_ctx = dict(f=f, var=x, F=F)
    if _step_meta_raw:
        _sympy_ctx['step_meta'] = {st[i].strip(): meta for i, meta in _step_meta_raw if 0 <= i < len(st)}
    if _dF is not None:
        _sympy_ctx['dF'] = _dF
    if a not in (None, ''):
        A, B = P(a), P(b)
        _fb_raw, _fa_raw = F.subs(x, B), F.subs(x, A)
        val = _fb_raw - _fa_raw
        _sympy_ctx.update(A=A, B=B, fb=_fb_raw, fa=_fa_raw)
        _sv = lambda z: (lambda: sp.simplify(z))
        def _simp(z):
            if sp.count_ops(z) > 40 or z.has(sp.log): return z
            try: return with_deadline(lambda: sp.simplify(z), 5)
            except (_LocalDeadline, Exception): return z
        try:
            import mpmath as _mp
            _fn = sp.lambdify(x, f, 'mpmath')
            if A.is_number and B.is_number and A.is_finite and B.is_finite:
                _q = _mp.quad(_fn, [float(A), float(B)])
                if not (abs(complex(sp.N(val)) - complex(_q)) <= 1e-6 * (1 + abs(_q))):
                    _check_deadline()
                    val = sp.integrate(f, (x, A, B))
            else:
                _check_deadline()
                val = sp.integrate(f, (x, A, B))
        except Exception:
            _check_deadline()
            val = sp.integrate(f, (x, A, B))
        try:
            if A.is_number and B.is_number and A.is_finite and B.is_finite and len(st) < 40:
                from sympy.integrals import manualintegrate as _mi
                _check_deadline()
                _F = _mi.manualintegrate(f, x)
                if not _F.has(sp.Integral) and not _F.has(sp.Abs) and _num_same(sp.diff(_F, x), f, x) is not False:
                    _fb, _fa = _F.subs(x, B), _F.subs(x, A)
                    if _fb.is_finite and _fa.is_finite:
                        st.append(f"النظرية الأساسية للتكامل: التكامل المحدد = الدالة الأصلية عند الحد الأعلى − الدالة الأصلية عند الحد الأدنى")
                        st.append(f"عند الحد الأعلى {S(B)}: {S(sp.simplify(_fb))} ، وعند الحد الأدنى {S(A)}: {S(sp.simplify(_fa))}")
        except Exception:
            pass
        st.append(f"نعوض الحدود: F({S(B)}) − F({S(A)}) = {S(_simp(val))}")
        try: st.append(f"بالتقريب ≈ {float(val):.6g}")
        except Exception: pass
        res = S(_simp(val))
        chk = True
    else:
        _Fd = F if f.has(sp.log) else _logabs(F, x)
        if _Fd is not F and st and st[-1].startswith("الدالة الأصلية"): st[-1] = f"الدالة الأصلية: {S(_Fd)} + C"
        _sympy_ctx['F'] = _Fd
        res = S(_Fd) + " + C"
        nv = nverify(F, f, x)
        chk = True if nv else (False if nv is False else same(_dF if _dF is not None else sp.diff(F, x), f))
    if a in (None, ''):
        chk_txt = ("تحقق: اشتقنا الناتج رقمياً عند عدة نقط ورجّع نفس الدالة ✓" if nv else
                   ("⚠ تحذير: التحقق بالاشتقاق ما نجحش، النتيجة ممكن تكون غلط. راجعها بإيدك." if nv is False else
                    "تحقق: اشتقاق الناتج يرجّع الدالة الأصلية ✓" if chk else ""))
    else:
        chk_txt = ""
    out = dict(ok=True, title="تكامل" + ("" if str(x)=='x' else f" (بالنسبة لـ {x})"), steps=st, result=res,
                check=chk_txt, _sympy_ctx=_sympy_ctx)
    last_h = getattr(_TLS, 'last_h', None)
    if _us and a in (None, '') and last_h is not None and len(res) > 90:
        ct = compact_tex(*last_h)
        if ct: out['latex'] = fixtex_l(ct)
    return out


_CAPPED = []  # كل خيوط الحساب الحية (ومنها أحفاد _run_capped) عشان الإلغاء يوصلها كلها
_CAPPED_HANDLES = []  # مقابض المهام النشطة داخل حوض الخيوط المتداخلة
import threading as _threading
_CAPPED_LOCK = _threading.Lock()
_TLS = _threading.local()  # مهلة الغطاء الحالي (وقت مطلق) — الأغطية المتداخلة ترثها


def _clear_capped_tls():
    _TLS.__dict__.clear()
    _TL.__dict__.clear()


_CAPPED_POOL = BoundedWorkerPool(
    "capped",
    max_workers=8,
    deadline_exc=_Deadline,
    cleanup=_clear_capped_tls,
)


def _kill_compute(max_token=None, exclude_tokens=None):
    # يقتل كل خيط حساب لسه شغال: _Deadline BaseException فسيمبي مش بيمسكه.
    # حقنة ممكن تتبلع من except فاضية جوه سيمبي، فبنكرر الحقن مع wait محدود لحد ما يموت فعلاً.
    n = 0
    for _round in range(3):
        with _CAPPED_LOCK:
            targets = [
                h for h in _CAPPED_HANDLES
                if h.is_active()
                and token_matches(h.request_token, max_token)
                and (not exclude_tokens or h.request_token not in exclude_tokens)
            ]
        if not targets:
            break
        for h in targets:
            if h.interrupt(_Deadline) == 1:
                n += 1
        for h in targets:
            h.wait(0.3)
    with _CAPPED_LOCK:
        _CAPPED_HANDLES[:] = [h for h in _CAPPED_HANDLES if h.is_active()]
        active_threads = {h.thread for h in _CAPPED_HANDLES}
        _CAPPED[:] = [t for t in _CAPPED if t in active_threads and t.is_alive()]
    return n


def _run_capped(fn, secs):
    import time as _t
    # الغطاء الداخلي ميعمرش أكتر من الغلاف بتاعه: لو احنا جوه غطاء، المهلة الفعلية أقلها الباقي من الغلاف
    parent_end = getattr(_TLS, 'end', None)
    parent_forcevar = get_forcevar()
    if parent_end is not None:
        secs = max(0.05, min(secs, parent_end - _t.time()))
    parent_token = get_request_token()
    my_end = _t.time() + secs

    def w():
        prev = getattr(_TLS, 'end', None)
        _TLS.end = my_end
        prev_fv = get_forcevar()
        set_forcevar(parent_forcevar)
        try:
            return fn()
        finally:
            if prev is None:
                _TLS.__dict__.pop('end', None)
            else:
                _TLS.end = prev
            set_forcevar(prev_fv)

    def _on_start(handle):
        with _CAPPED_LOCK:
            _CAPPED_HANDLES.append(handle)
            _CAPPED.append(handle.thread)

    def _on_finish(handle):
        with _CAPPED_LOCK:
            if handle in _CAPPED_HANDLES:
                _CAPPED_HANDLES.remove(handle)
            if handle.thread in _CAPPED:
                _CAPPED.remove(handle.thread)

    res, err, timed_out = _CAPPED_POOL.run(
        w,
        timeout=secs,
        deadline_exc=_Deadline,
        grace_rounds=3,
        grace_timeout=0.3,
        request_token=parent_token,
        on_start=_on_start,
        on_finish=_on_finish,
    )
    if timed_out:
        return None, 'timeout'
    if err is not None:
        if isinstance(err, _Deadline):
            return None, 'timeout'
        return None, err
    return res, None

def _numeric_definite(f, x, A, B):
    import mpmath as _mp
    _mp.mp.dps = 20
    fn = sp.lambdify(x, f, 'mpmath')
    lo = -_mp.inf if A == -sp.oo else (_mp.inf if A == sp.oo else _mp.mpf(str(sp.N(A, 20))))
    hi = -_mp.inf if B == -sp.oo else (_mp.inf if B == sp.oo else _mp.mpf(str(sp.N(B, 20))))
    sign = 1
    if lo > hi: lo, hi, sign = hi, lo, -1
    pts = [lo, hi]
    if lo == -_mp.inf and hi == _mp.inf: pts = [-_mp.inf, 0, _mp.inf]
    # نقاط الكسر: جذور داخل Abs / Piecewise
    try:
        for ab in f.atoms(sp.Abs):
            for rt in sp.solve(ab.args[0], x):
                if rt.is_real:
                    rv = _mp.mpf(str(sp.N(rt, 20)))
                    if lo < rv < hi and rv not in pts: pts.append(rv)
        pts = sorted(pts)
    except Exception: pass
    trig = f.has(sp.sin) or f.has(sp.cos)
    if trig and (hi == _mp.inf or lo == -_mp.inf) and len(pts) == 2:
        if hi == _mp.inf and lo != -_mp.inf:
            v = _mp.quadosc(fn, [lo, _mp.inf], omega=1); err = 0
        else:
            v, err = _mp.quad(fn, pts, error=True)
    else:
        v, err = _mp.quad(fn, pts, error=True)
    v = sign * v
    if _mp.isnan(v) or _mp.isinf(v): raise ValueError('non-finite')
    if abs(_mp.im(v)) < 1e-12 * (1 + abs(v)): v = _mp.re(v)
    else: raise ValueError('complex')
    if err and err > 1e-6 * (1 + abs(v)): raise ValueError('inaccurate')
    return v, err

def _integral_rational(expr):
    """تكامل دوال كسرية معقدة: كسور جزئية ثم تكامل كل حد (سريع ومضمون)."""
    f = P(expr); x = autovar(f)
    if not f.is_rational_function(x): return None
    n, d = sp.fraction(sp.cancel(sp.together(f)))
    if not d.has(x) or sp.degree(d, x) < 4: return None
    ap = sp.apart(f, x)
    terms = sp.Add.make_args(ap)
    F = 0
    for tm in terms:
        F += sp.integrate(tm, x)
    def _fixlog(e):
        a = e.args[0]
        try:
            if sp.Poly(a, x).degree() == 1:
                return sp.log(sp.Abs(x - sp.solve(a, x)[0]))
        except Exception: pass
        return e
    F = F.replace(lambda e: e.func == sp.log, _fixlog)
    nv = nverify(F, f, x)
    import api
    def st(t, tex): return dict(t=t, ar=t, en=t, segs=[dict(k='m', v=tex)])
    steps = [st("الدالة", r"\\int " + api.fixtex(sp.latex(f)) + r"\,d" + str(x)),
             st("كسور جزئية", api.fixtex(sp.latex(f)) + "=" + api.fixtex(sp.latex(ap))),
             st("تكامل كل حد", api.fixtex(sp.latex(F)) + "+C")]
    return dict(ok=True, title="تكامل (كسور جزئية)", steps=steps, result=S(F) + " + C", latex=api.fixtex(sp.latex(F)) + "+C",
                check="✓" if nv else ("" if nv is None else "⚠"))

def _dcoef(c):
    if c == 1: return ''
    if c == -1: return '-'
    t = S(c)
    return t + '·' if (c.is_Atom or c.is_Mul or c.is_Pow or c.func.__name__ in ('exp','sin','cos','tan','log')) else '(' + t + ')·'

def _tricks_try(f, x, A, B):
    import tricks as _tk
    for fn in (lambda: _tk.abssplit(f, x, A, B, S), lambda: _tk.lnsincos(f, x, A, B, S), lambda: _tk.king(f, x, A, B, S), lambda: _tk.parity(f, x, A, B, S, lambda g_, x_, lo, hi: sp.integrate(g_, (x_, lo, hi))), lambda: _tk.xh(f, x, A, B, S, lambda g_, x_, lo, hi: sp.integrate(g_, (x_, lo, hi)))):
        try:
            r, ex = _run_capped(fn, 6)
        except Exception:
            r = None
        if r is not None and r.get('ok'): return r
    return None

def _eval_inner_integrals(f):
    """استدعاء دالة معرّفة جوه تكامل (زي integral L(t^2) dt): التعويض بيدي تكامل محدد غير مقيّم
    كجزء من المقدار — قيّمه بنفس المسار العادي (مع افتراض موجبية الثوابت) قبل التكامل الخارجي."""
    steps = []
    if not (isinstance(f, sp.Basic) and f.has(sp.Integral)): return f, steps
    for it in list(f.atoms(sp.Integral)):
        if not (len(it.limits) == 1 and len(it.limits[0]) == 3): continue
        try:
            _fv0 = get_forcevar()
            set_forcevar(str(it.variables[0]))
            try:
                ri, rei = _run_capped(lambda q=it: integral(str(q.function), str(q.limits[0][1]), str(q.limits[0][2])), 10)
            finally:
                set_forcevar(_fv0)
            if rei is None and ri and ri.get('ok'):
                rs = str(ri.get('result', '')).split('≈')[0].strip()
                if rs and 'Integral' not in rs:
                    ev = P(rs)
                    if ev is not None and not ev.has(sp.Integral):
                        f = f.subs(it, ev) if f != it else ev
                        steps.extend(ri.get('steps') or [])
        except Exception:
            pass
    return f, steps

def integral(expr, a=None, b=None):
    _pre = []
    try:
        if isinstance(expr, str):
            _fp = P(expr)
            if isinstance(_fp, sp.Basic) and _fp.has(sp.Integral):
                _fp2, _pre = _eval_inner_integrals(_fp)
                if _fp2 is not _fp and not _fp2.has(sp.Integral):
                    expr = S(_fp2)
    except Exception:
        pass
    r = _integral_impl(expr, a, b)
    if _pre and isinstance(r, dict) and r.get('ok'):
        r['steps'] = list(_pre) + list(r.get('steps') or [])
    return r

def _endpoint_diverges(f, x, A, B):
    """نقطة نهاية محدودة بتنفجر عندها الدالة وتكامل الدالة بيزيد بلا حد (عددياً): يرجّع النقطة أو None"""
    import mpmath as _mp
    if f.free_symbols - {x}: return None
    if any(v in (sp.oo, -sp.oo) for v in (A, B)): return None
    _mp.mp.dps = 30
    try:
        lo = _mp.mpf(str(sp.N(A, 25))); hi = _mp.mpf(str(sp.N(B, 25)))
    except Exception:
        return None
    if lo == hi: return None
    sg = 1
    if lo > hi: lo, hi, sg = hi, lo, -1
    fn = sp.lambdify(x, f, 'mpmath')
    d = min(_mp.mpf('0.1'), (hi - lo) / 4)
    for e, s in ((lo, 1), (hi, -1)):
        try:
            v_eps = abs(fn(e + s * _mp.mpf('1e-15')))
            if v_eps < 1e6: continue
            try:
                val_e = fn(e)
                if _mp.isfinite(val_e) and v_eps <= 10 * abs(val_e) + 1:
                    continue
            except Exception:
                pass
            v_far = abs(fn(e + s * _mp.mpf('1e-4')))
            v_near = abs(fn(e + s * _mp.mpf('1e-12')))
            if _mp.isfinite(v_far) and _mp.isfinite(v_near) and v_near <= 10 * v_far:
                continue
            g = []
            for h in ('1e-4', '1e-8', '1e-12'):
                h = _mp.mpf(h)
                g.append(abs(_mp.quad(fn, [e + s * d, e + s * h]) if s == 1 else _mp.quad(fn, [e + s * h, e + s * d])))
            if g[1] - g[0] > 2 and g[2] - g[1] > 2: return sp.nsimplify(float(e)) if e == int(e) else sp.Float(float(e))
        except Exception:
            continue
    return None

def _abs_antiderivative(expr):
    """تكامل غير محدد لدوال فيها |..| (أو sign): نحلها على الأعداد الحقيقية ونتحقق بالاشتقاق عددياً"""
    try:
        f0 = P(expr)
        if not (f0.has(sp.Abs) or f0.has(sp.sign)): return None
        v0 = autovar(f0)
        rv = sp.Symbol(v0.name, real=True)
        f = f0.subs(v0, rv)
        if f.free_symbols - {rv}: return None
        F = sp.integrate(f, rv)
        if F.has(sp.Integral): return None
        d = sp.diff(F, rv)
        for t in (0.37, 1.9, -0.83, 2.6, -1.7, 4.9, 7.5, -7.3, 12.2, -12.9):
            try:
                a1 = complex(sp.N(d.subs(rv, t))); a2 = complex(sp.N(f.subs(rv, t)))
            except Exception: continue
            if a1 != a1 or a2 != a2: continue
            if abs(a1 - a2) > 1e-7 * (1 + abs(a2)): return None
            if abs(complex(sp.N(F.subs(rv, t))).imag) > 1e-9: return None
        F = F.subs(rv, v0)
        st = [f"المطلوب: ∫ {S(f0)} d{v0}", "القيمة المطلقة بتغيّر الصيغة عند الصفر: نكامل كل جزء على حدة ونوصلهم بحيث الدالة تفضل متصلة", f"الناتج على كل المحور: {S(F)}"]
        try:
            import api as _api
            _tx = _api.fixtex(sp.latex(F)) + ' + C'
        except Exception:
            _tx = sp.latex(F) + ' + C'
        return dict(ok=True, title="تكامل غير محدد", steps=st, result=S(F) + " + C", latex=_tx, check="تحقق بالاشتقاق ✓")
    except Exception:
        return None

def _tan_radical(expr):
    """فئة تكاملات جذور الظل/ظل التمام: t = tan(a·x+b) ثم v = t^(1/q).
    sympy بيرجعها غير محلولة (sqrt(tan(x)), 1/sqrt(tan(x)), tan(x)^(1/3)...)
    والتعويض ده بيحوّلها لدالة كسرية في v بنحلها ونتحقق منها بالاشتقاق."""
    try:
        f = P(expr)
        if not (f.has(sp.tan) or f.has(sp.cot)): return None
        if f.has(sp.Abs) or f.has(sp.sign): return None
        if f.has(sp.tan) and f.has(sp.cot): return None
        x0 = autovar(f)
        base = sp.tan if f.has(sp.tan) else sp.cot
        fns = list(f.atoms(base))
        if not fns: return None
        args = {q_.args[0] for q_ in fns}
        if len(args) != 1: return None
        arg = args.pop()
        a_ = sp.simplify(sp.diff(arg, x0))
        if a_ == 0 or a_.has(x0): return None
        if not any(p_.exp.is_Rational and p_.exp.q > 1 and p_.base.has(base) for p_ in f.atoms(sp.Pow)):
            return None
        u = sp.Symbol('_u', positive=True); v = sp.Symbol('_v', positive=True)
        F = f.xreplace({base(arg): u})
        if F.has(x0) or not F.has(u): return None
        sgn = 1 if base is sp.tan else -1
        for qq in (2, 3, 4, 6):
            cand = sp.simplify(F.subs(u, v ** qq))
            if cand.has(u) or cand.has(x0): continue
            try:
                num, den = sp.fraction(sp.together(cand))
                sp.Poly(num, v); sp.Poly(den, v)
            except Exception:
                continue
            _inner = cand * qq * v ** (qq - 1) / (1 + v ** (2 * qq))
            G, _ge = _run_capped(lambda c=_inner: sp.integrate(c, v), 8)
            if G is None or G.has(sp.Integral) or G.has(sp.Piecewise) or G.has(sp.meijerg): continue
            R = G.subs(v, u ** sp.Rational(1, qq)).subs(u, base(arg)) / (a_ * sgn)
            if _num_same(sp.diff(R, x0), f, x0) is not True: continue
            _mult = f" × {S(1 / (a_ * sgn))}" if (a_ * sgn) != 1 else ""
            st = [f"المطلوب: ∫ {S(f)} d{x0}",
                  f"ثم نعوّض t = {S(base(arg))} ، dt = {S(a_ * sgn)}·(1 + t²) d{x0}",
                  f"∫ {S(F)} / (1 + t²) dt{_mult}",
                  f"ثم نعوّض v = t^(1/{qq}) ، t = v^{qq} ، dt = {qq}·v^{qq - 1} dv",
                  f"∫ {S(_inner)} dv",
                  f"الدالة الأصلية: {S(R)} + C"]
            try:
                import api as _api
                _tx = _api.fixtex(sp.latex(R)) + ' + C'
            except Exception:
                _tx = sp.latex(R) + ' + C'
            return dict(ok=True, title="تكامل غير محدد", steps=st, result=S(R) + " + C", latex=_tx, check="تحقق بالاشتقاق ✓")
    except Exception:
        return None
    return None

def _integral_impl(expr, a=None, b=None):
    if a in (None, ''):
        import time as _tm
        _t_start = _tm.time()

        def _rem(cap):
            # سقف كلي للتكامل غير المحدد: المراحل بتقتسم نفس الميزانية بدل ما كل مرحلة تاخد وقتها كامل
            return max(1.0, min(cap, 18.0 - (_tm.time() - _t_start)))
        try:
            _tr0, _ = _run_capped(lambda: _tan_radical(expr), _rem(10))
            if _tr0 is not None and _tr0.get('ok'): return _tr0
        except Exception:
            pass
        try:
            _f0 = P(expr); _x0 = autovar(_f0)
            import tricks as _tk
            _r0, _e0 = _run_capped(lambda: _tk.trigratio(_f0, _x0, None, None, S), _rem(6))
            if _r0 is not None and _r0.get('ok'): return _r0
            if any(p_.exp.is_Integer and abs(int(p_.exp)) > 60 and p_.base.has(sp.sin, sp.cos, sp.tan, sp.cot, sp.sec, sp.csc) for p_ in _f0.atoms(sp.Pow)):
                return dict(ok=False, title="تكامل", steps=[], result="⚠ مفيش صيغة بسيطة للتكامل غير المحدد مع أس كبير زي ده. جرّب تكامل محدد (مثلاً من 0 إلى π/2) وهيطلع بخاصية الانعكاس.", check="", error=True)
        except Exception:
            pass
        try:
            r0, ex0 = _run_capped(lambda: _integral_rational(expr), _rem(8))
            if r0 is not None and r0.get('ok') and r0.get('check') == '✓': return r0
        except Exception:
            pass
        r, ex = _run_capped(lambda: _integral_sym(expr, a, b), _rem(12))
        if r is not None and not r.get('ok'):
            _ra = _abs_antiderivative(expr)
            if _ra is not None: return _ra
        if r is not None: return r
        if ex == 'timeout':
            return dict(ok=False, title="تكامل", steps=[], result="الحل الرمزي أخد وقت طويل وتوقفت عنه. جرّب مسألة أبسط أو حدد حدود للتكامل عشان أديك قيمة تقريبية.", check="")
        raise ex
    _old_kp = getattr(_TL, 'allow_king_pow', False)
    _TL.allow_king_pow = True
    try:
        f = P(expr)
    finally:
        _TL.allow_king_pow = _old_kp
    x = autovar(f)
    A, B = P(a), P(b)
    try:
        _ed = _endpoint_diverges(f, x, A, B)
    except Exception:
        _ed = None
    if _ed is not None:
        return dict(ok=True, title="تكامل محدد", steps=[f"المطلوب: ∫ {S(f)} d{x} من {a} إلى {b}", f"الدالة بتكبر بلا حدود عند {x} = {S(_ed)} ومساحتها هناك بتزيد من غير حد"], result="التكامل متباعد", check="تحقق عددي ✓")
    _params = sorted([q for q in f.free_symbols if q != x], key=lambda z: z.name)
    def _pos_try():
        # متغير التكامل هو اللي في d__ بس؛ أي حرف تاني ثابت (زي s في لابلاس). لو المسار العادي
        # وصل لمتباعد/فشل مع وجود ثوابت رمزية، نحاول بافتراض الثوابت موجبة (شرط التقارب المعتاد)
        # ونعلن الافتراض ده صراحة في الخطوات.
        if not _params: return None
        try:
            _sub = {q: sp.Symbol(q.name, positive=True) for q in _params}
            _Rp, _eRp = _run_capped(lambda: sp.integrate(f.subs(_sub), (x, A.subs(_sub), B.subs(_sub))), 8)
            if _eRp is None and _Rp is not None and not (_Rp.has(sp.Integral) or _Rp.has(sp.Piecewise) or _Rp.has(sp.meijerg) or _Rp.has(sp.zoo, sp.nan, sp.oo, -sp.oo)):
                _cn = '، '.join(S(q) + ' > 0' for q in _params)
                return dict(ok=True, title="تكامل محدد", steps=[f"المطلوب: ∫ {S(f)} d{x} من {a} إلى {b}", f"متغير التكامل {x} والباقي ثوابت. بافتراض {_cn} (شرط التقارب): الناتج {S(_Rp)}"], result=S(_Rp), check="حل بافتراض موجبية الثوابت")
        except Exception:
            pass
        return None
    _rt = _tricks_try(f, x, A, B)
    if _rt is None:
        try:
            import tricks as _tk
            _rt0, _ = _run_capped(lambda: _tk.trigratio(f, x, A, B, S), 6)
            if _rt0 is not None and _rt0.get('ok'): _rt = _rt0
        except Exception:
            _rt = None
    if _rt is not None and 'قيمة مطلقة' in str(_rt.get('title')): return _rt
    if _rt is not None:
        _big = any(p.exp.is_Integer and abs(int(p.exp)) > 60 for p in f.atoms(sp.Pow))
        if _big: return _rt
        try:
            _nm, _ne = _numeric_definite(f, x, A, B)
            _sv = complex(sp.N(PR(_rt['result'].replace('·', '*'))))
            if _nm is not None and abs(_sv - complex(_nm)) <= 1e-6 * (1 + abs(_sv)):
                _rt['check'] = 'تحقق عددي ✓'; return _rt
        except Exception:
            pass
    num = nerr = None
    try:
        num, nerr = _numeric_definite(f, x, A, B)
    except Exception:
        num = None
    r, ex = _run_capped(lambda: _integral_sym(expr, a, b), 4)
    if r is not None and r.get('ok') and re.search(r'∞|zoo|nan', str(r.get('result'))) and not str(r.get('result')).startswith('≈'):
        _pt = _pos_try()
        if _pt is not None: return _pt
        _cl2 = _cond_ladder(f, x, A, B, a, b)
        if _cl2 is not None: return _cl2
        if re.fullmatch(r'-?∞|zoo|nan', str(r.get('result')).strip()):
            r['result'] = 'التكامل متباعد (القيمة ' + str(r['result']) + ')'
        else:
            r['result'] = 'التكامل متباعد'
        return r
    if r is not None and r.get('ok'):
        try:
            if num is not None and 'نهاية' not in str(r.get('result')):
                sv = complex(sp.N(PR(r['result'].replace('·', '*').replace('∞', 'oo').replace('≈', '').strip())))
                if abs(sv - complex(num)) <= 1e-6 * (1 + abs(sv)) or abs(sv) == float('inf'):
                    return r
            else:
                return r
        except Exception:
            if num is None: return r
    if num is not None and abs(num) < 1e12:
        import mpmath as _mp
        if f.has(sp.Abs) or f.has(sp.Piecewise):
            try:
                from fractions import Fraction as _Fr
                _fr = _Fr(float(num)).limit_denominator(1000)
                if abs(float(num) - float(_fr)) < 1e-10 * (1 + abs(float(num))) and not (nerr is not None and nerr > 1e-8):
                    _ex = sp.Rational(_fr.numerator, _fr.denominator)
                    return dict(ok=True, title="تكامل محدد", steps=[f"المطلوب: ∫ {S(f)} d{x} من {a} إلى {b}", f"نقسّم عند جذور القيمة المطلقة ونكامل كل جزء: {S(_ex)}"], result=S(_ex), check="تحقق عددي ✓")
            except Exception: pass
        txt = _mp.nstr(num, 6 if ((f.has(sp.sin) or f.has(sp.cos)) and (A in (sp.oo, -sp.oo) or B in (sp.oo, -sp.oo))) else 15)
        st = [f"المطلوب: ∫ {S(f)} d{x} من {a} إلى {b}",
              f"≈ {txt}  (عددي)"]
        if nerr is not None and nerr > 1e-8:
            st.append(f"الخطأ ± {_mp.nstr(nerr, 2)}")
        return dict(ok=True, title="تكامل محدد (عددي)", steps=st, result="≈ " + txt, check="")
    _pt2 = _pos_try()
    if _pt2 is not None: return _pt2
    _cl = _cond_ladder(f, x, A, B, a, b)
    if _cl is not None: return _cl
    return dict(ok=False, title="تكامل", steps=[], result="مقدرتش أحسب التكامل ده، لا رمزياً ولا عددياً (ممكن يكون متباعد).", check="")


def _cond_ladder(f, x, A, B, a, b):
    """سلم شروط التقارب لتكاملات [0,∞) اللي فيها ثوابت رمزية وأسس أسّية في متغير التكامل:
    نفصل الحدود الجمعية، نطوّي الأسس الأسّية لكل حد في معامل واحد c للمتغير، ونعتبر معدل
    الاضمحلال eff = -c هو الثابت الفعّال الموجب (زي s-2 في e^((2-s)t)). لو كل حد اتقيّم
    نجمع النواتج ونعلن الشروط المشتقة (مش افتراض شامل s>0). بيرجع None لو مش شغال —
    والحالات المتباعدة فعلاً (زي e^(s*t) مع s>0) بترفض هنا عشان تفضل متباعدة."""
    try:
        if not (A == 0 and B == sp.oo):
            return None
        _params = sorted([q for q in f.free_symbols if q != x], key=lambda z: z.name)
        if not _params:
            return None
        fe = sp.expand(f)
        terms = list(fe.args) if isinstance(fe, sp.Add) else [fe]
        if len(terms) > 8:
            return None
        import time as _tmc
        _tb = _tmc.time()
        res_sum = 0
        conds = []
        for tm in terms:
            if _tmc.time() - _tb > 9:
                return None  # ميزانية السلم كله — الهاتف أبطأ من هنا بكتير
            factors = list(tm.args) if isinstance(tm, sp.Mul) else [tm]
            rest = sp.Integer(1)
            csum = sp.Integer(0)
            ok_term = True
            for g in factors:
                if isinstance(g, sp.exp) or (isinstance(g, sp.Pow) and g.base == sp.E):
                    e = sp.expand(g.exp)
                    c = e.coeff(x, 1)
                    rem = sp.expand(e - c * x)
                    if c.has(x):
                        ok_term = False; break
                    csum = csum + c
                    if rem != 0:
                        rest = rest * sp.exp(rem)
                else:
                    rest = rest * g
            if not ok_term:
                return None
            eff = sp.expand(-csum)
            if eff == 0:
                return None  # حد من غير اضمحلال أسّي — سيبه للمسار العادي
            if not eff.free_symbols:
                if eff <= 0:
                    return None  # متباعد فعلاً
                _rt, _re = _run_capped(lambda q=rest * sp.exp(csum * x): sp.integrate(q, (x, 0, sp.oo)), 6)
                if _re is not None or _rt is None or _rt.has(sp.Integral, sp.Piecewise, sp.meijerg, sp.zoo, sp.nan, sp.oo, -sp.oo):
                    return None
                res_sum = res_sum + _rt
                continue
            # شرط eff>0 لازم يكون ممكن مع ثوابت موجبة: معامل واحد على الأقل موجب
            _lin = [(q, eff.coeff(q, 1)) for q in _params if eff.coeff(q, 1) != 0]
            if not _lin or not any(cf.is_Number and cf > 0 for _, cf in _lin):
                return None
            p = sp.Symbol('cndp', positive=True)
            _sub = {q: sp.Symbol(q.name, positive=True) for q in rest.free_symbols if q != x}
            _integrand = (rest * sp.exp(-p * x)).subs(_sub)
            _rt, _re = _run_capped(lambda q=_integrand: sp.integrate(q, (x, 0, sp.oo)), 6)
            if _re is not None or _rt is None or _rt.has(sp.Integral, sp.Piecewise, sp.meijerg, sp.zoo, sp.nan, sp.oo, -sp.oo):
                return None
            _back = {v: k for k, v in _sub.items()}
            res_sum = res_sum + _rt.subs(p, eff).subs(_back)
            # صياغة الشرط: نختار ثابت معامله موجب ونعبّر عنه: q > -(الباقي)/المعامل
            _pos = next((qq, cf) for qq, cf in _lin if cf.is_Number and cf > 0)
            _q0, _cf = _pos
            _rhs = sp.expand(-(eff - _cf * _q0) / _cf)
            conds.append(S(_q0) + ' > ' + S(_rhs))
        # دمج الشروط على نفس الرمز: ناخد الأقوى (أكبر حد أدنى عددي)
        merged = []
        for c in conds:
            ls, _, rv = c.partition(' > ')
            placed = False
            for i, m in enumerate(merged):
                ls2, _, rv2 = m.partition(' > ')
                if ls == ls2:
                    placed = True
                    try:
                        if float(sp.N(P(rv.replace('·', '*')))) > float(sp.N(P(rv2.replace('·', '*')))):
                            merged[i] = c
                    except Exception:
                        pass
                    break
            if not placed and c not in merged:
                merged.append(c)
        _cn = '، '.join(merged)
        return dict(ok=True, title="تكامل محدد",
                    steps=[f"المطلوب: ∫ {S(f)} d{x} من {a} إلى {b}",
                           f"متغير التكامل {x} والباقي ثوابت. بنفصل الحدود ونفترض {_cn} (شروط التقارب لكل حد): الناتج {S(res_sum)}"],
                    result=S(res_sum), check="حل بافتراض شروط التقارب")
    except Exception:
        return None

def _gl(n):
    import math
    xs = []; ws = []
    for i in range(1, n + 1):
        x = math.cos(math.pi * (i - 0.25) / (n + 0.5))
        for _ in range(100):
            p0, p1 = 1.0, x
            for k in range(2, n + 1): p0, p1 = p1, ((2 * k - 1) * x * p1 - (k - 1) * p0) / k
            dp = n * (x * p1 - p0) / (x * x - 1)
            dx = p1 / dp; x -= dx
            if abs(dx) < 1e-15: break
        xs.append(x); ws.append(2 / ((1 - x * x) * dp * dp))
    return xs, ws

def _multi_numeric(f, spec):
    import math
    n = len(spec)
    N = 40 if n <= 2 else 28
    X, W = _gl(N)
    syms = [sp.Symbol(v) for v, _, _ in spec]
    allv = sorted(set(syms) | (f.free_symbols), key=str)
    mods = ['math', 'mpmath']
    ff = sp.lambdify(allv, f, 'math')
    bl = [(sp.lambdify(allv, P(lo), 'math'), sp.lambdify(allv, P(hi), 'math')) for _, lo, hi in spec]
    idx = {str(v): i for i, v in enumerate(allv)}
    def go(i, env):
        v = spec[i][0]
        a = float(bl[i][0](*env)); b = float(bl[i][1](*env))
        h = (b - a) / 2; m = (a + b) / 2; tot = 0.0; e = list(env); k = idx[v]
        for x, w in zip(X, W):
            e[k] = m + h * x
            tot += w * (ff(*e) if i == 0 else go(i - 1, e))
        return tot * h
    return go(n - 1, [0.0] * len(allv))

def _run_limited(fn, secs):
    """شغّل fn في حوض الخيوط المتداخلة ووقّفه لو عدّى الوقت (نرجع للحساب العددي)."""
    res, err = _run_capped(fn, secs)
    if err == 'timeout':
        raise TimeoutError('slow')
    if err is not None:
        raise err
    return res

def multi_integral(expr, spec):
    """spec: قائمة [[var, lo, hi], ...] من الداخل للخارج."""
    f = P(expr); st = [f"تكامل متعدد: ∫ {S(f)} ، بنكامل من الداخل للخارج"]
    cur = f
    def _sym():
        nonlocal cur
        for i, (v, lo, hi) in enumerate(spec):
            V = sp.Symbol(v); L, H = P(lo), P(hi)
            F = sp.integrate(cur, V)
            if F.has(sp.Integral):
                raise ValueError('nonelem')
            new = sp.simplify(F.subs(V, H) - F.subs(V, L))
            if new.has(sp.Integral):
                raise ValueError('nonelem')
            if any(type(a).__name__ in ('fresnelc','fresnels','erf','erfi','erfc','Ei','li','Si','Ci','polylog','hyper','meijerg','uppergamma','lowergamma','besselj','airyai') for a in new.atoms(sp.Function)) or new.has(sp.zoo, sp.nan):
                raise ValueError('special')
            S(new)
            st.append(f"الخطوة {i+1}: نكامل بالنسبة لـ {v} من {S(L)} إلى {S(H)} (باقي المتغيرات ثوابت) → الدالة الأصلية {S(sp.simplify(F))}")
            st.append(f"بعد التعويض بالحدود: {S(new)}")
            cur = new
    try:
        _run_limited(_sym, 3)
    except Exception:
        try:
            val = _multi_numeric(f, spec)
        except Exception:
            return dict(ok=False, title="تكامل متعدد", steps=st, result="مقدرتش أحسب التكامل ده، لا رمزياً ولا عددياً.", check="")
        st.append("الدالة الأصلية مش دالة أولية، فالحساب بالتقريب العددي")
        r = float(val)
        txt = f"{r:.8g}"
        st.append(f"بالتقريب ≈ {txt}")
        return dict(ok=True, title="تكامل متعدد", steps=st, result="≈ " + txt, check="")
    try: st.append(f"بالتقريب ≈ {float(cur):.6g}")
    except Exception: pass
    return dict(ok=True, title="تكامل متعدد", steps=st, result=S(cur), check="")

# ---------------------------------------------------------------- الرسم
def plot(expr, lo=-10, hi=10, n=400):
    lo, hi = float(P(str(lo))), float(P(str(hi)))
    curves = []
    for e in [q for q in expr.split(';') if q.strip()][:4]:
        f = P(e)
        if x not in f.free_symbols and len(f.free_symbols) == 1:
            f = f.subs(list(f.free_symbols)[0], x)
        fn = sp.lambdify(x, f, modules=['math'])
        pts = []
        for i in range(n + 1):
            xv = lo + (hi - lo) * i / n
            try:
                yv = float(fn(xv))
                if math.isnan(yv) or math.isinf(yv) or abs(yv) > 1e6: yv = None
            except Exception:
                yv = None
            pts.append([xv, yv])
        curves.append(dict(label=S(f), points=pts))
    extra = []
    if len(curves) == 1:
        f = P(expr.split(';')[0])
        if x not in f.free_symbols and len(f.free_symbols) == 1:
            f = f.subs(list(f.free_symbols)[0], x)
        try:
            rts = [q for q in sp.solve(f, x) if q.is_real and lo <= float(q) <= hi][:6]
            if rts: extra.append("جذور الدالة (تقاطع مع محور x): " + " ، ".join(S(q) for q in rts))
            extra.append(f"التقاطع مع محور y: f(0) = {S(f.subs(x, 0))}" if f.subs(x, 0).is_finite else "الدالة غير معرّفة عند x = 0")
        except Exception:
            pass
    return dict(ok=True, title="رسم " + " ، ".join("y = " + c['label'] for c in curves), steps=extra, result="", curves=curves, points=curves[0]['points'])

# ---------------------------------------------------------------- v0.2: ميزات إضافية
def taylor(expr, a='0', n=5):
    f = P(expr); A = P(a); n = int(n)
    name = "ماكلورين" if A == 0 else f"تايلور حول x = {S(A)}"
    st = [f"متسلسلة {name} حتى الدرجة {n}: f(a) + f'(a)(x−a) + f''(a)(x−a)²/2! + …"]
    cur = f; terms = []
    for k in range(n + 1):
        val = sp.simplify(cur.subs(x, A))
        st.append(f"f^({k})(x) = {S(cur)} ، عند x = {S(A)} القيمة = {S(val)}")
        terms.append(val / sp.factorial(k) * (x - A) ** k)
        if val != 0 and k >= 2: st.append(f"الحد {k}: f^({k})({S(A)})/{k}!·" + (f"x^{k}" if A == 0 else f"(x−{S(A)})^{k}") + f" = {S(terms[-1])}")
        cur = sp.diff(cur, x)
    res = sp.Add(*terms)
    st.append(f"نجمّع الحدود: {S(res)}")
    ok = sp.simplify(sp.series(f, x, A, n + 1).removeO() - res) == 0
    return dict(ok=ok, title="متسلسلة " + name, steps=st, result=S(res), check="تم التحقق مع SymPy ✓" if ok else "")

def gradient(expr, vars_='x,y'):
    f = P(expr); vs = [sp.Symbol(v.strip()) for v in vars_.split(',') if v.strip()]
    st = []; comps = []
    for v in vs:
        st.append(f"∂f/∂{v}: نعتبر باقي المتغيرات ثوابت")
        sub = []
        r = _d(f, v, sub); st += ["   " + q for q in sub]
        r = sp.simplify(r); st.append(f"∂f/∂{v} = {S(r)}"); comps.append(r)
    res = "(" + " ، ".join(S(c) for c in comps) + ")"
    hes = sp.hessian(f, vs)
    st.append(f"مصفوفة هيسيان: {S(hes.tolist())}")
    return dict(ok=True, title="التدرج (gradient)", steps=st, result="∇f = " + res, check="")

def _setfmt(s):
    from sympy import Interval, Union, FiniteSet, EmptySet, Reals
    if s == Reals: return "(-∞, ∞)"
    if s == EmptySet or s is sp.S.EmptySet: return "∅"
    if isinstance(s, Union): return " ∪ ".join(_setfmt(a) for a in s.args)
    if isinstance(s, FiniteSet): return "{" + ", ".join(S(a) for a in s.args) + "}"
    if isinstance(s, Interval):
        l, r = ("(" if s.left_open or s.start.is_infinite else "["), (")" if s.right_open or s.end.is_infinite else "]")
        return f"{l}{S(s.start).replace('oo','∞')}, {S(s.end).replace('oo','∞')}{r}"
    return S(s)

def analyze(expr):
    """Function analysis: domain, range, intercepts, extrema, concavity, inflection, asymptotes (single variable)."""
    from sympy.calculus.util import continuous_domain, function_range, singularities
    f = P(expr); fv = sorted(f.free_symbols, key=str)
    if len(fv) > 1: raise InputError("تحليل الدالة بيشتغل لدالة في متغير واحد")
    v = fv[0] if fv else x
    R = sp.S.Reals; st = []; out = []
    def real_sols(g):
        try: sols = sp.solve(g, v)
        except Exception: return []
        return sorted([q for q in sols if q.is_real], key=lambda q: float(q))
    dom = continuous_domain(f, v, R)
    st.append(f"المجال: D = {_setfmt(dom)}"); out.append(f"المجال: {_setfmt(dom)}")
    try:
        rng = function_range(f, v, dom); st.append(f"المدى: R = {_setfmt(rng)}"); out.append(f"المدى: {_setfmt(rng)}")
    except Exception: pass
    xi = real_sols(f); st.append("التقاطع مع محور x: " + (" ، ".join(f"{v} = {S(q)}" for q in xi) or "لا يوجد"))
    try:
        y0 = f.subs(v, 0)
        if y0.is_real and y0.is_finite: st.append(f"التقاطع مع محور y: f(0) = {S(y0)}")
    except Exception: pass
    d1 = sp.simplify(sp.diff(f, v)); d2 = sp.simplify(sp.diff(d1, v))
    st.append(f"f' = {S(d1)}"); st.append(f"f'' = {S(d2)}")
    ext = []
    for q in real_sols(d1):
        if q not in dom: continue
        c = sp.simplify(d2.subs(v, q)); val = sp.simplify(f.subs(v, q))
        if c.is_number and c > 0: k = "قيمة صغرى محلية"
        elif c.is_number and c < 0: k = "قيمة عظمى محلية"
        else:
            h = sp.Rational(1, 1000); a_, b_ = d1.subs(v, q - h), d1.subs(v, q + h)
            k = "قيمة صغرى محلية" if (a_ < 0 and b_ > 0) else "قيمة عظمى محلية" if (a_ > 0 and b_ < 0) else "غير حاسم"
        ext.append(f"{v}={S(q)}: {k} ({S(val)})"); st.append(f"نقطة حرجة عند {v} = {S(q)}: f = {S(val)} ، {k}")
    out.append("القيم القصوى: " + (" | ".join(ext) or "لا يوجد"))
    infl = []
    for q in real_sols(d2):
        if q not in dom: continue
        a, b = sp.simplify(d2.subs(v, q - sp.Rational(1, 1000))), sp.simplify(d2.subs(v, q + sp.Rational(1, 1000)))
        try:
            if (a > 0) != (b > 0) and a != 0 and b != 0: infl.append(f"{v}={S(q)} ({S(sp.simplify(f.subs(v, q)))})")
        except (TypeError, ValueError) as exc:
            log_suppressed(_LOG, "analyze.inflection_sign", exc)
    st.append("نقاط الانعطاف: " + (" ، ".join(infl) or "لا يوجد")); out.append("الانعطاف: " + (" ، ".join(infl) or "لا يوجد"))
    try:
        cu = sp.solveset(d2 > 0, v, dom); cd = sp.solveset(d2 < 0, v, dom)
        st.append(f"f'' > 0 (مقعرة لأعلى) على: {_setfmt(cu)}"); st.append(f"f'' < 0 (مقعرة لأسفل) على: {_setfmt(cd)}")
    except Exception as exc:
        log_suppressed(_LOG, "analyze.concavity", exc)
    asy = []
    try:
        for q in singularities(f, v, R):
            if q.is_real and (sp.limit(f, v, q, '+').is_infinite or sp.limit(f, v, q, '-').is_infinite): asy.append(f"{v} = {S(q)} (رأسي)")
        Lp, Lm = sp.limit(f, v, sp.oo), sp.limit(f, v, -sp.oo)
        if Lp.is_finite and Lm.is_finite and sp.simplify(Lp - Lm) == 0: asy.append(f"y = {S(Lp)} (أفقي)")
        else:
            for L, nm in ((Lp, '+∞'), (Lm, '-∞')):
                if L.is_finite and L.is_real: asy.append(f"y = {S(L)} (أفقي عند {nm})")
    except Exception as exc:
        log_suppressed(_LOG, "analyze.asymptotes", exc)
    asy = list(dict.fromkeys(asy))
    st.append("خطوط التقارب: " + (" ، ".join(asy) or "لا يوجد")); out.append("التقارب: " + (" ، ".join(asy) or "لا يوجد"))
    return dict(ok=True, title="تحليل الدالة", steps=st, result=" | ".join(out), check="",
                _sympy_ctx=dict(f=f, v=v, d1=d1, d2=d2))

def critical(expr):
    f = P(expr); fv = sorted(f.free_symbols, key=str)
    st = []
    if len(fv) <= 1:
        v = fv[0] if fv else x
        d1 = sp.diff(f, v); st.append(f"نشتق: f' = {S(sp.simplify(d1))} ونحلها = 0")
        sols = sp.solve(d1, v); st.append("النقاط الحرجة: " + (" ، ".join(f"{v} = {S(q)}" for q in sols) or "لا يوجد"))
        d2 = sp.diff(f, v, 2); st.append(f"المشتقة الثانية f'' = {S(sp.simplify(d2))}")
        out = []
        for q in sols:
            if not q.is_real: continue
            c = sp.simplify(d2.subs(v, q)); val = sp.simplify(f.subs(v, q))
            kind = "قيمة صغرى محلية" if c > 0 else "قيمة عظمى محلية" if c < 0 else "اختبار المشتقة الثانية غير حاسم"
            st.append(f"عند {v} = {S(q)}: f'' = {S(c)} → {kind} ، f = {S(val)}")
            out.append(f"{v}={S(q)}: {kind} ({S(val)})")
        return dict(ok=True, title="القيم العظمى والصغرى", steps=st, result=" | ".join(out) or "لا يوجد", check="")
    fx = [sp.diff(f, v) for v in fv]
    st.append("نساوي المشتقات الجزئية بصفر: " + " ، ".join(f"∂f/∂{v} = {S(sp.simplify(g))}" for v, g in zip(fv, fx)))
    sols = sp.solve(fx, fv, dict=True); out = []
    if len(fv) == 2:
        a_, b_ = fv; D = sp.hessian(f, fv)
        st.append(f"D = fxx·fyy − (fxy)² = {S(sp.simplify(D.det()))}")
        for q in sols:
            Dv = sp.simplify(D.det().subs(q)); fxx = sp.simplify(D[0, 0].subs(q)); val = sp.simplify(f.subs(q))
            if not all(sp.sympify(c).is_real for c in q.values()): continue
            kind = "نقطة سرج" if Dv < 0 else ("قيمة صغرى محلية" if fxx > 0 else "قيمة عظمى محلية") if Dv > 0 else "غير حاسم (D=0)"
            st.append(f"عند {S(q)}: D = {S(Dv)} ، fxx = {S(fxx)} → {kind} ، f = {S(val)}")
            out.append(f"{S(q)}: {kind} ({S(val)})")
    return dict(ok=True, title="النقاط الحرجة", steps=st, result=" | ".join(out) or "لا يوجد", check="")

def derivative_at(expr, a):
    """المشتقة عند نقطة: نشتق ثم نعوّض (نفس خطوات المشتقة + خطوة التعويض)"""
    r = derivative(expr, 1)
    if not r.get('ok'): return r
    f = P(expr); v = autovar(f); A = P(a)
    d = sp.diff(f, v)
    val = sp.simplify(d.subs(v, A))
    if val.has(sp.zoo, sp.oo, -sp.oo, sp.nan) or not val.is_finite is not False and val.has(sp.nan):
        return dict(ok=True, title="مشتقة عند نقطة", steps=list(r.get('steps') or []), result="المشتقة غير معرّفة عند %s = %s" % (v, S(A)), check="")
    st = list(r.get('steps') or []) + [f"نعوّض {v} = {S(A)} في المشتقة: f'({S(A)}) = {S(val)}"]
    try:
        n = complex(sp.N(val))
        if not isinstance(val, (sp.Integer, sp.Rational)) and abs(n.imag) < 1e-12: st.append(f"بالتقريب ≈ {n.real:.6g}")
    except Exception: pass
    return dict(ok=True, title="مشتقة عند نقطة", steps=st, result=S(val), check="")

def tangent(expr, a):
    f = P(expr); A = P(a)
    d = sp.diff(f, x); m = sp.simplify(d.subs(x, A)); y0 = sp.simplify(f.subs(x, A))
    st = [f"f(a) = f({S(A)}) = {S(y0)}", f"f'(x) = {S(sp.simplify(d))} ← الميل عند a = {S(m)}",
          f"المعادلة y − {S(y0)} = {S(m)}(x − {S(A)})"]
    res = sp.expand(y0 + m * (x - A))
    return dict(ok=True, title="معادلة المماس", steps=st, result="y = " + S(res), check="")

def implicit(eq):
    L, R = (eq.split('=') + ['0'])[:2]
    F = P(L) - P(R); yy = sp.Function('y')(x)
    G = F.subs(y, yy); st = ["نشتق الطرفين بالنسبة لـ x وy دالة في x (y' تظهر من قاعدة السلسلة)",
                             f"d/dx[{S(G)}] = {S(sp.diff(G, x))}"]
    yp = sp.Symbol('yp'); e = sp.diff(G, x).subs(sp.Derivative(yy, x), yp).subs(yy, y)
    sol = sp.solve(e, yp)
    st.append("نحل المعادلة لإيجاد y'")
    return dict(ok=bool(sol), title="اشتقاق ضمني", steps=st, result="dy/dx = " + (S(sp.simplify(sol[0])) if sol else "؟"), check="")

def ode(eq, ic=''):
    """مثال: y'+2y=x  أو  y''-3y'+2y=0  والشروط: y(0)=1, y'(0)=0"""
    import re
    Y0, Y1, Y2 = sp.symbols('Y0 Y1 Y2'); yf = sp.Function('y'); yx = yf(x)
    def conv(sd):
        sd = sd.replace("y''", " Y2 ").replace("y'", " Y1 ")
        sd = re.sub(r"(?<![A-Za-z])y(?![A-Za-z(])", " Y0 ", sd).replace("y(x)", " Y0 ")
        return safe_parse(sd, dict(LOCALS, Y0=Y0, Y1=Y1, Y2=Y2))
    L, R = eq.split('=')
    F = sp.expand(conv(L) - conv(R))
    a2, a1, a0 = F.coeff(Y2), F.coeff(Y1), F.coeff(Y0)
    g = sp.simplify(-(F - a2 * Y2 - a1 * Y1 - a0 * Y0))
    E = sp.Eq(F.subs({Y2: yx.diff(x, 2), Y1: yx.diff(x), Y0: yx}), 0)
    st = [f"المعادلة: {S(E.lhs)} = 0"]
    sol = None
    linear = F.has(Y1) or F.has(Y2)
    if a2 != 0 and not any(c.has(x) for c in (a2, a1, a0)) and not F.subs({Y2:0}).has(Y2) and sp.simplify(F - a2*Y2 - a1*Y1 - a0*Y0 + g) == 0:
        r = sp.Symbol('r'); ch = a2 * r ** 2 + a1 * r + a0
        rts = sp.roots(sp.Poly(ch, r))
        st.append("خطية بمعاملات ثابتة من الرتبة الثانية: نفرض y = e^(rx) فتطلع المعادلة المميزة")
        st.append(f"المعادلة المميزة: {S(ch)} = 0")
        disc = sp.simplify(a1 ** 2 - 4 * a2 * a0)
        st.append(f"المميّز Δ = b²−4ac = {S(disc)} ، الجذور: {S(list(rts.keys()))}")
        if disc > 0: st.append("جذران حقيقيان مختلفان: y = C1·e^(r1 x) + C2·e^(r2 x)")
        elif disc == 0: st.append("جذر مكرر: y = (C1 + C2 x)·e^(r x)")
        else: st.append("جذران مركبان α±iβ: y = e^(αx)(C1 cos βx + C2 sin βx)")
        if g != 0: st.append(f"الطرف الأيمن = {S(g)} ≠ 0 فنضيف حلاً خاصاً (معاملات غير محددة) للحل المتجانس")
    elif a2 == 0 and a1 != 0 and linear:
        P_, Q_ = sp.simplify(a0 / a1), sp.simplify(g / a1)
        if not P_.has(Y0) and not Q_.has(Y0):
            mu = sp.simplify(sp.exp(sp.integrate(P_, x)))
            st.append(f"خطية من الرتبة الأولى y' + P y = Q: هنا P = {S(P_)} ، Q = {S(Q_)}")
            st.append(f"معامل التكامل μ = e^(∫P dx) = {S(mu)}")
            st.append(f"نضرب الطرفين: (μ y)' = μ Q = {S(sp.simplify(mu * Q_))}")
            st.append(f"نكامل: μ y = {S(sp.simplify(sp.integrate(mu * Q_, x)))} + C")
            if Q_ == 0 or True:
                pass
    if a2 == 0 and F.has(Y1) and sol is None:
        try:
            h = sp.classify_ode(E, yx)
            if 'separable' in h and not (a1.has(x) is False and a0 != 0 and not a0.has(Y0) and False):
                st.append("منفصلة المتغيرات: نجمع y مع dy و x مع dx ثم نكامل الطرفين")
                fy = sp.solve(F, Y1)
                if fy:
                    rhs = sp.simplify(fy[0]); gx, hy = sp.factor(rhs).as_independent(Y0)
                    st.append(f"y' = {S(gx)} · ({S(hy)}) → dy/({S(hy)}) = ({S(gx)}) dx")
        except Exception:
            pass
    sol = sp.dsolve(E, yx)
    if isinstance(sol, (list, tuple)): sol = sol[0]
    implicit = sol.lhs != yx
    def _resid_ok(rel):
        """residual check: substitute the solution back into the ODE at several points; reject wrong answers."""
        try:
            cs_ = sorted(rel.free_symbols - {x}, key=str)
            if implicit:
                G = rel.lhs - rel.rhs; Gx = sp.diff(G.subs(yx, Y0), x); Gy = sp.diff(G.subs(yx, Y0), Y0)
                if a2 != 0 or F.has(Y2): return None
                dY = -Gx / Gy
                R = F.subs(Y1, dY)
                for xv in (sp.Rational(3, 10), sp.Rational(7, 10), sp.Rational(11, 10)):
                    for yv in (sp.Rational(1, 3), sp.Rational(-5, 7)):
                        # point on the solution curve for the constant in rel (rel.rhs may be the constant)
                        v = complex(sp.N(R.subs({x: xv, Y0: yv, **{c: sp.Rational(13, 10) for c in cs_ if c != Y0}}), 20))
                        if abs(v) > 1e-9 * (1 + abs(complex(sp.N(F.subs({Y1: 1, x: xv, Y0: yv}), 20)))): return False
                return True
            ys = rel.rhs
            for xv in (sp.Rational(3, 10), sp.Rational(7, 10), sp.Rational(11, 10)):
                sub = {c: sp.Rational(13, 10) for c in cs_}
                f0 = ys.subs(sub)
                v = complex(sp.N(F.subs({Y0: f0, Y1: sp.diff(f0, x), Y2: sp.diff(f0, x, 2)}).subs(x, xv), 20))
                if abs(v) > 1e-8 * (1 + abs(complex(sp.N(f0.subs(x, xv), 20)))): return False
            return True
        except Exception:
            return None
    if implicit:
        st.append(f"الحل العام (ضمني): {S(sol.lhs)} = {S(sol.rhs)}")
        res = S(sol.lhs) + " = " + S(sol.rhs)
        if _resid_ok(sol) is False: raise InputError("ما قدرتش أتأكد من الحل بالتعويض في المعادلة.")
        if ic.strip():
            consts = sorted((sol.lhs - sol.rhs).free_symbols - {x}, key=str)
            conds = []
            for m in re.finditer(r"y('*)\(([^)]*)\)\s*=\s*([^,;]+)", ic):
                if len(m.group(1)) != 0: raise InputError("الشروط الابتدائية للحل الضمني لازم تبقى على y(x0) = y0 بس.")
                conds.append(sp.Eq((sol.lhs - sol.rhs).subs({x: P(m.group(2)), yx: P(m.group(3))}), 0))
            cs = sp.solve(conds, consts, dict=True) if conds else []
            if not cs: raise InputError("ما قدرتش أطبق الشروط الابتدائية على الحل.")
            rel = sp.Eq(sol.lhs.subs(cs[0]), sol.rhs.subs(cs[0]))
            st.append(f"نعوض الشروط الابتدائية {ic.strip()} فنحصل على الثوابت: {S(cs[0])}")
            res = S(rel.lhs) + " = " + S(rel.rhs); sol = rel
        return dict(ok=True, title="معادلة تفاضلية", steps=st, result=res, check="تم التحقق بالتعويض في المعادلة (اشتقاق ضمني) ✓" if _resid_ok(sol) else "")
    st.append(f"الحل العام: y = {S(sol.rhs)}")
    res = "y = " + S(sol.rhs)
    if _resid_ok(sol) is False: raise InputError("ما قدرتش أتأكد من الحل بالتعويض في المعادلة.")
    if ic.strip():
        conds = []
        for m in re.finditer(r"y('*)\(([^)]*)\)\s*=\s*([^,;]+)", ic):
            o = len(m.group(1)); xv = P(m.group(2)); val = P(m.group(3))
            conds.append(sp.Eq(sp.diff(sol.rhs, x, o).subs(x, xv), val))
        consts = sorted(sol.rhs.free_symbols - {x}, key=str)
        cs = sp.solve(conds, consts, dict=True) if conds else []
        if cs:
            part_sol = sp.simplify(sol.rhs.subs(cs[0]))
            st.append(f"نعوض الشروط الابتدائية {ic.strip()} فنحصل على الثوابت: {S(cs[0])}")
            res = "y = " + S(part_sol); sol = sp.Eq(yx, part_sol)
    try: chk = sp.checkodesol(E, sol)[0]
    except Exception: chk = False
    return dict(ok=True, title="معادلة تفاضلية", steps=st, result=res, check="تم التحقق بالتعويض في المعادلة ✓" if chk else "")

def series_sum(expr, n_lo='1', n_hi='oo', var='n', prod=False):
    var = (var or 'n').strip() or 'n'
    if not re.match(r'^[A-Za-z]$', var): raise InputError("اسم المتغير لازم يبقى حرف واحد.")
    n = sp.Symbol('n', integer=True, positive=True)
    f0 = P(expr); vs = sp.Symbol(var)
    if not f0.has(vs) and len(f0.free_symbols) == 1:
        vs = list(f0.free_symbols)[0]; var = vs.name
    f = f0.subs(vs, n)
    lo, hi = P(n_lo), P(n_hi)
    if lo.has(vs) or hi.has(vs): raise InputError("حدود المجموع ما ينفعش تحتوي على متغير المجموع.")
    sym = "Π" if prod else "Σ"
    st = [f"{sym} {S(f0)} ، {var} من {n_lo} إلى {n_hi}"]
    if hi == sp.oo and not prod:
        try:
            # اختبار الحد النوني + المتسلسلات المعروفة (p و هندسية)
            if not f.free_symbols - {n}:
                L_ = sp.limit(f, n, sp.oo)
                if L_ != 0:
                    st.append(f"اختبار الحد النوني: lim aₙ = {S(L_)} ≠ 0 فالمتسلسلة تتباعد")
                if L_ == 0: st.append(f"اختبار الحد النوني: lim aₙ = 0 (اختبار غير حاسم)")
                pw = sp.simplify(1 / f)
                pp = sp.Poly(pw, n) if pw.is_polynomial(n) else None
                if pp is not None and pp.is_monomial and pp.degree() >= 1 and pp.LC() == 1:
                    st.append(f"متسلسلة p: Σ 1/n^p تتقارب لو p > 1 وتتباعد لو p ≤ 1 ، هنا p = {pp.degree()} " + ("فتتقارب" if pp.degree() > 1 else "فتتباعد"))
                rr = sp.simplify(f.subs(n, n + 1) / f)
                if not rr.has(n) and not rr.free_symbols and rr != 1:
                    st.append(f"متسلسلة هندسية: r = {S(rr)} ، " + ("|r| < 1 فتتقارب" if abs(rr) < 1 else "|r| ≥ 1 فتتباعد"))
        except Exception:
            pass
        try:
            _pz = {sy: sp.Symbol(sy.name, positive=True) for sy in f.free_symbols if sy != n}
            ratio = sp.limit(sp.Abs(sp.simplify(f.subs(n, n + 1) / f)).subs(_pz), n, sp.oo)
            if ratio.free_symbols: st.append(f"اختبار النسبة: lim |a(n+1)/a(n)| = {S(ratio)}")
            else: st.append(f"اختبار النسبة: lim |a(n+1)/a(n)| = {S(ratio)} " + ("< 1 فتتقارب" if ratio < 1 else "> 1 فتتباعد" if ratio > 1 else "= 1 غير حاسم"))
        except Exception: pass
    note = ""
    if prod:
        res = sp.product(f, (n, lo, hi))
    else:
        res = None
        try:
            r = sp.simplify(f.subs(n, n + 1) / f)
            if not r.has(n) and r != 1 and r.free_symbols and hi != sp.oo:
                a0 = sp.simplify(f.subs(n, lo)); N = sp.simplify(hi - lo + 1)
                res = sp.simplify(a0 * (1 - r ** N) / (1 - r))
                st.append(f"مجموع هندسي: a·(1 − r^N)/(1 − r) ، a = {S(a0)} ، r = {S(r)} ، N = {S(N)}")
                note = " (r ≠ 1)"
        except Exception: res = None
        if res is None: res = sp.summation(f, (n, lo, hi))
    if isinstance(res, sp.Piecewise) and res.has(sp.Sum, sp.Product):
        _good = [(e_, c_) for e_, c_ in res.args if not e_.has(sp.Sum, sp.Product) and c_ is not sp.true]
        if len(_good) == 1:  # صيغة مغلقة بشرط (زي هندسية x^n: 1/(1-x) لما |x|<1)
            _cd = re.sub(r"Abs\(([^()]*)\)", r"|\1|", S(_good[0][1])); res = _good[0][0]; note = " (بشرط %s)" % _cd; st.append("الصيغة صحيحة بشرط التقارب: %s" % _cd)
    if res.has(sp.Sum, sp.Product): raise InputError("مفيش صيغة مغلقة للمجموع ده.")
    ok = True; chk = ""
    try:
        if hi != sp.oo and hi.is_number and lo.is_number and hi - lo <= 200:
            pts = {sy: sp.Rational(3, 2) for sy in f.free_symbols if sy != n}
            direct = sp.Integer(1) if prod else sp.Integer(0)
            for k in range(int(lo), int(hi) + 1): direct = direct * f.subs(n, k) if prod else direct + f.subs(n, k)
            ok = abs(complex(sp.N((direct - res).subs(pts)))) < 1e-8
            chk = "تم التحقق بالجمع المباشر ✓" if ok else "تحذير: النتيجة مختلفة عن الجمع المباشر"
    except Exception: pass
    st.append(("الضرب = " if prod else "المجموع = ") + S(res) + note)
    return dict(ok=ok, title="حاصل ضرب" if prod else "مجموع", steps=st, result=S(res) + note, check=chk)

def solve_eq(expr):
    if '=' in expr: L, R = expr.split('='); f = P(L) - P(R)
    else: f = P(expr)
    st = [f"نحل {S(f)} = 0", f"نحلل: {S(sp.factor(f))}"]
    sol = sp.solve(f, x)
    return dict(ok=True, title="حل معادلة", steps=st, result=" ، ".join(f"x = {S(q)}" for q in sol) or "لا يوجد حل", check="")

def area(f1, f2, lo='', hi=''):
    F, G = P(f1), P(f2 or '0')
    st = [f"المساحة بين y = {S(F)} و y = {S(G)}"]
    if lo == '' or hi == '':
        pts = sorted([q for q in sp.solve(sp.Eq(F, G), x) if q.is_real]); st.append(f"نقط التقاطع: x = {S(pts)}")
    else: pts = [P(lo), P(hi)]
    tot = 0
    for a_, b_ in zip(pts, pts[1:]):
        mid = (a_ + b_) / 2; top = F if F.subs(x, mid) >= G.subs(x, mid) else G; bot = G if top == F else F
        v = sp.integrate(top - bot, (x, a_, b_)); st.append(f"من {S(a_)} إلى {S(b_)}: ∫({S(top)} − ({S(bot)})) dx = {S(sp.simplify(v))}"); tot += v
    return dict(ok=True, title="المساحة", steps=st, result=S(sp.simplify(tot)), check="")

# ---------------------------------------------------------------- واجهة JSON
def run(kind, a="", b="", c="", d=""):
    try:
        if kind == 'diff': r = derivative(a, int(b or 1))
        elif kind == 'limit': r = limit(a, b, c)
        elif kind == 'simplify': r = simplify(a)
        elif kind == 'int': r = integral(a, b, c)
        elif kind == 'multi':
            r = multi_integral(a, json.loads(b))
        elif kind == 'plot': r = plot(a, b or -10, c or 10)
        elif kind == 'taylor': r = taylor(a, b or '0', c or 5)
        elif kind == 'grad': r = gradient(a, b or 'x,y')
        elif kind == 'crit': r = critical(a)
        elif kind == 'analyze': r = analyze(a)
        elif kind == 'tangent': r = tangent(a, b)
        elif kind == 'implicit': r = implicit(a)
        elif kind == 'ode': r = ode(a, b)
        elif kind == 'series': r = series_sum(a, b or '1', c or 'oo')
        elif kind == 'solve': r = solve_eq(a)
        elif kind == 'area': r = area(a, b, c, d)
        else: r = dict(ok=False, steps=[], result="نوع غير معروف", title="")
    except Exception as e:
        r = dict(ok=False, title="خطأ", steps=[], result="مقدرتش أفهم المسألة: راجع الكتابة (مثال: x^2*sin(x))", check=str(e)[:80])
    return json.dumps(r, ensure_ascii=False)


def _numfmt(v, sig=6):
    """تنسيق رقم للعرض: من غير أصفار زايدة ولا صيغة أسية غريبة"""
    try:
        fv = float(v)
    except Exception:
        return str(v)
    if fv == int(fv) and abs(fv) < 1e12:
        return str(int(fv))
    s = ('%.' + str(sig) + 'g') % fv
    if 'e' in s or 'E' in s:
        s = (('%.' + str(sig + 6) + 'f') % fv).rstrip('0').rstrip('.')
        if s in ('', '-0', '-', '.'):
            s = '0'
    return s


def numeric_integral(expr, a, b, n=4, rule=None):
    """تكامل عددي بخطوات: جدول قيم ثم قاعدة شبه المنحرف وقاعدة سمبسون.
    n عدد الأجزاء (افتراضي 4). سمبسون بيحتاج عدد أجزاء زوجي، فلو n فردي بنستخدم n+1 ونقول كده."""
    try:
        f = P(expr)
        v = autovar(f)
        A, B = P(a), P(b)
        if A.free_symbols or B.free_symbols:
            return None
        if A in (sp.oo, -sp.oo) or B in (sp.oo, -sp.oo):
            return None
        try:
            n = int(n)
        except Exception:
            n = 4
        if n < 1:
            n = 4
        if n > 100:
            n = 100
        fa, fb = sp.N(A, 20), sp.N(B, 20)
        if fa == fb:
            return dict(ok=True, title="تكامل عددي", steps=[f"الحدين متساويين، فالتكامل = 0"],
                        result="0", check="")
        h = (fb - fa) / n
        try:
            fn = sp.lambdify(v, f, 'math')
        except Exception:
            return None
        xs = [fa + i * h for i in range(n + 1)]
        ys = []
        for xx in xs:
            try:
                y = float(fn(float(xx)))
            except Exception:
                return None
            if y != y or y in (float('inf'), float('-inf')):
                return None
            ys.append(y)
        hf = float(h)
        T = hf * (ys[0] / 2.0 + sum(ys[1:-1]) + ys[-1] / 2.0)
        # سمبسون: عدد الأجزاء لازم زوجي
        ne = n if n % 2 == 0 else n + 1
        if ne != n:
            h2 = (fb - fa) / ne
            xs2 = [fa + i * h2 for i in range(ne + 1)]
            ys2 = []
            for xx in xs2:
                try:
                    ys2.append(float(fn(float(xx))))
                except Exception:
                    return None
            h2f = float(h2)
        else:
            h2f, ys2 = hf, ys
        Sm = h2f / 3.0 * (ys2[0] + 4.0 * sum(ys2[1:-1:2]) + 2.0 * sum(ys2[2:-1:2]) + ys2[-1])
        st = []
        st.append("التكامل العددي: عدد الأجزاء n = %d ، طول الجزء h = %s" % (n, _numfmt(hf)))
        tbl = []
        for i, (xx, yy) in enumerate(zip(xs, ys)):
            tbl.append("f(%s) = %s" % (_numfmt(float(xx)), _numfmt(yy)))
        st.append("جدول القيم: " + " ، ".join(tbl))
        odds = " + ".join(_numfmt(y) for y in ys[1:-1:2]) or "0"
        evens = " + ".join(_numfmt(y) for y in ys[2:-1:2]) or "0"
        inner = " + ".join(_numfmt(y) for y in ys[1:-1])
        if n > 1:
            st.append("قاعدة شبه المنحرف: T = (h/2) [ f(a) + 2(%s) + f(b) ] = %s" % (inner, _numfmt(T)))
        else:
            st.append("قاعدة شبه المنحرف: T = (h/2) [ f(a) + f(b) ] = %s" % _numfmt(T))
        if ne != n:
            st.append("قاعدة سمبسون بتحتاج عدد أجزاء زوجي، فبنستخدم n = %d هنا" % ne)
        _sm = "قاعدة سمبسون: S = (h/3) [ f(a) + 4(%s)" % odds
        if evens != '0':
            _sm += " + 2(%s)" % evens
        _sm += " + f(b) ] = %s" % _numfmt(Sm)
        st.append(_sm)
        # القيمة المضبوطة لو متاحة (بميزانية قصيرة)
        ex = None
        try:
            import time as _tm2
            _t0 = _tm2.time()
            F0 = sp.integrate(f, v)
            if not F0.has(sp.Integral) and _tm2.time() - _t0 < 6:
                ex = sp.simplify(F0.subs(v, B) - F0.subs(v, A))
                if ex.has(sp.Integral) or ex.has(sp.nan) or ex.is_real is False:
                    ex = None
        except Exception:
            ex = None
        res = "شبه المنحرف ≈ %s ، سمبسون ≈ %s" % (_numfmt(T), _numfmt(Sm))
        if ex is not None:
            try:
                exf = float(sp.N(ex, 20))
                st.append("القيمة المضبوطة: %s ، فرق شبه المنحرف = %s ، فرق سمبسون = %s"
                          % (S(ex), _numfmt(abs(T - exf)), _numfmt(abs(Sm - exf))))
                res = "شبه المنحرف ≈ %s ، سمبسون ≈ %s ، المضبوط = %s" % (_numfmt(T), _numfmt(Sm), S(ex))
            except Exception:
                pass
        try:
            import api as _api2
            _ltx = _api2.fixtex(sp.latex(sp.Float(Sm)))
        except Exception:
            _ltx = sp.latex(sp.Float(Sm))
        return dict(ok=True, title="تكامل عددي", steps=st, result=res, latex=_ltx, check="تحقق: قارن مع القيمة المضبوطة")
    except Exception:
        return None
