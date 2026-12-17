# -*- coding: utf-8 -*-
"""Bode / Nyquist / phase portrait. Pure Python (no numpy)."""
import math, re, cmath
import sympy as sp
import engine as E
from engine import P, InputError
from runtime_utils import get_logger, log_suppressed

_LOG = get_logger("ctrl")

s_ = sp.Symbol('s')
_RE = re.compile(r"(?is)^\s*(bode|nyquist|بود|نايكويست|نيكويست|نايكوست|phase\s*portrait|phase\s*plane|phase|مستوى\s*الطور|مستوي\s*الطور|بورتريه\s*الطور)\b\s*[:]?\s*(.+?)\s*$")


def ctrl_parse(raw):
    m = _RE.match(raw or '')
    if not m: return None
    k = m.group(1).lower().replace(' ', '')
    body = m.group(2)
    if k in ('bode', 'بود'): return ('bode', body)
    if k in ('nyquist', 'نايكويست', 'نيكويست', 'نايكوست'): return ('nyquist', body)
    return ('phase', body)


def _tf(text):
    t0 = re.sub(r"(?i)^\s*[A-Za-z]\s*\(\s*s\s*\)\s*=\s*", "", text.strip())
    try:
        e = P(t0)
    except InputError:
        raise
    except Exception:
        raise InputError("اكتب دالة تحويل بالمتغير s")
    if e.free_symbols - {s_}:
        raise InputError("اكتب دالة تحويل بالمتغير s بس")
    if s_ not in e.free_symbols:
        raise InputError("اكتب دالة تحويل فيها s")
    e = sp.together(e)
    n, d = sp.fraction(e)
    try:
        pn, pd = sp.Poly(n, s_), sp.Poly(d, s_)
    except Exception:
        raise InputError("اكتب دالة كسرية في s")
    if pd.degree() < pn.degree():
        raise InputError("درجة المقام لازم تكون أكبر من أو تساوي البسط")
    if pd.degree() > 10:
        raise InputError("الدرجة كبيرة (لحد 10)")
    return e, pn, pd


def _ev(co, w):
    z = complex(0, w)
    r = 0j
    for c in co:
        r = r * z + c
    return r


def _roots(p):
    if p.degree() < 1: return []
    try:
        rr = sp.roots(p)
        if sum(rr.values()) == p.degree():
            return [complex(sp.N(r_, 15)) for r_, m_ in rr.items() for _ in range(m_)]
    except Exception as exc:
        log_suppressed(_LOG, "_roots.symbolic", exc)
    for n_, ms in ((15, 200), (12, 2000), (8, 5000)):
        try:
            return [complex(r) for r in p.nroots(n=n_, maxsteps=ms)]
        except Exception:
            continue
    raise InputError("الدرجة كبيرة (لحد 10)")


def _clean(v):
    v = complex(v)
    re_, im = v.real, v.imag
    if abs(re_) < 1e-9: re_ = 0.0
    if abs(im) < 1e-9: im = 0.0
    return complex(re_, im)


def _fmt(v):
    v = _clean(v)
    f = lambda a: ('%.4g' % a)
    if v.imag == 0: return f(v.real)
    if v.real == 0: return f(v.imag) + 'i'
    return f(v.real) + (' + ' if v.imag > 0 else ' - ') + f(abs(v.imag)) + 'i'


def _tex_list(rs):
    if not rs: return '\\emptyset'
    return ',\\; '.join(_fmt(r).replace(' + ', '+').replace(' - ', '-') for r in rs)


def _wrange(zs, ps):
    mags = [abs(r) for r in zs + ps if abs(r) > 1e-9]
    if not mags: return 0.01, 100.0
    lo = 10 ** (math.floor(math.log10(min(mags))) - 1)
    hi = 10 ** (math.ceil(math.log10(max(mags))) + 1)
    return lo, hi


def _freqs(lo, hi, n=401):
    a, b = math.log10(lo), math.log10(hi)
    return [10 ** (a + (b - a) * i / (n - 1)) for i in range(n)]


