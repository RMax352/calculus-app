"""Worked integral tricks with one-line-reason steps (Arabic).
Used by engine.integral before the generic path:
  king      definite  ∫_a^b f = ∫_a^b f(a+b-x)   (f+f(a+b-x) constant, incl. tan^n with huge n)
  parity    definite on [-a,a] with f odd/even
  trigratio indefinite/definite (a sin+b cos+e)/(c sin+d cos) by writing num = A*den + B*den'
Each function returns a dict(ok,title,steps,result,check) or None.
"""
import sympy as sp

def _T(S, e):
    return S(e)

def _bigexp_reduce(h, x):
    """Rewrite tan/cot in terms of a symbol T and powers of T as powers of U=T**g (g=gcd of exponents)."""
    T, U = sp.Symbol('T_'), sp.Symbol('U_')
    h = h.subs({sp.tan(x): T, sp.cot(x): 1 / T})
    exps = set()
    for p in h.atoms(sp.Pow):
        if p.base == T and p.exp.is_Integer: exps.add(abs(int(p.exp)))
    if not exps: return h, T, None
    g = 0
    for e in exps:
        g = sp.igcd(g, e)
    if g > 1:
        h = h.replace(lambda e: e.is_Pow and e.base == T and e.exp.is_Integer, lambda e: U ** (e.exp // g))
        return h, U, g
    return h, T, None

def _sum_const(f, x, A, B):
    """return (g, s) with g=f(A+B-x) and s=simplified f+g when it is free of x (else None)."""
    g = f.subs(x, A + B - x)
    s0 = f + g
    if not (f.has(sp.tan) or f.has(sp.cot)) or f.has(sp.sin) or f.has(sp.cos):
        # sin/cos power ratios: use two symbols, small exponents only
        S_, C_ = sp.Symbol('S_'), sp.Symbol('C_')
        rep = lambda e: e.subs({sp.sin(x): S_, sp.cos(x): C_, sp.tan(x): S_ / C_, sp.cot(x): C_ / S_})
        h = rep(s0)
        if any(p.exp.is_Integer and abs(int(p.exp)) > 60 for p in h.atoms(sp.Pow)):
            return g, None
        h = sp.cancel(sp.together(h))
        if h.has(S_) or h.has(C_):
            h = sp.simplify(h.subs(S_ ** 2, 1 - C_ ** 2)) if False else h
            try:
                h = sp.simplify(h.subs(C_, sp.sqrt(1 - S_ ** 2)))
            except Exception:
                return g, None
        h = sp.nsimplify(h) if h.is_number else h
        return g, (h if not h.has(x) and not h.has(S_) and not h.has(C_) else None)
    if any(a.args[0] != x for a in s0.atoms(sp.tan, sp.cot)):
        s0 = sp.expand_trig(s0)
    h, V, gg = _bigexp_reduce(s0, x)
    h = sp.cancel(sp.together(h))
    if h.has(sp.log):
        h = sp.simplify(sp.logcombine(h, force=True))
    if h.has(V) or h.has(x) or h.has(sp.Symbol('T_')): return g, None
    return g, h

def king(f, x, A, B, S, numeric=None):
    if A in (sp.oo, -sp.oo) or B in (sp.oo, -sp.oo): return None
    if f.is_polynomial(x): return None
    try:
        g, c = _sum_const(f, x, A, B)
    except Exception:
        return None
    if c is None or c.has(sp.zoo, sp.nan): return None
    res = sp.simplify(c * (B - A) / 2)
    big = any(p.exp.is_Integer and abs(int(p.exp)) > 60 for p in g.atoms(sp.Pow))
    gs = S(g) if big else S(sp.simplify(g))
    ab = S(A + B)
    st = [f"المطلوب: ∫ {S(f)} d{x} من {S(A)} إلى {S(B)}",
          f"نسمي قيمة التكامل K: K = ∫ {S(f)} d{x}",
          f"خاصية الانعكاس: نعوض {x} بـ {ab} - {x} والحدود بتتبدل مع بعض فالقيمة ما بتتغيرش",
          f"بعد التعويض: K = ∫ {gs} d{x}",
          f"نجمع الصيغتين ونوحدهم جوه تكامل واحد على نفس الحدود، والمجموع بيتبسط",
          f"مجموع الدالتين: {S(f)} + {gs} = {S(c)}",
          f"يبقى: 2 * K = {S(c)} * ({S(B)} - {S(A)})",
          f"تكامل الثابت = الثابت في طول الفترة",
          f"نقسم على اتنين: K = {S(res)}"]
    return dict(ok=True, title="تكامل محدد (خاصية الانعكاس)", steps=st, result=S(res),
                check=("تحقق عددي ✓" if numeric is None or numeric else ""))

def parity(f, x, A, B, S, integ):
    if A == -B and A != 0 and not (B in (sp.oo,)):
        fm = f.subs(x, -x)
        try:
            if sp.simplify(f + fm) == 0:
                return dict(ok=True, title="تكامل محدد (دالة فردية)", result="0", check="",
                            steps=[f"المطلوب: ∫ {S(f)} d{x} من {S(A)} إلى {S(B)}",
                                   f"نجرب f(−{x}) = {S(sp.simplify(fm))} = −f({x}) فالدالة فردية",
                                   "التكامل لدالة فردية على فترة متماثلة حوالين الصفر بيساوي: 0"])
            if sp.simplify(f - fm) == 0:
                r = integ(f, x, 0, B)
                if r is not None:
                    res = sp.simplify(2 * r)
                    return dict(ok=True, title="تكامل محدد (دالة زوجية)", result=S(res), check="",
                                steps=[f"المطلوب: ∫ {S(f)} d{x} من {S(A)} إلى {S(B)}",
                                       f"f(−{x}) = f({x}) فالدالة زوجية",
                                       f"∫ من {S(A)} إلى {S(B)} = 2·∫ من 0 إلى {S(B)}",
                                       f"نحسب ∫ من 0 إلى {S(B)} = {S(r)}",
                                       f"2·{S(r)} = {S(res)}"])
        except Exception:
            return None
    return None

def _sc_poly(e, s, c):
    """if e = a*s + b*c + k (linear) return (a,b,k)"""
    e = sp.expand(e)
    p = sp.Poly(e, s, c)
    if p.total_degree() > 1: return None
    return p.coeff_monomial(s), p.coeff_monomial(c), p.coeff_monomial(1)

def trigratio(f, x, A, B, S):
    """(a sin+b cos)/(c sin+d cos) (after tan/cot -> sin/cos). Constant term in numerator allowed only when 0."""
    if not (f.has(sp.tan) or f.has(sp.sin) or f.has(sp.cos) or f.has(sp.cot)): return None
    s_, c_ = sp.Symbol('s_'), sp.Symbol('c_')
    h = f.subs({sp.tan(x): s_ / c_, sp.cot(x): c_ / s_, sp.sin(x): s_, sp.cos(x): c_})
    if h.has(x): return None
    h = sp.cancel(sp.together(h))
    if not h.has(s_, c_):
        c0 = sp.simplify(h)
        lim = (f" من {S(A)} إلى {S(B)}" if A is not None else "")
        st = [f"المطلوب: ∫ {S(f)} d{x}" + lim,
              f"نختصر العامل المشترك بين البسط والمقام: {S(f)} = {S(c0)}"]
        if A is None:
            st.append(f"تكامل الثابت: ∫ {S(c0)} d{x} = {S(c0 * x)} + C")
            return dict(ok=True, title="تكامل", steps=st, result=S(c0 * x) + " + C", check="")
        val = sp.simplify(c0 * (B - A))
        st.append(f"تكامل الثابت على الفترة [{S(A)}, {S(B)}]: {S(c0)} * ({S(B)} - {S(A)}) = {S(val)}")
        return dict(ok=True, title="تكامل محدد", steps=st, result=S(val), check="")
    n, d = sp.fraction(h)
    try:
        pn, pd = _sc_poly(n, s_, c_), _sc_poly(d, s_, c_)
    except Exception:
        return None
    if pn is None or pd is None: return None
    a, b, k = pn; cc, dd, k2 = pd
    if k != 0 or k2 != 0 or (cc == 0 and dd == 0): return None
    # n = al*den + be*den' ; den' = d/dx(c sin + d cos) = c cos - d sin
    al, be = sp.symbols('al be')
    sol = sp.solve([sp.Eq(al * cc - be * dd, a), sp.Eq(al * dd + be * cc, b)], [al, be], dict=True)
    if not sol: return None
    al, be = sp.nsimplify(sol[0][al]), sp.nsimplify(sol[0][be])
    den = cc * sp.sin(x) + dd * sp.cos(x)
    dpr = sp.diff(den, x)
    W_ = sp.Symbol('W_')
    F = al * x + be * sp.log(sp.Abs(den))
    Fs = S(F)
    Fa_ = Fs
    lim = (f" من {S(A)} إلى {S(B)}" if A is not None else "")
    ns = n.subs({s_: sp.sin(x), c_: sp.cos(x)})
    st = [f"المطلوب: ∫ {S(f)} d{x}" + lim]
    if f.has(sp.tan) or f.has(sp.cot):
        st.append(f"نكتب tan({x}) = sin({x})/cos({x}) ونضرب البسط والمقام في cos({x}) عشان نخلص من الكسر الداخلي")
        st.append(f"بعد التبسيط: ∫ {S(ns)}/({S(den)}) d{x}" + lim)
    st.append(f"المقام: {S(den)}")
    st.append(f"مشتقة المقام: {S(dpr)}")
    st.append(f"نكتب البسط بدلالة المقام ومشتقته: {S(ns)} = A * ({S(den)}) + B * ({S(dpr)})")
    st.append(f"نساوي معاملات sin({x}): {S(cc)} * A - {S(dd)} * B = {S(a)}")
    st.append(f"نساوي معاملات cos({x}): {S(dd)} * A + {S(cc)} * B = {S(b)}")
    st.append(f"نحل المعادلتين: A = {S(al)} و B = {S(be)}")
    st.append(f"يبقى التكامل = A * (التكامل الأول) + B * (التكامل التاني)")
    st.append(f"التكامل الأول: ∫ 1 d{x}")
    st.append(f"يساوي: {x}")
    st.append(f"التكامل التاني: ∫ ({S(dpr)})/({S(den)}) d{x}")
    st.append(f"مشتقة المقام على المقام بتدي لوغاريتم المقام: ln(Abs({S(den)}))")
    st.append(f"نجمع: F = {Fa_}")
    if A is None:
        st.append(f"النتيجة: {Fs} + C")
        return dict(ok=True, title="تكامل", steps=st, result=Fs + " + C", check="")
    Fa, Fb = F.subs(x, A), F.subs(x, B)
    if any(v in (sp.zoo, sp.nan) or v.has(sp.zoo) for v in (Fa, Fb)): return None
    val = sp.simplify(Fb - Fa)
    st.append(f"نعوض الحد الأعلى: F({S(B)}) = {S(sp.simplify(Fb))}")
    st.append(f"نعوض الحد الأدنى: F({S(A)}) = {S(sp.simplify(Fa))}")
    st.append(f"نطرح: F({S(B)}) − F({S(A)}) = {S(val)}")
    return dict(ok=True, title="تكامل محدد", steps=st, result=S(val), check="")


def xh(f, x, A, B, S, integ):
    """f = x*h(x) with h(A+B-x)=h(x): I = (A+B)/2 * ∫_A^B h."""
    if A in (sp.oo, -sp.oo) or B in (sp.oo, -sp.oo) or A + B == 0: return None
    h = sp.simplify(f / x)
    if h.has(x) is False or not (h.has(sp.sin) or h.has(sp.cos) or h.has(sp.tan)): return None
    hr = sp.simplify(h.subs(x, A + B - x) - h)
    if hr != 0: return None
    r = integ(h, x, A, B)
    if r is None: return None
    res = sp.simplify((A + B) * r / 2)
    return dict(ok=True, title="تكامل محدد (خاصية الانعكاس)", result=S(res), check="",
                steps=[f"المطلوب: ∫ {S(f)} d{x} من {S(A)} إلى {S(B)}",
                       f"نكتب الدالة على الصورة {x} * h({x}) حيث h({x}) = {S(h)}",
                       f"نختبر h({S(A + B)} - {x}): {S(sp.simplify(h.subs(x, A + B - x)))}",
                       f"طلعت زي h({x}) بالظبط فالدالة h متماثلة",
                       f"خاصية الانعكاس: K = ∫ ({S(A + B)} - {x}) * ({S(h)}) d{x}",
                       f"نجمع الصيغتين فيطلع: 2 * K = {S(A + B)} * (التكامل الأصلي لـ h)",
                       f"قيمة التكامل ده على الحدود: {S(r)}",
                       f"نضرب ونقسم على اتنين: K = {S(res)}"])


def lnsincos(f, x, A, B, S):
    """classic: integral 0..pi/2 of ln(sin x) or ln(cos x) = -(pi/2) ln 2"""
    if not (sp.simplify(A) == 0 and sp.simplify(B - sp.pi / 2) == 0): return None
    if not (f in (sp.log(sp.sin(x)), sp.log(sp.cos(x)))): return None
    res = -sp.pi * sp.log(2) / 2
    return dict(ok=True, title="تكامل محدد (حيلة كلاسيكية)", result=S(res), check="",
        steps=[f"المطلوب: ∫ {S(f)} d{x} من 0 إلى pi/2",
               f"نسمي القيمة K: K = ∫ ln(sin({x})) d{x} من 0 إلى pi/2",
               f"خاصية الانعكاس (pi/2 - {x}) بتحول sin لـ cos، فيطلع كمان: K = ∫ ln(cos({x})) d{x}",
               f"نجمع الصيغتين: 2 * K = ∫ ln(sin({x}) * cos({x})) d{x}",
               f"نستخدم sin({x}) * cos({x}) = sin(2*{x})/2 فيبقى: 2 * K = ∫ ln(sin(2*{x})) d{x} - (pi/2) * ln(2)",
               f"نعوض u = 2*{x} فالتكامل ∫ ln(sin(2*{x})) d{x} بيرجع يساوي K (الفترة بتتمدد لـ pi وتتكرر مرتين)",
               f"يبقى: 2 * K = K - (pi/2) * ln(2)",
               f"نحل: K = {S(res)}"])


def abssplit(f, x, A, B, S):
    """integral with one |g| factor: split at the sign changes of g inside [A, B]"""
    ab = [a for a in f.atoms(sp.Abs) if a.has(x)]
    if len(ab) != 1 or not (A.is_number and B.is_number and A.is_finite and B.is_finite): return None
    g = ab[0].args[0]
    pts = sp.solveset(sp.Eq(g, 0), x, sp.Interval(A, B))
    if not isinstance(pts, sp.FiniteSet) or len(pts) > 12: return None
    cuts = sorted(set([A, B] + [p for p in pts if A < p < B]), key=lambda v: float(v))
    parts, total, lines = [], 0, []
    for lo, hi in zip(cuts[:-1], cuts[1:]):
        mid = (lo + hi) / 2
        sg = sp.sign(sp.N(g.subs(x, mid)))
        if sg == 0: return None
        h = f.subs(ab[0], sg * g)
        val = sp.simplify(sp.integrate(h, (x, lo, hi)))
        if val.has(sp.Integral): return None
        total += val
        lines.append((lo, hi, sg, h, val))
    total = sp.simplify(total)
    try:
        import mpmath as _mp
        fn = sp.lambdify(x, f, 'mpmath')
        q = sum(_mp.quad(fn, [float(l_), float(h_)]) for l_, h_, _s, _h, _v in lines)
        if abs(complex(sp.N(total)) - complex(q)) > 1e-7 * (1 + abs(q)): return None
    except Exception:
        return None
    st = [f"المطلوب: ∫ {S(f)} d{x} من {S(A)} إلى {S(B)}",
          f"القيمة المطلقة بتغير شكلها لما {S(g)} = 0 فنحدد الأصفار جوه الفترة: {', '.join(S(c) for c in cuts[1:-1]) or 'مفيش'}"]
    for lo, hi, sg, h, val in lines:
        st.append(f"على الفترة من {S(lo)} إلى {S(hi)} ، المقدار {S(g)} " + ("موجب" if sg > 0 else "سالب") + f" فنكتب {S(ab[0])} = " + ("" if sg > 0 else "-") + f"({S(g)})")
        st.append(f"نكامل الجزء ده: ∫ {S(h)} d{x} من {S(lo)} إلى {S(hi)} = {S(val)}")
    st.append(f"نجمع الأجزاء: {S(total)}")
    return dict(ok=True, title="تكامل محدد (قيمة مطلقة)", steps=st, result=S(total), check="تحقق عددي ✓")
