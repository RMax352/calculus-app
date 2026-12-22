# -*- coding: utf-8 -*-
"""قسم المعادلات التفاضلية: خطوات رياضية فقط (بدون جمل شرح)، الحل بأكتر من طريقة، شروط ابتدائية عند أي نقطة."""
import math
import re
import sympy as sp
import compact as CP
import engine as E
import trans as T
from engine import InputError, PR, S
from runtime_utils import get_logger, log_suppressed

_LOG = get_logger("odes")

def _fx(e): return T._fx(e)
def _st(ar, *parts): return T._st(ar, *parts)

_DN = {'x': sp.Symbol('Q'), 'y': sp.Symbol('W'), 'z': sp.Symbol('V'), 't': sp.Symbol('U')}

_FORM = {}
_DRE = r'(?:(?<![A-Za-z])|(?<=[xyzt]))d([xyzt])(?![A-Za-z0-9(])'


_BACK = {}
_CURBK = {}
_TOK = r"(?<![A-Za-z\\])([xyz])(?![A-Za-z])"
def _remap(s, mp):
    return re.sub(_TOK, lambda m: mp.get(m.group(1), m.group(1)), s)

def fixdp(t):
    """dx(...) و (...)dx : لو فيه تفاضلين او اكتر والمعادلة فيها = نعتبر dx تفاضل مش d*x"""
    if '=' in t and len(re.findall(r'(?<![A-Za-z])d[xyzt](?![A-Za-z0-9])', t)) >= 2:
        t = re.sub(r'((?<![A-Za-z])d[xyzt])\s*\(', r'\1*(', t)
    return t

def canon_deriv(t, partial=True):
    """يوحّد كتابة المشتقات: ((dx)/(dt)) و (dx/dt) و d/dt(x) و ∂x/∂t كلها تبقى dx/dt"""
    if partial: t = t.replace('∂', 'd')
    DN = r'd\^?\{?\d?\}?\s*\(?\s*[xyzt]\s*\)?'
    DD = r'd\s*\(?\s*[xyzt]\s*\)?\^?\{?\d?\}?'
    pat = re.compile(r'\(+\s*(' + DN + r')\s*\)*\s*/\s*\(*\s*(' + DD + r')\s*\)+')
    def core(m):
        sp_ = m.group(0); o = sp_.count('('); c = sp_.count(')')
        r = m.group(1).replace(' ', '') + '/' + m.group(2).replace(' ', '')
        r = re.sub(r'[()]', '', r)
        if m.string[m.end():m.end() + 1] == '^':
            return '(' * max(o - c, 0) + '(1*' + r + '*1)' + ')' * max(c - o, 0)  # (dy/dx)^n: keep the power on the whole derivative, not on dx
        return '(' * max(o - c, 0) + r + ')' * max(c - o, 0)
    for _ in range(4):
        t2 = re.sub(r'(?<![A-Za-z0-9)\]])\(+\s*(' + DN + r')\s*\)*\s*/\s*\(*\s*(' + DD + r')\s*\)+', core, t)
        t2 = re.sub(r'(?<![A-Za-z0-9)\]])(' + DN + r')\s*\)*\s*/\s*\(+\s*(' + DD + r')\s*\)+', core, t2)
        if t2 == t: break
        t = t2
    if '=' in t:
        t = re.sub(r'(?<![A-Za-z])d\s*/\s*d([xyzt])\s*[\(\[]\s*([xyzt])\s*[\)\]]', lambda m: 'd' + m.group(2) + '/d' + m.group(1) if m.group(1) != m.group(2) else m.group(0), t)
        t = re.sub(r'(?<![A-Za-z])d\s*/\s*d([xyzt])\s+([xyzt])(?![A-Za-z0-9(])', lambda m: 'd' + m.group(2) + '/d' + m.group(1) if m.group(1) != m.group(2) else m.group(0), t)
    return t

def _lift_bracket_d(t):
    """(A*dx)/dy -> (A)*dx/dy : a bracket that wraps the numerator together with its differential. Without this the bracket is left
    unbalanced after dx/dy is read as one derivative. Only fires on that shape (rest non-empty, bracket ends with *dX, followed by /dY)."""
    i = 0
    while True:
        m = re.compile(r"\)\s*/\s*\(?\s*d\s*\(?\s*[xyzt]\s*\)?(?![A-Za-z0-9(])").search(t, i)
        if not m: return t
        close = m.start(); depth = 0; j = close
        while j >= 0:
            if t[j] == ')': depth += 1
            elif t[j] == '(':
                depth -= 1
                if depth == 0: break
            j -= 1
        i = m.end()
        if j < 0: continue
        inner = t[j + 1:close]
        mm = re.fullmatch(r"(.+?)\s*\*\s*(d\s*\(?\s*[xyzt]\s*\)?)", inner.strip())
        if mm and re.search(r"[A-Za-z0-9]", mm.group(1)) and not re.search(r"(?<![A-Za-z])d[xyzt](?![A-Za-z0-9])", mm.group(1)):
            new = "(" + mm.group(1) + ")*" + mm.group(2).replace(' ', '')
            t = t[:j] + new + t[close + 1:]
            i = j + len(new)

def _ic_point_form(text, N_, D_):
    """equation written for N_ as a function of D_ (dx/dy form). A condition y(a)=b on the ORIGINAL independent variable's letter is the
    book's way to give the point (x=a, y=b), so it becomes x(b)=a before the letters are swapped. A condition written for the dependent
    letter itself (x(b)=a) is already right."""
    out = []
    for p_ in T._split_top(text):
        m = re.fullmatch(r"\s*" + D_ + r"\s*\(\s*([^()]*(?:\([^()]*\)[^()]*)*)\)\s*=\s*(.+?)\s*", p_)
        if m and "'" not in p_: out.append("%s(%s)=%s" % (N_, m.group(2), m.group(1)))
        else: out.append(p_)
    return ', '.join(out)

def diffnorm(text):
    _BACK.clear()
    text = _lift_bracket_d(text)
    pm = re.search(r"(?<![A-Za-z])d\^?\{?\d?\}?\(?([A-Za-z])\)?\s*/\s*\(?d\(?([A-Za-z])\)?(?![A-Za-z0-9(])", text)
    if pm and pm.group(1) not in 'eiEI' and pm.group(2) not in 'eiEI' and pm.group(1) != pm.group(2) and not (pm.group(1) == 'y' and pm.group(2) == 'x') and len(re.findall(r"(?<![A-Za-z])d\^?\{?\d?\}?\(?[A-Za-z]\)?\s*/\s*\(?d", text)) == 1:
        N_, D_ = pm.group(1), pm.group(2)
        body = re.sub(r"(?<![A-Za-z])d\^?\{?\d?\}?\(?[A-Za-z]\)?\s*/\s*\(?d\(?[A-Za-z]\)?\^?\{?\d?\}?\)?", "@", text)
        vs = set(re.findall(r"(?<![A-Za-z])([xyzt])(?![A-Za-z])", re.sub(r"[A-Za-z]{2,}", "", body)))
        if vs <= {N_, D_}:
            mp = {D_: 'x', N_: 'y'}
            def rv(m):
                return mp.get(m.group(1), m.group(1))
            text = _ic_point_form(text, N_, D_)
            t2 = re.sub(r"(?<![A-Za-z])([A-Za-z])(?![A-Za-z])", rv, text.replace(pm.group(0), "dy/dx", 1))
            r0 = _diffnorm(t2)
            _BACK[r0] = {'x': D_, 'y': N_}
            return r0
    return _diffnorm(text)

def _diffnorm(text):
    """dy/dx -> y' ، d2y/dx2 -> y'' ، M dx + N dy = 0 -> N y' + M = 0"""
    t = fixdp(text.replace('∂', 'd').replace('²', '2'))
    def hi(m):
        n = int(m.group(1) or 1)
        return m.group(2) + "'" * n
    t = re.sub(r"\(?\s*(?<![A-Za-z])d\^?\{?(\d?)\}?\s*\(?\s*([a-z])\s*\)?\s*/\s*\(?\s*d\s*\(?([a-z])\)?\s*\^?\{?\d?\}?\s*\)?(?![A-Za-z0-9(])", lambda m: hi(m), t)
    parts = T._split_top(t)
    out = []
    for p_ in parts:
        if '=' in p_ and re.search(_DRE, p_):
            lhs, rhs = p_.split('=', 1)
            def sub(z):
                return re.sub(_DRE, lambda m: ('*' if m.start() > 0 and (m.string[m.start() - 1].isalnum() or m.string[m.start() - 1] == ')') else '') + '(' + _DN[m.group(1)].name + ')', z)
            e = E.P(sub(lhs)) - E.P(sub(rhs))
            e = sp.expand(e)
            pres = [k for k in 'xyzt' if e.has(_DN[k])]
            if len(pres) != 2: raise InputError("⚠ dx/dy مش في صيغة مفهومة")
            I = 't' if 't' in pres else pres[0]
            D = pres[1] if pres[0] == I else pres[0]
            CD = e.coeff(_DN[D]); CI = e.coeff(_DN[I])
            if sp.expand(e - CD * _DN[D] - CI * _DN[I]) != 0: raise InputError("⚠ مش صيغة M dx + N dy")
            sy = {k: sp.Symbol(k) for k in 'xyzt'}
            tmp = {'x': sp.Symbol('Xtmp'), 'y': sp.Symbol('Ytmp')}
            mp = {sy[D]: tmp['y']}
            if I != 't': mp[sy[I]] = tmp['x']
            fin = {tmp['y']: sy['y'], tmp['x']: sy['x']}
            CD2 = CD.subs(mp, simultaneous=True).subs(fin)
            CI2 = CI.subs(mp, simultaneous=True).subs(fin)
            out.append(("(%s)*y' + (%s) = 0" % (E.S(CD2), E.S(CI2))).replace('·', '*'))
            back = {'y': D}
            if I != 't': back['x'] = I
            _BACK[out[-1]] = back
            if D == 'y' and I == 'x': _FORM[out[-1]] = (CI, CD)
            continue
        out.append(p_)
    r_ = ', '.join(out)
    if len(out) == 1 and r_ not in _BACK and not re.search(r"y'|y\s*\(", r_):
        pr = set(re.findall(r"(?<![A-Za-z])([xz])'", r_))
        if len(pr) == 1:
            a = pr.pop()
            if a == 'x' and not re.search(r'(?<![A-Za-z])t(?![A-Za-z])', r_) and re.search(r'(?<![A-Za-z])y(?![A-Za-z])', r_):
                mp = {'x': 'y', 'y': 'x'}
            else:
                mp = {a: 'y'}
            r2 = _remap(r_, mp)
            _BACK[r2] = {v_: k_ for k_, v_ in mp.items()}
            return r2
    return r_

