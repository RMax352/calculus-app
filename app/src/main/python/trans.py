# -*- coding: utf-8 -*-
"""شاشة التحويلات: لابلاس، معكوسه، فورييه، Z — خطوات بالـLaTeX مع قاعدة الجدول المستخدمة."""
import re
import sympy as sp
from engine import x, P, PR, S, InputError
import engine as E
import adv
from runtime_utils import get_logger, log_suppressed, split_top_level

_LOG = get_logger("trans")

def _fx(e):
    import api
    return api.fixtex(sp.latex(e))

def _st(ar, *parts):
    if not parts: parts = (('t', ar),); ar = 'قاعدة'
    segs = [dict(k=k, v=v) for k, v in parts]
    return dict(t=ar, ar=ar, en=ar, segs=segs)

def _res(title, steps, expr, check=""):
    return dict(ok=True, title=title, steps=steps, result=S(expr), latex=_fx(expr), check=check)

# ---- جداول القواعد (نمط, اسم القاعدة, LaTeX للقاعدة)
def _lap_table(tt):
    a, b, n = (sp.Wild(k, exclude=[tt]) for k in 'abn')
    return [(sp.Integer(1), r"\mathcal{L}\{1\}=\frac{1}{s}"),
            (tt**n, r"\mathcal{L}\{t^{n}\}=\frac{n!}{s^{n+1}}"),
            (sp.exp(a*tt), r"\mathcal{L}\{e^{at}\}=\frac{1}{s-a}"),
            (sp.sin(b*tt), r"\mathcal{L}\{\sin bt\}=\frac{b}{s^{2}+b^{2}}"),
            (sp.cos(b*tt), r"\mathcal{L}\{\cos bt\}=\frac{s}{s^{2}+b^{2}}"),
            (sp.sinh(b*tt), r"\mathcal{L}\{\sinh bt\}=\frac{b}{s^{2}-b^{2}}"),
            (sp.cosh(b*tt), r"\mathcal{L}\{\cosh bt\}=\frac{s}{s^{2}-b^{2}}")]

def laplace(expr):
    if len(_split_top(expr)) == 2 and not re.search(r'\b(ode)\b', expr): return periodic_laplace(expr)
    s_ = sp.Symbol('s', positive=True); tt = sp.Symbol('t', positive=True)
    f = P(expr).subs(sp.Symbol('t'), tt)
    steps = [_st("التعريف", ('m', r"\mathcal{L}\{f(t)\}=\int_0^{\infty}e^{-st}f(t)\,dt"), ('t', "حيث"), ('m', "f(t)=" + _fx(f)))]
    parts = sp.Add.make_args(sp.expand(f))
    if len(parts) > 1: steps.append(_st("الخطية", ('m', r"\mathcal{L}\{af+bg\}=a\mathcal{L}\{f\}+b\mathcal{L}\{g\}"), ('t', "نحوّل كل حد لوحده")))
    tab = _lap_table(tt); tot = 0
    for p_ in parts:
        c, g = p_.as_independent(tt)
        rule = None
        for pat, tx in tab:
            if g.match(pat) is not None or g == pat: rule = tx; break
        r = lap_core(p_, tt, s_)
        if r is None: return _nolap(f, steps)
        r = sp.simplify(r)
        if rule is None:
            fac = sp.Mul.make_args(g)
            if any(q.func == sp.exp for q in fac) and len(fac) > 1:
                rule = r"\mathcal{L}\{e^{at}g(t)\}=G(s-a)"; lab = "نظرية الإزاحة الأولى"
            elif any(q.func == sp.Heaviside for q in fac):
                rule = r"\mathcal{L}\{f(t-c)u(t-c)\}=e^{-cs}F(s)"; lab = "نظرية الإزاحة الزمنية"
            elif sp.fraction(sp.together(g))[1].has(tt) and sp.simplify(sp.fraction(sp.together(g))[1] / tt).free_symbols.isdisjoint({tt}):
                rule = r"\mathcal{L}\left\{\frac{f(t)}{t}\right\}=\int_{s}^{\infty}F(u)\,du"; lab = "القسمة على t"
            elif any(q.is_Pow and q.base == tt for q in fac) or tt in fac:
                rule = r"\mathcal{L}\{t^{n}f(t)\}=(-1)^{n}\frac{d^{n}}{ds^{n}}F(s)"; lab = "الضرب في tⁿ"
            else: rule = r"\mathcal{L}\{f\}=\int_0^\infty e^{-st}f\,dt"; lab = "التعريف / الخواص"
        else: lab = "من جدول لابلاس"
        steps.append(_st(lab, ('m', rule)))
        steps.append(_st("ناتج الحد", ('m', r"\mathcal{L}\{" + _fx(p_) + r"\}=" + _fx(r))))
        tot += r
    res = sp.simplify(tot)
    if res.has(sp.I):
        try:
            _r2 = sp.factor(sp.simplify(sp.together(sp.expand_complex(res))))
            if not _r2.has(sp.I): res = _r2
        except Exception: pass
    if _bad(res):
        w = lap_core(f, tt, s_)
        if w is not None and not _bad(w): res = sp.simplify(w)
        else: return _nolap(f, steps)
    try:
        if sp.fraction(sp.together(f))[1].has(tt) and sp.simplify(f * tt).is_polynomial(tt) is not None and not sp.simplify(f * tt).has(1 / tt) and sp.denom(sp.together(f)).has(tt):
            steps.append(_st("القسمة على t", ('m', r"\mathcal{L}\left\{\frac{f(t)}{t}\right\}=\int_{s}^{\infty}F(u)\,du")))
    except Exception: pass
    return _res("تحويل لابلاس", steps, res, "تحقق: معكوس لابلاس يرجّع الدالة" if _chk_lap(res, f, s_, tt) else "")


