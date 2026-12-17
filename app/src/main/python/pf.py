"""تفكيك لكسور جزئية (apart) وتوحيد الكسور (together). خطوات رياضية فقط."""
import sympy as sp
from engine import P, S, InputError, x
from trans import _st, _fx
from runtime_utils import get_logger, log_suppressed

_LOG = get_logger("pf")

def _var(f):
    fs = f.free_symbols
    for n in ('x', 's', 't', 'z', 'n'):
        for q in fs:
            if str(q) == n: return q
    return x if not fs else sorted(fs, key=str)[0]

def _chk(a, b, v):
    try:
        d = sp.simplify(sp.together(a - b))
        if d == 0: return True
        for pt in (0.37, 1.9, -2.3):
            if abs(complex((a - b).subs(v, pt).evalf())) > 1e-8: return False
        return True
    except Exception: return False

def apart_steps(text):
    f = P(text); v = _var(f)
    num, den = sp.fraction(sp.cancel(sp.together(f)))
    if not den.has(v): raise InputError("⚠ مفيش مقام")
    if not (sp.Poly(num, v).is_polynomial if False else True): pass
    try:
        pn = sp.Poly(num, v); pd = sp.Poly(den, v)
    except Exception:
        raise InputError("⚠ مش دالة كسرية")
    if pd.degree() < 1 or any(c.free_symbols - {v} for c in pn.all_coeffs() + pd.all_coeffs()):
        res = sp.apart(f, v)
        return dict(ok=True, title="كسور جزئية", steps=[_st("", ('m', _fx(f)))], result=S(res), latex=_fx(res), check="✓" if _chk(res, f, v) else "")
    st = [_st("الدالة", ('m', _fx(f)))]
    q, r = sp.div(pn, pd)
    if pd.degree() <= pn.degree():
        st.append(_st("القسمة الطويلة", ('m', _fx(f) + '=' + _fx(q.as_expr()) + '+' + _fx(sp.Mul(r.as_expr(), 1 / den, evaluate=False)))))
    rn = r.as_expr()
    c, facs = sp.factor_list(den, v)
    st.append(_st("تحليل المقام", ('m', _fx(sp.factor(den)))))
    syms = []; tmpl = 0; k = 0
    for fa, m in facs:
        d = sp.degree(fa, v)
        for j in range(1, m + 1):
            if d == 1:
                k += 1; A = sp.Symbol('A_{%d}' % k); syms.append(A); tmpl += A / fa ** j
            elif d == 2:
                k += 1; A = sp.Symbol('A_{%d}' % k); B = sp.Symbol('B_{%d}' % k); syms += [A, B]; tmpl += (A * v + B) / fa ** j
            else:
                k += 1; cs = [sp.Symbol('C_{%d%d}' % (k, i)) for i in range(d)]; syms += cs
                tmpl += sum(cs[i] * v ** i for i in range(d)) / fa ** j
    st.append(_st("الصيغة", ('m', _fx(sp.Mul(rn, 1 / den, evaluate=False)) + '=' + sp.latex(tmpl, order='none'))))
    lhs = sp.expand(rn / c)
    rhs = sp.expand(sp.cancel(tmpl * den / c))
    st.append(_st("نضرب في المقام", ('m', _fx(rn) + '=' + _fx(rhs))))
    eqs = sp.Poly(lhs - rhs, v).all_coeffs()
    st.append(_st("نساوي المعاملات", ('m', r'\begin{cases}' + r'\\'.join(sp.latex(sp.Eq(e, 0)) for e in eqs) + r'\end{cases}')))
    sol = sp.solve(eqs, syms, dict=True)
    if not sol: raise InputError("⚠ ما اتفككتش")
    sol = sol[0]
    st.append(_st("المجاهيل", ('m', r',\ '.join(sp.latex(a) + '=' + sp.latex(sol.get(a, 0)) for a in syms))))
    res = q.as_expr() + sp.Add(*[ (tmpl.subs(sol)).as_ordered_terms()[i] for i in range(0)]) if False else q.as_expr() + tmpl.subs(sol)
    res = sp.Add(q.as_expr(), *[sp.simplify(t_) if False else t_ for t_ in sp.Add.make_args(sp.expand(tmpl.subs(sol), deep=False)) if t_ != 0]) if False else q.as_expr() + tmpl.subs(sol)
    ok = _chk(res, f, v)
    try:
        ra = sp.apart(f, v)
        if _chk(ra, f, v): res = ra
    except Exception as exc:
        log_suppressed(_LOG, "apart_steps.sympy_apart", exc)
    st.append(_st("الناتج", ('m', _fx(f) + '=' + _fx(res))))
    return dict(ok=True, title="كسور جزئية", steps=st, result=S(res), latex=_fx(res), check="✓" if ok else "")

def together_steps(text):
    f = P(text); v = _var(f)
    st = [_st("المقدار", ('m', _fx(f)))]
    terms = sp.Add.make_args(sp.expand(f)) if f.is_Add else sp.Add.make_args(f)
    t2 = sp.together(f)
    n, d = sp.fraction(t2)
    st.append(_st("المقام المشترك", ('m', _fx(sp.factor(d)))))
    nn = sp.expand(n)
    st.append(_st("البسط بعد التوحيد", ('m', _fx(nn))))
    res = sp.cancel(t2)
    rn, rd = sp.fraction(res)
    if sp.simplify(rn * d - nn * rd) == 0 and (rn != n or rd != d):
        st.append(_st("اختصار", ('m', _fx(sp.Mul(sp.factor(rn), 1 / sp.factor(rd), evaluate=False)))))
    out = sp.factor(res)
    ok = _chk(res, f, v)
    return dict(ok=True, title="توحيد المقامات", steps=st, result=S(out), latex=_fx(out), check="✓" if ok else "")