def _mul_prime(text):
    """y'(x+1) -> y'*(x+1): a bracket after a prime is a factor. y'(x), y'(t) -> y' (argument form). A number or constant in the bracket is an initial condition and stays."""
    def f(m):
        inner = m.group(2).strip()
        if inner == 'x': return m.group(1)  # y'(x) is the derivative written with its argument
        if re.fullmatch(r"[xt]|-?[0-9.]+(/[0-9.]+)?|[-+]?(pi|e)", inner) or not re.search(r"[xt0-9]", inner): return m.group(0)
        return m.group(1) + '*(' + m.group(2) + ')'
    return re.sub(r"([a-z]'+)\s*\(([^()]*)\)", f, text)

def _prep(text):
    text = _mul_prime(diffnorm(text))
    text = text.replace('٫', '.').replace('′', "'").replace('’', "'")
    parts = T._split_top(text)
    ics, eqs = [], []
    for p_ in parts:
        if re.match(r"^[a-z]('*)\s*\(\s*[^)]*\)\s*=", p_.replace(' ', '')) and re.match(r"^[a-z]'*\s*\(\s*[-+0-9a-z.*/^()]+\)\s*=", p_.replace(' ', '')) and not re.match(r"^[a-z]\s*\(\s*[xt]\s*\)\s*=", p_.replace(' ', '')) :
            ics.append(p_)
        elif '=' in p_: eqs.append(p_)
        else: raise InputError("⚠ ناقص")
    return eqs, ics

def _varof(text):
    return E.t if (re.search(r'(?<![A-Za-z])t(?![A-Za-z])', text) and not re.search(r'(?<![A-Za-z])x(?![A-Za-z])', re.sub(r"x'", '', text))) else E.x

def _order(eq):
    return max([len(m) for m in re.findall(r"y('*)", eq.replace('y(x)', 'y').replace('y(t)', 'y'))] or [0])

def _build(eq, v, order):
    Ys = sp.symbols('Y0:%d' % (order + 1))
    def conv(sd):
        sd = sd.replace('y(x)', 'y').replace('y(t)', 'y')
        for k in range(order, 0, -1): sd = sd.replace('y' + "'" * k, ' Y%d ' % k)
        sd = re.sub(r"(?<![A-Za-z])y(?![A-Za-z0-9])", " Y0 ", sd)
        return E.safe_parse(sd, dict(E._defs_locals(), **{'Y%d' % k: Ys[k] for k in range(order + 1)}))
    L, R = eq.split('=', 1)
    return sp.expand(conv(L) - conv(R)), Ys

def _parse_ics(ics, v):
    out = []
    for p_ in ics:
        m = re.fullmatch(r"y('*)\s*\(\s*(.+?)\s*\)\s*=\s*(.+)", p_.replace(' ', ''))
        if not m: raise InputError("⚠ شرط")
        out.append((len(m.group(1)), PR(m.group(2)), PR(m.group(3))))
    return out

def _rootsym(coefs, v):
    """symbol for the characteristic root: never the independent variable or a parameter (dS/dr = k S has independent variable r)"""
    used = {str(v)} | {str(x_) for x_ in _CURBK.values()} | {str(s_) for c_ in coefs for s_ in sp.sympify(c_).free_symbols}
    for nm in ('r', 'm', 'p', 'q', 's'):
        if nm not in used: return sp.Symbol(nm)
    return sp.Symbol('r')

def _hom(coefs, v):
    """الحل المتجانس من الجذور: (التعبير، قائمة الجذور)"""
    r = _rootsym(coefs, v)
    ch = sum(coefs[k] * r ** k for k in range(len(coefs)))
    rts = sp.roots(sp.Poly(ch, r))
    if sum(rts.values()) != len(coefs) - 1: return None, ch, rts
    Cs = iter(sp.symbols('C1:%d' % (len(coefs) + 1)))
    yh = 0; seen = set()
    for rt, m in rts.items():
        if rt in seen: continue
        if rt.is_real:
            for j in range(m): yh += next(Cs) * v ** j * sp.exp(rt * v)
            seen.add(rt)
        else:
            al, be = sp.re(rt), abs(sp.im(rt)); seen.add(rt); seen.add(sp.conjugate(rt))
            for j in range(m): yh += v ** j * sp.exp(al * v) * (next(Cs) * sp.cos(be * v) + next(Cs) * sp.sin(be * v))
    return yh, ch, rts

def _clean(e): return sp.simplify(e)

def _backmap(r, bk):
    r = dict(r)
    for k in ('result', 'latex'):
        if isinstance(r.get(k), str): r[k] = _remap(r[k], bk)
    st = []
    for s_ in r.get('steps', []):
        s_ = dict(s_); s_['segs'] = [dict(g, v=_remap(g['v'], bk)) if g.get('k') == 'm' and isinstance(g.get('v'), str) else g for g in s_.get('segs', [])]
        st.append(s_)
    r['steps'] = st
    return r

def preview_tex(text):
    """LaTeX of an ODE as typed (left side = right side, derivatives as y', y''), for the input preview. None when the shape is not a single
    equation with simple initial conditions (caller falls back to the generic preview)."""
    eqs, ics = _prep(text)
    if len(eqs) != 1 or len(ics) > 4: return None
    eq = eqs[0]; order = _order(eq)
    if order == 0 or order > 4: return None
    Ys = sp.symbols('Y0:%d' % (order + 1))
    ps = [sp.Symbol('y' + "'" * k) for k in range(order + 1)]
    mp = {Ys[k]: ps[k] for k in range(order + 1)}
    def conv(sd):
        sd = sd.replace('y(x)', 'y').replace('y(t)', 'y')
        for k in range(order, 0, -1): sd = sd.replace('y' + "'" * k, ' Y%d ' % k)
        sd = re.sub(r"(?<![A-Za-z])y(?![A-Za-z0-9])", " Y0 ", sd)
        return E.safe_parse(sd, dict(E._defs_locals(), **{'Y%d' % k: Ys[k] for k in range(order + 1)})).subs(mp)
    L, R = eq.split('=', 1)
    def side(sd):
        e = sp.expand(conv_raw(sd))
        groups = {}
        for tm in sp.Add.make_args(e):
            ks = [k for k in range(order + 1) if tm.has(Ys[k])]
            groups.setdefault(max(ks) if ks else -1, []).append(tm)
        txt = ''
        for k in sorted(groups, reverse=True):
            if k >= 0:
                c_ = sp.factor_terms(sp.Add(*groups[k])) / Ys[k]
                c_ = sp.simplify(c_)
                if c_.free_symbols & set(Ys):
                    g_ = sp.factor_terms(sp.Add(*groups[k])).subs(mp); t_ = _fx(g_)
                else:
                    neg = bool(c_.could_extract_minus_sign()); ca = -c_ if neg else c_
                    cs_ = r"\left(" + _fx(ca) + r"\right)" if ca.is_Add else ("" if ca == 1 else _fx(ca))
                    t_ = ('-' if neg else '') + cs_ + (' ' if cs_ else '') + _fx(ps[k])
            else:
                t_ = _fx(sp.Add(*groups[k]))
            txt += (' - ' + t_[1:].lstrip() if t_.startswith('-') else (' + ' if txt else '') + t_) if txt else t_
        return txt or '0'
    def conv_raw(sd):
        sd = sd.replace('y(x)', 'y').replace('y(t)', 'y')
        for k in range(order, 0, -1): sd = sd.replace('y' + "'" * k, ' Y%d ' % k)
        sd = re.sub(r"(?<![A-Za-z])y(?![A-Za-z0-9])", " Y0 ", sd)
        return E.safe_parse(sd, dict(E._defs_locals(), **{'Y%d' % k: Ys[k] for k in range(order + 1)}))
    out = [side(L) + '=' + side(R)]
    for ic in ics:
        ic = ic.replace(' ', '')
        if not re.fullmatch(r"[a-z]'*\(-?[0-9.]+\)=-?[0-9./]+", ic): return None
        out.append(ic)
    return r' \;;\; '.join(out)

def solve_ode(text):
    key = diffnorm(text)
    bk = _BACK.get(key)
    _CURBK.clear(); _CURBK.update(bk or {})
    r = _solve_ode(text)
    if bk and r.get('ok'): r = _backmap(r, bk)
    if key in _FORM and r.get('ok'):
        M, N = _FORM[key]
        try:
            x_, y_ = E.x, E.y
            My, Nx = sp.simplify(sp.diff(M, y_)), sp.simplify(sp.diff(N, x_))
            st0 = [_st("M dx + N dy = 0", ('m', (r"\left(" + _fx(M) + r"\right)" if sp.sympify(M).is_Add else _fx(M)) + r"\,dx+\left(" + _fx(N) + r"\right)dy=0")),
                   _st("∂M/∂y , ∂N/∂x", ('m', r"M_y=" + _fx(My) + r",\ N_x=" + _fx(Nx)))]
            if sp.simplify(My - Nx) == 0:
                psi = sp.integrate(M, x_)
                st0.append(_st("تامة: ψ = ∫M dx", ('m', r"\psi=" + _fx(psi) + "+g(y)")))
            else:
                st0.append(_st("مش تامة", ('m', r"M_y\ne N_x")))
            r['steps'] = st0 + r.get('steps', [])
        except Exception:
            pass
    return r

def _exact_pot(M_, N_, v, yy):
    """potential function of an exact equation M dx + N dy = 0 (M_y = N_x): returns (Ph1, G, Ph) or None. verified by both partials."""
    conds = []
    def _pw(e_):
        conds.append(e_.args[0][1]); return e_.args[0][0]
    def _pot():
        Ph1 = sp.integrate(M_, v)
        Ph1 = Ph1.replace(lambda e_: isinstance(e_, sp.Piecewise), _pw)  # generic branch (e.g. y != 0); verified by differentiation below
        gy = sp.simplify(N_ - sp.diff(Ph1, yy))
        return Ph1, gy, sp.integrate(gy, yy)
    r, _e = E._run_capped(_pot, 10)
    if r is None: return None
    Ph1, gy, G = r; Ph = Ph1 + G
    if sp.simplify(sp.diff(Ph, v) - M_) != 0 or sp.simplify(sp.diff(Ph, yy) - N_) != 0: return None
    return Ph1, gy, G, Ph, list(dict.fromkeys(conds))

