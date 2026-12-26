# -*- coding: utf-8 -*-
"""ميزات متقدمة: معادلات، مصفوفات، لابلاس، فورييه، متجهات، أعداد مركبة، إحصاء، هندسة."""
import math, random, re
import sympy as sp
from engine import (x, y, z, t, P, S, same, same_numeric_all, InputError, norm, LOCALS, safe_parse)
from runtime_utils import get_logger, log_suppressed, split_top_level

_LOG = get_logger("adv")


def MS(M):
    M = sp.Matrix(M)
    return "[" + " ; ".join("[" + " , ".join(S(v) for v in M.row(i)) + "]" for i in range(M.rows)) + "]"


def parse_matrix(txt):
    """[[1,2],[3,4]] أو 1 2; 3 4"""
    s = norm(txt).strip()
    rows = []
    if s.startswith('['):
        inner = re.findall(r'\[([^\[\]]*)\]', s)
        rows = [[P(v) for v in r.split(',') if v.strip()] for r in inner]
    else:
        for line in re.split(r'[;\n]', s):
            line = line.strip()
            if line:
                rows.append([P(v) for v in re.split(r'[,\s]+', line) if v])
    if not rows or any(len(r) != len(rows[0]) for r in rows):
        raise InputError("المصفوفة لازم كل صفوفها بنفس عدد الأعمدة")
    return sp.Matrix(rows)


# ---------------------------------------------------------------- تحليل/فك
def factor_expand(kind, expr):
    f = P(expr)
    if kind == 'factor':
        st = [f"نحلل {S(f)} لعوامل"]
        g = sp.gcd_terms(f)
        cur = f
        if S(g) != S(f) and same(g, f):
            st.append(f"العامل المشترك الأكبر: {S(g)}")
            cur = g
        res = sp.factor(f)
        try:
            fs = [q for q in f.free_symbols]
            if len(fs) == 1:
                v = fs[0]; pl = sp.Poly(sp.expand(f), v)
                if pl.degree() == 2:
                    A_, B_, C_ = pl.all_coeffs()
                    if B_ == 0 and A_ != 0 and C_ != 0:
                        st.append("فرق مربعين: a^2-b^2 = (a-b)*(a+b)")
                    elif A_ == 1 and all(c.is_Integer for c in (B_, C_)) and sp.factor_list(f)[1] and len(sp.factor_list(f)[1]) == 2:
                        r1, r2 = sp.solve(f, v)
                        st.append(f"نبحث عن عددين حاصل ضربهما {S(C_)} ومجموعهما {S(B_)}: {S(-r1)} و {S(-r2)}")
                elif pl.degree() == 3 and len(sp.expand(f).args) == 2:
                    st.append("فرق/مجموع مكعبين: a^3-b^3 = (a-b)*(a^2+a*b+b^2)")
        except Exception:
            pass
        st.append(f"التحليل الكامل: {S(res)}")
        ok = same(res, f)
        return dict(ok=ok, title="تحليل لعوامل", steps=st, result=S(res),
                    check="تحقق: فك الناتج يرجّع التعبير الأصلي ✓" if ok else "")
    res = sp.expand(f)
    st = [f"نفك الأقواس: {S(f)}"]
    try:
        for p_ in sp.preorder_traversal(f):
            if isinstance(p_, sp.Pow) and isinstance(p_.base, sp.Add) and p_.exp.is_Integer and 2 <= p_.exp <= 6 and len(p_.base.args) == 2:
                a1, b1 = sorted(p_.base.args, key=lambda q: (not q.free_symbols, str(q)))
                st.append(f"نظرية ذات الحدين: (a+b)^{p_.exp} = Σ C({p_.exp},k)·a^({p_.exp}-k)·b^k")
                terms = [sp.Mul(sp.binomial(p_.exp, k), sp.Pow(a1, p_.exp - k, evaluate=False), sp.Pow(b1, k, evaluate=False), evaluate=False) for k in range(p_.exp + 1)]
                tsum = sp.Add(*terms, evaluate=False)
                if same(tsum, p_): st.append(f"بالتعويض: {S(tsum)}")
                break
    except Exception:
        pass
    st.append(f"نجمّع الحدود المتشابهة: {S(res)}")
    return dict(ok=True, title="فك الأقواس", steps=st, result=S(res), check="تحقق ✓" if same(res, f) else "")


# ---------------------------------------------------------------- معادلات / متباينات / أنظمة

def _split_top_commas(s):
    return split_top_level(s, seps=',;\n', strip=True, drop_empty=True)

_OPS = r'(<=|>=|<|>)'

def _ineq_system(parts):
    rels = []
    for p_ in parts:
        toks = re.split(_OPS, p_)
        if len(toks) == 1: raise InputError("⚠ المتباينات فقط في النظام")
        for i in range(1, len(toks), 2):
            rels.append((toks[i - 1], toks[i], toks[i + 1]))
    fs = [P(a) - P(b) for a, _, b in rels]
    syms = set().union(*[f.free_symbols for f in fs])
    v = x if x in syms else (sorted(syms, key=str) or [x])[0]
    if len(syms) > 1: raise InputError("⚠ متغير واحد بس في نظام المتباينات")
    sets = []; st = []
    for (a, op, b), f in zip(rels, fs):
        rel = {'<': sp.Lt, '>': sp.Gt, '<=': sp.Le, '>=': sp.Ge}[op](f, 0)
        so = sp.solve_univariate_inequality(rel, v, relational=False)
        sets.append(so); st.append(_st_m(f"{a}{op}{b}", _interval_str(so)))
    inter = sp.Intersection(*sets)
    res = _interval_str(inter)
    st.append(_st_m("∩", res))
    return dict(ok=True, title="نظام متباينات", steps=st, result=res, check="")

def _st_m(a, b):
    return f"{a}  ⇒  {b}"

def _solve_any_sym(text):
    s = norm(text.strip())
    if re.search(r'\s(?:for|في الفترة|على)\s.+(<=|<)\s*[a-z]\s*(<=|<)', s) and re.search(r'(<=|>=|<|>)', s.split(' for ')[0] if ' for ' in s else s):
        return _inequality(s)
    if re.search(_OPS, s):
        _pp = _split_top_commas(s)
        if len(_pp) > 1 or len(re.findall(_OPS, s)) > 1: return _ineq_system(_pp)
    parts = [p_ for p_ in re.split(r'[;\n]', s) if p_.strip()]
    if len(parts) == 1 and s.count('=') >= 2 and ',' in s:
        parts = [p_ for p_ in s.split(',') if '=' in p_]
    if len(parts) > 1:
        return _system(parts)
    if re.search(r'<=|>=|<|>', s):
        return _inequality(s)
    return _equation(s)


def solve_any(text):
    """حل رمزي بحد 3 ثواني، وبعدها جذور عددية (nroots) لو كثيرة حدود."""
    import engine as _E
    r, err = _E._run_capped(lambda: _solve_any_sym(text), 3)
    if err is None: return r
    if isinstance(err, InputError): raise err
    s = norm(text.strip())
    if s.count('=') == 1 and not re.search(r'[;<>,]', s):
        L, R = s.split('=')
        f = sp.expand(P(L) - P(R))
        fs = list(f.free_symbols)
        if len(fs) == 1 and f.is_polynomial(fs[0]):
            v = fs[0]
            roots = sp.Poly(f, v).nroots(n=15, maxsteps=200)
            st = ["الحل الرمزي أخد وقت طويل، فنحسب الجذور عددياً (طريقة nroots)"]
            real = [rt for rt in roots if abs(sp.im(rt)) < 1e-12]
            cplx = [rt for rt in roots if abs(sp.im(rt)) >= 1e-12]
            res = " ، ".join("%s ≈ %s" % (v, sp.N(sp.re(rt), 12)) for rt in real) or "مفيش جذور حقيقية"
            if cplx:
                st.append("جذور مركبة موجودة كمان وبتظهر في النتيجة")
                _cx = []
                for c_ in cplx:
                    z_ = complex(c_); _cx.append("%s ≈ %.8g %s %.8g·i" % (v, z_.real, '+' if z_.imag >= 0 else '−', abs(z_.imag)))
                res = (res + " ، " if real else "") + " ، ".join(_cx)
            return dict(ok=True, title="حل المعادلة (عددي تقريبي)", steps=st, result=res, check="قيم تقريبية؛ تحققنا بالتعويض في المعادلة" if all(abs(sp.N(f.subs(v, rt))) < 1e-8 for rt in real) else "")
    raise InputError("الحل أخد وقت طويل جداً. جرّب معادلة أبسط.")

def _eq_of(p_):
    if '=' in p_:
        L, R = p_.split('=', 1)
        return P(L) - P(R)
    return P(p_)


def _E_deg():
    import engine as _E
    return _E.SESSION.get('angle') == 'deg' and not getattr(_E._TL, 'rad', False)