def _nolap(f, steps):
    """فشل أو مهلة في حساب التحويل: رسالة واضحة بدل خانة فاضية أو رموز خام."""
    steps = list(steps or [])
    steps.append(_st("⚠ مفيش تحويل", ('t', "مفيش تحويل لابلاس للدالة دي: التكامل متباعد على [0, ∞) (زي tan(t) اللي عندها مقاربات رأسية عند π/2 + kπ) أو مالوش صيغة مغلقة معروفة.")))
    return dict(ok=True, title="تحويل لابلاس", steps=steps, result="⚠ مفيش تحويل لابلاس للدالة دي", latex='', check="")

def _bad(e):
    return e is None or e.has(sp.InverseLaplaceTransform) or e.has(sp.LaplaceTransform) or e.has(sp.Integral) or e.has(sp.nan) or e.has(sp.zoo)


def _safe_pt(F, s_, base=3.7):
    """نقطة فحص يمين كل قطب (منطقة التقارب): base أو أكبر جزء حقيقي لأقطاب F + 1.3. بدونها الكسر A/(s-a)^n بـ a>base يدّعي فشل ناتج صحيح."""
    b = base
    try:
        dn = sp.denom(sp.together(F))
        if dn.has(s_):
            roots = []
            try:
                roots = [complex(p, 0).real if p.is_real else complex(sp.re(p), sp.im(p)).real for p in sp.roots(dn, s_)]
            except Exception:
                roots = []
            if not roots:
                try: roots = [complex(p).real for p in sp.nroots(dn, maxsteps=200)]
                except Exception: roots = []
            if roots: b = max(b, max(roots) + 1.3)
    except Exception:
        pass
    return b

def _verify_inv(F, r, s_, tt):
    """تحقق عددي مستقل: لابلاس عددي للناتج عند s=_safe_pt لازم يساوي F عند نفس النقطة. True لو مش قابل للفحص."""
    try:
        if (F.free_symbols | r.free_symbols) - {s_, tt}: return True
        if r.has(sp.Heaviside) or r.has(sp.DiracDelta): return True
        import mpmath as _mp
        s0 = _safe_pt(F, s_)
        fn = sp.lambdify(tt, r, 'mpmath')
        sv = _mp.mpf(s0)
        back = _mp.quad(lambda u: _mp.e ** (-sv * u) * fn(u), [0, 1, 4, 12, 40])
        ref = complex(sp.N(F.subs(s_, sp.Float(s0))))
        return abs(complex(back) - ref) <= 1e-5 * (1 + abs(ref))
    except Exception:
        return True