def _exact_steps(M_, N_, pot, v, yy):
    ys = sp.Symbol('y'); f = lambda e_: _fx(e_.subs(yy, ys))
    Ph1, gy, G, Ph, conds = pot; vs = str(v)
    st = [_st("تامة", ('m', r"M=" + f(M_) + r",\;N=" + f(N_))),
          _st("نتحقق إن المعادلة تامة", ('m', r"M_y=" + f(sp.diff(M_, yy)) + r",\;N_" + vs + r"=" + f(sp.diff(N_, v)) + r"\Rightarrow M_y=N_" + vs), ('t', "المعادلة تامة لما يتساوى المشتقان الجزئيان")),
          _st("دالة الجهد", ('m', r"F=\int M\,d" + vs + r"=" + f(Ph1) + r"+g(y)"), ('t', "نكامل الحد الأول بالنسبة للمتغير المستقل ونضيف دالة مجهولة في المتغير التابع")),
          _st("دالة الجهد", ('m', r"F_y=N\Rightarrow g'(y)=" + f(gy) + r"\Rightarrow g(y)=" + f(G)), ('t', "نشتق دالة الجهد بالنسبة للمتغير التابع ونساويها بالحد الثاني لنجد الدالة المجهولة")),
          _st("دالة الجهد", ('m', r"F(" + vs + r",y)=" + f(Ph) + r"=C"), ('t', "الحل العام هو دالة الجهد تساوي ثابتا"))]
    if conds:
        st.append(_st("شرط صلاحية دالة الجهد", ('m', r",\;".join(sp.latex(c_.subs(yy, ys)) for c_ in conds))))
    return st

_SEPROOTS = []
_SEPY = []
_SEPH = []
_STEP_STRICT = False   # tests set True so a step-generation exception is not swallowed
_SEPREL = []

def _sep_steps(F, Ys, v, _skip_y=False):   # _skip_y: the caller already knows isolating y is slow (fast path timed out on it)
    """separable first-order: y' = g(v) h(y). returns steps with the real separated expressions, or []."""
    _SEPY[:] = []; _SEPROOTS[:] = []; _SEPH[:] = []; _SEPREL[:] = []
    try:
        rr = sp.solve(F, Ys[1])
        if len(rr) != 1: return []
        rhs = sp.factor(sp.simplify(rr[0])); gx, hy = rhs.as_independent(Ys[0], as_Add=False)
        if hy.has(v) or gx.has(Ys[0]) or hy == 1 or gx == 1 and False: return []
        _SEPH[:] = [hy, gx]
        ys = sp.Symbol('y'); f = lambda e_: _fx(e_.subs(Ys[0], ys)); vs = str(v); ihy = sp.simplify(1 / hy); pw = lambda e_: (r"\left(" + f(e_) + r"\right)") if e_.is_Add else f(e_)
        st = [_st("منفصلة المتغيرات", ('m', r"\frac{dy}{d" + vs + r"}=" + f(gx) + r"\cdot\left(" + f(hy) + r"\right)")),
              _st("نفصل المتغيرات", ('m', pw(ihy) + r"\,dy=" + pw(gx) + r"\,d" + vs), ('m', r"x,y\in\mathbb{R},\;" + f(hy) + r"\neq 0"), ('t', "نجمع كل ما فيه المتغير التابع وتفاضله في طرف وكل ما فيه المتغير المستقل وتفاضله في الطرف الآخر"))]
        def _ints():
            return sp.integrate(1 / hy, Ys[0]), sp.integrate(gx, v)
        r, _e = E._run_capped(_ints, 8)
        if r is not None and not r[0].has(sp.Integral) and not r[1].has(sp.Integral):
            _ab = lambda e_: e_.replace(lambda q_: isinstance(q_, sp.log) and not q_.args[0].is_positive and not isinstance(q_.args[0], sp.Abs), lambda q_: sp.log(sp.Abs(q_.args[0])))
            r = (r[0], r[1])
            _abr = lambda e_: e_.replace(lambda q_: isinstance(q_, sp.log) and not q_.args[0].is_positive and not isinstance(q_.args[0], sp.Abs), lambda q_: sp.log(sp.Abs(q_.args[0])))
            _SEPREL[:] = [sp.Eq(_abr(r[0]).subs(Ys[0], sp.Function('y')(v)), _abr(r[1]) + sp.Symbol('C'))]   # real-variable relation (the app has no complex mode)
            st.append(_st("نكامل كل طرف", ('m', r"\int " + pw(ihy) + r"\,dy=\int " + pw(gx) + r"\,d" + vs + r"\;\Rightarrow\;" + f(_abr(r[0])) + r"=" + f(_abr(r[1])) + r"+C"), ('t', "نكامل الطرفين ونضيف ثابتا واحدا فقط")))
        if r is not None and not r[0].has(sp.Integral) and not r[1].has(sp.Integral) and not _skip_y:
            try:
                Cs = sp.Symbol('C'); sy, _se = E._run_capped(lambda: sp.solve(sp.Eq(r[0], r[1] + Cs), Ys[0]), 3)   # capped: isolating y from the log form can hang (y'=sin(y)*x took 7 s here)
                if sy and len(sy) == 1:
                    _SEPY[:] = [sp.simplify(sy[0])]
                    st.append(_st("نحل لـ", ('m', r"y=" + f(sp.simplify(sy[0]))), ('t', "نعزل المتغير التابع في طرف وحده")))
            except Exception: pass
        roots = [q for q in sp.solve(hy, Ys[0]) if not q.has(v) and q.is_real is not False][:3] if hy.has(Ys[0]) else []
        _SEPROOTS[:] = roots
        if roots:
            st.append(_st("حلول ثابتة", ('m', f(hy) + r"=0\Rightarrow y=" + ",\\;".join(_fx(q) for q in roots)), ('t', "كل قيمة تصفر المقدار الذي قسمنا عليه تحقق المعادلة مباشرة لأن المشتقة تساوي صفرا")))
        return st
    except Exception:
        if _STEP_STRICT: raise
        return []

def _stack(parts):
    return parts[0] if len(parts) == 1 else r"\begin{array}{l}" + r"\\ ".join(parts) + r"\end{array}"

def _rel_ok(F, Ys, v, rel):
    """implicit relation H(y)=G(x)+C: implicit differentiation must reproduce the ODE (numeric spot check at 3 points, any y,x)."""
    try:
        yy = sp.Symbol('YY', real=True); xr = sp.Symbol('XR', real=True)
        G = (rel.lhs - rel.rhs).subs(sp.Function('y')(v), yy).subs(v, xr)
        yp = -sp.diff(G, xr) / sp.diff(G, yy)
        for xv_, yv_ in ((sp.Rational(37, 100), sp.Rational(9, 10)), (sp.Rational(71, 100), sp.Rational(23, 10)), (sp.Rational(12, 10), sp.Rational(5, 10))):
            r_ = F.subs({Ys[0]: yy, Ys[1]: yp}).subs({v: xr}).subs({xr: xv_, yy: yv_})
            if abs(complex(sp.N(r_))) > 1e-8: return False
        return True
    except Exception: return False

def _fam_ok(F, Ys, v, fams):
    """sampling status only (drives the green line, NEVER solver branch acceptance): for every family some ONE constant C
    makes it real at >=2 sample points of its domain, with ODE residual ~0 at all real points (120-digit evaluation).
    Corroboration, not a proof."""
    xs = [sp.Rational(a, 100) for a in (37, 71, 10, 20, 50, -30, 150, 300, -500, -800)]
    for e_ in fams:
        try:
            rs0 = F.subs({Ys[0]: e_, Ys[1]: sp.diff(e_, v)})
            cl = [c_ for c_ in (rs0.free_symbols | e_.free_symbols) if str(c_).startswith('C')]
        except Exception: return False
        ok_c = False
        # include interior fractions: a family can be real only for a narrow window of the constant (e.g. C in (-1,0))
        for cv in (sp.Rational(3, 10), 2, 5, -2, -5, 20, -20, 60, 100, -100, sp.Rational(-1, 2), sp.Rational(1, 2), sp.Rational(-3, 10), sp.Rational(-7, 10), sp.Rational(-1, 10), sp.Rational(-9, 10), sp.Rational(7, 10), sp.Rational(13, 10), sp.Rational(-13, 10), sp.Rational(3, 2), sp.Rational(-3, 2)):
            cs_ = {c_: cv for c_ in cl}; real_pts = 0; bad_pt = False
            for xv_ in xs:
                try:
                    yv_ = complex(sp.N(e_.subs(cs_).subs(v, xv_), 120))
                    if abs(yv_.imag) != 0.0 or yv_ != yv_: continue
                    val = complex(sp.N(rs0.subs(cs_).subs(v, xv_), 120))
                    if abs(val) < 1e-8 and val == val: real_pts += 1
                    else: bad_pt = True; break
                except Exception: continue
            if real_pts >= 2 and not bad_pt: ok_c = True; break
        if not ok_c: return False
    return True