def _equation(s):
    f = _eq_of(s)
    if f.has(sp.Abs) and f.free_symbols:
        _sy = sorted(f.free_symbols, key=str)[0]
        f = f.subs(_sy, sp.Symbol(str(_sy), real=True))
    try:
        _fz = sp.simplify(f)
    except Exception:
        _fz = f
    if _fz == 0:
        return dict(ok=True, title="حل معادلة", steps=["الطرفين متساويين بعد التبسيط"], result="المعادلة صحيحة لكل قيم المتغير (متطابقة)", check="")
    if not _fz.free_symbols and _fz != 0:
        return dict(ok=True, title="حل معادلة", steps=["بعد النقل لطرف واحد بيطلع عدد ثابت مش صفر: %s ≠ 0" % S(_fz)], result="∄ مفيش حل (المعادلة مستحيلة)", check="")
    fv = sorted(f.free_symbols, key=str) or [x]
    v = x if x in f.free_symbols else fv[0]
    st = [f"ننقل كل الحدود لطرف واحد: {S(sp.expand(f))} = 0"]
    poly = None
    try:
        poly = sp.Poly(f, v)
    except Exception:
        pass
    if poly is not None and poly.degree() == 1:
        a, b = poly.all_coeffs()
        st.append(f"معادلة من الدرجة الأولى a{v} + b = 0 حيث a = {S(a)} ، b = {S(b)}")
        st.append(f"{v} = −b/a = {S(-b / a)}")
    elif poly is not None and poly.degree() == 2:
        a, b, c = poly.all_coeffs()
        disc = sp.simplify(b ** 2 - 4 * a * c)
        st.append(f"معادلة تربيعية a{v}² + b{v} + c = 0 حيث a = {S(a)} ، b = {S(b)} ، c = {S(c)}")
        fac = sp.factor(f)
        if len(sp.Mul.make_args(fac)) > 1 and S(fac) != S(sp.expand(f)):
            st.append(f"بالتحليل: {S(fac)} = 0 فكل عامل = 0")
        st.append(f"المميّز Δ = b² − 4ac = {S(disc)}" + (" > 0 : جذران حقيقيان مختلفان" if disc > 0 else " = 0 : جذر مكرر" if disc == 0 else " < 0 : جذران مركبان"))
        st.append(f"القانون العام {v} = (−b ± √Δ)/(2a)")
    elif poly is not None and poly.degree() >= 3:
        st.append(f"معادلة من الدرجة {poly.degree()}: نحلل لعوامل: {S(sp.factor(f))} ثم نساوي كل عامل بصفر")
    elif f.has(sp.Abs):
        st.append("معادلة فيها قيمة مطلقة: |A| = c معناها A = c أو A = −c (بشرط c ≥ 0) فنفصلها لحالتين ونحل كل واحدة")
    elif f.has(sp.sin) or f.has(sp.cos) or f.has(sp.tan):
        st.append("معادلة مثلثية: نعزل الدالة المثلثية ثم نستخدم الدالة العكسية مع الدورية")
    elif f.has(sp.exp) or f.has(sp.log):
        st.append("معادلة أسية/لوغاريتمية: نعزل الدالة ثم نطبّق عكسها (ln أو e^) على الطرفين")
    else:
        st.append("نحل المعادلة رمزياً")
    _noreal = False
    if (f.has(sp.sin) or f.has(sp.cos) or f.has(sp.tan)) and len(f.free_symbols) == 1 and not f.has(sp.exp):
        try:
            _rv = sp.Symbol(str(v), real=True)
            _ss = sp.solveset(f.subs(v, _rv), _rv, sp.S.Reals)
            if _ss == sp.S.EmptySet:
                _noreal = True
            _items = list(_ss.args) if isinstance(_ss, sp.Union) else [_ss]
            if _items and all(isinstance(q, sp.ImageSet) for q in _items):
                _fam = []
                for q in _items:
                    lam = q.lamda
                    _ex_ = lam.expr.subs(lam.variables[0], sp.Symbol('n'))
                    if _E_deg(): _ex_ = sp.expand(sp.simplify(_ex_))
                    _fam.append(f"{v} = {S(_ex_)}" + ("°" if _E_deg() else ""))
                res = " ، ".join(_fam) + "   (n ∈ ℤ)"
                st.append(f"الحلول العامة: {res}")
                return dict(ok=True, title="حل معادلة", steps=st, result=res, check="")
        except Exception:
            pass
    if _noreal: raise InputError("مفيش حل حقيقي")
    sols = []
    try:
        sols = sp.solve(f, v)
    except Exception:
        pass
    if not sols and len(f.free_symbols) == 1:
        try:
            import engine as _EE
            _rv2 = sp.Symbol(str(v), real=True)
            _ss2, _ex2 = _EE._run_capped(lambda: sp.solveset(f.subs(v, _rv2), _rv2, sp.S.Reals), 4)
            if _ss2 == sp.S.EmptySet:
                raise InputError("مفيش حل حقيقي")
        except InputError:
            raise
        except Exception:
            pass
    if not sols:
        nums = _numeric_roots(f, v)
        if nums:
            st.append("الحل الرمزي مش متاح، فبنستخدم حل عددي (طريقة نيوتن) على فترات")
            res_ = " ، ".join(f"{v} ≈ {q:.8g}" for q in nums)
            try:
                if poly is not None and poly.degree() >= 3:
                    for rt in poly.nroots(n=15, maxsteps=200):
                        c_ = complex(rt)
                        if abs(c_.imag) >= 1e-9 * max(1, abs(c_.real)):
                            res_ += f" ، {v} ≈ {c_.real:.8g} {'+' if c_.imag >= 0 else '−'} {abs(c_.imag):.8g}·i"
            except Exception:
                pass
            return dict(ok=True, title="حل معادلة (عددي)", steps=st,
                        result=res_, check="حل تقريبي")
        return dict(ok=False, title="حل معادلة", steps=st, result="لا يوجد حل حقيقي (أو مقدرتش أوصله)", check="")
    def _show(q):
        t = S(q)
        if not q.free_symbols and len(t) > 34:
            try:
                c = complex(sp.N(q, 15))
                if abs(c.imag) < 1e-12 * max(1, abs(c.real)): return f"{v} ≈ {c.real:.10g}"
                return f"{v} ≈ {c.real:.8g} {'+' if c.imag >= 0 else '−'} {abs(c.imag):.8g}·i"
            except Exception:
                return f"{v} = {t}"
        return f"{v} = {t}"
    _long = [q for q in sols if not q.free_symbols and len(S(q)) > 34]
    if _long: st.append("الجذور بالصيغة الجبرية الدقيقة طويلة (Cardano)، فبنعرضها بالتقريب العددي")
    res = " ، ".join(_show(q) for q in sols)
    try:
        for q in sols[:3]:
            if not q.free_symbols and abs(complex(sp.N(f.subs(v, q)))) < 1e-8:
                st.append(f"تحقق: نعوض {v} = {S(q)} في المعادلة فيطلع الطرفين متساويين ✓")
    except Exception:
        pass
    chk = all(abs(complex(sp.N(f.subs(v, q)))) < 1e-8 for q in sols if not q.free_symbols)
    st.append(f"الحلول: {res}")
    return dict(ok=True, title="حل معادلة", steps=st, result=res,
                check="تم التحقق بالتعويض في المعادلة ✓" if chk else "")


def _numeric_roots(f, v):
    import mpmath
    fn = sp.lambdify(v, f, 'mpmath')
    out = []
    for a in [i * 0.5 for i in range(-80, 80)]:
        try:
            r = mpmath.findroot(fn, a)
            r = float(r.real) if abs(r.imag) < 1e-10 else None
            if r is not None and abs(complex(fn(r))) < 1e-9 and all(abs(r - o) > 1e-6 for o in out):
                out.append(r)
        except Exception:
            pass
    return sorted(out)[:8]


def _inequality(s):
    dom = None
    _md = re.search(r'\s+(?:for|في الفترة|على)\s+(.+?)\s*(<=|<)\s*[a-z]\s*(<=|<)\s*(.+)$', s)
    if _md:
        _lo, _hi = P(_md.group(1)), P(_md.group(4))
        dom = sp.Interval(_lo, _hi, _md.group(2) == '<', _md.group(3) == '<')
        s = s[:_md.start()]
    m = re.search(r'(<=|>=|<|>)', s)
    op = m.group(1)
    L, R = s.split(op, 1)
    f = P(L) - P(R)
    _sy = sorted(f.free_symbols, key=str)
    if len(_sy) == 1:
        _rv = sp.Symbol(str(_sy[0]), real=True)
        f = f.subs(_sy[0], _rv)
    if len(f.free_symbols) > 1: raise InputError("⚠ متغير واحد بس في المتباينة")
    v = x if x in f.free_symbols else (sorted(f.free_symbols, key=str) or [x])[0]
    sym = {'<': '<', '>': '>', '<=': '≤', '>=': '≥'}[op]
    st = [f"ننقل كل الحدود لطرف: {S(sp.expand(f))} {sym} 0"]
    eqs = sp.solve(f, v) if dom is None else sp.solve(f, v)
    real = sorted([q for q in eqs if q.is_real], key=lambda q: float(q))
    st.append("نوجد النقاط الحرجة (اللي بيصفّر عندها التعبير): " + (" ، ".join(S(q) for q in real) or "لا يوجد"))
    pts = [float(q) for q in real]
    probes = [pts[0] - 1] + [(a + b) / 2 for a, b in zip(pts, pts[1:])] + [pts[-1] + 1] if pts else [0]
    for pr in probes:
        val = complex(sp.N(f.subs(v, pr)))
        st.append(f"نختبر {v} = {pr:.4g}: القيمة {val.real:.4g} ← " + ("موجبة" if val.real > 0 else "سالبة" if val.real < 0 else "صفر"))
    rel = {'<': sp.Lt, '>': sp.Gt, '<=': sp.Le, '>=': sp.Ge}[op](f, 0)
    try:
        sol = sp.solve_univariate_inequality(rel, v, relational=False, domain=dom) if dom is not None else sp.solve_univariate_inequality(rel, v, relational=False)
    except NotImplementedError:
        sol = _ineq_probe(f, v, op, real, dom)
    res = _interval_str(sol)
    st.append(f"مجموعة الحل: {res}")
    return dict(ok=True, title="حل متباينة", steps=st, result=res, check="")


def _ineq_probe(f, v, op, roots, dom):
    # حل بالنقاط الحرجة والاختبار (لما sympy مش قادر يقارن الحدود)
    lo, hi = (dom.start, dom.end) if dom is not None else (-sp.oo, sp.oo)
    pts = [q for q in roots if lo <= q <= hi]
    sing = []
    try:
        for lg in f.atoms(sp.log):
            sing += [q for q in sp.solve(lg.args[0], v) if q.is_real]
        _n, _d = sp.fraction(sp.together(f))
        if _d.has(v): sing += [q for q in sp.solve(_d, v) if q.is_real]
    except Exception:
        pass
    cuts = sorted(set([lo] + pts + [q for q in sing if lo <= q <= hi] + [hi]), key=lambda q: float(q))
    parts = []
    for a_, b_ in zip(cuts, cuts[1:]):
        if a_ == b_: continue
        if a_ == -sp.oo and b_ == sp.oo: pr = 0
        elif a_ == -sp.oo: pr = float(b_) - 1
        elif b_ == sp.oo: pr = float(a_) + 1
        else: pr = (float(a_) + float(b_)) / 2
        try:
            val = complex(sp.N(f.subs(v, pr)))
        except Exception:
            continue
        if abs(val.imag) > 1e-9: continue
        good = val.real > 0 if op in ('>', '>=') else val.real < 0
        if good:
            parts.append(sp.Interval(a_, b_, True, True))
    sol = sp.Union(*parts) if parts else sp.S.EmptySet
    if op in ('<=', '>='):
        sol = sp.Union(sol, sp.FiniteSet(*[q for q in pts if q.is_real and q not in sing]))
    return sol


