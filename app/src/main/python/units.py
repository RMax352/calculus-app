# -*- coding: utf-8 -*-
"""وحدات هندسية مع فحص الأبعاد (L, M, T, I, Θ)."""
import re
import sympy as sp
from fractions import Fraction

Z = (0, 0, 0, 0, 0)
def D(L=0, M=0, T=0, I=0, TH=0): return (L, M, T, I, TH)
def dadd(a, b): return tuple(p + q for p, q in zip(a, b))
def dsub(a, b): return tuple(p - q for p, q in zip(a, b))
def dmul(a, k): return tuple(p * k for p in a)

UNITS = {}
def u(names, factor, dim):
    if isinstance(factor, sp.Basic):
        val = factor
    elif isinstance(factor, int):
        val = sp.Integer(factor)
    elif isinstance(factor, str) and '/' in factor:
        num, den = factor.split('/', 1)
        val = sp.Rational(int(num), int(den))
    else:
        val = sp.Rational(factor)
    for n in names.split():
        UNITS[n] = (val, dim)
# طول
u('m', 1, D(L=1)); u('cm', sp.Rational(1, 100), D(L=1)); u('mm', sp.Rational(1, 1000), D(L=1)); u('km', 1000, D(L=1))
u('in inch', sp.Rational(254, 10000), D(L=1)); u('mile miles', sp.Rational(1609344, 1000), D(L=1)); u('mph', sp.Rational(44704, 100000), D(L=1, T=-1)); u('knot', sp.Rational(514444, 1000000), D(L=1, T=-1)); u('ft', sp.Rational(3048, 10000), D(L=1)); u('yd', sp.Rational(9144, 10000), D(L=1)); u('mi', sp.Rational(1609344, 1000), D(L=1))
# كتلة
u('kg', 1, D(M=1)); u('g', sp.Rational(1, 1000), D(M=1)); u('mg', sp.Rational(1, 1000000), D(M=1)); u('ton tonne', 1000, D(M=1)); u('lb lbm', sp.Rational(45359237, 100000000), D(M=1))
# زمن
u('s sec', 1, D(T=1)); u('ms', sp.Rational(1, 1000), D(T=1)); u('min', 60, D(T=1)); u('h hr', 3600, D(T=1)); u('day', 86400, D(T=1))
# تيار / حرارة
u('A', 1, D(I=1)); u('mA', sp.Rational(1, 1000), D(I=1)); u('K', 1, D(TH=1))
# قوة وضغط وطاقة وقدرة
u('N', 1, D(1, 1, -2)); u('kN', 1000, D(1, 1, -2)); u('MN', 1000000, D(1, 1, -2)); u('lbf', sp.Rational(444822161526, 100000000000), D(1, 1, -2)); u('kgf', sp.Rational(980665, 100000), D(1, 1, -2))
u('Pa', 1, D(-1, 1, -2)); u('kPa', 1000, D(-1, 1, -2)); u('MPa', 1000000, D(-1, 1, -2)); u('GPa', 1000000000, D(-1, 1, -2)); u('bar', 100000, D(-1, 1, -2)); u('psi', sp.Rational(689475729, 100000), D(-1, 1, -2)); u('atm', 101325, D(-1, 1, -2))
u('J', 1, D(2, 1, -2)); u('kJ', 1000, D(2, 1, -2)); u('MJ', 1000000, D(2, 1, -2)); u('Wh', 3600, D(2, 1, -2)); u('kWh', 3600000, D(2, 1, -2)); u('cal', sp.Rational(4184, 1000), D(2, 1, -2))
u('W', 1, D(2, 1, -3)); u('kW', 1000, D(2, 1, -3)); u('MW', 1000000, D(2, 1, -3)); u('hp', sp.Rational(7456998716, 10000000), D(2, 1, -3))
# كهرباء
u('V', 1, D(2, 1, -3, -1)); u('mV', sp.Rational(1, 1000), D(2, 1, -3, -1)); u('kV', 1000, D(2, 1, -3, -1))
u('ohm Ω', 1, D(2, 1, -3, -2)); u('kohm kΩ', 1000, D(2, 1, -3, -2)); u('Mohm MΩ', 1000000, D(2, 1, -3, -2))
u('C', 1, D(0, 0, 1, 1)); u('F', 1, D(-2, -1, 4, 2)); u('uF µF', sp.Rational(1, 1000000), D(-2, -1, 4, 2)); u('nF', sp.Rational(1, 1000000000), D(-2, -1, 4, 2)); u('pF', sp.Rational(1, 1000000000000), D(-2, -1, 4, 2))
u('H', 1, D(2, 1, -2, -2)); u('mH', sp.Rational(1, 1000), D(2, 1, -2, -2)); u('Hz', 1, D(0, 0, -1)); u('kHz', 1000, D(0, 0, -1)); u('MHz', 1000000, D(0, 0, -1))
u('rad', 1, Z)
u('L liter', sp.Rational(1, 1000), D(3)); u('mL', sp.Rational(1, 1000000), D(3))