def _phase_series(lead, zs, ps, ws):
    out = []
    prev = None
    base = 0.0 if lead.real > 0 else math.pi
    for w in ws:
        v = base
        for z in zs: v += math.atan2(w - z.imag, -z.real)
        for p in ps: v -= math.atan2(w - p.imag, -p.real)
        if prev is not None:
            while v - prev > math.pi: v -= 2 * math.pi
            while v - prev < -math.pi: v += 2 * math.pi
        prev = v
        out.append(v)
    return out


def _setup(text):
    e, pn, pd = _tf(text)
    cn = [float(c) for c in pn.all_coeffs()]
    cd = [float(c) for c in pd.all_coeffs()]
    zs, ps = _roots(pn), _roots(pd)
    lead = cn[0] / cd[0]
    return e, cn, cd, zs, ps, lead


def _stable(ps):
    return all(p.real < -1e-9 for p in ps)


def _stab_title(ps):
    if _stable(ps): return "النظام مستقر"
    if all(p.real < 1e-9 for p in ps): return "النظام على حافة الاستقرار"
    return "النظام مش مستقر"


def _margins(ws, mag, ph):
    """gain crossover (|H|=1) -> phase margin; phase = -180 -> gain margin"""
    pm = gm = None
    wg = wp = None
    for i in range(1, len(ws)):
        if mag[i - 1] is None or mag[i] is None: continue
        if pm is None and (mag[i - 1] > 0) != (mag[i] > 0):
            a, b = ws[i - 1], ws[i]
            f = mag[i - 1] / (mag[i - 1] - mag[i])
            wg = 10 ** (math.log10(a) + f * (math.log10(b) - math.log10(a)))
            phi = math.degrees(ph[i - 1] + f * (ph[i] - ph[i - 1]))
            pm = 180 + phi
        d0 = math.degrees(ph[i - 1]) + 180
        d1 = math.degrees(ph[i]) + 180
        if gm is None and (d0 > 0) != (d1 > 0) and mag[i] is not None:
            f = d0 / (d0 - d1)
            wp = 10 ** (math.log10(ws[i - 1]) + f * (math.log10(ws[i]) - math.log10(ws[i - 1])))
            gm = -(mag[i - 1] + f * (mag[i] - mag[i - 1]))
    return pm, wg, gm, wp


def bode(text):
    e, cn, cd, zs, ps, lead = _setup(text)
    lo, hi = _wrange(zs, ps)
    ws = _freqs(lo, hi)
    mag, ph0 = [], []
    for w in ws:
        v = abs(_ev(cn, w) / _ev(cd, w)) if abs(_ev(cd, w)) > 0 else None
        mag.append(20 * math.log10(v) if v and v > 0 else None)
    ph = _phase_series(complex(lead), zs, ps, ws)
    lw = [math.log10(w) for w in ws]
    c1 = [dict(label="|H| dB  (x = log10 ω)", points=[[lw[i], mag[i]] for i in range(len(ws))])]
    c2 = [dict(label="∠H °  (x = log10 ω)", points=[[lw[i], math.degrees(ph[i])] for i in range(len(ws))])]
    pm, wg, gm, wp = _margins(ws, mag, ph)
    secs = [dict(title="الأقطاب", latex=_tex_list(ps)), dict(title="الأصفار", latex=_tex_list(zs))]
    if pm is not None:
        secs.append(dict(title="هامش الطور", latex='%.4g^{\\circ}\\;(\\omega=%.4g)' % (pm, wg)))
    if gm is not None:
        secs.append(dict(title="هامش الكسب", latex='%.4g\\ \\mathrm{dB}\\;(\\omega=%.4g)' % (gm, wp)))
    secs.append(dict(title=_stab_title(ps), latex='H(s)=' + sp.latex(e)))
    return dict(ok=True, title="مخطط بود", steps=[], result="", panels=[dict(curves=c1), dict(curves=c2)], sections=secs, check="")