def ilap_core(F, s_, tt, depth=0):
    """معكوس لابلاس بجدول sympy ثم قواعد إضافية: الإزاحة في s (Heaviside)، اللوغاريتم/arctan (قسمة على t)، sqrt"""
    F = sp.sympify(F)
    if F == 0: return sp.Integer(0)
    if not F.has(s_):
        return F * sp.DiracDelta(sp.Symbol('t'))
    r = None
    try:
        r = sp.inverse_laplace_transform(F, s_, tt)
        r = r.replace(sp.Heaviside(tt), 1)
    except Exception:
        r = None
    if r is not None and not _bad(r) and _verify_inv(F, r, s_, tt): return r
    if depth > 3: return None
    # خطية
    try: _ap = sp.apart(F, s_)
    except Exception: _ap = F
    terms = sp.Add.make_args(_ap if _ap != F else sp.expand(F, log=False))
    if len(terms) > 1:
        out = 0
        for q in terms:
            v = ilap_core(q, s_, tt, depth + 1)
            if v is None: break
            out += v
        else: return out
    # إزاحة في الزمن: e^(-c s) G(s)
    c_, g_ = F.as_independent(s_, as_Add=False)
    ex = [q for q in sp.Mul.make_args(g_) if q.func == sp.exp and (q.args[0] / s_).is_number]
    if ex:
        k = sp.simplify(-ex[0].args[0] / s_)
        if k.is_positive:
            rest = sp.simplify(F / ex[0])
            g = ilap_core(rest, s_, tt, depth + 1)
            if g is not None:
                return sp.simplify(g.subs(tt, tt - k)) * sp.Heaviside(tt - k)
    # دالة غير جبرية: L{t f} = -F'  ->  f = -L^-1{F'}/t
    if F.has(sp.log) or F.has(sp.atan) or F.has(sp.acot):
        d = sp.simplify(sp.diff(F, s_))
        g = ilap_core(d, s_, tt, depth + 1)
        if g is not None: return sp.simplify(-g / tt)
    return None

def lap_core(f, tt, s_, _d=0):
    # كل نداء sympy تقيل بسقف وقت (الميزانية بتتورث من السقف الخارجي): tan(t) وعيلتها
    # كانت بتعلّق laplace_transform بلا نهاية بدل ما نرد "مفيش تحويل".
    r = None
    try:
        r, _e = E._run_capped(lambda: sp.laplace_transform(f, tt, s_, noconds=True), 6)
        if _e is not None: r = None
    except Exception: r = None
    if r is not None and not _bad(r): return r
    # f = g/t  ->  تكامل G من s إلى ما لا نهاية. بس لما يكون فيه t في المقام فعلاً
    # (من غير الشرط ده tan(t) كانت بتتضاعف في t لانهائياً) وبعمق محدود.
    try:
        if _d >= 3 or not sp.fraction(sp.together(f))[1].has(tt): return r
        k, _e2 = E._run_capped(lambda: sp.simplify(f * tt), 2)
        if _e2 is not None: k = None
        if k is not None and k != f and not k.has(sp.Integral):
            G = lap_core(sp.expand(k), tt, s_, _d + 1) if not (k.has(1 / tt)) else None
            if G is not None:
                u = sp.Symbol('u', positive=True)
                I, _e3 = E._run_capped(lambda: sp.integrate(sp.simplify(G.subs(s_, u)), (u, s_, sp.oo)), 6)
                if _e3 is None and I is not None and not _bad(I): return sp.simplify(sp.logcombine(sp.expand_log(I, force=True), force=True))
    except Exception: pass
    return r

def _chk_lap(F, f, s_, tt):
    try:
        g = sp.inverse_laplace_transform(F, s_, tt).replace(sp.Heaviside(tt), 1)
        return sp.simplify(g - f) == 0 or abs(complex(sp.N((g - f).subs(tt, 1.3)))) < 1e-9
    except Exception:
        try:
            s0 = _safe_pt(F, s_)
            return abs(complex(sp.N((sp.laplace_transform(f, tt, s_, noconds=True) - F).subs(s_, s0)))) < 1e-6
        except Exception: return False