NAMED = [  # بُعد -> اسم الوحدة المشتقة المفضلة في العرض (وحدة SI)
    (D(1, 1, -2), 'N'), (D(-1, 1, -2), 'Pa'), (D(2, 1, -2), 'J'), (D(2, 1, -3), 'W'),
    (D(2, 1, -3, -1), 'V'), (D(2, 1, -3, -2), 'Ω'), (D(0, 0, 1, 1), 'C'), (D(-2, -1, 4, 2), 'F'),
    (D(2, 1, -2, -2), 'H'), (D(0, 0, -1), 'Hz')]
BASE = ['m', 'kg', 's', 'A', 'K']

def dim_str(d):
    num, den = [], []
    for sym, k in zip(BASE, d):
        if k == 0: continue
        (num if k > 0 else den).append(sym if abs(k) == 1 else "%s^%s" % (sym, abs(k)))
    if not num and not den: return '1 (بدون وحدة)'
    r = '·'.join(num) or '1'
    if den: r += '/' + ('·'.join(den) if len(den) == 1 else '(' + '·'.join(den) + ')')
    return r

class UnitError(Exception):
    pass

class Q:
    def __init__(self, v, d=Z, label=None):
        self.v = sp.nsimplify(v) if not isinstance(v, sp.Basic) else v
        self.d = d
        self.label = label
    def _c(self, o):
        return o if isinstance(o, Q) else Q(o)
    def __add__(self, o):
        o = self._c(o)
        if o.d != self.d:
            raise UnitError("مينفعش تجمع أو تطرح وحدات مختلفة الأبعاد: [%s] و [%s]" % (dim_str(self.d), dim_str(o.d)))
        return Q(self.v + o.v, self.d)
    __radd__ = __add__
    def __neg__(self): return Q(-self.v, self.d)
    def __sub__(self, o): return self + (-self._c(o))
    def __rsub__(self, o): return self._c(o) + (-self)
    def __mul__(self, o):
        o = self._c(o); return Q(self.v * o.v, dadd(self.d, o.d))
    __rmul__ = __mul__
    def __truediv__(self, o):
        o = self._c(o); return Q(self.v / o.v, dsub(self.d, o.d))
    def __rtruediv__(self, o):
        return self._c(o) / self
    def __pow__(self, k):
        if isinstance(k, Q):
            if k.d != Z: raise UnitError("الأس لازم يكون رقم من غير وحدة")
            k = k.v
        k = sp.nsimplify(k)
        return Q(self.v ** k, dmul(self.d, k))

def _unit_obj(name):
    f, d = UNITS[name]
    return Q(f, d, name)

_UNIT_ALT = '|'.join(sorted((re.escape(k) for k in UNITS), key=len, reverse=True))
UNIT_RE = re.compile(r'(?<![A-Za-z])(' + _UNIT_ALT + r')(?![A-Za-z])')
_LOOKS_LIKE_UNITS_RE = re.compile(r'\d\s*(?:' + _UNIT_ALT + r')(?![A-Za-z])')

def looks_like_units(text):
    """رقم متبوع بوحدة معروفة (5 kN) أو تحويل 'to'."""
    return bool(_LOOKS_LIKE_UNITS_RE.search(text))