def nyquist(text):
    e, cn, cd, zs, ps, lead = _setup(text)
    lo, hi = _wrange(zs, ps)
    ws = _freqs(lo / 10, hi * 10, 801)
    up, dn = [], []
    for w in ws:
        d = _ev(cd, w)
        if abs(d) < 1e-12:
            up.append([None, None]); dn.append([None, None]); continue
        h = _ev(cn, w) / d
        if abs(h) > 50:
            up.append([None, None]); dn.append([None, None]); continue
        up.append([h.real, h.imag]); dn.append([h.real, -h.imag])
    cross = [dict(label="−1", points=[[-1.15, 0.0], [-0.85, 0.0], [None, None], [-1.0, -0.15], [-1.0, 0.15]], xy=True)]
    cur = [dict(label="ω > 0", points=up, xy=True), dict(label="ω < 0", points=dn, xy=True, dash=True)] + cross
    cl = sp.Poly(sp.expand(sp.fraction(e)[1] + sp.fraction(e)[0]), s_)
    cps = _roots(cl)
    secs = [dict(title="الأقطاب", latex=_tex_list(ps)),
            dict(title="أقطاب الحلقة المغلقة", latex=_tex_list(cps)),
            dict(title="الحلقة المغلقة مستقرة" if _stable(cps) else "الحلقة المغلقة مش مستقرة", latex='1+H(s)=0')]
    return dict(ok=True, title="مخطط نايكويست", steps=[], result="", curves=cur, equal=True, sections=secs, check="")


# ---------------------------------------------------------------- phase portrait
def _split_sys(text):
    parts, d, cur = [], 0, ''
    for ch in text.replace('\n', ';'):
        if ch in '([': d += 1
        if ch in ')]': d -= 1
        if ch in ';,' and d == 0:
            parts.append(cur); cur = ''
        else:
            cur += ch
    parts.append(cur)
    return [p.strip() for p in parts if p.strip()]


def phase_parse(text):
    fx = fy = None
    for p in _split_sys(text):
        m = re.match(r"(?is)^(?:d\s*([xy])\s*/\s*dt|([xy])\s*['′’]|([xy])\s*\.)\s*=\s*(.+)$", p)
        if not m: raise InputError("اكتب المعادلتين: x' = ... ; y' = ...")
        v = m.group(1) or m.group(2) or m.group(3)
        ex = P(m.group(4))
        if ex.free_symbols - {E.x, E.y}: raise InputError("المتغيرات x و y بس")
        if v == 'x': fx = ex
        else: fy = ex
    if fx is None or fy is None: raise InputError("اكتب المعادلتين: x' = ... ; y' = ...")
    return fx, fy


def _classify(J):
    ev = [complex(v) for v in J.eigenvals(multiple=True)] if True else []
    tr = float(J.trace()); det = float(J.det())
    if abs(det) < 1e-9: return "degenerate"
    if det < 0: return "saddle"
    disc = tr * tr - 4 * det
    if abs(tr) < 1e-9: return "center"
    if disc < 0: return "stable spiral" if tr < 0 else "unstable spiral"
    return "stable node" if tr < 0 else "unstable node"


_TYPES = {"saddle": "سرج", "center": "مركز", "stable spiral": "حلزوني مستقر", "unstable spiral": "حلزوني غير مستقر",
          "stable node": "عقدة مستقرة", "unstable node": "عقدة غير مستقرة", "degenerate": "منعدم"}