def ilaplace(expr):
    s_ = sp.Symbol('s', positive=True); tt = sp.Symbol('t', positive=True)
    F = P(expr).subs(sp.Symbol('s'), s_)
    steps = [_st("المطلوب", ('m', r"\mathcal{L}^{-1}\{F(s)\},\;F(s)=" + _fx(F)))]
    res = None
    try:
        ap = sp.apart(F, s_)
    except Exception:
        ap = F
    if S(ap) != S(F): steps.append(_st("كسور جزئية", ('m', "F(s)=" + _fx(ap))))
    tot = 0
    try:
        for p_ in sp.Add.make_args(ap):
            r = ilap_core(p_, s_, tt)
            if r is None: raise ValueError
            r = sp.simplify(r)
            if p_.has(sp.log) or p_.has(sp.atan) or p_.has(sp.acot):
                steps.append(_st("اللوغاريتم", ('m', r"\mathcal{L}\{t f(t)\}=-F'(s)\Rightarrow f(t)=-\frac{1}{t}\mathcal{L}^{-1}\{F'(s)\}")))
            elif any(q.func == sp.exp for q in sp.Mul.make_args(p_)):
                steps.append(_st("نظرية الإزاحة الثانية", ('m', r"\mathcal{L}^{-1}\{e^{-cs}G(s)\}=g(t-c)\,u(t-c)")))
            else:
                steps.append(_st(adv._ilap_rule(p_, s_)))
            steps.append(_st("ناتج الحد", ('m', r"\mathcal{L}^{-1}\{" + _fx(p_) + r"\}=" + _fx(r))))
            tot += r
        res = sp.simplify(tot)
    except Exception:
        res = None
    if res is None:
        r0 = ilap_core(F, s_, tt)
        if r0 is None: raise InputError("∄ معكوس")
        res = sp.simplify(r0)
    steps += initial_final(F, s_)
    chk = ""
    try:
        back = sp.laplace_transform(res, tt, s_, noconds=True)
        if abs(complex(sp.N((back - F).subs(s_, _safe_pt(F, s_, 2.7))))) < 1e-9: chk = "✓"
    except Exception: pass
    return _res("معكوس لابلاس", steps, res, chk)

def ztransform(expr, inverse=False):
    r = adv.ztransform(expr, inverse)
    n_ = sp.Symbol('n'); z_ = sp.Symbol('z')
    if not inverse:
        f = P(expr)
        steps = [_st("التعريف", ('m', r"X(z)=\sum_{n=0}^{\infty}x[n]\,z^{-n}"), ('t', "حيث"), ('m', "x[n]=" + _fx(f)))]
        tabl = {"aⁿ": r"\mathcal{Z}\{a^{n}\}=\frac{z}{z-a}", "c": r"\mathcal{Z}\{c\}=\frac{c\,z}{z-1}", "n": r"\mathcal{Z}\{n\}=\frac{z}{(z-1)^{2}}",
                "n·aⁿ": r"\mathcal{Z}\{n a^{n}\}=\frac{a z}{(z-a)^{2}}", "sin": r"\mathcal{Z}\{a^{n}\sin bn\}=\frac{a z\sin b}{z^{2}-2az\cos b+a^{2}}",
                "cos": r"\mathcal{Z}\{a^{n}\cos bn\}=\frac{z(z-a\cos b)}{z^{2}-2az\cos b+a^{2}}"}
        for p_ in sp.Add.make_args(sp.expand(f)):
            nn = sp.Symbol('n')
            c_, g_ = p_.as_independent(nn)
            geo = [q for q in sp.Mul.make_args(g_) if q.is_Pow and q.exp == nn and not q.base.has(nn)]
            has_n = nn in sp.Mul.make_args(g_)
            ru = ""
            key = "c" if g_ == 1 else "sin" if g_.has(sp.sin) else "cos" if g_.has(sp.cos) else "n·aⁿ" if (geo and has_n) else "aⁿ" if geo else "n" if g_ == nn else None
            if key is None: ru = "نستخدم التعريف: نجمع Σ x[n]·z^(−n) مباشرة (متسلسلة هندسية)"
            steps.append(_st("من جدول Z" if key else "من التعريف", ('m', tabl[key])) if key else _st(ru))
    else:
        steps = [_st("المطلوب", ('m', r"\mathcal{Z}^{-1}\{X(z)\},\;X(z)=" + _fx(P(expr))))]
        steps.append(_st("نقسم على z ونفكك بالكسور الجزئية", ('m', r"\frac{X(z)}{z}=" + _fx(sp.apart(sp.cancel(P(expr) / z_), z_)))))
        steps.append(_st("من الجدول", ('m', r"\mathcal{Z}^{-1}\left\{\frac{z}{z-a}\right\}=a^{n}")))
    steps.append(_st("الناتج", ('m', _fx(PR(r['result'].split('   ')[0])) if True else "")))
    r['steps'] = steps
    try: r['latex'] = _fx(PR(r['result'].split('   ')[0])) + ("\\quad(n\\ge 0)" if inverse else "")
    except Exception: pass
    return r

