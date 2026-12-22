# -*- coding: utf-8 -*-
"""حل مفصّل لنظام خطي بمعاملات ثابتة X' = A X + F(t): مصفوفة، قيم/متجهات ذاتية، متجانس، خاص، عام، تحقق"""
import sympy as sp
import trans as T
from engine import S

def _fx(e): return T._fx(e)
def _st(ar, *parts): return T._st(ar, *parts)

def _vec(entries):
    return sp.Matrix(list(entries))

def _sy(l): return sp.Symbol(l) if isinstance(l, str) else l

def _cases(lhs, rhs):
    return r"\begin{cases}" + r"\\".join(_fx(_sy(l)) + "=" + _fx(r) for l, r in zip(lhs, rhs)) + r"\end{cases}"

def _simp(e):
    e = sp.expand(e)
    try:
        e2 = sp.simplify(e)
        return e2 if sp.count_ops(e2) <= sp.count_ops(e) + 2 else e
    except Exception:
        return e

def _parse_term(term, tt):
    coeff = sp.Integer(1); k = 0; g = sp.Integer(0); w = sp.Integer(0)
    for f in sp.Mul.make_args(term):
        if not f.has(tt): coeff *= f
        elif f == tt: k += 1
        elif f.is_Pow and f.base == tt and f.exp.is_Integer and f.exp > 0: k += int(f.exp)
        elif f.func == sp.exp:
            q = sp.simplify(f.args[0] / tt)
            if q.has(tt): return None
            g += q
        elif f.func in (sp.sin, sp.cos):
            q = sp.simplify(f.args[0] / tt)
            if q.has(tt) or w != 0: return None
            if q < 0:
                q = -q
                if f.func == sp.sin: coeff = -coeff
            w = q
            coeff = (coeff, f.func)
        else: return None
    return coeff, k, g, w

def _classes(F, tt):
    """يقسّم الطرف الأيمن لأصناف (γ, ω): t^k e^(γt) cos/sin(ωt). يرجع {(γ,ω): (درجة, متجه)} أو None."""
    out = {}
    n = len(F)
    for i, f in enumerate(F):
        for term in sp.Add.make_args(sp.expand(f)):
            if term == 0: continue
            pr = _parse_term(term, tt)
            if pr is None: return None
            co, k, g, w = pr
            term_ = term
            key = (g, w)
            d, vec = out.get(key, (0, sp.zeros(n, 1)))
            vec[i] += term_
            out[key] = (max(d, k), vec)
    return out