def _interval_str(sol):
    def one(i):
        if isinstance(i, sp.Interval):
            l = '[' if not i.left_open else '('
            r = ']' if not i.right_open else ')'
            return f"{l}{S(i.start)} , {S(i.end)}{r}"
        if isinstance(i, sp.FiniteSet):
            return "{" + " , ".join(S(q) for q in i.args) + "}"
        return S(i)
    if isinstance(sol, sp.Union):
        return " ∪ ".join(one(a) for a in sol.args)
    if sol == sp.S.EmptySet:
        return "لا يوجد حل (∅)"
    return one(sol)


def _system(parts):
    eqs = []
    syms = set()
    for p_ in parts:
        e = _eq_of(p_)
        eqs.append(e)
        syms |= e.free_symbols
    syms = sorted(syms, key=str)
    st = ["النظام:"] + ["   " + S(e) + " = 0" for e in eqs]
    lin = all(sp.Poly(e, *syms).total_degree() <= 1 for e in eqs)
    if lin and len(syms) <= 4:
        A, b = sp.linear_eq_to_matrix(eqs, syms)
        aug = A.row_join(b)
        st.append(f"نكتب المصفوفة الممتدة [A|b] = {MS(aug)}")
        R, piv = aug.rref()
        st.append(f"بالاختزال الصفّي (حذف جاوس–جوردان) نصل إلى: {MS(R)}")
    else:
        st.append("النظام غير خطي: نحلّه بالتعويض/الحذف رمزياً")
    sol = sp.solve(eqs, syms, dict=True)
    if not sol:
        return dict(ok=False, title="حل نظام", steps=st, result="النظام ملوش حل (متناقض)", check="")
    res = " | ".join("، ".join(f"{k} = {S(v)}" for k, v in s_.items()) for s_ in sol)
    chk = all(abs(complex(sp.N(e.subs(sol[0])))) < 1e-8 for e in eqs if not e.subs(sol[0]).free_symbols)
    st.append(f"الحل: {res}")
    return dict(ok=True, title="حل نظام معادلات", steps=st, result=res,
                check="تم التحقق بالتعويض في كل المعادلات ✓" if chk else "")


# ---------------------------------------------------------------- لابلاس / فورييه
def _ilap_rule(p_, s_):
    num, den = sp.fraction(sp.together(p_))
    try:
        if sp.degree(den, s_) == 1: return "جدول: L⁻¹{1/(s−a)} = e^(at)"
        if sp.degree(den, s_) == 2:
            pd = sp.Poly(den, s_)
            if pd.coeff_monomial(s_) != 0: return "نكمّل المربع في المقام ثم نستخدم نظرية الإزاحة الأولى مع جدول sin/cos"
            return "جدول: L⁻¹{b/(s²+b²)} = sin(bt) و L⁻¹{s/(s²+b²)} = cos(bt)"
        if den.is_Pow or sp.degree(den, s_) > 2: return "جدول: L⁻¹{n!/s^(n+1)} = tⁿ (أو الإزاحة للمقام ذو القوة)"
    except Exception as exc:
        log_suppressed(_LOG, "_ilap_rule", exc)
    return "نستخدم الجدول والخواص"


def _z_rule(p_, n_):
    c, g = p_.as_independent(n_)
    if g == 1: return "جدول: Z{δ[n]} = 1 (أو ثابت مضروب في خطوة الوحدة u[n]: z/(z−1))"
    a0, b0 = sp.Wild('a0', exclude=[n_]), sp.Wild('b0', exclude=[n_])
    for pat, txt in ((a0**n_, "جدول: Z{aⁿ} = z/(z−a)"), (n_, "جدول: Z{n} = z/(z−1)²"), (n_**2, "جدول: Z{n²} = z(z+1)/(z−1)³"),
                     (n_*a0**n_, "جدول: Z{n·aⁿ} = a·z/(z−a)²"), (sp.sin(b0*n_), "جدول: Z{sin(bn)} = z·sin b/(z²−2z·cos b+1)"),
                     (sp.cos(b0*n_), "جدول: Z{cos(bn)} = z(z−cos b)/(z²−2z·cos b+1)")):
        if g.match(pat) is not None: return txt
    return "نستخدم التعريف Z{x[n]} = Σ x[n]·z^(−n) من n=0 حتى ∞"

def ztransform(expr, inverse=False):
    z_ = sp.Symbol('z')  # محايد: الأقطاب السالبة (متعاقبة الإشارة) حلول صحيحة، الافتراض الموجب كان بيرفضها
    n_ = sp.Symbol('n', integer=True, nonnegative=True)
    if not inverse:
        f = P(expr).subs(sp.Symbol('n'), n_)
        st = [f"Z{{x[n]}} = Σ_(n=0)^∞ x[n]·z^(−n)  حيث x[n] = {S(f)}"]
        tot = 0
        parts = sp.Add.make_args(sp.expand(f))
        if len(parts) > 1: st.append("نستخدم الخطية: نحوّل كل حد لوحده")
        for p_ in parts:
            r = sp.simplify(sp.summation(p_ * z_**(-n_), (n_, 0, sp.oo)))
            if isinstance(r, sp.Piecewise): r = r.args[0][0]
            _A, _B = sp.Wild('A', exclude=[n_]), sp.Wild('B', exclude=[n_])
            _c, _g = p_.as_independent(n_)
            _m = _g.match(_A**n_ * sp.sin(_B*n_)); _m2 = _g.match(_A**n_ * sp.cos(_B*n_))
            _m3 = _g.match(sp.sin(_B*n_)); _m4 = _g.match(sp.cos(_B*n_))
            if _m or _m2 or _m3 or _m4:
                Av = (_m or _m2 or {}).get(_A, 1); Bv = (_m or _m2 or _m3 or _m4)[_B]
                den = z_**2 - 2*Av*z_*sp.cos(Bv) + Av**2
                r = _c * ((Av*z_*sp.sin(Bv)) if (_m or _m3) else z_*(z_ - Av*sp.cos(Bv))) / den
            elif r.has(sp.Sum):
                q2 = sp.expand(sp.powsimp(sp.expand(p_.rewrite(sp.exp)), combine='exp'))
                r = 0
                for t2 in sp.Add.make_args(q2):
                    c2, g2 = t2.as_independent(n_)
                    g2 = sp.powsimp(g2)
                    if g2.func == sp.exp: A2 = sp.exp(g2.args[0].coeff(n_))
                    elif g2.is_Pow and g2.exp == n_: A2 = g2.base
                    else: raise InputError("مفيش صيغة جاهزة لتحويل Z ده")
                    r += c2 * z_ / (z_ - A2)
                r = sp.simplify(sp.together(r).rewrite(sp.cos))
                r = sp.simplify(sp.trigsimp(r))
            r = sp.simplify(r)
            st.append(_z_rule(p_, n_)); st.append(f"Z{{{S(p_)}}} = {S(r)}")
            tot += r
        return dict(ok=True, title="تحويل Z", steps=st, result=S(sp.simplify(tot)), check="منطقة التقارب: |z| أكبر من أكبر |قطب|")
    F = P(expr).subs(sp.Symbol('z'), z_)
    st = [f"نوجد Z⁻¹{{X(z)}} حيث X(z) = {S(F)}", "نقسم على z ثم نفكك بالكسور الجزئية: X(z)/z"]
    ap = sp.apart(sp.cancel(F / z_), z_)
    st.append(f"X(z)/z = {S(ap)}")
    tot = 0
    for p_ in sp.Add.make_args(ap):
        q = sp.cancel(p_ * z_)
        num, den = sp.fraction(sp.together(q))
        r = None
        if sp.degree(den, z_) == 0: r = sp.KroneckerDelta(n_, 0) * q
        else:
            m = sp.Poly(den, z_)
            if m.degree() == 1 and sp.degree(num, z_) <= 1:
                root = sp.solve(den, z_)[0]
                c1 = sp.simplify(q * (z_ - root) / z_) if False else sp.simplify(sp.limit(q * (z_ - root) / z_, z_, root)) if root != 0 else None
                if c1 is not None: r = c1 * root**n_
            if r is None and m.degree() == 2 and sp.degree(num, z_) <= 2:
                for rt in sp.roots(den, z_):
                    pass
                r = sum(sp.simplify(sp.residue(q * z_**(n_ - 1), z_, rt)) for rt in sp.roots(den, z_))
            if r is None:
                r = sp.simplify(sum(sp.residue(q * z_**(n_ - 1), z_, rt) for rt in sp.roots(den, z_)))
        r = sp.simplify(r)
        st.append("جدول: Z⁻¹{z/(z−a)} = aⁿ" if not r.has(sp.KroneckerDelta) else "جدول: Z⁻¹{1} = δ[n]")
        st.append(f"Z⁻¹{{{S(sp.simplify(q))}}} = {S(r)}")
        tot += r
    return dict(ok=True, title="معكوس Z", steps=st, result=S(sp.simplify(tot)) + "   (n ≥ 0)", check="")

def _par_fix(r, v):
    """تصحيح الزوجية: لو f زوجية حقيقية فالتحويل لازم يكون زوجي. sympy أحياناً يرجع e^(−a·v) الصحيحة لـ v≥0 بس؛ نثبتها بـ |v| بعد فحص عددي."""
    try:
        if not r.has(v): return r
        rp = complex(sp.N(r.subs(v, 2.3))); rn = complex(sp.N(r.subs(v, -2.3)))
        if abs(rp - rn) <= 1e-9 * (1 + abs(rp)): return r
        if abs(rp.imag) > 1e-9 * (1 + abs(rp.real)): return r
        return sp.simplify(r.subs(v, sp.Abs(v)))
    except Exception:
        return r