def ftransform(expr, inverse=False):
    r = adv.fourier_transform(expr, inverse)
    if not inverse:
        steps = [_st("التعريف", ('m', r"\hat f(\omega)=\int_{-\infty}^{\infty}f(t)e^{-i\omega t}\,dt")),
                 _st("نستخدم الجدول والخواص (الخطية، الإزاحة، القياس)")]
    else:
        steps = [_st("التعريف", ('m', r"f(t)=\frac{1}{2\pi}\int_{-\infty}^{\infty}\hat f(\omega)e^{i\omega t}\,d\omega"))]
    r['steps'] = steps
    try: r['latex'] = _fx(PR(r['result']))
    except Exception as exc:
        log_suppressed(_LOG, "fourier_latex", exc)
    return r


# ---------------------------------------------------------------- تطبيقات لابلاس
def _split_top(s):
    return split_top_level(s, seps=',;', strip=True, drop_empty=True)

def is_ivp(text):
    return bool(re.search(r"y'*\s*\(\s*0\s*\)\s*=", text)) and bool(re.search(r"y'|y''|y'''", text))

def ode_ivp(text):
    """معادلة تفاضلية مع شروط ابتدائية بطريقة لابلاس: y''+3y'+2y=f(t) , y(0)=1 , y'(0)=0"""
    import re as _re
    s_ = sp.Symbol('s', positive=True); tt = sp.Symbol('t', positive=True)
    parts = _split_top(text.replace('٫', '.'))
    ics = {}; eq = None
    for p_ in parts:
        m = _re.fullmatch(r"y('*)\s*\(\s*0\s*\)\s*=\s*(.+)", p_.replace(' ', ''))
        if m: ics[len(m.group(1))] = PR(m.group(2))
        elif '=' in p_ and eq is None: eq = p_
    if eq is None: raise InputError("⚠ ناقص")
    order = max([len(m_) for m_ in _re.findall(r"y('*)(?!\s*\()", eq.replace('y(t)', 'y').replace('y(x)', 'y'))] or [1])
    eq = eq.replace('y(t)', 'y').replace('y(x)', 'y')
    order = max(len(m_) for m_ in _re.findall(r"y('*)", eq))
    PH = [sp.Symbol('omega'), sp.Symbol('rho'), sp.Symbol('phi'), sp.Symbol('theta')]  # y, y', y'', y'''
    def conv(sd):
        for k in (3, 2, 1):
            sd = sd.replace("y" + "'" * k, " %s " % PH[k].name)
        sd = _re.sub(r"(?<![A-Za-z])y(?![A-Za-z])", " omega ", sd)
        return PR(sd.replace('x', 't') if 'x' in sd and 't' not in sd else sd)
    L, R = eq.split('=', 1)
    G = sp.expand(conv(L) - conv(R))
    coef = [G.coeff(PH[k]) for k in range(order + 1)]
    forcing = -sp.expand(G - sum(coef[k] * PH[k] for k in range(order + 1)))
    forcing = forcing.subs(sp.Symbol('t'), tt)
    y0 = [ics.get(k, sp.Integer(0)) for k in range(order)]
    steps = [_st("المعادلة", ('m', _fx(sum(coef[k] * sp.Symbol('y' + "'" * k) for k in range(order + 1))).replace("y'", "y'") + "=" + _fx(forcing))),
             _st("نظرية المشتقة", ('m', r"\mathcal{L}\{y^{(n)}\}=s^{n}Y-s^{n-1}y(0)-\cdots-y^{(n-1)}(0)"))]
    Y = sp.Symbol('Y')
    lhs = 0
    for k in range(order + 1):
        Lk = s_ ** k * Y - sum(s_ ** (k - 1 - j) * y0[j] for j in range(k))
        lhs += coef[k] * Lk
    Fs = lap_core(forcing, tt, s_) if forcing != 0 else sp.Integer(0)
    if Fs is None: raise InputError("⚠ تعذّر الحساب")
    steps.append(_st("تحويل الطرفين", ('m', _fx(sp.collect(sp.expand(lhs), Y)) + "=" + _fx(Fs))))
    Ys = sp.simplify(sp.solve(sp.Eq(lhs, Fs), Y)[0])
    steps.append(_st("نحل جبرياً", ('m', "Y(s)=" + _fx(Ys))))
    try:
        ap = sp.apart(Ys, s_)
        if S(ap) != S(Ys): steps.append(_st("كسور جزئية", ('m', "Y(s)=" + _fx(ap))))
    except Exception: pass
    yt = ilap_core(Ys, s_, tt)
    if yt is None: raise InputError("⚠ تعذّر الحساب")
    yt = sp.simplify(yt)
    steps.append(_st("معكوس لابلاس", ('m', "y(t)=" + _fx(yt))))
    # تحقق عددي: نعوض في المعادلة
    chk = ""
    try:
        yy = yt
        expr = sum(coef[k] * sp.diff(yy, tt, k) for k in range(order + 1)) - forcing
        pts = [0.7, 1.9, 3.1] if not forcing.has(sp.Heaviside) else [4.2, 5.3]
        if all(abs(complex(sp.N(expr.subs(tt, p)))) < 1e-8 for p in pts) and all(abs(complex(sp.N(sp.diff(yy, tt, k).subs(tt, sp.Rational(1, 10**9)) - y0[k]))) < 1e-6 for k in range(order)):
            chk = "✓"
    except Exception: pass
    r = _res("حل بلابلاس", steps, yt, chk)
    r['result'] = 'y(t) = ' + r['result']; r['latex'] = 'y(t)=' + r['latex']
    return r