def phase(text):
    fx, fy = phase_parse(text)
    f = sp.lambdify((E.x, E.y), fx, 'math')
    g = sp.lambdify((E.x, E.y), fy, 'math')
    eqs = []
    try:
        sols = sp.solve([fx, fy], [E.x, E.y], dict=True)
        for sl in sols:
            if E.x in sl and E.y in sl and sl[E.x].is_real and sl[E.y].is_real:
                eqs.append((sl[E.x], sl[E.y]))
    except Exception as exc:
        log_suppressed(_LOG, "phase.equilibria", exc)
    eqs = eqs[:6]
    R = 3.0
    for a, b in eqs:
        R = max(R, abs(float(a)) + 2, abs(float(b)) + 2)
    R = min(R, 50.0)
    cx = cy = 0.0
    if eqs:
        cx = sum(float(a) for a, _ in eqs) / len(eqs); cy = sum(float(b) for _, b in eqs) / len(eqs)

    def vel(px, py):
        try:
            return float(f(px, py)), float(g(px, py))
        except Exception:
            return None

    def rk(px, py, h, sgn):
        k1 = vel(px, py)
        if not k1: return None
        def nz(k):
            n = math.hypot(*k)
            return None if n < 1e-12 else (sgn * k[0] / n, sgn * k[1] / n)
        a = nz(k1)
        if not a: return None
        h = min(h, 0.04 * math.hypot(*k1) * 1.0)
        if h < R * 1e-4: return None
        k2 = vel(px + h / 2 * a[0], py + h / 2 * a[1]); k2 = k2 and nz(k2)
        if not k2: return None
        k3 = vel(px + h / 2 * k2[0], py + h / 2 * k2[1]); k3 = k3 and nz(k3)
        if not k3: return None
        k4 = vel(px + h * k3[0], py + h * k3[1]); k4 = k4 and nz(k4)
        if not k4: return None
        return (px + h / 6 * (a[0] + 2 * k2[0] + 2 * k3[0] + k4[0]), py + h / 6 * (a[1] + 2 * k2[1] + 2 * k3[1] + k4[1]))

    def traj(px, py, sgn):
        out = []
        h = R / 40
        for _ in range(200):
            q = rk(px, py, h, sgn)
            if not q: break
            px, py = q
            if abs(px - cx) > 1.3 * R or abs(py - cy) > 1.3 * R or not (math.isfinite(px) and math.isfinite(py)): break
            out.append([px, py])
        return out

    curves = []
    n = 5
    for i in range(n):
        for j in range(n):
            sx = cx - R + 2 * R * (i + 0.5) / n
            sy = cy - R + 2 * R * (j + 0.5) / n
            bk = traj(sx, sy, -1)
            fw = traj(sx, sy, 1)
            pts = list(reversed(bk)) + [[sx, sy]] + fw
            if len(pts) < 4: continue
            m = len(pts) // 2
            p0, p1 = pts[max(m - 1, 0)], pts[min(m + 1, len(pts) - 1)]
            dx, dy = p1[0] - p0[0], p1[1] - p0[1]
            nn = math.hypot(dx, dy)
            if nn > 0:
                dx, dy = dx / nn, dy / nn
                L = R * 0.07
                tip = pts[m]
                pts += [[None, None],
                        [tip[0] - L * (dx * 0.8 - dy * 0.5), tip[1] - L * (dy * 0.8 + dx * 0.5)], tip,
                        [tip[0] - L * (dx * 0.8 + dy * 0.5), tip[1] - L * (dy * 0.8 - dx * 0.5)]]
            curves.append(dict(label="", points=pts, xy=True))
    secs = []
    if eqs:
        jac = sp.Matrix([fx, fy]).jacobian([E.x, E.y])
        for a, b in eqs:
            J = jac.subs({E.x: a, E.y: b})
            try:
                ty = _TYPES[_classify(J)]
            except Exception:
                ty = "؟"
            secs.append(dict(title=ty, latex='(%s,\\ %s)' % (sp.latex(sp.nsimplify(a)), sp.latex(sp.nsimplify(b)))))
        mk = []
        for a, b in eqs:
            a, b = float(a), float(b); L = R * 0.06
            mk += [[a - L, b], [a + L, b], [None, None], [a, b - L], [a, b + L], [None, None]]
        curves.append(dict(label="•", points=mk, xy=True))
    else:
        secs.append(dict(title="مفيش نقاط اتزان", latex='\\emptyset'))
    secs.insert(0, dict(title="المعادلتان", latex="\\dot x=%s,\\quad \\dot y=%s" % (sp.latex(fx), sp.latex(fy))))
    return dict(ok=True, title="مستوى الطور", steps=[], result="", curves=curves, equal=True, sections=secs, check="")


def run(kind, text):
    return {'bode': bode, 'nyquist': nyquist, 'phase': phase}[kind](text)