def fourier_transform(expr, inverse=False):
    w_ = sp.Symbol('w', real=True)
    if not inverse:
        f = P(expr).subs(sp.Symbol('t'), x)
        st = ["F{f}(ω) = ∫_(−∞)^∞ f(t)·e^(−iωt) dt", f"f(t) = {S(f)}"]
        r = sp.fourier_transform(f, x, w_ / (2 * sp.pi))
        r = sp.simplify(r)
        if r.has(sp.FourierTransform): raise InputError("مفيش صيغة جاهزة لتحويل فورييه ده")
        try:
            if sp.simplify(f - f.subs(x, -x)) == 0: r = _par_fix(r, w_)
        except Exception: pass
        st.append("نستخدم جدول فورييه والخواص (الخطية، الإزاحة، القياس)")
        return dict(ok=True, title="تحويل فورييه", steps=st, result=S(r), check="")
    F = P(expr).subs(sp.Symbol('w'), w_)
    r = sp.inverse_fourier_transform(F, w_, x / (2 * sp.pi))
    r = sp.simplify(r)
    if r.has(sp.InverseFourierTransform): raise InputError("مفيش صيغة جاهزة لمعكوس فورييه ده")
    r = sp.simplify(r / (2 * sp.pi))  # sympy بيرجع 2π·f بالاصطلاح ده
    try:
        if sp.simplify(F - F.subs(w_, -w_)) == 0: r = _par_fix(r, x)
    except Exception: pass
    return dict(ok=True, title="معكوس فورييه", steps=["f(t) = (1/2π)∫ F(ω) e^(iωt) dω"], result=S(r), check="")


def fourier(expr, L='pi', n=3):
    f = P(expr)
    Lv = P(L)
    n = int(n)
    k = sp.Symbol('k', integer=True, positive=True)
    st = [f"متسلسلة فورييه للدالة f(x) = {S(f)} على الفترة [−{S(Lv)} , {S(Lv)}]",
          "a0 = (1/L)∫f dx ، an = (1/L)∫f cos(nπx/L) dx ، bn = (1/L)∫f sin(nπx/L) dx"]
    a0 = sp.simplify(sp.integrate(f, (x, -Lv, Lv)) / Lv)
    an = sp.simplify(sp.integrate(f * sp.cos(k * sp.pi * x / Lv), (x, -Lv, Lv)) / Lv)
    bn = sp.simplify(sp.integrate(f * sp.sin(k * sp.pi * x / Lv), (x, -Lv, Lv)) / Lv)
    st += [f"a0 = {S(a0)}", f"an = {S(an)}", f"bn = {S(bn)}"]
    ser = a0 / 2 + sum(an.subs(k, i) * sp.cos(i * sp.pi * x / Lv) + bn.subs(k, i) * sp.sin(i * sp.pi * x / Lv) for i in range(1, n + 1))
    return dict(ok=True, title="متسلسلة فورييه", steps=st, result="f(x) ≈ " + S(sp.simplify(ser)), check=f"(أول {n} حدود)")


# ---------------------------------------------------------------- متجهات
def vec(op, comps, vars_='x,y,z'):
    vs = [sp.Symbol(v.strip()) for v in vars_.split(',') if v.strip()]
    if op == 'lap':
        f = P(comps)
        st = ["∇²f = ∂²f/∂x² + ∂²f/∂y² + ∂²f/∂z²"]
        terms = []
        for v in vs:
            d2 = sp.diff(f, v, 2)
            st.append(f"∂²f/∂{v}² = {S(sp.simplify(d2))}")
            terms.append(d2)
        return dict(ok=True, title="اللابلاسيان", steps=st, result=S(sp.simplify(sum(terms))), check="")
    c = [P(q) for q in re.split(r',(?![^()]*\))', norm(comps).strip().strip('()'))]
    vs = vs[:len(c)]
    st = ["F = (" + " , ".join(S(q) for q in c) + ")"]
    if op == 'div':
        parts = []
        for q, v in zip(c, vs):
            d = sp.diff(q, v)
            st.append(f"∂/∂{v} ({S(q)}) = {S(d)}")
            parts.append(d)
        return dict(ok=True, title="التباعد (Divergence)", steps=st + ["div F = مجموع المشتقات"], result=S(sp.simplify(sum(parts))), check="")
    if op == 'curl':
        if len(c) != 3:
            raise InputError("الدوران (curl) لمتجه ثلاثي المركبات")
        X, Y, Z = vs
        P_, Q_, R_ = c
        comp = [sp.diff(R_, Y) - sp.diff(Q_, Z), sp.diff(P_, Z) - sp.diff(R_, X), sp.diff(Q_, X) - sp.diff(P_, Y)]
        st.append("curl F = (∂R/∂y − ∂Q/∂z , ∂P/∂z − ∂R/∂x , ∂Q/∂x − ∂P/∂y)")
        for nm, v_ in zip(('i', 'j', 'k'), comp):
            st.append(f"المركبة {nm}: {S(sp.simplify(v_))}")
        return dict(ok=True, title="الدوران (Curl)", steps=st, result="(" + " , ".join(S(sp.simplify(v_)) for v_ in comp) + ")", check="")
    raise InputError("عملية متجهات غير معروفة")


def vector_basic(op, a, b=''):
    def pv(s):
        return sp.Matrix([P(q) for q in re.split(r'[,\s]+', norm(s).strip('() ')) if q])
    A = pv(a)
    B = pv(b) if b else None
    st = [f"A = {S(list(A))}" + (f" ، B = {S(list(B))}" if B is not None else "")]
    if op == 'norm':
        r = sp.sqrt(sum(q ** 2 for q in A))
        st.append("|A| = √(مجموع مربعات المركبات)")
        return dict(ok=True, title="طول المتجه", steps=st, result=S(sp.simplify(r)), check="")
    if op == 'dot':
        r = A.dot(B)
        st.append("A·B = a1b1 + a2b2 + …")
        ang = sp.acos(r / (A.norm() * B.norm()))
        return dict(ok=True, title="الضرب القياسي",
                    steps=st + [f"الزاوية بينهما = {S(sp.simplify(ang))} راديان ≈ {float(ang)*180/math.pi:.4g}°"], result=S(r), check="")
    if op == 'cross':
        r = A.cross(B)
        st.append("A×B بالمحدد |i j k; a1 a2 a3; b1 b2 b3|")
        return dict(ok=True, title="الضرب الاتجاهي", steps=st,
                    result=S(list(r)) + f" ، المساحة = {S(sp.simplify(r.norm()))}", check="")
    raise InputError("عملية متجهات غير معروفة")


# ---------------------------------------------------------------- مركبة
def complex_op(expr):
    src = re.sub(r'(?<![A-Za-z])i(?![A-Za-z])', 'I', norm(expr))
    zv = safe_parse(src, dict(LOCALS, I=sp.I, j=sp.I))
    zv = sp.nsimplify(sp.simplify(zv))
    a, b = sp.re(zv), sp.im(zv)
    r = sp.simplify(sp.Abs(zv))
    th = sp.simplify(sp.arg(zv))
    st = [f"نوحّد الصورة a + bi : {S(sp.expand(zv))}", f"الجزء الحقيقي a = {S(a)} ، التخيلي b = {S(b)}",
          f"المقياس |z| = √(a²+b²) = {S(r)}", f"الزاوية θ = arg z = {S(th)} راديان ≈ {float(th)*180/math.pi:.5g}°",
          f"الصورة القطبية: z = {S(r)}(cos θ + i sin θ)", f"المرافق z̄ = {S(sp.conjugate(zv))}"]
    return dict(ok=True, title="عدد مركب", steps=st, result=f"{S(sp.expand(zv))}  |  r = {S(r)} ، θ = {S(th)}", check="")