def initial_final(F, s_):
    """نظريتا القيمة الابتدائية والنهائية كخطوات رياضية"""
    out = []
    try:
        fi = sp.limit(s_ * F, s_, sp.oo)
        out.append(_st("القيمة الابتدائية", ('m', r"f(0^{+})=\lim_{s\to\infty}sF(s)=" + _fx(fi))))
    except Exception: pass
    try:
        den = sp.denom(sp.together(F))
        rts = sp.roots(sp.Poly(den, s_)) if den.is_polynomial(s_) else None
        stable = rts is not None and all((sp.re(r_) < 0) or (r_ == 0 and m_ == 1) for r_, m_ in rts.items())
        if stable:
            ff = sp.limit(s_ * F, s_, 0)
            out.append(_st("القيمة النهائية", ('m', r"f(\infty)=\lim_{s\to 0}sF(s)=" + _fx(ff))))
    except Exception: pass
    return out

def periodic_laplace(text):
    """f(t) ; T  : دالة دورية بدور T على الفترة [0,T)"""
    s_ = sp.Symbol('s', positive=True); tt = sp.Symbol('t', positive=True)
    p_ = _split_top(text)
    if len(p_) != 2: raise InputError("⚠ ناقص")
    f = PR(p_[0]).subs(sp.Symbol('t'), tt); T = PR(p_[1])
    I = sp.integrate(sp.exp(-s_ * tt) * f, (tt, 0, T))
    F = sp.simplify(I / (1 - sp.exp(-s_ * T)))
    steps = [_st("الدالة الدورية", ('m', r"\mathcal{L}\{f\}=\frac{1}{1-e^{-sT}}\int_{0}^{T}e^{-st}f(t)\,dt")),
             _st("التعويض", ('m', r"\frac{1}{1-e^{-s" + _fx(T) + r"}}\int_{0}^{" + _fx(T) + r"}e^{-st}(" + _fx(f) + r")\,dt")),
             _st("الناتج", ('m', "F(s)=" + _fx(F)))]
    return _res("لابلاس لدالة دورية", steps, F)

def convolution(text):
    s_ = sp.Symbol('s', positive=True); tt = sp.Symbol('t', positive=True)
    p_ = _split_top(text)
    if len(p_) != 2: raise InputError("⚠ ناقص")
    f = PR(p_[0]).subs(sp.Symbol('t'), tt); g = PR(p_[1]).subs(sp.Symbol('t'), tt)
    Ff, Gg = lap_core(f, tt, s_), lap_core(g, tt, s_)
    if Ff is None or Gg is None: raise InputError("⚠ تعذّر الحساب")
    h = ilap_core(sp.simplify(Ff * Gg), s_, tt)
    if h is None: raise InputError("⚠ تعذّر الحساب")
    h = sp.simplify(h)
    steps = [_st("نظرية الالتفاف", ('m', r"\mathcal{L}\{f*g\}=F(s)\,G(s)")),
             _st("التحويلان", ('m', "F=" + _fx(Ff) + r",\;G=" + _fx(Gg))),
             _st("الضرب", ('m', "F\\,G=" + _fx(sp.simplify(Ff * Gg)))),
             _st("المعكوس", ('m', "(f*g)(t)=" + _fx(h)))]
    return _res("الالتفاف", steps, h)