def _real_cover(gen, hy, Ys, v, F):
    """check that the explicit family gen(v, C) reaches every real region of y (between zeros of h) with a REAL constant.
    returns (extra_branches, partial) : extra branches found by a complex shift of the constant that give a real family; partial=True if some region stays uncovered."""
    try:
        Cs = [c for c in gen.free_symbols if str(c).startswith('C')]
        if len(Cs) != 1: return [], False
        C = Cs[0]; y0s = []
        rts = sorted([sp.N(q) for q in sp.solve(hy, Ys[0]) if q.is_real and not q.has(v)])
        if rts: y0s = [rts[0] - 1] + [(rts[i] + rts[i + 1]) / 2 for i in range(len(rts) - 1)] + [rts[-1] + 1]
        else: return [], False
        xv = sp.Rational(37, 100)
        def covered(g, y0):
            try:
                sl = sp.solve(sp.Eq(g.subs(v, xv), y0), C)
                return any(abs(complex(sp.N(sl_)).imag) < 1e-9 for sl_ in sl)
            except Exception: return False
        unc = [y0 for y0 in y0s if not covered(gen, y0)]
        if not unc: return [], False
        extra = []
        for k in (1, 2, 3):
            try:
                br = sp.simplify(gen.subs(C, C + k * sp.I * sp.pi / 2))
                if br.has(sp.I) or br == gen: continue
                _res = F.subs({Ys[0]: br, Ys[1]: sp.diff(br, v)}).subs({C: sp.Rational(3, 10)})
                if abs(complex(sp.N(_res.subs(v, sp.Rational(37, 100))))) > 1e-9: continue   # branch must satisfy the ODE
                if any(covered(br, y0) for y0 in unc):
                    extra.append(br)
                    unc = [y0 for y0 in unc if not covered(br, y0)]
                    if not unc: break
            except Exception: pass
        return extra, bool(unc)
    except Exception:
        return [], False

def _cs_tex(c0):
    items = [sp.Eq(k, vv) for k, vv in c0.items()]
    if len(items) == 1: return _fx(items[0])
    return _fx(sp.Tuple(*items)).replace(r"\left(", "").replace(r"\right)", "")

def _cs_fix(c0, gen, v):
    """a constant solved as a non-real number (C1 = -ln3/2 + i*pi) is replaced by its real part when the substituted
    solution is numerically identical at several real points (periodic functions); otherwise unchanged."""
    out = dict(c0)
    for k, vv in c0.items():
        try:
            if vv.is_real is False or sp.im(vv) != 0:
                cand = sp.simplify(sp.re(vv))
                pts = [sp.Rational(n_, 7) for n_ in (3, 5, 9)]
                ok = all(abs(complex(sp.N(gen.subs(c0).subs(v, q_) - gen.subs({**c0, k: cand}).subs(v, q_)))) < 1e-9 for q_ in pts)
                if ok: out[k] = cand
        except Exception:
            if _STEP_STRICT: raise
    return out

def _lincomb_solve(F, Ys, v):
    """y' = g(k*x + y) (k a number): u = y + k*x gives u' = g(u) + k, autonomous. Returns real explicit families or None."""
    fl = sp.solve(F, Ys[1])
    if len(fl) != 1: return None
    f_ = fl[0]
    if any(f_.has(y_) for y_ in Ys[2:]): return None
    fy = sp.diff(f_, Ys[0])
    if fy == 0: return None
    k = sp.simplify(sp.diff(f_, v) / fy)
    if k.free_symbols or k == 0 or not k.is_real: return None
    u = sp.Function('u')
    g_ = sp.simplify(f_.subs(Ys[0], u(v) - k * v) + k)
    if g_.subs(u(v), sp.Dummy('w')).has(v): return None
    s_ = sp.dsolve(sp.Eq(u(v).diff(v), g_), u(v))
    s_ = s_ if isinstance(s_, list) else [s_]
    out = [sp.simplify(q.rhs - k * v) for q in s_ if not q.rhs.has(sp.I)]
    return out or None

_LCINFO = []
def _lincomb_implicit(F, Ys, v):
    _LCINFO[:] = []
    """y' = g(k x + y): the real implicit relation  P(u) - x = C1  (u = y + k x), or None."""
    fl = sp.solve(F, Ys[1])
    if len(fl) != 1: return None
    f_ = fl[0]; fy = sp.diff(f_, Ys[0])
    if fy == 0: return None
    k = sp.simplify(sp.diff(f_, v) / fy)
    if k.free_symbols or k == 0 or not k.is_real: return None
    w_ = sp.Dummy('w'); g_ = sp.simplify(f_.subs(Ys[0], w_ - k * v) + k)
    if g_.has(v): return None
    P_ = sp.integrate(sp.apart(sp.simplify(1 / g_), w_), w_)
    if P_.has(sp.Integral): return None
    P_ = P_.replace(lambda q_: isinstance(q_, sp.log) and not q_.args[0].is_positive and not isinstance(q_.args[0], sp.Abs), lambda q_: sp.log(sp.Abs(q_.args[0])))
    _LCINFO[:] = [(g_, P_, w_, k, Ys[0], v)]
    return sp.simplify((P_ - v).subs(w_, Ys[0] + k * v)), k

_HOMINFO = []
def _hom_implicit(F, Ys, v, yv):
    _HOMINFO[:] = []
    fl = sp.solve(F, Ys[1])
    if len(fl) != 1: return None
    f_ = fl[0]
    xp, vp = sp.Symbol('xp', positive=True), sp.Symbol('vp', positive=True)
    g_ = sp.simplify(f_.subs({Ys[0]: vp * xp, v: xp}))
    if g_.has(xp) or g_.has(sp.I) or sp.simplify(g_ - vp) == 0: return None
    try: P_ = sp.integrate(sp.apart(sp.simplify(1 / (g_ - vp)), vp), vp)
    except sp.PolynomialError:   # roots of v (sqrt(x*y) = x*sqrt(v)): v = w^2 makes it rational
        wp = sp.Symbol('wp', positive=True)
        Pw = sp.integrate(sp.apart(sp.simplify(2 * wp / (g_.subs(vp, wp**2) - wp**2)), wp), wp)
        P_ = Pw.subs(wp, sp.sqrt(vp))
    if P_.has(sp.Integral): return None
    P_ = P_.replace(lambda q_: isinstance(q_, sp.log) and not isinstance(q_.args[0], sp.Abs), lambda q_: sp.log(sp.Abs(q_.args[0])))
    _HOMINFO[:] = [(f_, g_, P_, Ys[0], v, xp, vp)]
    return sp.Eq(sp.simplify((P_ - sp.log(sp.Abs(xp))).subs(vp, yv / v).subs(xp, v)), sp.Symbol('C1'))

def _hom_steps():
    """the real steps of the y = v x substitution, with this problem's expressions (Arabic reasons contain no Latin letters or digits)."""
    if not _HOMINFO: return []
    f_, g_, P_, yy, v, xp, vp = _HOMINFO[0]
    ys, vs = sp.Symbol('y'), sp.Symbol('v'); xs = sp.Symbol('x')
    disp = lambda e_: _fx(e_.subs({vp: vs, xp: xs}).subs({yy: ys}))
    return [_st("متجانسة", ('m', r"y'=" + _fx(f_.subs(yy, ys)) ), ('t', "الطرف الأيمن لا يتغير لو ضربنا المتغيرين في نفس العدد فالمعادلة متجانسة")),
            _st("نعوض", ('m', r"y=vx\Rightarrow y'=v+x\,v'"), ('m', r"v+x\,v'=" + disp(g_)), ('t', "نعوض عن المتغير التابع بحاصل ضرب متغير جديد في المتغير المستقل فيصبح الطرف الأيمن دالة في المتغير الجديد فقط")),
            _st("نفصل المتغيرات", ('m', r"x\,v'=" + disp(sp.simplify(g_ - vp)) ), ('m', r"\frac{dv}{" + disp(sp.simplify(g_ - vp)) + r"}=\frac{dx}{x}"), ('t', "ننقل المتغير الجديد في طرف والمتغير المستقل في الطرف الآخر")),
            _st("نكامل", ('m', r"\int\frac{dv}{" + disp(sp.simplify(g_ - vp)) + r"}=" + disp(P_) + r"=\ln x+C"), ('t', "نكامل الطرفين")),
            _st("نرجع للمتغير الأصلي", ('m', r"v=\frac{y}{x}"), ('t', "نعوض عن المتغير الجديد بنسبة المتغيرين")),
            _st("نطاق الحل", ('m', r"x>0,\;y>0"), ('t', "الحل صالح حيث الجذور واللوغاريتمات معرّفة فقط"))]

def _fast_separable(F, Ys, v, yv, order):
    """Fast path for y' = f(x) g(y) where BOTH factors depend on a variable (dsolve + classify take seconds on e.g. (e^y+1)^2 e^-y dx + (e^x+1)^3 e^-x dy = 0,
    over the phone's time limit). Returns Eq(y(x), explicit) with constant C1, or None to fall back to the general path (anything not clean)."""
    if order != 1: return None
    try:
        Fe = sp.expand(F); N_ = Fe.coeff(Ys[1]); M_ = sp.expand(Fe - N_ * Ys[1])
        if N_ == 0 or N_.has(Ys[1]) or M_.has(Ys[1]): return None
        y = Ys[0]; g = -M_ / N_
        if not (g.has(v) and g.has(y)): return None
        d = sp.separatevars(g, [v, y], dict=True)
        if not d or v not in d or y not in d: d = sp.separatevars(sp.factor(g), [v, y], dict=True)
        if not d or v not in d or y not in d: return None
        X = d[v] * d.get('coeff', 1); Y = d[y]
        if Y.has(v) or X.has(y): return None
        r, _e = E._run_capped(lambda: (sp.integrate(1 / Y, y), sp.integrate(X, v)), 3)
        if not r: return None
        Iy, Ix = r
        if Iy.has(sp.Integral) or Ix.has(sp.Integral): return None
        C1 = sp.Symbol('C1')
        s, _e = E._run_capped(lambda: sp.solve(sp.Eq(Iy, Ix + C1), y), 6)
        if not s: return ('rel',)   # isolation failed / too slow: the implicit relation is the quick, honest answer
        def _name_c(e_):
            try:   # textbook constant naming: exp(C1)*A -> C1*A (same family; the sign branches live in the constant)
                _q = sp.simplify(e_ / sp.exp(C1))
                if not _q.has(C1): return sp.simplify(C1 * _q)
            except Exception: pass
            return e_
        def _branch_real(b_):
            """some one constant makes the branch real at >=2 sample points, like the family sampling status (kills never-real asin families; a sqrt family real only on part of the line still counts)."""
            for cv_ in (sp.Rational(3, 10), sp.Rational(-1, 2), 2, -2, 5, -5, 20, -20, 100, -100):
                bc_ = b_.subs(C1, cv_)
                rp = 0
                for xv_ in (sp.Rational(37, 100), sp.Rational(71, 100), sp.Rational(11, 10), 2, 5, 10, sp.Rational(-3, 10), -1, -2, -5):
                    try:
                        val = complex(sp.N(bc_.subs(v, xv_), 20))
                        if math.isfinite(val.real) and abs(val.imag) <= 1e-12:
                            rp += 1
                            if rp >= 2: return True
                    except Exception: pass
            return False
        if len(s) != 1:
            # several branches: show them explicitly when they are short, clean and real (y^2-y+t^2/2-5t/2=C -> y=(1±sqrt(..))/2);
            # otherwise (cubic Cardano, never-real trig branches) the implicit relation is the quick, honest answer
            if all(not b_.has(sp.I) and not b_.has(sp.Piecewise) and not b_.has(y) and sp.count_ops(b_) <= 120 for b_ in s) and all(_branch_real(b_) for b_ in s):
                return [sp.Eq(yv, _name_c(b_)) for b_ in s]
            return ('rel',)
        ex_ = s[0]
        if ex_.has(sp.I) or ex_.has(sp.Piecewise) or ex_.has(y) or sp.count_ops(ex_) > 120: return ('rel',)
        return sp.Eq(yv, _name_c(ex_))
    except Exception:
        return None