def evaluate(text):
    """يحسب تعبير فيه وحدات، مع 'to' للتحويل. يرجع dict."""
    from engine import norm, TR, S
    from sympy.parsing.sympy_parser import parse_expr
    raw = text
    stripped = raw.strip()
    m = re.split(r'\s*(?:->|→)\s*|\s+(?:to|الى|إلى|ب)\s+', stripped, maxsplit=1, flags=re.IGNORECASE)
    if len(m) > 1:
        expr_txt, target_txt = m[0], m[1]
    else:
        expr_txt, target_txt = stripped, None
        for _im in re.finditer(r'\s+in\s+', stripped, flags=re.IGNORECASE):
            _lhs = stripped[:_im.start()].strip()
            _rhs = stripped[_im.end():].strip()
            if _lhs and _rhs and not re.search(r'(?:^|[\s(+\-*/])\d+(?:\.\d+)?$', _lhs) and not re.match(r'^[+\-*/^]', _rhs):
                expr_txt, target_txt = _lhs, _rhs
                break
    def to_q(t):
        t = norm(t)
        t = re.sub(r'/\s*(\d+(?:\.\d+)?\s*[A-Za-zΩµ][A-Za-z0-9\^]*(?:\s*\*\s*[A-Za-zΩµ][A-Za-z0-9\^]*)*)', lambda m_: '/(' + m_.group(1) + ')', t)
        t = t.replace('^', '**').replace('µ', 'u').replace('Ω', 'ohm')
        loc = {k: _unit_obj(k) for k in UNITS}
        loc['pi'] = sp.pi
        # 5kN -> 5*kN ; 3 m -> 3*m
        t = re.sub(r'(\d)\s*([A-Za-zΩµ])', r'\1*\2', t)
        t = re.sub(r'([A-Za-z\)])\s+(?=[A-Za-z\(])', r'\1*', t)
        t = re.sub(r'\)\s*\(', ')*(', t)
        t = re.sub(r'(\d)\s*\(', r'\1*(', t)
        _tt = t.replace(' ', '')
        _tt = re.sub(r'(?<![A-Za-z0-9_])in(?![A-Za-z0-9_])', 'inch', _tt)
        if not re.fullmatch(r'[A-Za-z0-9_+\-*/().]+', _tt) or '__' in _tt or re.search(r'\.[A-Za-z_]', _tt):
            raise UnitError("مدخل الوحدات فيه رموز مش مسموحة.")
        for _w in re.findall(r'[A-Za-z_][A-Za-z0-9_]*', _tt):
            if _w not in loc and _w != 'sqrt': raise UnitError("وحدة مش معروفة: %s" % _w)
        try:
            r = eval(compile(_tt, '<u>', 'eval'), {'__builtins__': {}}, dict(loc, **{'sqrt': lambda q: q ** sp.Rational(1, 2)}))
        except UnitError:
            raise
        except Exception as e:
            raise UnitError("مقدرتش أفهم المعادلة بالوحدات. اكتب زي: 5 kN * 3 m أو 10 m/s * 5 s. (%s)" % str(e)[:50])
        return r if isinstance(r, Q) else Q(r)
    q = to_q(expr_txt)
    steps = []
    steps.append("نحوّل كل وحدة لوحدات SI الأساسية (m, kg, s, A, K) ونحسب الأرقام")
    steps.append("القيمة في وحدات SI = %s ، البُعد [%s]" % (_fmt(q.v), dim_str(q.d)))
    named = dict(NAMED).get(q.d)
    out = {}
    if target_txt:
        tq = to_q(target_txt)
        if tq.d != q.d:
            raise UnitError("مينفعش أحوّل: بُعد الناتج [%s] ومش نفس بُعد الوحدة المطلوبة [%s]" % (dim_str(q.d), dim_str(tq.d)))
        val = sp.nsimplify(q.v / tq.v)
        steps.append("نقسم على قيمة الوحدة المطلوبة (%s = %s في SI): %s / %s" % (target_txt.strip(), _fmt(tq.v), _fmt(q.v), _fmt(tq.v)))
        res = "%s %s" % (_fmt(val), target_txt.strip())
    else:
        # أفضل عرض: لو في اسم مشتق نستخدمه (مع بادئة مناسبة)
        res = _best(q)
    if named and not target_txt:
        steps.append("البُعد [%s] يطابق الوحدة %s" % (dim_str(q.d), named))
    check = "فحص الأبعاد: سليم ✓ (البُعد [%s])" % dim_str(q.d)
    return dict(ok=True, title="حساب بالوحدات", steps=steps, result=res, check=check, value_si=float(q.v) if q.v.is_number else None)

def _fmt(v):
    v = sp.nsimplify(v)
    try:
        f = float(v)
        _q = int(v.q) if v.is_Rational else 1
        while _q % 2 == 0: _q //= 2
        while _q % 5 == 0: _q //= 5
        if v.is_Rational and v.q != 1 and _q == 1: return "%.10g" % f
        if v.is_Rational and v.q != 1 and abs(f) > 1e-9:
            return "%s (≈ %.6g)" % (v, f)
        return "%.10g" % f
    except Exception:
        return str(v)

def _best(q):
    d = q.d; v = q.v
    name = dict(NAMED).get(d)
    if name:
        for pre, k in (('M', 1e6), ('k', 1e3), ('', 1), ('m', 1e-3)):
            val = float(v) / k
            if 1 <= abs(val) < 1000 or (pre == 'm'):
                nm = (pre + name) if name != 'Ω' else (pre + 'Ω')
                extra = ""
                if d == D(2, 1, -2):
                    extra = "  (= %.10g N·m)" % float(v)
                return "%.10g %s%s" % (val, nm, extra)
    if d == Z:
        return "%.10g" % float(v)
    return "%.10g %s" % (float(v), dim_str(d))