# ---------------------------------------------------------------- إحصاء وتوافيق
def stats(data):
    xs = [sp.nsimplify(P(v)) for v in re.split(r'[,\s;]+', norm(data).strip()) if v]
    n = len(xs)
    if n == 0:
        raise InputError("اكتب بيانات مفصولة بفواصل")
    s_ = sorted(xs)
    mean = sum(xs) / n
    med = s_[n // 2] if n % 2 else (s_[n // 2 - 1] + s_[n // 2]) / 2
    from collections import Counter
    cnt = Counter(xs)
    mx = max(cnt.values())
    mode = [k for k, v in cnt.items() if v == mx]
    var_p = sum((v - mean) ** 2 for v in xs) / n
    sd_p = float(sp.sqrt(var_p))
    st = [f"عدد القيم n = {n} ، المرتبة: {S(s_)}", f"المتوسط = المجموع/n = {S(sum(xs))}/{n} = {S(mean)}", f"الوسيط = {S(med)}",
          f"المنوال = {S(mode) if mx > 1 else 'لا يوجد'}", f"التباين (للمجتمع) σ² = Σ(x−μ)²/n = {S(var_p)}"]
    if n > 1:
        var_s = sum((v - mean) ** 2 for v in xs) / (n - 1)
        st.append(f"التباين (للعينة) s² = Σ(x−x̄)²/(n−1) = {S(var_s)}")
        st.append(f"الانحراف المعياري σ ≈ {sd_p:.5g} ، s ≈ {float(sp.sqrt(var_s)):.5g}")
    st.append(f"أصغر قيمة {S(s_[0])} ، أكبر قيمة {S(s_[-1])} ، المدى = {S(s_[-1]-s_[0])}")
    return dict(ok=True, title="إحصاء وصفي", steps=st, result=f"المتوسط = {S(mean)} ، الوسيط = {S(med)} ، σ ≈ {sd_p:.5g}", check="")


def comb(text):
    s = norm(text).replace(' ', '')
    m = re.match(r'(?i)(?:c|ncr)\((\d+),(\d+)\)$', s)
    if m:
        n, r = int(m.group(1)), int(m.group(2))
        import math as _mm
        if n > 100000 or (n >= r and (_mm.lgamma(n + 1) - _mm.lgamma(r + 1) - _mm.lgamma(n - r + 1)) / _mm.log(10) > 30000): raise InputError('الأرقام كبيرة جداً للتوافيق (الناتج هيبقى ضخم).')
        return dict(ok=True, title="توافيق", steps=[f"nCr = n!/(r!(n−r)!) = {n}!/({r}!·{n-r}!)"], result=str(sp.binomial(n, r)), check="")
    m = re.match(r'(?i)(?:p|npr)\((\d+),(\d+)\)$', s)
    if m:
        n, r = int(m.group(1)), int(m.group(2))
        if n > 100000 or r > 5000: raise InputError('الأرقام كبيرة جداً للتباديل.')
        return dict(ok=True, title="تباديل", steps=[f"nPr = n!/(n−r)! = {n}!/{n-r}!"], result=str(sp.factorial(n) / sp.factorial(n - r)), check="")
    m = re.match(r'(\d+)!$', s)
    if m:
        n = int(m.group(1))
        if n > 3300: raise InputError("الرقم كبير جداً للمضروب.")  # 3300! = 9000 رقم ≈ 6s هنا؛ الموبايل أبطأ
        return dict(ok=True, title="مضروب", steps=[f"{n}! = " + "×".join(str(i) for i in range(n, 0, -1))], result=str(sp.factorial(n)), check="")
    raise InputError("اكتب مثلاً C(10,3) أو P(5,2) أو 6!")


def base_conv(text):
    m = re.match(r'\s*([0-9A-Fa-f]+)\s*(?:\(|_)?\s*(?:base)?\s*(\d+)\s*\)?\s*(?:to|->|الى|إلى)\s*(?:base)?\s*(\d+)\s*$', text)
    if not m:
        raise InputError("اكتب زي: 255 (10) to 16 أو 1011 (2) to 10")
    s_, b1, b2 = m.group(1), int(m.group(2)), int(m.group(3))
    n = int(s_, b1)
    digs = '0123456789ABCDEF'
    out = ''
    k = n
    while k:
        out = digs[k % b2] + out
        k //= b2
    return dict(ok=True, title="تحويل أنظمة العد",
                steps=[f"نحوّل {s_} من الأساس {b1} للعشري: {n}", f"نقسم على {b2} متكرراً ونجمع الباقي من الآخر للأول"],
                result=(out or '0') + f" (أساس {b2})", check="")


# ---------------------------------------------------------------- تكاملات متعددة بإحداثيات
def multi_coords(expr, spec, coord):
    f = P(expr)
    r, th, ph, rho = sp.symbols('r theta phi rho', positive=True)
    st = []
    zp = sp.Symbol('z', positive=True)
    f = f.subs(z, zp)
    f = f.subs({sp.Symbol('r'): r, sp.Symbol('theta'): th, sp.Symbol('phi'): ph, sp.Symbol('rho'): rho})
    if f.has(r, th, ph, rho):
        st.append("الدالة مكتوبة بمتغيرات الإحداثيات (" + "، ".join(str(q) for q in (r, th, ph, rho) if f.has(q)) + ") فنستخدمها مباشرة")
    if coord == 'polar':
        f2 = f.subs({x: r * sp.cos(th), y: r * sp.sin(th)})
        jac = r
        st.append("إحداثيات قطبية: x = r cosθ ، y = r sinθ ، dA = r dr dθ")
    elif coord == 'cyl':
        f2 = f.subs({x: r * sp.cos(th), y: r * sp.sin(th)})
        jac = r
        st.append("إحداثيات أسطوانية: x = r cosθ ، y = r sinθ ، z = z ، dV = r dz dr dθ")
    else:
        f2 = f.subs({x: rho * sp.sin(ph) * sp.cos(th), y: rho * sp.sin(ph) * sp.sin(th), zp: rho * sp.cos(ph)})
        jac = rho ** 2 * sp.sin(ph)
        st.append("إحداثيات كروية: x = ρ sinφ cosθ ، y = ρ sinφ sinθ ، z = ρ cosφ ، dV = ρ² sinφ dρ dφ dθ")
    cur = sp.simplify(f2 * jac)
    st.append(f"الدالة بعد التحويل × معامل التحويل (Jacobian = {S(jac)}): {S(cur)}")
    for v, lo, hi in spec:
        V = sp.Symbol(v, positive=True)
        L, H = P(lo), P(hi)
        F = sp.integrate(cur, V)
        new = sp.simplify(F.subs(V, H) - F.subs(V, L))
        st.append(f"نكامل بالنسبة لـ {v} من {S(L)} إلى {S(H)} ← {S(sp.simplify(F))} ثم نعوّض: {S(new)}")
        cur = new
    try:
        st.append(f"بالتقريب ≈ {float(cur):.6g}")
    except Exception:
        pass
    return dict(ok=True, title="تكامل متعدد بإحداثيات " + {'polar': 'قطبية', 'cyl': 'أسطوانية', 'sph': 'كروية'}[coord],
                steps=st, result=S(cur), check="")


def swap_order(expr, spec):
    """spec = [[inner var,lo,hi],[outer var,lo,hi]]"""
    f = P(expr)
    (v1, l1, h1), (v2, l2, h2) = spec[0], spec[1]
    V1, V2 = sp.Symbol(v1), sp.Symbol(v2)
    L1, H1, L2, H2 = P(l1), P(h1), P(l2), P(h2)
    st = [f"الترتيب الحالي: ∫[{v2}:{S(L2)}→{S(H2)}] ∫[{v1}:{S(L1)}→{S(H1)}] f d{v1} d{v2}"]
    orig = sp.integrate(sp.integrate(f, (V1, L1, H1)), (V2, L2, H2))
    if not (L1.has(V2) or H1.has(V2)):
        st.append("الحدود ثابتة (منطقة مستطيلة) فنقدر نبدّل الترتيب مباشرة")
        new_spec = [[v2, S(L2), S(H2)], [v1, S(L1), S(H1)]]
        new = sp.integrate(sp.integrate(f, (V2, L2, H2)), (V1, L1, H1))
    else:
        st.append(f"حدود {v1} بتعتمد على {v2}: نرسم المنطقة ونعيد وصفها (نعبّر عن {v2} بدلالة {v1})")
        lows = sp.solve(sp.Eq(V1, L1), V2) if L1.has(V2) else []
        ups = sp.solve(sp.Eq(V1, H1), V2) if H1.has(V2) else []
        rng = [L1.subs(V2, L2), L1.subs(V2, H2), H1.subs(V2, L2), H1.subs(V2, H2)]
        lo_v1 = min(rng, key=lambda q: float(q))
        hi_v1 = max(rng, key=lambda q: float(q))
        cands = list(lows) + list(ups) + [L2, H2]
        v2m = (float(L2) + float(H2)) / 2
        v1m = (float(L1.subs(V2, v2m)) + float(H1.subs(V2, v2m))) / 2
        vals = []
        for c in cands:
            try:
                vals.append((float(c.subs(V1, v1m)), c))
            except Exception:
                pass
        below = [(vv, c) for vv, c in vals if vv <= v2m + 1e-12]
        above = [(vv, c) for vv, c in vals if vv >= v2m - 1e-12]
        if not below or not above:
            raise InputError("المنطقة دي محتاجة تقسيم لأكتر من جزء، مش مدعومة في التبديل التلقائي")
        inside = [max(below, key=lambda q: q[0]), min(above, key=lambda q: q[0])]
        low2, high2 = inside[0][1], inside[-1][1]
        st.append(f"نعبّر عن {v2}: من {S(low2)} إلى {S(high2)} ، و{v1} من {S(lo_v1)} إلى {S(hi_v1)}")
        new_spec = [[v2, S(low2), S(high2)], [v1, S(lo_v1), S(hi_v1)]]
        new = sp.integrate(sp.integrate(f, (V2, low2, high2)), (V1, lo_v1, hi_v1))
    st.append(f"الترتيب الجديد: ∫[{new_spec[1][0]}:{new_spec[1][1]}→{new_spec[1][2]}] ∫[{new_spec[0][0]}:{new_spec[0][1]}→{new_spec[0][2]}] f d{new_spec[0][0]} d{new_spec[1][0]}")
    same_v = sp.simplify(orig - new) == 0
    st.append(f"قيمة التكامل بالترتيب الأصلي = {S(sp.simplify(orig))} ، وبالترتيب الجديد = {S(sp.simplify(new))}")
    return dict(ok=same_v, title="تبديل ترتيب التكامل", steps=st, result=S(sp.simplify(new)),
                check="القيمتان متطابقتان ✓" if same_v else "تحذير: القيمتان مختلفتان", new_spec=new_spec)


def line_int(kind, field, xt, yt, a, b):
    X, Y = P(xt), P(yt)
    A, B = P(a), P(b)
    dx, dy = sp.diff(X, t), sp.diff(Y, t)
    st = [f"المسار: x(t) = {S(X)} ، y(t) = {S(Y)} ، t من {S(A)} إلى {S(B)}", f"x'(t) = {S(dx)} ، y'(t) = {S(dy)}"]
    if kind == 'scalar':
        f = P(field).subs({x: X, y: Y})
        ds = sp.sqrt(sp.simplify(dx ** 2 + dy ** 2))
        st.append(f"∫ f ds = ∫ f(x(t),y(t))·√(x'²+y'²) dt ، حيث ds = {S(sp.simplify(ds))} dt")
        val = sp.integrate(sp.simplify(f * ds), (t, A, B))
    else:
        comps = [P(q) for q in re.split(r',(?![^()]*\))', norm(field).strip().strip('()'))]
        Pf, Qf = [c.subs({x: X, y: Y}) for c in comps[:2]]
        integrand = sp.simplify(Pf * dx + Qf * dy)
        st.append(f"∫ F·dr = ∫ (P x' + Q y') dt = ∫ ({S(integrand)}) dt")
        val = sp.integrate(integrand, (t, A, B))
    val = sp.simplify(val)
    try:
        st.append(f"≈ {float(val):.6g}")
    except (TypeError, ValueError, OverflowError) as exc:
        log_suppressed(_LOG, "line_integral.approx", exc)
    return dict(ok=True, title="تكامل خطي", steps=st, result=S(val), check="")


# ---------------------------------------------------------------- هندسة: إستاتيكا وديناميكا
def forces(text):
    """كل سطر: F angle [x y]  (الزاوية بالدرجات من محور x الموجب)"""
    rows = [[P(v) for v in re.split(r'[,\s]+', ln.strip()) if v] for ln in re.split(r'[;\n]', text) if ln.strip()]
    st = []
    Rx = Ry = M = 0
    for i, r in enumerate(rows):
        F, ang = r[0], r[1]
        fx = sp.simplify(F * sp.cos(ang * sp.pi / 180))
        fy = sp.simplify(F * sp.sin(ang * sp.pi / 180))
        st.append(f"القوة {i+1}: Fx = F cosθ = {S(F)}·cos({S(ang)}°) = {float(fx):.5g} ، Fy = F sinθ = {float(fy):.5g}")
        Rx += fx
        Ry += fy
        if len(r) >= 4:
            m = r[2] * fy - r[3] * fx
            M += m
            st.append(f"   العزم حول نقطة الأصل = x·Fy − y·Fx = {float(m):.5g}")
    R = sp.sqrt(Rx ** 2 + Ry ** 2)
    th = sp.atan2(Ry, Rx) * 180 / sp.pi
    st.append(f"ΣFx = {float(Rx):.5g} ، ΣFy = {float(Ry):.5g}")
    st.append(f"المحصلة R = √(ΣFx² + ΣFy²) = {float(R):.5g} ، اتجاهها θ = atan2(ΣFy, ΣFx) = {float(th):.5g}°")
    res = f"R = {float(R):.5g} بزاوية {float(th):.5g}°" + (f" ، ΣM = {float(M):.5g}" if M != 0 else "")
    return dict(ok=True, title="محصلة القوى", steps=st, result=res, check="")


def beam(text):
    """L=6; P=10@2; w=3@3-6  (كمرة بسيطة الاستناد: A عند x=0 و B عند x=L)"""
    parts = [p_.strip() for p_ in re.split(r'[;\n]', text) if p_.strip()]
    L = None
    loads = []
    for p_ in parts:
        if re.match(r'(?i)^L\s*=', p_):
            L = P(p_.split('=')[1])
        elif re.match(r'(?i)^P\s*=', p_):
            a, b = p_.split('=')[1].split('@')
            loads.append(('P', P(a), P(b), None))
        elif re.match(r'(?i)^w\s*=', p_):
            a, b = p_.split('=')[1].split('@')
            lo, hi = b.split('-')
            loads.append(('w', P(a), P(lo), P(hi)))
    if L is None:
        raise InputError("اكتب الطول: L=6")
    st = [f"كمرة بسيطة الاستناد طولها L = {S(L)} ، الركيزة A عند x=0 وB عند x=L"]
    tot = 0
    mom = 0
    for k, a, b, c in loads:
        if k == 'P':
            st.append(f"حمل مركز {S(a)} عند x = {S(b)}")
            tot += a
            mom += a * b
        else:
            W = a * (c - b)
            xc = (b + c) / 2
            st.append(f"حمل موزع {S(a)} من x={S(b)} إلى x={S(c)} ⇒ محصلته {S(W)} عند x = {S(xc)}")
            tot += W
            mom += W * xc
    RB = sp.nsimplify(mom / L)
    RA = sp.nsimplify(tot - RB)
    st.append(f"ΣM حول A = 0 ⇒ R_B·L = Σ(الحمل × ذراعه) = {S(mom)} ⇒ R_B = {S(RB)}")
    st.append(f"ΣFy = 0 ⇒ R_A = ΣP − R_B = {S(tot)} − {S(RB)} = {S(RA)}")

    def Mx(xv):
        m = float(RA) * xv
        for k, a, b, c in loads:
            if k == 'P' and xv > float(b):
                m -= float(a) * (xv - float(b))
            if k == 'w' and xv > float(b):
                e = min(xv, float(c))
                m -= float(a) * (e - float(b)) * (xv - (float(b) + e) / 2)
        return m
    xs = [float(L) * i / 400 for i in range(401)]
    mm = max(((Mx(v), v) for v in xs), key=lambda q: abs(q[0]))
    st.append(f"أقصى عزم انحناء ≈ {mm[0]:.5g} عند x ≈ {mm[1]:.4g}")
    return dict(ok=True, title="ردود أفعال كمرة", steps=st, result=f"R_A = {S(RA)} ، R_B = {S(RB)} ، M_max ≈ {mm[0]:.5g}",
                check="تحقق: R_A + R_B = مجموع الأحمال ✓")


def suvat(text):
    vals = {}
    for p_ in re.split(r'[;\n,]', text):
        if '=' in p_:
            k, v = p_.split('=')
            vals[k.strip()] = P(v)
    s_, u_, v_, a_, t_ = sp.symbols('s u v a t')
    eqs = [sp.Eq(v_, u_ + a_ * t_), sp.Eq(s_, u_ * t_ + a_ * t_ ** 2 / 2), sp.Eq(v_ ** 2, u_ ** 2 + 2 * a_ * s_)]
    sym = {'s': s_, 'u': u_, 'v': v_, 'a': a_, 't': t_}
    known = {sym[k]: v for k, v in vals.items() if k in sym}
    if len(known) != 3:
        raise InputError("لازم تدخل 3 قيم بالظبط من s,u,v,a,t")
    unknown = [q for q in sym.values() if q not in known]
    st = ["المعلوم: " + " ، ".join(f"{k} = {S(v)}" for k, v in vals.items()), "المجهول: " + " ، ".join(str(q) for q in unknown),
          "معادلات الحركة بعجلة منتظمة: v = u + at ، s = ut + ½at² ، v² = u² + 2as"]
    sol = sp.solve([e.subs(known) for e in eqs], unknown, dict=True)
    if not sol:
        return dict(ok=False, title="حركة", steps=st, result="مفيش حل", check="")
    res = " | ".join("، ".join(f"{k} = {S(sp.simplify(v))} (≈ {float(v):.5g})" for k, v in s0.items()) for s0 in sol)
    return dict(ok=True, title="حركة بعجلة منتظمة", steps=st, result=res, check="الوحدات: m, m/s, m/s², s")


def projectile(text):
    vals = {}
    for p_ in re.split(r'[;\n,]', text):
        if '=' in p_:
            k, v = p_.split('=')
            vals[k.strip()] = P(v)
    v0 = vals.get('v0') or vals.get('v')
    ang = vals.get('angle') or vals.get('theta') or vals.get('ang')
    h0 = vals.get('h0', sp.Integer(0))
    g = vals.get('g', sp.Float(9.81))
    if v0 is None or ang is None:
        raise InputError("اكتب: v0=20; angle=30; h0=0")
    th = ang * sp.pi / 180
    vx, vy = v0 * sp.cos(th), v0 * sp.sin(th)
    H = h0 + vy ** 2 / (2 * g)
    T = (vy + sp.sqrt(vy ** 2 + 2 * g * h0)) / g
    R = vx * T
    st = [f"v0x = v0 cosθ = {float(vx):.5g} ، v0y = v0 sinθ = {float(vy):.5g}", f"أقصى ارتفاع H = h0 + v0y²/(2g) = {float(H):.5g}",
          f"زمن الطيران: h0 + v0y t − ½ g t² = 0 ⇒ t = {float(T):.5g}", f"المدى الأفقي R = v0x · t = {float(R):.5g}"]
    return dict(ok=True, title="حركة المقذوف", steps=st, result=f"H = {float(H):.5g} ، T = {float(T):.5g} ، R = {float(R):.5g}", check="SI: m, s")


# ---------------------------------------------------------------- تكافؤ وتدريب
def _equiv_sign_test(A, B):
    """(نتيجة على قيم موجبة، نتيجة على قيم سالبة): True/False/None لو مفيش قيم صالحة"""
    fs = sorted(A.free_symbols | B.free_symbols, key=str)
    if not fs: return (None, None)
    import itertools
    def run(vals):
        seen = False
        for combo in itertools.product(*[vals] * len(fs)) if len(fs) <= 2 else [tuple(vals[:1] * len(fs)), tuple(vals[1:2] * len(fs))]:
            sub = dict(zip(fs, combo))
            try:
                a, b = complex(sp.N(A.subs(sub))), complex(sp.N(B.subs(sub)))
            except Exception: continue
            if any(v != v or abs(v) == float('inf') for v in (a, b)): continue
            seen = True
            if abs(a - b) > 1e-8 * (1 + abs(a)): return False
        return True if seen else None
    # second run: negative AND mixed-sign values (ln(z/x) vs ln z - ln x only differs when the signs differ)
    return (run([sp.Rational(17, 10), sp.Rational(3, 5), sp.Rational(7, 2)]), run([-sp.Rational(17, 10), sp.Rational(3, 5), -sp.Rational(7, 2), sp.Rational(7, 2)]))

def equiv(a, b):
    A, B = P(a), P(b)
    d = sp.simplify(A - B)
    st = [f"نطرح: ({S(A)}) − ({S(B)}) = {S(d)}"]
    _pn = _equiv_sign_test(A, B)
    if (d == 0 or same_numeric_all(A, B)) and _pn == (True, False):
        return dict(ok=True, title="فحص التكافؤ", steps=st + ["القيم الموجبة للمتغير بتدّي نفس النتيجة، لكن القيم السالبة بتدّي نتيجة مختلفة"], result="متكافئتان للقيم الموجبة فقط ⚠", check="")
    if (d == 0 or same_numeric_all(A, B)) and _pn[0] is not False:
        return dict(ok=True, title="فحص التكافؤ", steps=st + ["الفرق = 0 فالإجابتين متكافئتين"], result="متكافئتان ✓", check="")
    if d.is_constant():
        return dict(ok=True, title="فحص التكافؤ", steps=st + ["الفرق ثابت: مقبول في التكامل غير المحدد (الثابت C)"],
                    result=f"تختلفان بثابت ({S(d)}) فقط", check="")
    return dict(ok=True, title="فحص التكافؤ", steps=st + ["الفرق مش صفر: الإجابتين مختلفتين"], result="غير متكافئتين ✗", check="")


def practice(topic):
    """Practice generator: topic[:level]; level 1 easy, 2 medium, 3 hard. Answers are computed by SymPy, never stored."""
    r = random.Random()
    topic, _, lv = str(topic).partition(':')
    lv = int(lv) if lv in ('1', '2', '3') else 2
    n = lambda a, b: r.randint(a, b)
    if topic == 'diff':
        pools = {1: [lambda: f"{n(2,9)}*x^{n(2,5)}+{n(1,9)}*x", lambda: f"{n(2,9)}*x^{n(2,4)}-{n(1,9)}", lambda: f"sin({n(2,5)}*x)", lambda: f"e^({n(2,4)}*x)"],
                 2: [lambda: f"x^{n(2,4)}*sin({n(1,3)}*x)", lambda: f"e^({n(2,4)}*x)*x", lambda: f"ln(x^2+{n(1,5)})", lambda: f"(x^2+{n(1,4)})/(x-{n(1,4)})"],
                 3: [lambda: f"sin(x^{n(2,3)}+{n(1,3)}*x)*e^({n(1,3)}*x)", lambda: f"ln(x)/(x^{n(2,3)}+{n(1,4)})", lambda: f"arctan({n(2,4)}*x)*x^{n(2,3)}", lambda: f"(x^2+{n(1,3)})^{n(3,5)}*cos(x)"]}
        pr = r.choice(pools[lv])(); prob = "اشتق: " + S(P(pr))
    elif topic == 'int':
        pools = {1: [lambda: f"{n(2,9)}*x^{n(1,4)}+{n(1,9)}", lambda: f"cos({n(2,5)}*x)", lambda: f"e^({n(2,5)}*x)", lambda: f"1/(x+{n(1,5)})"],
                 2: [lambda: "x*e^x", lambda: "x*sin(x)", lambda: f"x*cos({n(2,4)}*x)", lambda: f"x/(x^2+{n(1,5)})"],
                 3: [lambda: f"x^2*e^({n(1,3)}*x)", lambda: f"e^x*sin({n(1,3)}*x)", lambda: f"1/(x^2+{n(1,4)}*x+{n(5,9)})", lambda: f"x*ln(x)"]}
        pr = r.choice(pools[lv])(); prob = "كامل: " + S(P(pr))
    elif topic == 'solve':
        a, b, c = r.sample(range(-6, 7), 3)
        if lv == 1: pr = f"(x-{a})*(x-{b})"
        elif lv == 2: pr = f"(x-{a})*(x-{b})*(x-{c})"
        else:
            rs = r.sample(range(-5, 6), 4); pr = "*".join(f"(x-{q})" for q in rs)
        pr = str(sp.expand(P(pr))); prob = "حل المعادلة: " + S(P(pr)) + " = 0"; topic = 'solve'
    else:
        a = n(1, 6)
        if lv == 1: pr = f"(x^2-{a*a})/(x-{a})@{a}"
        elif lv == 2: pr = f"sin({n(2,5)}*x)/x@0"
        else:
            k = n(1, 3); pr = f"(e^({k}*x)-1-{k}*x)/x^2@0"
        prob = f"النهاية لما x تقرب من {pr.split('@')[1]}: {pr.split('@')[0]}"; topic = 'limit'
    return dict(ok=True, title="تدريب", steps=[], result="", problem=prob, expr=pr, topic=topic, level=lv, practice=True)


def _practice_parse_error(exc, topic):
    raw = str(exc or "").strip()
    low = raw.lower()
    if not raw or "اكتب المسألة" in raw or "المدخل فاضي" in raw or "empty" in low:
        if topic == 'solve':
            pt = "Digite ao menos uma raiz válida separada por vírgula (ex.: -2, 3)."
            en = "Enter at least one valid root separated by commas (e.g. -2, 3)."
        else:
            pt = "Digite uma expressão matemática completa antes de verificar."
            en = "Enter a complete mathematical expression before checking."
    elif "الأقواس مش متساوية" in raw or "paren" in low or "bracket" in low:
        pt = "Parênteses desbalanceados. Feche todos os parênteses abertos e tente novamente."
        en = "Unbalanced parentheses. Close every open parenthesis and try again."
    elif "محتاجة قيمة" in raw or "الأقواس فاضية" in raw:
        pt = "Há uma função com parênteses vazios (ex.: sin()). Informe o argumento dentro dos parênteses."
        en = "A function has empty parentheses (e.g. sin()). Enter an argument inside the parentheses."
    elif "ناقصة" in raw or "آخرها" in raw or "unexpected eof" in low:
        pt = "Expressão incompleta. Complete o termo após o último operador e tente novamente."
        en = "Incomplete expression. Complete the term after the last operator and try again."
    elif "علامتين" in raw:
        pt = "Há operadores repetidos em sequência. Revise a sintaxe da expressão."
        en = "There are consecutive operators. Check your expression syntax."
    elif topic == 'solve':
        pt = "Sintaxe inválida. Informe cada raiz válida separada por vírgula (ex.: -2, 3)."
        en = "Invalid syntax. Enter each valid root separated by commas (e.g. -2, 3)."
    else:
        pt = "Sintaxe inválida. Revise operadores, parênteses e variáveis e tente novamente."
        en = "Invalid syntax. Check operators, parentheses, and variables and try again."
    return dict(
        ok=False,
        error=True,
        correct=False,
        expected="",
        title="Syntax error",
        steps=[],
        result=en,
        errorMessage=en,
        errorPt=pt,
        errorEn=en,
    )


def _practice_expected(topic, expr):
    if topic == 'solve':
        f = P(expr)
        ans = sp.solve(f, x)
        return ans, ", ".join(S(a_) for a_ in ans)
    if topic == 'limit':
        fx, _, at = expr.partition('@')
        ans = sp.limit(P(fx), x, P(at)) if at else sp.limit(P(fx), x, 0)
        return ans, S(ans)
    f = P(expr)
    if topic == 'diff':
        ans = sp.diff(f, x)
    else:
        ans = sp.integrate(f, x)
    return ans, S(ans)


def check_answer(topic, expr, user):
    raw_user = str(user or "").strip()
    if not raw_user:
        return _practice_parse_error(InputError("empty"), topic)
    if topic == 'solve':
        parts = re.split(r'[,;،]|\s+أو\s+|\bor\b', raw_user)
        stripped = [t.strip() for t in parts]
        if not stripped or any(not t for t in stripped):
            return _practice_parse_error(InputError("empty"), topic)
        try:
            U = [P(t) for t in stripped]
        except (InputError, Exception) as e:
            return _practice_parse_error(e, topic)
        ans, exp_str = _practice_expected(topic, expr)
        ok = bool(U) and len(U) == len(set(map(sp.srepr, U))) and all(any(same(a_, u_) for a_ in ans) for u_ in U) and len(U) == len(ans)
        return dict(ok=True, correct=bool(ok), expected=exp_str, title="نتيجة التدريب", steps=[], result=("إجابة صحيحة 🎉" if ok else "إجابة غير صحيحة، الصح: " + exp_str))
    try:
        U = P(raw_user)
    except (InputError, Exception) as e:
        return _practice_parse_error(e, topic)
    ans, exp_str = _practice_expected(topic, expr)
    if topic == 'limit':
        ok = same(ans, U)
        return dict(ok=True, correct=bool(ok), expected=exp_str, title="نتيجة التدريب", steps=[], result=("إجابة صحيحة 🎉" if ok else "إجابة غير صحيحة، الصح: " + exp_str))
    ok = same(ans, U) or (topic == 'int' and sp.simplify(ans - U).is_constant())
    return dict(ok=True, correct=bool(ok), expected=exp_str, title="نتيجة التدريب", steps=[], result=("إجابة صحيحة 🎉" if ok else "إجابة غير صحيحة، الصح: " + exp_str))


def practice_reveal(topic, expr):
    try:
        _, exp_str = _practice_expected(topic, expr)
    except (InputError, Exception) as e:
        return _practice_parse_error(e, topic)
    return dict(
        ok=True,
        revealed=True,
        correct=False,
        expected=exp_str,
        title="Expected answer",
        steps=[],
        result=exp_str,
    )


def practice_hint(topic, expr):
    """Topic- and structure-aware Feynman method cue without revealing the final answer."""
    try:
        raw_expr = str(expr or "").strip()
        if topic == 'limit':
            fx_str, _, at_str = raw_expr.partition('@')
            fx = P(fx_str)
            at_val = P(at_str) if at_str.strip() else sp.Integer(0)
            num, den = sp.fraction(sp.together(fx))
            indet = False
            try:
                indet = (num.subs(x, at_val) == 0 and den.subs(x, at_val) == 0)
            except Exception:
                indet = False
            has_trans = fx.has(sp.sin, sp.cos, sp.tan, sp.exp, sp.log)
            if indet and has_trans:
                pt = "A substituição direta gera a forma indeterminada 0/0 com função transcendente. Aplique a regra de L'Hôpital (derive numerador e denominador separadamente) ou use limites fundamentais."
                en = "Direct substitution gives a 0/0 indeterminate form with a transcendental function. Apply L'Hopital's rule (differentiate numerator and denominator separately) or use a standard limit."
            elif indet:
                pt = "A substituição direta gera 0/0. Fatore o numerador e cancele o fator comum com o denominador antes de substituir o ponto do limite."
                en = "Direct substitution gives 0/0. Factor the numerator and cancel the common factor with the denominator before substituting the limit point."
            else:
                pt = "Comece testando a substituição direta no ponto indicado; se surgir 0/0 ou infinito/infinito, simplifique algebricamente ou aplique L'Hôpital."
                en = "Start by testing direct substitution at the target point; if you get 0/0 or infinity/infinity, simplify algebraically or apply L'Hopital's rule."
        elif topic == 'solve':
            f = P(raw_expr)
            poly = sp.Poly(f, x) if f.is_polynomial(x) else None
            deg = poly.degree() if poly is not None else 0
            if deg == 2:
                pt = "Equação quadrática: procure fatorar em (x - r1)(x - r2) = 0 ou aplique a fórmula de Bhaskara, depois informe as raízes separadas por vírgula."
                en = "Quadratic equation: factor into (x - r1)(x - r2) = 0 or apply the quadratic formula, then enter the roots separated by commas."
            elif deg >= 3:
                pt = "Polinômio de grau maior ou igual a 3: teste divisores inteiros do termo constante (Teorema das Raízes Racionais), divida pelo fator (x - r) encontrado e repita até obter todas as raízes."
                en = "Polynomial of degree 3 or higher: test integer divisors of the constant term (Rational Root Theorem), divide out (x - r) to lower the degree, and repeat until all roots are found."
            else:
                pt = "Isole x aplicando operações inversas passo a passo e confira cada raiz encontrada na equação original."
                en = "Isolate x by applying inverse operations step by step and check each root in the original equation."
        elif topic == 'diff':
            f = P(raw_expr)
            num, den = sp.fraction(f)
            if den.has(x) and num.has(x):
                pt = "Identifique o quociente u(x)/v(x) e aplique a regra do quociente: (u'·v - u·v') / v^2."
                en = "Identify the quotient u(x)/v(x) and apply the quotient rule: (u'·v - u·v') / v^2."
            elif f.is_Mul and sum(1 for arg in f.args if arg.has(x)) >= 2:
                pt = "Separe a expressão em dois fatores u(x) e v(x) e aplique a regra do produto (u·v)' = u'·v + u·v', usando a regra da cadeia em qualquer função composta."
                en = "Split the expression into two factors u(x) and v(x) and apply the product rule (u·v)' = u'·v + u·v', using the chain rule on any composite factor."
            elif f.has(sp.sin, sp.cos, sp.tan, sp.exp, sp.log, sp.atan):
                pt = "Reconheça a função externa e a expressão interna e aplique a regra da cadeia: derive a externa mantendo a interna e multiplique pela derivada da interna."
                en = "Identify the outer function and the inner expression and apply the chain rule: differentiate the outer keeping the inner fixed, then multiply by the derivative of the inner."
            else:
                pt = "Aplique a regra da potência termo a termo: multiplique pelo expoente e diminua o expoente em 1 (a derivada de uma constante é 0)."
                en = "Apply the power rule term by term: multiply by the exponent and reduce the exponent by 1 (the derivative of a constant is 0)."
        else:
            f = P(raw_expr)
            num, den = sp.fraction(f)
            if den.has(x):
                poly_den = sp.Poly(den, x) if den.is_polynomial(x) else None
                if poly_den is not None and poly_den.degree() == 2 and not num.has(x):
                    pt = "O denominador é um quadrático sem x no numerador. Complete o quadrado no denominador para chegar à forma 1/((x + p)^2 + q^2), que integra em arctan."
                    en = "The denominator is a quadratic with no x in the numerator. Complete the square in the denominator to reach 1/((x + p)^2 + q^2), which integrates to arctan."
                else:
                    pt = "Tente substituição u igual ao denominador: relacione du ao numerador para transformar a integral em integral de (1/u) du = ln|u| + C."
                    en = "Try u-substitution with u equal to the denominator: match du to the numerator to rewrite the integral as integral of (1/u) du = ln|u| + C."
            elif f.is_Mul and sum(1 for arg in f.args if arg.has(x)) >= 2:
                if f.has(sp.exp) and f.has(sp.sin, sp.cos):
                    pt = "Produto de exponencial com trigonométrica: integre por partes duas vezes mantendo a mesma escolha de u e dv, depois isole a integral original."
                    en = "Product of an exponential and a trig function: integrate by parts twice with the same choice of u and dv, then solve algebraically for the original integral."
                else:
                    pt = "Use integração por partes: integral(u dv) = u·v - integral(v du). Escolha u pela ordem LIATE (logaritmo antes de potência de x)."
                    en = "Use integration by parts: integral(u dv) = u·v - integral(v du). Choose u using LIATE (logarithm before powers of x)."
            elif f.has(sp.sin, sp.cos, sp.exp):
                pt = "Faça substituição linear u = k·x (du = k dx), integre a função básica e divida pelo coeficiente k, sem esquecer + C."
                en = "Use linear substitution u = k·x (du = k dx), integrate the basic function, and divide by the coefficient k, remembering + C."
            else:
                pt = "Integre termo a termo pela regra inversa da potência: some 1 ao expoente, divida pelo novo expoente e adicione a constante + C."
                en = "Integrate term by term using the reverse power rule: add 1 to each exponent, divide by the new exponent, and add the constant + C."
        return dict(
            ok=True,
            title="Hint",
            steps=[],
            result=en,
            hintText=en,
            hintPt=pt,
            hintEn=en,
            topic=topic,
            expr=raw_expr,
        )
    except (InputError, Exception) as e:
        return _practice_parse_error(e, topic)


_NF_MAX = 10 ** 15


def _nf_fmt(f):
    return "·".join(("%d^%d" % (p, e)) if e > 1 else str(p) for p, e in sorted(f.items()))


def _nf_tex(f):
    return "\\cdot ".join(("%d^{%d}" % (p, e)) if e > 1 else str(p) for p, e in sorted(f.items()))


def _nfs(*segs):
    """خطوة جاهزة: ('t', نص) أو ('m', لاتكس)."""
    sg = [dict(k=k, v=v) for k, v in segs]
    return dict(t=" ".join(v for _, v in segs), ar='خطوة', en='Step', segs=sg)


def numfacts(op, n):
    """حقائق عن عدد صحيح: تحليل لعوامل أولية / هل هو أولي / القواسم."""
    n = int(n)
    if n > _NF_MAX:
        raise InputError("العدد كبير جداً (لحد 10^15).")
    if n < 1:
        raise InputError("اكتب عدد صحيح موجب.")
    f = sp.factorint(n) if n > 1 else {}
    isp = n > 1 and len(f) == 1 and list(f.values())[0] == 1
    tau = 1
    sig = 1
    for p, e in f.items():
        tau *= (e + 1)
        sig *= (p ** (e + 1) - 1) // (p - 1)
    sections = []
    if op == 'prime':
        import math as _m
        r_ = _m.isqrt(n)
        if n == 1:
            return dict(ok=True, title="هل العدد أولي؟", steps=[_nfs(('m', '1 = 1'))], result="1 مش عدد أولي", check="")
        st = [_nfs(('m', '\\sqrt{%d} \\approx %d' % (n, r_)))]
        if isp:
            st.append(_nfs(('t', 'نجرب القسمة على الأعداد الأولية حتى'), ('m', str(r_)), ('t', 'مفيش قاسم')))
            res = "%d عدد أولي" % n
        else:
            p0 = min(f)
            st.append(_nfs(('m', '%d \\div %d = %d' % (n, p0, n // p0))))
            st.append(_nfs(('t', 'إذن:'), ('m', '%d = %s' % (n, _nf_tex(f)))))
            res = "%d مش عدد أولي" % n
        return dict(ok=True, title="هل العدد أولي؟", steps=st, result=res, check="")
    if op == 'div':
        ds = sorted(sp.divisors(n))
        lst = ", ".join(str(d) for d in ds[:200]) + (" …" if len(ds) > 200 else "")
        st = []
        if n > 1:
            st.append(_nfs(('m', '%d = %s' % (n, _nf_tex(f)))))
        st.append(_nfs(('t', 'عدد القواسم'), ('m', '= ' + ("".join("(%d+1)" % e for e in f.values()) if f else "1") + ' = %d' % tau)))
        st.append(_nfs(('t', 'إذن: القواسم'), ('m', lst.replace('…', '\\ldots'))))
        sections = [dict(title="عدد القواسم", value=str(tau)), dict(title="مجموع القواسم", value=str(sig))]
        return dict(ok=True, title="قواسم", steps=st, result=lst, check="", sections=sections)
    if n == 1:
        return dict(ok=True, title="تحليل لعوامل أولية", steps=[_nfs(('m', '1 = 1'))], result="1", check="")
    st = [_nfs(('t', 'نحلل'), ('m', str(n)), ('t', 'لعوامل أولية'))]
    cur = n
    if not isp:
        for p, e in sorted(f.items()):
            for _ in range(e):
                st.append(_nfs(('m', '%d \\div %d = %d' % (cur, p, cur // p))))
                cur //= p
    st.append(_nfs(('t', 'إذن:'), ('m', '%d = %s' % (n, _nf_tex(f)))))
    if isp:
        sections.append(dict(title="عدد أولي", value="✓"))
    sections += [dict(title="عدد القواسم", value=str(tau)), dict(title="مجموع القواسم", value=str(sig))]
    ok = sp.Mul(*[sp.Integer(p) ** e for p, e in f.items()]) == n
    return dict(ok=ok, title="تحليل لعوامل أولية", steps=st, result=_nf_fmt(f), latex=_nf_tex(f), check="تحقق: ضرب العوامل يرجّع %d ✓" % n if ok else "", sections=sections)


def numfacts_parse(raw):
    """(op, n) لو النص طلب حقائق عن عدد، وإلا None."""
    s = raw.strip()
    m = re.match(r'(?is)^(?:prime\s+factors?(?:\s+of)?|prime\s+factori[sz]ation(?:\s+of)?|factori[sz]e|factor|تحليل|حلل|عوامل(?:\s+اولية|\s+أولية)?)\s+(\d+)$', s)
    if m: return ('pf', int(m.group(1)))
    m = re.match(r'(?is)^(?:divisors?(?:\s+of)?|factors\s+of|قواسم|القواسم)\s+(\d+)$', s)
    if m: return ('div', int(m.group(1)))
    m = (re.match(r'(?is)^is\s+(\d+)\s+(?:a\s+)?prime\s*\??$', s) or re.match(r'(?is)^(?:isprime|prime|primality|هل)\s+(\d+)(?:\s+(?:اولي|أولي|عدد\s+اولي|عدد\s+أولي))?\s*\??$', s)
         or re.match(r'(?is)^(\d+)\s+(?:is\s+)?(?:prime|اولي|أولي)\s*\??$', s))
    if m: return ('prime', int(m.group(1)))
    return None