def _solve_ode(text):
    _SEPY[:] = []; _SEPROOTS[:] = []; _SEPH[:] = []; _SEPREL[:] = []
    eqs, ics = _prep(text)
    if len(eqs) > 1: return solve_system(', '.join(eqs + ics))
    eq = eqs[0]
    v = _varof(' , '.join(eqs + ics))
    order = _order(eq)
    if order == 0: raise InputError("⚠ ناقص")
    if order > 4: raise InputError("⚠ رتبة")
    F, Ys = _build(eq, v, order)
    yf = sp.Function('y'); yv = yf(v)
    sub = {Ys[0]: yv}; sub.update({Ys[k]: sp.diff(yv, v, k) for k in range(1, order + 1)})
    ode_eq = sp.Eq(F.subs(sub), 0)
    coefs = [F.coeff(Ys[k]) for k in range(order + 1)]
    g = sp.simplify(-(F - sum(coefs[k] * Ys[k] for k in range(order + 1))))
    linear = not (g.free_symbols & set(Ys)) and not any(c.free_symbols & set(Ys) for c in coefs)
    const = linear and all(not c.has(v) for c in coefs) and coefs[order] != 0
    ic_list = _parse_ics(ics, v)
    try:
        _ys = [sp.Symbol('y' + "'" * k) for k in range(order + 1)]
        _sb = {Ys[k]: _ys[k] for k in range(order + 1)}
        if linear:
            _tt = ""
            for k in range(order, -1, -1):
                c_ = sp.simplify(coefs[k])
                if c_ == 0: continue
                ys_ = _fx(_ys[k]); neg = False
                if c_.is_Add: cs_ = r"\left(" + _fx(c_) + r"\right)"
                else:
                    neg = bool(c_.could_extract_minus_sign()); ca = -c_ if neg else c_
                    cs_ = "" if ca == 1 else _fx(ca)
                _tt += ("-" if neg else ("+" if _tt else "")) + " " + cs_ + " " + ys_ + " "
            _step1 = _tt.strip() + "=" + _fx(g)
        else: _step1 = _fx(F.subs(_sb)) + "=0"
    except Exception:
        if _STEP_STRICT: raise
        _step1 = _fx(ode_eq.lhs) + "=0"
    steps = [_st("المعادلة", ('m', _step1))]
    ics_at0 = ic_list and all(sp.simplify(p) == 0 for (_, p, _) in ic_list) and len(ic_list) == order and sorted(o for o, _, _ in ic_list) == list(range(order))
    # --- لابلاس: خطية بمعاملات ثابتة + شروط عند 0 + متغير t
    if const and ics_at0 and v == E.t:
        try:
            r = T.ode_ivp(text)
            r['steps'] = [_st("المعادلة", ('m', _fx(ode_eq.lhs) + "=0")), _st("طريقة لابلاس", ('m', r"\mathcal{L}\{y^{(n)}\}=s^{n}Y-\sum s^{n-1-k}y^{(k)}(0)"))] + r['steps'][2:]
            r['title'] = "معادلة تفاضلية (لابلاس)"
            return r
        except Exception as exc:
            log_suppressed(_LOG, "solve_ode.laplace_ivp", exc)
    _fast = _fast_separable(F, Ys, v, yv, order)
    if isinstance(_fast, tuple):
        _fast = None
        if not ic_list:
            _sp0 = _sep_steps(F, Ys, v, True)
            if _sp0 and _SEPREL and _rel_ok(F, Ys, v, _SEPREL[0]):
                rel = _SEPREL[0]; _ys0 = sp.Symbol('y'); _Cc = sp.Symbol('C')
                rel = sp.Eq(rel.lhs - (rel.rhs - _Cc), _Cc)   # G(x,y) = C: the app's implicit format (x and y on the left, constant on the right)
                _cst = list(_SEPROOTS)   # constant solutions (roots of the factor we divided by), shown like the main path does
                _parts = ["y = " + S(q) for q in _cst] + [S(rel.lhs.subs(yv, _ys0)) + " = " + S(rel.rhs.subs(yv, _ys0))]
                _lx = ["y=" + _fx(q) for q in _cst] + [_fx(rel.lhs.subs(yv, _ys0)) + "=" + _fx(rel.rhs)]
                return dict(ok=True, rel=True, title="معادلة تفاضلية", steps=steps + _sp0, result="  ،  ".join(_parts), latex=_stack(_lx), check="✓")
    hints = ()
    if _fast is not None: hints = ('separable',)
    else:
        try: hints = sp.classify_ode(ode_eq, yv)
        except Exception as exc:
            log_suppressed(_LOG, "solve_ode.classify_ode", exc)
    _ex = None
    if order == 1 and F.has(Ys[1]):
        try:
            Fe = sp.expand(F); N_ = Fe.coeff(Ys[1]); M_ = sp.expand(Fe - N_ * Ys[1])
            if N_ != 0 and M_ != 0 and not M_.has(Ys[1]) and not N_.has(Ys[1]) and sp.simplify(sp.diff(M_, Ys[0]) - sp.diff(N_, v)) == 0: _ex = (M_, N_)
        except Exception: _ex = None
    sol, ex = (_fast, None) if _fast is not None else E._run_capped(lambda: sp.dsolve(ode_eq, yv), 4 if _ex else 12)
    _ex_steps = []
    if sol is None and order == 1:
        # fallback: exact equation M + N y' = 0 with M_y = N_x -> potential function F(x,y) = C1
        try:
            if _ex is not None:
                pot = _exact_pot(_ex[0], _ex[1], v, Ys[0])
                if pot is not None:
                    _ex_steps = _exact_steps(_ex[0], _ex[1], pot, v, Ys[0])
                    sol = sp.Eq(pot[3].subs(Ys[0], yv), sp.Symbol('C1'))
        except Exception:
            sol = None
    if sol is None and order == 1:
        # y' = g(k x + y): u = y + k x is autonomous, u' = g(u) + k, so  integral du/(g(u)+k) - x = C  (implicit, real)
        try:
            def _lc_rel():
                fl = sp.solve(F, Ys[1])
                if len(fl) != 1: return None
                f_ = fl[0]; fy = sp.diff(f_, Ys[0])
                if fy == 0: return None
                k = sp.simplify(sp.diff(f_, v) / fy)
                if k.free_symbols or k == 0 or not k.is_real: return None
                w_ = sp.Dummy('w'); g_ = sp.simplify(f_.subs(Ys[0], w_ - k * v) + k)
                if g_.has(v): return None
                P_ = sp.integrate(sp.apart(sp.simplify(1 / g_), w_), w_)
                if P_.has(sp.Integral): return None
                P_ = P_.replace(lambda q_: isinstance(q_, sp.log) and not q_.args[0].is_positive and not isinstance(q_.args[0], sp.Abs), lambda q_: sp.log(sp.Abs(q_.args[0])))
                return sp.Eq(sp.simplify((P_ - v).subs(w_, yv + k * v)), sp.Symbol('C1'))
            _lr, _ = E._run_capped(_lc_rel, 8)
            if _lr is not None: sol = _lr
        except Exception:
            if _STEP_STRICT: raise
    if sol is None and ex == 'timeout' and order == 1:
        # dsolve's default hint search can hang while one specific method is fast (homogeneous x dx + (y-2x) dy = 0): try each named method alone
        for h_ in [h for h in hints if 'Integral' not in h and h not in ('1st_power_series', 'lie_group')][:4][::-1]:
            s_, _e = E._run_capped(lambda: sp.dsolve(ode_eq, yv, hint=h_), 3)
            if s_ is not None: sol = s_; break
    if sol is None and order == 1:
        # homogeneous of degree 0, with roots such as sqrt(x*y) that dsolve cannot handle: y = v x (x, v > 0) gives  int dv/(f(v)-v) = ln x + C
        try:
            _hom_rel = lambda: _hom_implicit(F, Ys, v, yv)
            _hr, _ = E._run_capped(_hom_rel, 10)
            if _hr is not None: sol = _hr; steps[:] = [s_ for s_ in steps if s_.get('t') != "متجانسة"] + _hom_steps()
        except Exception:
            if _STEP_STRICT: raise
    if sol is None:
        if ex == 'timeout': raise InputError("⏱ وقت طويل")
        raise InputError("∄ حل")
    sols = sol if isinstance(sol, list) else [sol]
    try:  # the app is real-variable: a constant solution with a non-real value (y=i) is not a real solution
        _real = [s_ for s_ in sols if not (s_.rhs.is_number and s_.rhs.is_real is False)]
        if _real and len(_real) < len(sols): sols = _real
    except Exception:
        if _STEP_STRICT: raise
    try:  # real-variable app: families containing the imaginary unit are dropped when the equation has none and a real family exists
        if not F.has(sp.I):
            _noI = [s_ for s_ in sols if not s_.rhs.has(sp.I)]
            if _noI and len(_noI) < len(sols): sols = _noI
            elif not _noI and order == 1:
                _alt, _ae = E._run_capped(lambda: _lincomb_solve(F, Ys, v), 10)
                if _alt: sols = [sp.Eq(yv, a_) for a_ in _alt]
    except Exception:
        if _STEP_STRICT: raise
    # compact final answers (Ahmed's rule): factor, powers, trig identities, log laws; each change is verified equal on the reals
    # with the same real domain, otherwise the original is kept. The "how" is shown as a step.
    _CMP0 = None
    try:
        _cs_ = []
        for s_ in sols:
            if s_.lhs == yv and not s_.rhs.has(sp.Integral):
                _nr, _kd = E._run_capped(lambda: CP.compact(s_.rhs), 8)[0] or (s_.rhs, [])
                _cs_.append((s_, _nr, _kd))
            else: _cs_.append((s_, None, []))
        if _cs_ and _cs_[0][2]: _CMP0 = (_cs_[0][0].rhs, _cs_[0][1], _cs_[0][2])
        sols = [sp.Eq(yv, nr_) if kd_ else s_ for s_, nr_, kd_ in _cs_]
    except Exception:
        if _STEP_STRICT: raise
    sol = sols[0]
    yh = None
    if const:
        yh, ch, rts = _hom(coefs, v)
        r_ = _rootsym(coefs, v)
        steps.append(_st("المعادلة المميزة", ('m', _fx(sum(coefs[k] * r_ ** k for k in range(order + 1))) + "=0"), ('t', 'نفرض أن الحل دالة أسية أسها الجذر المجهول مضروبا في المتغير المستقل فتتحول المعادلة إلى معادلة جبرية في الجذر')))
        _rl = [rt for rt, m in rts.items() for _ in range(m)]
        steps.append(_st("الجذور", ('m', _fx(r_) + "=" + (_fx(_rl[0]) if len(_rl) == 1 else _fx(sp.Tuple(*_rl)).replace(r"\left(", "").replace(r"\right)", "")))))
        _cx = any(not rt.is_real for rt in rts); _rp = any(m_ > 1 for m_ in rts.values())
        _why = 'جذور مركبة فالجزء الحقيقي يعطي الأس والجزء التخيلي يعطي جيب وجيب تمام' if _cx else ('جذر مكرر فنضرب الحل المكرر في قوى المتغير المستقل للحصول على حلول مستقلة' if _rp else 'جذور حقيقية مختلفة فكل جذر يعطي حلا أسيا مستقلا')
        if yh is not None:
            steps[-1] = _st("الجذور", steps[-1]['segs'][0] and ('m', steps[-1]['segs'][0]['v']), ('t', _why))
            try:  # show y_h with the SAME constants/labelling as the general solution below (dsolve's), so the IC fit refers to what is displayed
                _cz = {c: 0 for c in sol.rhs.free_symbols if str(c).startswith('C')}
                _yd = sol.rhs if g == 0 else sp.expand(sol.rhs - sol.rhs.subs(_cz))
                if _cz and _yd != 0: yh = _yd
            except Exception:
                if _STEP_STRICT: raise
            steps.append(_st("الحل المتجانس", ('m', "y_h=" + _fx(yh)), ('t', 'نجمع الحلول المستقلة بثوابت اختيارية فنحصل على الحل المتجانس')))
        if g != 0 and yh is not None:
            yp = _clean(sol.rhs - yh.subs({}) )
            yp = sp.simplify(sol.rhs.subs({c: 0 for c in sol.rhs.free_symbols if str(c).startswith('C')}))
            steps.append(_st("حل خاص", ('m', "y_p=" + _fx(yp)), ('t', 'الطرف الأيمن غير صفري فنضيف حلا خاصا يحقق المعادلة الكاملة')))
            steps.append(_st("الحل العام", ('m', "y=y_h+y_p"), ('t', 'الحل العام هو مجموع الحل المتجانس والحل الخاص')))
    elif linear and order == 1:
        a1, a0 = coefs[1], coefs[0]
        P_, Q_ = sp.simplify(a0 / a1), sp.simplify(g / a1)
        mu = sp.simplify(sp.exp(sp.integrate(P_, v)))
        steps.append(_st("خطية من الرتبة الأولى", ('m', r"y'+P(" + str(v) + r")y=Q(" + str(v) + r"),\;P=" + _fx(P_) + r",\;Q=" + _fx(Q_)), ('t', 'نضع المعادلة على الصورة القياسية بقسمة الطرفين على معامل المشتقة')))
        steps.append(_st("معامل التكامل", ('m', r"\mu=e^{\int P\,d" + str(v) + r"}=" + _fx(mu)), ('t', 'نضرب في معامل التكامل لأن مشتقة حاصل ضربه في الدالة المجهولة تساوي معامل التكامل مضروبا في الطرف الأيسر')))
        steps.append(_st("نضرب ونكامل", ('m', r"(\mu y)'=\mu Q\Rightarrow \mu y=\int " + _fx(sp.simplify(mu * Q_)) + r"\,d" + str(v)), ('t', 'نكامل الطرفين ثم نقسم على معامل التكامل لنعزل الدالة المجهولة')))
    elif order == 1 and any('separable' in h for h in hints):
        _sp = _sep_steps(F, Ys, v)
        if _sp: steps.extend(_sp)
        else: steps.append(_st("منفصلة المتغيرات", ('m', r"\frac{dy}{h(y)}=g(" + str(v) + r")\,d" + str(v) + r"\Rightarrow\int\frac{dy}{h(y)}=\int g\,d" + str(v))))
    elif order == 1 and any('Bernoulli' in h for h in hints):
        steps.append(_st("برنولي", ('m', r"y'+P y=Q y^{n}\Rightarrow u=y^{1-n}")))
    elif order == 1 and (_ex_steps or _ex is not None or any('exact' in h for h in hints)):
        if _ex is not None and not _ex_steps:
            _pt = _exact_pot(_ex[0], _ex[1], v, Ys[0])
            if _pt is not None: _ex_steps = _exact_steps(_ex[0], _ex[1], _pt, v, Ys[0])
        if _ex_steps: steps.extend(_ex_steps)
        else: steps.append(_st("تامة", ('m', r"M\,dx+N\,dy=0,\;M_y=N_x\Rightarrow F(x,y)=C")))
    elif order == 1 and any('homogeneous' in h for h in hints):
        steps.append(_st("متجانسة", ('m', r"y=v x\Rightarrow\frac{dv}{f(v)-v}=\frac{dx}{x}")))
    elif order == 2 and any('Euler' in h or 'euler' in h for h in hints):
        steps.append(_st("كوشي-أويلر", ('m', r"y=x^{m}\Rightarrow am(m-1)+bm+c=0")))
    def _resid_ok(rel):
        """substitute the answer back into the ODE at several points: False = wrong, None = could not decide."""
        try:
            Q = sp.Rational
            if rel.lhs != yv:  # implicit relation G(v,y)=C, order 1 only
                if order != 1: return None
                G = (rel.lhs - rel.rhs).subs(yv, Ys[0]); cs_ = [c for c in G.free_symbols if c not in (v, Ys[0])]
                dY = -sp.diff(G, v) / sp.diff(G, Ys[0]); R = F.subs(Ys[1], dY)
                nval = 0
                for xv in (Q(3, 10), Q(7, 10), Q(11, 10)):
                    for yvv in (Q(1, 3), Q(-5, 7), Q(3, 2)):
                        sb = {v: xv, Ys[0]: yvv}; sb.update({c: Q(13, 10) for c in cs_})
                        # a point outside the real domain of the ODE (sqrt(x*y) with x*y < 0) is not a sample of a real solution: skip it
                        if abs(complex(sp.N(F.subs({Ys[1]: 1}).subs(sb), 20)).imag) > 1e-12: continue
                        scale = 1 + abs(complex(sp.N(F.subs({Ys[1]: 1}).subs(sb), 20)))
                        if abs(complex(sp.N(R.subs(sb), 20))) > 1e-9 * scale: return False
                        nval += 1
                return True if nval >= 3 else None
            cs_ = [c for c in rel.rhs.free_symbols if c != v]
            # branch-aware: an explicit family of a sqrt-type ODE (y'=x*sqrt(1-y^2) -> y=sin(C+x^2/2)) satisfies the ODE only on the
            # branch where the root has the right sign, so a single constant can fail at some sample points without the family being wrong.
            # A WRONG family fails for every constant, so require only that SOME constant passes at all 3 points.
            for cv_ in (Q(13, 10), Q(3, 10), Q(-1, 10), Q(2), Q(5), Q(-2), Q(1, 2), Q(7, 3)):
                f0 = rel.rhs.subs({c: cv_ for c in cs_}); good = True
                for xv in (Q(3, 10), Q(7, 10), Q(11, 10)):
                    sb = {Ys[k]: sp.diff(f0, v, k) for k in range(order + 1)}
                    val = complex(sp.N(F.subs(sb).subs(v, xv), 20))
                    if abs(val) > 1e-8 * (1 + abs(complex(sp.N(f0.subs(v, xv), 20)))): good = False; break
                if good: return True
            return False
        except Exception:
            return None
    if _resid_ok(sol) is False:
        # the CAS family failed the residual check: try the separable solution the app built itself (same check), never present an unchecked one
        _alt_ok = False
        try:
            if order == 1 and _SEPY and not ic_list:
                _c1 = sp.Symbol('C1')
                _cand = sp.Eq(yv, sp.simplify(_SEPY[0].subs(sp.Symbol('C'), _c1)))
                if _resid_ok(_cand) is True: sol = _cand; sols = [sol]; _alt_ok = True
        except Exception:
            if _STEP_STRICT: raise
        if not _alt_ok and order == 1:   # dsolve's family failed the check: the homogeneous (y = v x) real relation, same check
            try:
                _hr2, _ = E._run_capped(lambda: _hom_implicit(F, Ys, v, yv), 10)
                if _hr2 is not None and _resid_ok(_hr2) is not False: sol = _hr2; sols = [sol]; _alt_ok = True; steps[:] = [s_ for s_ in steps if s_.get('t') != "متجانسة"] + _hom_steps()
            except Exception:
                if _STEP_STRICT: raise
        if not _alt_ok: raise InputError("∄ تحقق")
    if sol.lhs != yv:
        if order != 1: raise InputError("∄ حل")
        G0 = sol.lhs - sol.rhs; _ys = sp.Symbol('y')
        steps.append(_st("الحل العام", ('m', _fx(sol.lhs.subs(yv, _ys)) + "=" + _fx(sol.rhs.subs(yv, _ys)))))
        rel = sol
        if ic_list:
            if any(o != 0 for o, _, _ in ic_list): raise InputError("∄ شروط")
            consts = sorted([c for c in G0.free_symbols if str(c).startswith('C')], key=str)
            cs = sp.solve([sp.Eq(G0.subs({v: p0, yv: val}), 0) for o, p0, val in ic_list], consts, dict=True)
            if not cs: raise InputError("∄ شروط")
            for o, p0, val in ic_list:
                steps.append(_st("شرط", ('m', "y(" + _fx(p0) + ")=" + _fx(val)), ('t', 'نعوض الشرط الابتدائي في الحل العام فنحصل على معادلة في الثوابت')))
            steps.append(_st("الثوابت", ('m', _cs_tex(cs[0])), ('t', 'نحل هذه المعادلات لنجد قيم الثوابت')))
            rel = sp.Eq(sol.lhs.subs(cs[0]), sol.rhs.subs(cs[0]))
            steps.append(_st("الحل الخاص", ('m', _fx(rel.lhs.subs(yv, _ys)) + "=" + _fx(rel.rhs.subs(yv, _ys))), ('t', 'نعوض قيم الثوابت في الحل العام فنحصل على الحل الخاص')))
        ok_ = _resid_ok(rel)
        return dict(ok=True, rel=True, title="معادلة تفاضلية", steps=steps, result=S(rel.lhs.subs(yv, _ys)) + " = " + S(rel.rhs.subs(yv, _ys)), latex=_fx(rel.lhs.subs(yv, _ys)) + "=" + _fx(rel.rhs.subs(yv, _ys)), check="✓" if ok_ else "")
    gen = sol.rhs
    if order == 1 and _SEPY and _fast is None and any('separable' in h for h in hints):
        try:
            c1_ = [c for c in gen.free_symbols if str(c).startswith('C')]
            if len(c1_) == 1:
                Ks = sp.Symbol('K'); kk = (E._run_capped(lambda: sp.solve(sp.simplify(gen.subs(c1_[0], Ks) - _SEPY[0].subs(sp.Symbol('C'), sp.Symbol('C'))), Ks), 1.5)[0] or [])   # cosmetic step: capped
                if len(kk) == 1 and not kk[0].has(v) and kk[0] != sp.Symbol('C'):
                    steps.append(_st("نعيد تسمية الثابت", ('m', _fx(c1_[0]) + "=" + _fx(kk[0])), ('t', "الثابت الجديد اختياري فنكتبه بنفس الرمز")))
        except Exception: pass
    if _CMP0:
        steps.append(_st("الحل العام", ('m', "y=" + _fx(_CMP0[0]))))
        _prev = _CMP0[0]
        for _k, _c in _CMP0[2]:
            steps.append(_st("نبسّط الإجابة", ('m', "y=" + _fx(_prev) + r"\;\Rightarrow\;y=" + _fx(_c)), ('t', CP.reason(_k)))); _prev = _c
    else:
        steps.append(_st("الحل العام", ('m', "y=" + _fx(gen))))
    res_expr = gen; chk_sol = sol; extra = []
    if ic_list and order == 1 and len(ic_list) == 1 and ic_list[0][0] == 0 and _SEPH and any('separable' in h for h in hints):
        try:
            _p0, _y0 = ic_list[0][1], ic_list[0][2]
            for _r in [q for q in sp.solve(_SEPH[0], Ys[0]) if not q.has(v)]:
                if sp.simplify(_y0 - _r) == 0 and sp.simplify(F.subs({Ys[1]: 0, Ys[0]: _r})) == 0:
                    _dh = sp.diff(_SEPH[0], Ys[0]).subs(Ys[0], _r)
                    if _dh.is_finite is True:   # Lipschitz at the constant: unique solution
                        steps.append(_st("حلول ثابتة", ('m', "y=" + _fx(_r) + r"\Rightarrow y'=0"), ('m', "y(" + _fx(_p0) + ")=" + _fx(_y0))))
                        return dict(ok=True, rel=True, title="معادلة تفاضلية", steps=steps, result="y = " + S(_r), latex="y=" + _fx(_r), check="✓")
        except Exception: pass
    if ic_list:
        for cand in sols:
            gen = cand.rhs
            consts = sorted([c for c in gen.free_symbols if str(c).startswith('C')], key=str)
            conds = [sp.Eq(sp.diff(gen, v, o).subs(v, p0), val) for o, p0, val in ic_list]
            try: cs = sp.solve(conds, consts, dict=True)
            except Exception: cs = []
            if cs:
                cs[0] = _cs_fix(cs[0], gen, v)
                for o, p0, val in ic_list:
                    steps.append(_st("شرط", ('m', "y" + "'" * o + "(" + _fx(p0) + ")=" + _fx(val)), ('t', 'نشتق الحل العام بنفس رتبة الشرط ثم نعوض فيه فنحصل على معادلة ثانية في الثوابت' if o > 0 else 'نعوض الشرط الابتدائي في الحل العام فنحصل على معادلة في الثوابت')))
                steps.append(_st("الثوابت", ('m', _cs_tex(cs[0])), ('t', 'نحل هذه المعادلات لنجد قيم الثوابت')))
                res_expr = sp.simplify(gen.subs(cs[0])); chk_sol = sp.Eq(yv, res_expr)
                _pk = None
                try:
                    _pn, _pkd = E._run_capped(lambda: CP.compact(res_expr), 8)[0] or (res_expr, [])
                    if _pkd: _pk = (res_expr, _pn, _pkd)
                except Exception:
                    if _STEP_STRICT: raise
                steps.append(_st("الحل الخاص", ('m', "y=" + _fx(res_expr)), ('t', 'نعوض قيم الثوابت في الحل العام فنحصل على الحل الخاص')))
                if _pk:
                    res_expr = _pk[1]; chk_sol = sp.Eq(yv, res_expr)
                    _prev = _pk[0]
                    for _k, _c in _pk[2]:
                        steps.append(_st("نبسّط الإجابة", ('m', "y=" + _fx(_prev) + r"\;\Rightarrow\;y=" + _fx(_c)), ('t', CP.reason(_k)))); _prev = _c
                break
        else:
            # the explicit family (LambertW) has no real member through the initial point: use the real implicit relation of y' = g(kx+y)
            _li = None
            if order == 1 and len(ic_list) == 1 and ic_list[0][0] == 0:
                _li, _e = E._run_capped(lambda: _lincomb_implicit(F, Ys, v), 8)
            if not _li and order == 1 and len(ic_list) == 1 and ic_list[0][0] == 0 and _SEPH and any('separable' in h for h in hints):
                # separable y' = g(x) h(y): the real implicit relation  int dy/h - int g dx = C  (log|.| for the logarithmic parts)
                def _sep_imp():
                    hy_, gx_ = _SEPH[0], _SEPH[1]
                    absl = lambda e_: e_.replace(lambda q_: isinstance(q_, sp.log) and not q_.args[0].is_positive and not isinstance(q_.args[0], sp.Abs), lambda q_: sp.log(sp.Abs(q_.args[0])))
                    Hy = sp.integrate(sp.apart(sp.simplify(1 / hy_), Ys[0]), Ys[0]); Gx = sp.integrate(gx_, v)
                    if Hy.has(sp.Integral) or Gx.has(sp.Integral): return None
                    return sp.simplify(absl(Hy) - absl(Gx)), None
                _li, _e = E._run_capped(_sep_imp, 8)
            if not _li: raise InputError("∄ شروط")
            P0 = _li[0].subs(Ys[0], yv); _p0, _y0 = ic_list[0][1], ic_list[0][2]
            C1_ = sp.Symbol('C1'); cval = sp.simplify(P0.subs({v: _p0, yv: _y0}))
            if not cval.is_real or cval.has(sp.zoo, sp.nan, sp.oo, -sp.oo): raise InputError("∄ شروط")
            _ys = sp.Symbol('y')
            # the explicit LambertW "general solution" step was a dead end for this initial point: drop it so only one general solution shows
            steps[:] = [s_ for s_ in steps if not (s_.get('t') == "الحل العام" and s_['segs'] and s_['segs'][0]['v'].startswith("y="))]
            if _LCINFO and _li and _li[1] is not None:
                g_, P_, w_, k_, y0_, v0_ = _LCINFO[0]; us = sp.Symbol('u'); dd = lambda e_: _fx(e_.subs(w_, us).subs(y0_, _ys))
                steps.append(_st("نعوض", ('m', "u=y" + ("+" if k_ > 0 else "-") + (_fx(abs(k_)) if abs(k_) != 1 else "") + "x\\Rightarrow u'=y'" + ("+" if k_ > 0 else "-") + _fx(abs(k_)) + "=" + dd(g_)), ('t', "نسمي المجموع متغيرا جديدا فتصبح المعادلة قابلة لفصل المتغيرات")))
                steps.append(_st("نفصل المتغيرات", ('m', "\\frac{du}{" + dd(g_) + "}=dx"), ('t', "ننقل المتغير الجديد في طرف والمتغير المستقل في الطرف الآخر")))
                steps.append(_st("نكامل", ('m', "\\int\\frac{du}{" + dd(g_) + "}=" + dd(P_) + "=x+C"), ('t', "نكامل الطرفين")))
            steps.append(_st("الحل العام", ('m', _fx(P0.subs(yv, _ys)) + "=C_1")))
            steps.append(_st("شرط", ('m', "y(" + _fx(_p0) + ")=" + _fx(_y0)), ('t', 'نعوض الشرط الابتدائي في الحل العام فنحصل على معادلة في الثوابت')))
            steps.append(_st("الثوابت", ('m', "C_1=" + _fx(cval)), ('t', 'نحل هذه المعادلات لنجد قيم الثوابت')))
            rel = sp.Eq(P0, cval)
            steps.append(_st("الحل الخاص", ('m', _fx(rel.lhs.subs(yv, _ys)) + "=" + _fx(rel.rhs)), ('t', 'نعوض قيم الثوابت في الحل العام فنحصل على الحل الخاص')))
            ok_ = _resid_ok(rel)
            if not ok_:   # d/dx log|z| = d/dx log z, so verify symbolically with the bars dropped
                try:
                    Gc = (rel.lhs).subs(yv, Ys[0]).replace(lambda q_: isinstance(q_, sp.Abs), lambda q_: q_.args[0])
                    dY = -sp.diff(Gc, v) / sp.diff(Gc, Ys[0])
                    ok_ = sp.simplify(F.subs(Ys[1], dY)) == 0
                except Exception: ok_ = False
            return dict(ok=True, rel=True, title="معادلة تفاضلية", steps=steps, result=S(rel.lhs.subs(yv, _ys)) + " = " + S(rel.rhs.subs(yv, _ys)), latex=_fx(rel.lhs.subs(yv, _ys)) + "=" + _fx(rel.rhs), check="✓" if ok_ else "")
    elif len(sols) > 1:
        extra = [s_.rhs for s_ in sols[1:]]
    chk = ""
    try:
        _cr, _ce = E._run_capped(lambda: sp.checkodesol(ode_eq, chk_sol)[0], 8)   # capped: checkodesol can hang on Lambert-W families
        if _cr: chk = "✓"
    except Exception as exc:
        log_suppressed(_LOG, "solve_ode.checkodesol", exc)
    allr = [res_expr] + extra; _relp = []; _note = ''
    if order == 1 and not ic_list and _SEPH and any('separable' in h for h in hints):
        _cheap = sp.Poly(_SEPH[0], Ys[0]).degree() <= 2 if _SEPH[0].is_polynomial(Ys[0]) else False
        _rc, _e = (E._run_capped(lambda: _real_cover(res_expr, _SEPH[0], Ys, v, F), 3) if _cheap else (None, 'skipped'))
        _ex_b, _part = _rc if _rc is not None else ([], False)
        _hasroot = bool([q for q in sp.solve(_SEPH[0], Ys[0]) if not q.has(v)])
        if (not _cheap or _rc is None) and _hasroot: _note = 'اكتمال الحلول غير مؤكد ولم نتحقق من وجود فروع أخرى'
        if _ex_b: allr = allr[:1] + _ex_b + allr[1:]
        if _part: _note = 'الحل جزئي والعائلة المعروضة لا تغطي كل المجالات'
        if _part and _SEPREL: _relp = [_SEPREL[0]]
    if order == 1 and not ic_list and _SEPH and any('separable' in h for h in hints):
        try:
            for r_ in [q for q in sp.solve(_SEPH[0], Ys[0]) if not q.has(v) and q.is_real is not False][:3]:
                cc_ = [c for c in res_expr.free_symbols if str(c).startswith('C')]
                inside = bool(cc_) and any(abs(complex(sp.N(q_)).imag) < 1e-9 for q_ in sp.solve(sp.simplify(res_expr - r_), cc_[0]) if not q_.free_symbols)
                if not inside: allr.append(r_)
        except Exception: pass
    if order == 1 and (chk or (_SEPH and not ic_list)):
        try:
            _ok_all, _e = E._run_capped(lambda: _fam_ok(F, Ys, v, allr), 6)
            if not _ok_all:
                chk = ""
                if not ic_list and _SEPREL and not _relp:
                    if _rel_ok(F, Ys, v, _SEPREL[0]):
                        _relp = [_SEPREL[0]]   # added, nothing removed
                        _n2 = 'عرضنا العلاقة الضمنية لأن بعض الصيغ الصريحة لم تكن حقيقية في عينة الفحص'
                        _note = (_note + ' | ' if _note else '') + _n2
                        if any(q.has(sp.sin, sp.cos, sp.tan) for q in [_SEPH[0]]) if _SEPH else False:
                            _note += ' | ' + 'الحلول الثابتة المعروضة بعض الجذور فقط وقد توجد جذور دورية أخرى'
        except Exception: chk = ""
    try:
        if order == 1 and not ic_list and _SEPH and (len(allr) > 1 or _relp):
            for i_, st_ in enumerate(steps):
                if st_.get('t') == "الحل العام":
                    steps[i_] = _st("الحل العام", ('m', _stack(["y=" + _fx(e_) for e_ in allr] + [_fx(q_.lhs.subs(sp.Function('y')(v), sp.Symbol('y'))) + "=" + _fx(q_.rhs) for q_ in _relp])))
    except Exception:
        if _STEP_STRICT: raise
    return dict(ok=True, rel=True, title="معادلة تفاضلية", steps=steps, result="  ،  ".join(["y = " + S(e_) for e_ in allr] + [S(q_.lhs.subs(yv, sp.Symbol('y'))) + " = " + S(q_.rhs.subs(yv, sp.Symbol('y'))) for q_ in _relp]), latex=_stack(["y=" + _fx(e_) for e_ in allr] + [_fx(q_.lhs.subs(sp.Function('y')(v), sp.Symbol('y'))) + "=" + _fx(q_.rhs) for q_ in _relp]), check=("" if _relp else chk), **({"note": _note} if _note else {}))