def detailed(names, A, F, tt, ics):
    n = len(names)
    lam = sp.Symbol('lambda')
    I_ = sp.eye(n)
    syms = [sp.Symbol(nm) for nm in names]
    fns = [sp.Function(nm)(tt) for nm in names]
    steps = []
    Xv = sp.Matrix(syms)
    dX = sp.Matrix([sp.Symbol(nm + "'") for nm in names])
    steps.append(_st("الصورة المصفوفية", ('m', _fx(dX) + "=" + _fx(A) + _fx(Xv) + ("" if all(f == 0 for f in F) else "+" + _fx(F)))))
    # المعادلة المميزة والقيم الذاتية
    p = sp.expand((A - lam * I_).det())
    if any(sp.degree(fc, lam) > 2 for fc, _m in sp.factor_list(p)[1]): return None
    roots = sp.roots(sp.Poly(p, lam))
    if sum(roots.values()) != n: return None
    steps.append(_st("المعادلة المميزة", ('m', r"\det(A-\lambda I)=" + _fx(sp.factor(p)) + "=0")))
    lst = []
    for r_, m_ in sorted(roots.items(), key=lambda kv: (sp.re(kv[0]), sp.im(kv[0]))):
        lst += [r_] * m_
    steps.append(_st("القيم الذاتية", ('m', r"\lambda=" + ",\\;".join(_fx(v) for v in lst))))
    # جوردان
    P, J = A.jordan_form()
    sols = []; i = 0
    while i < n:
        l0 = sp.simplify(J[i, i]); s = 1
        while i + s < n and J[i + s - 1, i + s] == 1: s += 1
        cols = [P[:, i + k].applyfunc(sp.simplify) for k in range(s)]
        im = sp.im(l0)
        if im == 0:
            steps.append(_st("المتجه الذاتي", ('m', r"\lambda=" + _fx(l0) + r":\;(A-\lambda I)v=0\;\Rightarrow\;v_1=" + _fx(cols[0]))))
            for k in range(1, s):
                steps.append(_st("متجه معمّم", ('m', r"(A-\lambda I)v_{%d}=v_{%d}\;\Rightarrow\;v_{%d}=" % (k + 1, k, k + 1) + _fx(cols[k]))))
            for j in range(s):
                v = sp.zeros(n, 1)
                for q in range(j + 1): v += tt ** q / sp.factorial(q) * cols[j - q]
                sols.append((sp.exp(l0 * tt) * v).applyfunc(sp.simplify))
        else:
            if s > 1: return None
            if im > 0:
                v = cols[0]
                a = v.applyfunc(sp.re); b = v.applyfunc(sp.im)
                al, be = sp.re(l0), sp.im(l0)
                steps.append(_st("متجه ذاتي مركّب", ('m', r"\lambda=" + _fx(l0) + r":\;v=" + _fx(v) + "=" + _fx(a) + "+i" + _fx(b))))
                steps.append(_st("نفصل الجزء الحقيقي والتخيلي", ('m', r"e^{\lambda t}v=e^{" + _fx(al * tt) + r"}\left(" + _fx(a) + r"\cos " + _fx(be * tt) + "-" + _fx(b) + r"\sin " + _fx(be * tt) + r"\right)+i\,e^{" + _fx(al * tt) + r"}\left(" + _fx(a) + r"\sin " + _fx(be * tt) + "+" + _fx(b) + r"\cos " + _fx(be * tt) + r"\right)")))
                sols.append((sp.exp(al * tt) * (a * sp.cos(be * tt) - b * sp.sin(be * tt))).applyfunc(sp.simplify))
                sols.append((sp.exp(al * tt) * (a * sp.sin(be * tt) + b * sp.cos(be * tt))).applyfunc(sp.simplify))
        i += s
    if len(sols) != n: return None
    Phi = sp.Matrix.hstack(*sols)
    if (Phi.diff(tt) - A * Phi).applyfunc(lambda z: sp.simplify(z)) != sp.zeros(n, n): return None
    Cs = sp.symbols('C1:%d' % (n + 1))
    Xh = sum((Cs[k] * sols[k] for k in range(n)), sp.zeros(n, 1)).applyfunc(sp.expand)
    steps.append(_st("الحل المتجانس", ('m', _cases(names, [sp.simplify(e) for e in Xh]).replace("{cases}", "{cases}"))))
    # الحل الخاص
    Fz = all(sp.simplify(f) == 0 for f in F)
    Xp = sp.zeros(n, 1)
    if not Fz:
        cl = _classes(F, tt)
        if cl is not None:
            c_, s_ = sp.symbols('cc_ ss_')
            total = sp.zeros(n, 1); allun = []; shapes = []; eqlist = []; solvals = {}
            for ci, ((g, w), (d, Fc)) in enumerate(cl.items()):
                m = sum(mu for r_, mu in roots.items() if sp.simplify(r_ - (g + sp.I * w)) == 0)
                deg = d + m
                A_s = [[sp.Symbol(('a_{%s}' % (str(k) if ci == 0 else '%d,%d' % (ci, k))).replace('a', 'abcdefgh'[r], 1)) for k in range(deg + 1)] for r in range(n)]
                B_s = [[sp.Symbol('b_{%s%d,%d}' % (names[r], ci, k)) for k in range(deg + 1)] for r in range(n)]
                env = sp.exp(g * tt)
                if w == 0:
                    ans = sp.Matrix([env * sum(A_s[r][k] * tt ** k for k in range(deg + 1)) for r in range(n)]); unk = [u for row in A_s for u in row]
                else:
                    ans = sp.Matrix([env * sum((A_s[r][k] * sp.cos(w * tt) + B_s[r][k] * sp.sin(w * tt)) * tt ** k for k in range(deg + 1)) for r in range(n)]); unk = [u for row in A_s for u in row] + [u for row in B_s for u in row]
                eq = (ans.diff(tt) - A * ans - Fc) * sp.exp(-g * tt)
                eqs = []
                for r in range(n):
                    e_ = sp.expand(sp.expand(eq[r]).subs({sp.cos(w * tt): c_, sp.sin(w * tt): s_}) if w != 0 else sp.expand(eq[r]))
                    pol = sp.Poly(e_, tt, c_, s_)
                    eqs += [co for co in pol.coeffs() if co != 0]
                sol = sp.solve(eqs, unk, dict=True)
                if not sol: return None
                sol = sol[0]
                free = {u: 0 for u in unk if u not in sol}
                vals = {u: sp.simplify(sol[u].subs(free)) if u in sol else 0 for u in unk}
                shapes.append(ans); allun += unk; eqlist += eqs; solvals.update(vals)
                total += ans.subs(vals)
            shape = sum(shapes, sp.zeros(n, 1))
            steps.append(_st("نفرض حلاً خاصاً بنفس شكل الطرف الأيمن", ('m', _cases([nm + "_p" for nm in names], list(shape)))))
            steps.append(_st("نعوّض في المعادلة ونساوي المعاملات", ('m', r"\begin{cases}" + r"\\".join(_fx(e_) + "=0" for e_ in eqlist[:12]) + (r"\\\vdots" if len(eqlist) > 12 else "") + r"\end{cases}")))
            steps.append(_st("نحل المعادلات", ('m', ",\\;".join(_fx(u) + "=" + _fx(solvals[u]) for u in allun[:16]) + (r",\;\ldots" if len(allun) > 16 else ""))))
            Xp = total.applyfunc(_simp)
            steps.append(_st("الحل الخاص", ('m', _cases([nm + "_p" for nm in names], list(Xp)))))
        else:
            steps.append(_st("نستخدم تغيير الثوابت", ('m', r"X_p=\Phi(t)\int\Phi(t)^{-1}F(t)\,dt")))
            steps.append(_st("المصفوفة الأساسية", ('m', r"\Phi(t)=" + _fx(Phi.applyfunc(sp.simplify)))))
            Pi = Phi.inv().applyfunc(sp.simplify)
            g = (Pi * F).applyfunc(sp.simplify)
            steps.append(_st("نحسب", ('m', r"\Phi^{-1}F=" + _fx(g))))
            u = g.applyfunc(lambda z: sp.integrate(z, tt))
            if any(z.has(sp.Integral) for z in u): return None
            steps.append(_st("نكامل", ('m', r"\int\Phi^{-1}F\,dt=" + _fx(u.applyfunc(sp.simplify)))))
            Xp = (Phi * u).applyfunc(_simp)
            steps.append(_st("الحل الخاص", ('m', _cases([nm + "_p" for nm in names], list(Xp)))))
    G = (Xh + Xp).applyfunc(_simp)
    steps.append(_st("الحل العام مجموع المتجانس والخاص", ('m', _cases(names, [sp.simplify(e) for e in G]))))
    final = G
    if ics:
        consts = list(Cs)
        conds = []
        for nm, p0, val in ics:
            k = names.index(nm)
            conds.append(sp.Eq(G[k].subs(tt, p0), val))
            steps.append(_st("شرط", ('m', _fx(sp.Symbol(nm)) + "(" + _fx(p0) + ")=" + _fx(val))))
        cs_ = sp.solve(conds, consts, dict=True)
        if not cs_: return None
        steps.append(_st("الثوابت", ('m', ",\\;".join(_fx(k_) + "=" + _fx(v_) for k_, v_ in cs_[0].items()))))
        final = G.subs(cs_[0]).applyfunc(_simp)
        steps.append(_st("الحل الخاص بالشروط", ('m', _cases(names, [sp.simplify(e) for e in final]))))
    # تحقق بالتعويض
    d = final.diff(tt).applyfunc(_simp)
    rhs = (A * final + F).applyfunc(_simp)
    okc = all(sp.simplify(d[k] - rhs[k]) == 0 for k in range(n))
    steps.append(_st("تحقق نشتق الحل", ('m', ",\\;".join(_fx(sp.Symbol(nm + "'")) + "=" + _fx(d[k]) for k, nm in enumerate(names)))))
    steps.append(_st("تحقق نعوّض في الطرف الأيمن", ('m', ",\\;".join(_fx(rhs[k]) for k in range(n)) + (r"\;\checkmark" if okc else ""))))
    res = "  ،  ".join("%s(t) = %s" % (nm, S(sp.simplify(final[k]))) for k, nm in enumerate(names))
    ltx = r",\;".join(_fx(sp.Symbol(nm)) + "(t)=" + _fx(sp.simplify(final[k])) for k, nm in enumerate(names))
    return dict(ok=True, title="نظام معادلات تفاضلية", steps=steps, result=res, latex=ltx, check="✓" if okc else "")