def solve_system(text):
    """نظام معادلات تفاضلية من الرتبة الأولى: x'=..; y'=.. مع شروط x(0)=.. اختيارية. المتغير t."""
    parts = T._split_top(text.replace('\n', ';'))
    names, rhs, ics = [], [], []
    for p_ in parts:
        pp = p_.replace(' ', '')
        m = re.fullmatch(r"([a-z])'=(.+)", pp)
        m2 = re.fullmatch(r"([a-z])\((.+?)\)=(.+)", pp)
        if m: names.append(m.group(1)); rhs.append(m.group(2))
        elif m2: ics.append((m2.group(1), PR(m2.group(2)), PR(m2.group(3))))
        else: raise InputError("⚠ نظام")
    if len(names) < 2: raise InputError("⚠ ناقص")
    tt = E.t
    fn = {n: sp.Function(n) for n in names}
    loc = dict(E._defs_locals())
    for n in names: loc[n] = fn[n](tt)
    R = [E.safe_parse(r_, loc) for r_ in rhs]
    X = [fn[n](tt) for n in names]
    eqs = [sp.Eq(sp.diff(X[i], tt), R[i]) for i in range(len(names))]
    steps = [_st("النظام", ('m', r"\begin{cases}" + r"\\".join(n + "'=" + _fx(R[i].subs({fn[m](tt): sp.Symbol(m) for m in names})) for i, n in enumerate(names)) + r"\end{cases}"))]
    syms = sp.symbols('u0:%d' % len(names))
    ics_n = [(n_, p0_, v_) for n_, p0_, v_ in ics]
    A = None
    try:
        sub = dict(zip(X, syms))
        Rs = [sp.expand(r.subs(sub)) for r in R]
        A = sp.Matrix([[sp.diff(r, s_) for s_ in syms] for r in Rs])
        Fv = sp.Matrix([sp.simplify(Rs[i] - sum(A[i, j] * syms[j] for j in range(len(names)))) for i in range(len(names))])
        if any(f.has(*syms) for f in Fv) or A.has(tt): A = None
    except Exception: A = None
    if A is not None:
        steps.append(_st("الصورة المصفوفية", ('m', r"X'=AX" + ("" if all(f == 0 for f in Fv) else "+F") + r",\;A=" + sp.latex(A))))
        try:
            ev = A.eigenvals()
            steps.append(_st("القيم الذاتية", ('m', r"\lambda=" + sp.latex(sp.Tuple(*[k for k, m in ev.items() for _ in range(m)])).replace(r"\left(", "").replace(r"\right)", ""))))
        except Exception as exc:
            log_suppressed(_LOG, "solve_system.eigenvals", exc)
    if A is not None:
        try:
            import lsys
            _dr, _de = E._run_capped(lambda: lsys.detailed(names, A, Fv.subs({s_: 0 for s_ in syms}) if False else sp.Matrix([sp.simplify(Rs[i] - sum(A[i, j] * syms[j] for j in range(len(names)))) for i in range(len(names))]), tt, ics_n), 25)
        except Exception:
            _dr = None
        if _dr is not None and _dr.get('ok') and _dr.get('check') == '✓':
            _dr['steps'] = [steps[0]] + _dr['steps']
            return _dr
    sol, ex = E._run_capped(lambda: sp.dsolve(eqs), 15)
    if sol is None: raise InputError("⏱ وقت طويل" if ex == 'timeout' else "∄ حل")
    steps.append(_st("الحل العام", ('m', r"\begin{cases}" + r"\\".join(_fx(s_.lhs) + "=" + _fx(s_.rhs) for s_ in sol) + r"\end{cases}")))
    final = sol
    if ics:
        consts = sorted({c for s_ in sol for c in s_.rhs.free_symbols if str(c).startswith('C')}, key=str)
        conds = []
        for n, p0, val in ics:
            s_ = [q for q in sol if q.lhs.func == fn[n]][0]
            conds.append(sp.Eq(s_.rhs.subs(tt, p0), val))
            steps.append(_st("شرط", ('m', n + "(" + _fx(p0) + ")=" + _fx(val)), ('t', 'نعوض الشرط الابتدائي في الحل العام فنحصل على معادلة في الثوابت')))
        cs = sp.solve(conds, consts, dict=True)
        if not cs: raise InputError("∄ شروط")
        steps.append(_st("الثوابت", ('m', _cs_tex(cs[0])), ('t', 'نحل هذه المعادلات لنجد قيم الثوابت')))
        final = [sp.Eq(s_.lhs, sp.simplify(s_.rhs.subs(cs[0]))) for s_ in sol]
        steps.append(_st("الحل الخاص", ('m', r"\begin{cases}" + r"\\".join(_fx(s_.lhs) + "=" + _fx(s_.rhs) for s_ in final) + r"\end{cases}"), ('t', 'نعوض قيم الثوابت في الحل العام فنحصل على الحل الخاص')))
    chk = ""
    try:
        okc = all(abs(complex(sp.N((sp.diff(s_.rhs, tt) - R[i].subs({X[j]: final[j].rhs for j in range(len(names))})).subs(tt, 0.83)))) < 1e-8 for i, s_ in enumerate(final))
        chk = "✓" if okc else ""
    except (TypeError, ValueError, ZeroDivisionError, OverflowError) as exc:
        log_suppressed(_LOG, "solve_system.numeric_check", exc)
    return dict(ok=True, rel=True, title="نظام معادلات تفاضلية", steps=steps, result="  ،  ".join(S(s_.lhs) + " = " + S(s_.rhs) for s_ in final),
                latex=r",\;".join(_fx(s_.lhs) + "=" + _fx(s_.rhs) for s_ in final), check=chk)
