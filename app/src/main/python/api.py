# -*- coding: utf-8 -*-
"""نقطة الدخول الوحيدة من التطبيق: api.run(kind, a, b, c, d) -> JSON."""
import json, math, re, sys, threading, time
import sympy as sp
import engine as E
from engine import x, y, z, t, P, PR, S, InputError, SESSION, DEFS
from runtime_utils import (
    BoundedWorkerPool,
    _powfn,
    fixtex,
    get_logger,
    inject_async_exc,
    log_suppressed,
    split_top_level,
    token_matches,
)

_LOG = get_logger("api")
_STRICT_PEDAGOGY = False

def _odes():
    import odes
    return odes

def _adv():
    import adv
    return adv

def _ctrl():
    import ctrl
    return ctrl

def _trans():
    import trans
    return trans

def _units():
    import units
    return units

def _pedagogy():
    import pedagogy
    return pedagogy

_CTRL_HINT_RE = re.compile(
    r"(?is)^\s*(?:bode|nyquist|بود|نايكويست|نيكويست|نايكوست|phase\s*portrait|phase\s*plane|phase|مستوى\s*الطور|مستوي\s*الطور|بورتريه\s*الطور)\b"
)
_NUMFACTS_HINT_RE = re.compile(
    r"(?is)^\s*(?:prime|factori[sz]|factor|تحليل|حلل|عوامل|divisors?|factors\s+of|قواسم|القواسم|is\s+\d|isprime|primality|هل\s+\d|\d+\s+(?:is\s+)?(?:prime|اولي|أولي))"
)
_ODE_DRE = r'(?:(?<![A-Za-z])|(?<=[xyzt]))d([xyzt])(?![A-Za-z0-9(])'
_UNIT_HINT_RE = re.compile(r'\d\s*[A-Za-zΩµ]')

def _is_ivp(text):
    return bool(re.search(r"y'*\s*\(\s*0\s*\)\s*=", text)) and bool(re.search(r"y'|y''|y'''", text))

_CACHE = {}
_FAILCACHE = {}   # نفس مدخل فشل: نرجّع نفس الرسالة فوراً بدل ما نعيد نفس المحاولة
_LOCK = threading.Lock()

# ------------------------------------------------------------ تسميات القواعد (عربي / إنجليزي)
RULES = [
    ('نظرية ذات الحدين', 'نظرية ذات الحدين', 'Binomial theorem'), ('العامل المشترك الأكبر', 'إخراج العامل المشترك', 'Common factor'), ('نبحث عن عددين', 'تحليل ثلاثية الحدود', 'Factor trinomial'),
    ('اختبار الحد النوني', 'اختبار الحد النوني', 'nth-term test'), ('متسلسلة p', 'متسلسلة p', 'p-series'), ('متسلسلة هندسية', 'متسلسلة هندسية', 'Geometric series'), ('الحد ', 'حد من متسلسلة تايلور', 'Taylor term'),
    ('cᵢⱼ', 'ضرب صف في عمود', 'Row times column'), ('بالتعويض:', 'التعويض', 'Substitute'), ('نبسّط', 'تبسيط', 'Simplify'), ('نفك الأقواس', 'فك الأقواس', 'Expand'),
    ('نهاية أساسية', 'نهاية أساسية معروفة', 'Standard limit'), ('المرافق', 'الضرب في المرافق', 'Conjugate'), ('فرق مربعين', 'فرق مربعين', 'Difference of squares'),
    ('بعد الاختصار', 'الاختصار', 'Simplify'), ('قسمة البسط', 'القسمة على أعلى قوة', 'Divide by highest power'), ('الدرجتان', 'مقارنة الدرجات', 'Compare degrees'),
    ('درجة البسط', 'مقارنة الدرجات', 'Compare degrees'), ('نشتق:', 'اشتقاق البسط والمقام (لوبيتال)', "L'Hôpital: differentiate"), ('لسه الشكل', 'لوبيتال مرة تانية', "L'Hôpital again"),
    ('غير معيّن', 'شكل غير معيّن', 'Indeterminate form'), ('إذن:', 'النتيجة', 'Result'), ('تحقق:', 'التحقق بالتعويض', 'Check by substitution'),
    ('النظرية الأساسية', 'النظرية الأساسية للتكامل', 'Fundamental theorem'), ('عند الحد الأعلى', 'التعويض بالحدود', 'Evaluate at bounds'),
    ('قيمة مطلقة', 'القيمة المطلقة', 'Absolute value'), ('معادلة مثلثية', 'معادلة مثلثية', 'Trig equation'), ('معادلة أسية', 'معادلة أسية/لوغاريتمية', 'Exp/log equation'),
    ('نحسبها مباشرة', 'حساب مباشر', 'Direct'), ('النتيجة =', 'النتيجة', 'Result'),
    ('مشتقة الثابت', 'قاعدة الثابت', 'Constant rule'), ('قاعدة المجموع', 'قاعدة المجموع', 'Sum rule'),
    ('يطلع بره', 'إخراج الثابت', 'Constant multiple rule'), ('قاعدة الضرب', 'قاعدة الضرب', 'Product rule'),
    ('قاعدة القسمة', 'قاعدة القسمة', 'Quotient rule'), ('قاعدة القوة', 'قاعدة القوة', 'Power rule'),
    ('قاعدة السلسلة', 'قاعدة السلسلة', 'Chain rule'), ('(e^u)', 'مشتقة الأسية', 'Exponential rule'),
    ('(a^u)', 'مشتقة الأسية', 'Exponential rule'), ('(ln u)', 'مشتقة اللوغاريتم', 'Logarithm rule'),
    ('(sin u)', 'مشتقة مثلثية', 'Trig derivative'), ('(cos u)', 'مشتقة مثلثية', 'Trig derivative'),
    ('(tan u)', 'مشتقة مثلثية', 'Trig derivative'), ('arc', 'مشتقة معكوس مثلثية', 'Inverse trig derivative'),
    ('بالتعويض: u', 'التعويض', 'u-substitution'), ('بالتجزيء', 'التكامل بالأجزاء', 'Integration by parts'),
    ('لوبيتال', 'قاعدة لوبيتال', "L'Hôpital's rule"), ('نحذف العامل', 'حذف العامل المشترك', 'Cancel common factor'),
    ('نعوض مباشرة', 'التعويض المباشر', 'Direct substitution'), ('نحلل البسط', 'التحليل لعوامل', 'Factoring'),
    ('المعادلة المميزة', 'المعادلة المميزة', 'Characteristic equation'), ('معامل التكامل', 'معامل التكامل', 'Integrating factor'),
    ('الشروط الابتدائية', 'الشروط الابتدائية', 'Initial conditions'), ('اختبار النسبة', 'اختبار النسبة', 'Ratio test'),
    ('منفصلة المتغيرات', 'فصل المتغيرات', 'Separation of variables'), ('المميّز', 'المميّز', 'Discriminant'),
    ('القانون العام', 'القانون العام', 'Quadratic formula'), ('الاختزال', 'اختزال جاوس', 'Gaussian elimination'),
    ('det', 'المحدد', 'Determinant'), ('المعادلة المميزة det', 'المعادلة المميزة', 'Characteristic polynomial'),
    ('Jacobian', 'معامل التحويل', 'Jacobian'), ('نكامل بالنسبة', 'تكامل متكرر', 'Iterated integral'),
    ('تقاطع', 'نقط التقاطع', 'Intersection points'), ('فحص الأبعاد', 'فحص الأبعاد', 'Dimension check'),
    ('نحوّل كل وحدة', 'تحويل الوحدات', 'Unit conversion'), ('ننقل كل الحدود', 'نقل الحدود', 'Move terms'),
    ('التكامل العددي', 'التكامل العددي', 'Numerical integration'), ('جدول القيم', 'جدول القيم', 'Table of values'),
    ('قاعدة شبه المنحرف', 'قاعدة شبه المنحرف', 'Trapezoid rule'), ('قاعدة سمبسون', 'قاعدة سمبسون', "Simpson's rule"),
    ('القيمة المضبوطة', 'القيمة المضبوطة', 'Exact value'),
    ('نحدد', 'خطوة', 'Step'), ('قاعدة أساسية', 'قاعدة أساسية', 'Basic rule'), ('نقسم التكامل', 'خطية التكامل', 'Linearity'),
]


WHY = {
    'Power rule': ('لأن مشتقة $x^{n}$ هي $n x^{n-1}$: ننزّل الأس كمعامل وننقص الأس واحد.', 'The derivative of $x^{n}$ is $n x^{n-1}$: bring the exponent down and lower it by one.'),
    'Product rule': ('لما يكون حاصل ضرب دالتين، مش بنشتق كل واحدة لوحدها: $(fg)\' = f\'g + fg\'$.', 'For a product of two functions: $(fg)\' = f\'g + fg\'$. Each factor is differentiated in turn.'),
    'Quotient rule': ('لما يكون قسمة دالتين: $\\left(\\frac{f}{g}\\right)\' = \\frac{f\'g - fg\'}{g^{2}}$.', 'For a quotient: $\\left(\\frac{f}{g}\\right)\' = \\frac{f\'g - fg\'}{g^{2}}$.'),
    'Chain rule': ('دالة جوه دالة: نشتق الخارجية ثم نضرب في مشتقة الداخلية.', 'A function inside a function: differentiate the outer one, then multiply by the derivative of the inner one.'),
    'Sum rule': ('مشتقة المجموع = مجموع المشتقات، فنشتق كل حد لوحده.', 'The derivative of a sum is the sum of derivatives, so each term is done on its own.'),
    'Constant multiple rule': ('الثابت المضروب بيطلع بره الاشتقاق أو التكامل ومبيتغيرش.', 'A constant factor can be pulled out of a derivative or an integral.'),
    'Constant rule': ('مشتقة الثابت صفر لأنه مبيتغيرش.', 'The derivative of a constant is zero because it does not change.'),
    'Linearity': ('تكامل المجموع = مجموع التكاملات، فنقسم ونكامل كل حد.', 'The integral of a sum is the sum of integrals, so split it and integrate each term.'),
    'u-substitution': ('نسمي الجزء الداخلي $u$ عشان التكامل يرجع لشكل معروف.', 'Name the inner part $u$ so the integral becomes a known form.'),
    'Integration by parts': ('لما يكون حاصل ضرب: $\\int u\\,dv = uv - \\int v\\,du$، ونختار $u$ اللي بتبسط لما نشتقها.', 'For a product: $\\int u\\,dv = uv - \\int v\\,du$. Pick $u$ so it gets simpler when differentiated.'),
    "L'Hôpital's rule": ('الشكل $0/0$ أو $\\infty/\\infty$: النهاية = نهاية (مشتقة البسط ÷ مشتقة المقام).', 'For the forms $0/0$ or $\\infty/\\infty$ the limit equals the limit of (derivative of top / derivative of bottom).'),
    "L'Hôpital: differentiate": ('الشكل $0/0$ أو $\\infty/\\infty$: نشتق البسط والمقام كل واحد لوحده.', 'Form $0/0$ or $\\infty/\\infty$: differentiate top and bottom separately.'),
    'Indeterminate form': ('$0/0$ أو $\\infty/\\infty$ مش قيمة، فلازم نغيّر الشكل أو نستخدم لوبيتال.', '$0/0$ or $\\infty/\\infty$ is not a value, so the form must be changed or L\'Hôpital used.'),
    'Direct substitution': ('لو التعويض مبيعملش شكل غير معيّن فالنهاية = قيمة الدالة.', 'If substituting gives no indeterminate form, the limit is the function value.'),
    'Factoring': ('التحليل بيظهر عامل مشترك نقدر نختصره.', 'Factoring exposes a common factor that can be cancelled.'),
    'Cancel common factor': ('العامل اللي بيصفّر البسط والمقام بيتحذف عشان يتشال الشكل غير المعيّن.', 'The factor that zeroes both top and bottom is cancelled to remove the indeterminate form.'),
    'Conjugate': ('الضرب في المرافق بيشيل الجذر باستخدام فرق مربعين.', 'Multiplying by the conjugate removes the root using a difference of squares.'),
    'Difference of squares': ('$a^{2} - b^{2} = (a-b)(a+b)$ بتسهّل التحليل.', '$a^{2} - b^{2} = (a-b)(a+b)$ makes factoring easy.'),
    'Divide by highest power': ('نقسم على أعلى قوة عشان الحدود الصغيرة تروح للصفر عند $\\infty$.', 'Divide by the highest power so the small terms go to zero at infinity.'),
    'Compare degrees': ('نهاية الكسر عند $\\infty$ بتتحدد بمقارنة درجة البسط والمقام.', 'The limit of a fraction at infinity depends on the degrees of top and bottom.'),
    'Standard limit': ('نهاية معروفة (زي $\\frac{\\sin x}{x} = 1$) نستخدمها جاهزة.', 'A known standard limit (like $\\frac{\\sin x}{x} = 1$) is used as is.'),
    'Move terms': ('ننقل كل الحدود لطرف واحد عشان المعادلة تبقى $=0$.', 'Move all terms to one side so the equation is $=0$.'),
    'Quadratic formula': ('القانون العام بيجيب جذور أي معادلة تربيعية.', 'The quadratic formula gives the roots of any quadratic.'),
    'Discriminant': ('المميّز $b^{2}-4ac$ بيحدد عدد ونوع الجذور.', 'The discriminant $b^{2}-4ac$ tells the number and type of roots.'),
    'Separation of variables': ('نفصل المتغيرات: كل $x$ مع $dx$ وكل $y$ مع $dy$ ثم نكامل الطرفين.', 'Separate variables: all $x$ with $dx$ and all $y$ with $dy$, then integrate both sides.'),
    'Integrating factor': ('نضرب في معامل تكامل عشان الطرف الأيسر يبقى مشتقة حاصل ضرب.', 'Multiply by an integrating factor so the left side becomes a product derivative.'),
    'Characteristic equation': ('نجرب $y = e^{rx}$ فتطلع معادلة جبرية في $r$.', 'Try $y = e^{rx}$; this gives an algebraic equation in $r$.'),
    'Initial conditions': ('الشروط الابتدائية بتحدد قيم الثوابت الاختيارية.', 'Initial conditions fix the arbitrary constants.'),
    'Ratio test': ('نسبة الحد التالي للحالي: لو أصغر من $1$ المتسلسلة بتتقارب.', 'Ratio of next term to current: below $1$ means the series converges.'),
    'Check by substitution': ('نعوّض الناتج في الأصل عشان نتأكد إنه صح.', 'Substitute the result back to confirm it is right.'),
    'Fundamental theorem': ('التكامل المحدد = قيمة المشتقة العكسية عند الحد الأعلى - عند الحد الأدنى.', 'A definite integral = antiderivative at the upper bound minus at the lower bound.'),
    'Evaluate at bounds': ('نعوّض بالحدين ونطرح عشان نحصل على القيمة.', 'Substitute both bounds and subtract to get the value.'),
    'Exponential rule': ('مشتقة $e^{u}$ هي $e^{u}u\'$.', 'The derivative of $e^{u}$ is $e^{u}u\'$.'),
    'Logarithm rule': ('مشتقة $\\ln u$ هي $\\frac{u\'}{u}$.', 'The derivative of $\\ln u$ is $\\frac{u\'}{u}$.'),
    'Trig derivative': ('مشتقة الدالة المثلثية معروفة، ونضرب في مشتقة الزاوية.', 'The trig derivative is known; multiply by the derivative of the angle.'),
    'Inverse trig derivative': ('مشتقة معكوس المثلثية معروفة، ونضرب في مشتقة الداخل.', 'The inverse-trig derivative is known; multiply by the derivative of the inside.'),
    'Basic rule': ('قاعدة تكامل أساسية معروفة نستخدمها مباشرة.', 'A basic integration rule used directly.'),
}

def _lx(s):
    try: return fixtex(sp.latex(PR(s)))
    except Exception: return None

def _lxe(e):
    try: return fixtex(sp.latex(e))
    except Exception: return None

_DEFER_MATH_HINT_RE = re.compile(r'[=∫→≈^√′∑±ΔA-Za-z0-9]')


def _should_defer_segs(step_text, en):
    """Return True when pedagogy._upgrade_segs() will overwrite seg_step() output."""
    s_strip = str(step_text).strip()
    if not s_strip or not _DEFER_MATH_HINT_RE.search(s_strip):
        return False
    return (
        s_strip.startswith('مشتقة ')
        or s_strip.startswith('إذن:')
        or en in ('Quadratic formula', 'Discriminant')
        or 'القانون العام' in s_strip
        or s_strip.startswith('المميّز ')
    )


class FinalizeContext:
    """Strictly per-request cache of parsed SymPy expressions and LaTeX renderings."""

    def __init__(self, a='', b='', c='', d='', sympy_ctx=None, seg_step_fn=None):
        self.a = str(a or '').strip()
        self.b = str(b or '').strip()
        self.c = str(c or '').strip()
        self.d = str(d or '').strip()
        self.sympy_ctx = sympy_ctx if isinstance(sympy_ctx, dict) else None
        self.seg_step_fn = seg_step_fn
        self._p_cache = {}
        self._pr_cache = {}
        self._tex_cache = {}
        self.default_var = None
        if self.sympy_ctx is not None:
            f_obj = self.sympy_ctx.get('f')
            if f_obj is not None and self.a:
                self._p_cache[self.a] = (True, f_obj)
                norm_a = E.norm(self.a).strip()
                if norm_a and norm_a != self.a:
                    self._p_cache[norm_a] = (True, f_obj)

    def parse_p(self, s):
        key = str(s or '').strip()
        entry = self._p_cache.get(key)
        if entry is not None:
            ok, val = entry
            if ok:
                return val
            raise val
        try:
            obj = E.P(key)
        except Exception as exc:
            self._p_cache[key] = (False, exc)
            raise
        self._p_cache[key] = (True, obj)
        return obj

    def parse_pr(self, s):
        key = str(s or '').strip()
        entry = self._pr_cache.get(key)
        if entry is not None:
            ok, val = entry
            if ok:
                return val
            raise val
        try:
            obj = E.PR(key)
        except Exception as exc:
            self._pr_cache[key] = (False, exc)
            raise
        self._pr_cache[key] = (True, obj)
        return obj

    def set_pr(self, s, obj, tex=None):
        key = str(s or '').strip()
        if key:
            self._pr_cache[key] = (True, obj)
        if tex is not None and obj is not None:
            self._tex_cache[id(obj)] = (obj, tex)

    def has_pr(self, s):
        key = str(s or '').strip()
        entry = self._pr_cache.get(key)
        return bool(entry is not None and entry[0])

    def latex_of(self, expr):
        if expr is None:
            return ''
        eid = id(expr)
        cached = self._tex_cache.get(eid)
        if cached is not None and cached[0] is expr:
            return cached[1]
        tex = fixtex(sp.latex(expr))
        self._tex_cache[eid] = (expr, tex)
        return tex

    def expr_tex(self, raw_expr):
        s = str(raw_expr or '').strip()
        if not s:
            return ''
        try:
            return self.latex_of(self.parse_p(s))
        except Exception:
            try:
                return self.latex_of(self.parse_pr(s))
            except Exception:
                return None

    def step_meta_for(self, tx):
        if self.sympy_ctx is None:
            return None
        smeta = self.sympy_ctx.get('step_meta')
        if isinstance(smeta, dict):
            return smeta.get(tx)
        return None


def add_how(steps, ctx=None):
    """micro-steps: كل خطوة كبيرة (تجزيء، تعويض، حدود، تحقق) ليها قايمة how بخطوات صغيرة"""
    Fprev = None
    sctx = ctx.sympy_ctx if ctx is not None else None
    _lxe_fn = (lambda e: ctx.latex_of(e)) if ctx is not None else _lxe
    _p_fn = ctx.parse_p if ctx is not None else E.P
    for s in steps:
        tx = str(s.get('t', '')).strip()
        try:
            m = re.match(r'^الدالة الأصلية:\s*(.+?)\s*\+\s*C\s*$', tx)
            if m:
                Fprev = m.group(1); continue
            how = None
            meta = ctx.step_meta_for(tx) if ctx is not None else None
            m = re.search(r'u = (.+?) (?:\(نشتقها\) و|،) ?dv = (.+?) d([a-z])', tx)
            if m and ('تجزيء' in tx or 'بالتجزيء' in tx):
                if meta and all(k in meta for k in ('u', 'dv', 'du', 'v')):
                    u, dv, du, vv = meta['u'], meta['dv'], meta['du'], meta['v']
                    v = str(meta.get('var', m.group(3)))
                else:
                    v = m.group(3); xs = sp.Symbol(v)
                    u, dv = _p_fn(m.group(1)), _p_fn(m.group(2))
                    du = sp.simplify(sp.diff(u, xs)); vv = sp.simplify(sp.integrate(dv, xs))
                a, b, c, d = _lxe_fn(u), _lxe_fn(dv), _lxe_fn(du), _lxe_fn(vv)
                if all((a, b, c, d)):
                    how = [(f'نشتق $u$: $\\frac{{d}}{{d{v}}}\\left({a}\\right) = {c}$ يعني $du = {c}\\,d{v}$',
                            f'Differentiate $u$: $\\frac{{d}}{{d{v}}}\\left({a}\\right) = {c}$, so $du = {c}\\,d{v}$'),
                           (f'نكامل $dv$: $\\int {b}\\,d{v} = {d}$ يعني $v = {d}$',
                            f'Integrate $dv$: $\\int {b}\\,d{v} = {d}$, so $v = {d}$'),
                           (f'نعوض في $uv - \\int v\\,du$: $\\left({a}\\right)\\left({d}\\right) - \\int \\left({d}\\right)\\left({c}\\right)d{v}$',
                            f'Plug into $uv - \\int v\\,du$: $\\left({a}\\right)\\left({d}\\right) - \\int \\left({d}\\right)\\left({c}\\right)d{v}$')]
            m = re.match(r'^بالتعويض: u = (.+?) ، du = ', tx)
            if m and not how:
                if meta and 'u' in meta and 'du' in meta:
                    U = meta['u']
                    xs = meta.get('var') or autov_of(U)
                    du = sp.simplify(meta['du'])
                else:
                    U = _p_fn(m.group(1)); xs = autov_of(U); du = sp.simplify(sp.diff(U, xs))
                a, c = _lxe_fn(U), _lxe_fn(du)
                if a and c:
                    how = [(f'نشتق: $\\frac{{du}}{{d{xs}}} = {c}$ يعني $du = {c}\\,d{xs}$', f'Differentiate: $\\frac{{du}}{{d{xs}}} = {c}$, so $du = {c}\\,d{xs}$'),
                           (f'نحط $u$ مكان $ {a} $ و $du$ مكان $ {c}\\,d{xs} $ في التكامل', f'Replace ${a}$ by $u$ and ${c}\\,d{xs}$ by $du$ in the integral'),
                           (f'نكامل بالنسبة لـ $u$ ثم نرجّع $u = {a}$', f'Integrate in $u$, then substitute back $u = {a}$')]
            m = re.match(r'^نعوض الحدود: F\((.+?)\) − F\((.+?)\) = ', tx)
            if m and Fprev and not how:
                if sctx and all(k in sctx for k in ('F', 'A', 'B', 'fb', 'fa')):
                    F, A, B = sctx['F'], sctx['A'], sctx['B']
                    xs = sctx.get('var') or autov_of(F)
                    fb, fa = sp.simplify(sctx['fb']), sp.simplify(sctx['fa'])
                else:
                    B, A = _p_fn(m.group(1)), _p_fn(m.group(2)); F = _p_fn(Fprev); xs = autov_of(F)
                    fb, fa = sp.simplify(F.subs(xs, B)), sp.simplify(F.subs(xs, A))
                Fl, Bl, Al, fbl, fal = _lxe_fn(F), _lxe_fn(B), _lxe_fn(A), _lxe_fn(fb), _lxe_fn(fa)
                if all((Fl, Bl, Al, fbl, fal)):
                    how = [(f'الحد الأعلى: نعوض $ {xs} = {Bl} $ في $F = {Fl}$ فيطلع $F\\left({Bl}\\right) = {fbl}$', f'Upper bound: put ${xs} = {Bl}$ in $F = {Fl}$, giving $F\\left({Bl}\\right) = {fbl}$'),
                           (f'الحد الأدنى: نعوض $ {xs} = {Al} $ فيطلع $F\\left({Al}\\right) = {fal}$', f'Lower bound: put ${xs} = {Al}$, giving $F\\left({Al}\\right) = {fal}$'),
                           (f'نطرح: $F\\left({Bl}\\right) - F\\left({Al}\\right) = {fbl} - \\left({fal}\\right) = {_lxe_fn(sp.simplify(fb - fa))}$', f'Subtract: $F\\left({Bl}\\right) - F\\left({Al}\\right) = {fbl} - \\left({fal}\\right) = {_lxe_fn(sp.simplify(fb - fa))}$')]
            if tx.startswith('تحقق: نشتق الناتج') and Fprev and not how:
                if sctx and 'F' in sctx:
                    F = sctx['F']
                    xs = sctx.get('var') or autov_of(F)
                    d0 = sctx['dF'] if 'dF' in sctx else sp.diff(F, xs)
                    d1 = sp.simplify(d0)
                else:
                    F = _p_fn(Fprev); xs = autov_of(F); d0 = sp.diff(F, xs); d1 = sp.simplify(d0)
                Fl, d0l, d1l = _lxe_fn(F), _lxe_fn(d0), _lxe_fn(d1)
                if all((Fl, d0l, d1l)):
                    how = [(f'نشتق الناتج حد حد: $\\frac{{d}}{{d{xs}}}\\left({Fl}\\right) = {d0l}$', f'Differentiate the result term by term: $\\frac{{d}}{{d{xs}}}\\left({Fl}\\right) = {d0l}$'),
                           (f'نبسّط: $ {d1l} $ وده هو التكامل الأصلي', f'Simplify: ${d1l}$, which is the original integrand')]
            if how:
                s['how'] = [h[0] for h in how]; s['howEn'] = [h[1] for h in how]
        except Exception:
            pass
    return steps

def autov_of(e):
    fs = sorted(e.free_symbols, key=lambda q: q.name)
    return sp.Symbol('x') if (not fs or sp.Symbol('x') in fs) else fs[0]

def add_why(steps):
    for s in steps:
        w = WHY.get(s.get('en', ''))
        if w and 'why' not in s:
            s['why'], s['whyEn'] = w
    return steps

def rule_of(step):
    for key, ar, en in RULES:
        if key in step:
            return ar, en
    return 'خطوة', 'Step'

GIVEN = {
    'diff': ("f(x) = {a}", "المشتقة f'(x)"), 'int': ("f(x) = {a}", "∫ f(x) dx"), 'limit': ("f(x) = {a} ، x → {b}", "النهاية"),
    'simplify': ("التعبير {a}", "أبسط صورة"), 'factor': ("{a}", "التحليل لعوامل"), 'apart': ("{a}", "كسور جزئية"), 'together': ("{a}", "كسر واحد"), 'expand': ("{a}", "فك الأقواس"),
    'solve': ("{a}", "قيم المجهول"), 'taylor': ("f(x) = {a} ، حول x = {b}", "متسلسلة تايلور"), 'ode': ("{a}", "الحل y(x)"),
    'matrix': ("A = {a}", "العملية المطلوبة"), 'laplace': ("f(t) = {a}", "L{f(t)}"), 'ilaplace': ("F(s) = {a}", "L⁻¹{F(s)}"),
    'ztrans': ("x[n] = {a}", "Z{x[n]}"), 'iztrans': ("X(z) = {a}", "Z⁻¹{X(z)}"), 'ftrans': ("f(t) = {a}", "F{f}(ω)"), 'iftrans': ("F(ω) = {a}", "F⁻¹{F}(t)"),
    'units': ("{a}", "الناتج بالوحدة الصحيحة"), 'multi': ("f = {a}", "قيمة التكامل المتعدد"),
}

def textbook(r, kind, a, b):
    g, q = GIVEN.get(kind, ("{a}", r.get('title', 'المطلوب')))
    try:
        g = g.format(a=a, b=b)
    except Exception:
        g = a
    return dict(given=g, required=q, solution=[s['t'] if isinstance(s, dict) else s for s in r.get('steps', [])], answer=r.get('result', ''))


MATHCH = re.compile(r"^[A-Za-z0-9_+\-*/^().·√∞π=<>,|'\[\];:≈→∈∪−×÷!%∫ΔΣ²³⁴ⁿ]+$")

def seg_step(t):
    """يقسم نص الخطوة إلى أجزاء: نص عربي وأجزاء رياضية (LaTeX)"""
    _mi = re.match(r'^\s*المطلوب:\s*∫\s*(.+?)\s+d([a-z])(?:\s+من\s+(.+?)\s+إلى\s+(.+?))?\s*$', t)
    if _mi:
        try:
            _lt = fixtex(sp.latex(PR(_mi.group(1))))
            _lim = ('_{' + fixtex(sp.latex(PR(_mi.group(3)))) + '}^{' + fixtex(sp.latex(PR(_mi.group(4)))) + '}') if _mi.group(3) else ''
            return [dict(k='m', v=r'\int' + _lim + ' ' + _lt + r'\, d' + _mi.group(2))]
        except Exception:
            pass
    toks = t.split(' ')
    segs, run = [], []
    def flush():
        if not run: return
        raw = ' '.join(run).strip(' ،,:')
        run.clear()
        if not raw: return
        _mp = re.fullmatch(r'(.+?)\s*[−-]\s*∫\s*(.+?)\s+d([a-z])', raw)
        if _mp and '=' not in raw:
            try:
                segs.append(dict(k='m', v=fixtex(sp.latex(PR(_mp.group(1)))) + r' - \int ' + fixtex(sp.latex(PR(_mp.group(2)))) + r'\, d' + _mp.group(3)))
                return
            except Exception:
                pass
        if '∫' in raw:
            try:
                body_ = raw.split('∫', 1)[1].strip()
                m_ = re.search(r'\s*d([a-z])$', body_)
                var_ = m_.group(1) if m_ else 'x'
                if m_: body_ = body_[:m_.start()]
                segs.append(dict(k='m', v=r'\int ' + fixtex(sp.latex(PR(body_))) + r'\, d' + var_))
                return
            except Exception:
                pass
        if len(raw) == 1 and not raw.isalnum():
            segs.append(dict(k='t', v=raw)); return
        try:
            parts = re.split(r'(<=|>=|=|≈|→|<|>)', raw)
            out = []
            for q_ in parts:
                if q_ in ('=', '≈', '<', '>'): out.append(q_)
                elif q_ == '<=': out.append(r'\le ')
                elif q_ == '>=': out.append(r'\ge ')
                elif q_ == '→': out.append(r'\to ')
                elif q_.strip():
                    _s = q_.strip()
                    _m1 = re.fullmatch(r'F\((.+?)\)\s*[−-]\s*F\((.+?)\)', _s)
                    _m2 = re.fullmatch(r'(.+?)\s+(d[uvxyzt])', _s)
                    if _m1:
                        out.append('F(' + fixtex(sp.latex(PR(_m1.group(1)))) + ')-F(' + fixtex(sp.latex(PR(_m1.group(2)))) + ')')
                    elif re.fullmatch(r'-?\d+(\.\d+)?([eE][-+]?\d+)?', _s):
                        out.append(_s)
                    elif _m2:
                        out.append(fixtex(sp.latex(PR(_m2.group(1)))) + ' ' + _m2.group(2))
                    elif re.search(r'\bd[uvxyzt]\b', q_):
                        out.append(q_.strip().replace('*', ' ').replace('_u','u').replace('_',' '))
                    else:
                        _lx = fixtex(sp.latex(PR(q_.strip())))
                        if 'NaN' in _lx or 'tilde' in _lx:
                            _lx = re.sub(r'(\w+|\([^()]*\))\s*/\s*(\w+|\([^()]*\))', r'\\frac{\1}{\2}', q_.strip()).replace('oo', r'\infty').replace('*', r'\cdot ')
                        out.append(_lx)
            segs.append(dict(k='m', v=' '.join(out)))
        except Exception:
            segs.append(dict(k='t', v=raw))
    for tk in toks:
        if tk and MATHCH.match(tk) and not (tk.isalpha() and len(tk) > 2 and tk.lower() not in ('sin','cos','tan','exp','ln','pi','sqrt')):
            run.append(tk)
        else:
            flush()
            if tk: segs.append(dict(k='t', v=tk))
    flush()
    # a bare integer between words is text, unless it is the only math in the step
    if sum(1 for g in segs if g['k'] == 'm' and not re.fullmatch(r'-?\d+', g['v'].strip())) >= 1:
        for g in segs:
            if g['k'] == 'm' and re.fullmatch(r'\d+', g['v'].strip()): g['k'] = 't'
    # دمج النصوص المتجاورة
    merged = []
    for s_ in segs:
        if merged and merged[-1]['k'] == 't' and s_['k'] == 't':
            merged[-1]['v'] += ' ' + s_['v']
        else:
            merged.append(s_)
    return merged

_ALAB = [
    (r'^المجال:\s*', 'المجال', 'Domain'), (r'^المدى:\s*', 'المدى', 'Range'),
    (r'^التقاطع مع محور x:\s*', 'التقاطع مع محور x', 'x-intercepts'), (r'^التقاطع مع محور y:\s*', 'التقاطع مع محور y', 'y-intercept'),
    (r"^f'' =", 'المشتقة الثانية', 'Second derivative'), (r"^f' =", 'المشتقة الأولى', 'First derivative'),
    (r'^نقطة حرجة عند\s*', 'نقطة حرجة', 'Critical point'), (r'^نقاط الانعطاف:\s*', 'نقاط الانعطاف', 'Inflection points'),
    (r"^f'' > 0 \(مقعرة لأعلى\) على:\s*", 'مقعرة لأعلى', 'Concave up'), (r"^f'' < 0 \(مقعرة لأسفل\) على:\s*", 'مقعرة لأسفل', 'Concave down'),
    (r'^خطوط التقارب:\s*', 'خطوط التقارب', 'Asymptotes'),
]
def _alabel(s):
    s = str(s)
    for pat, ar, en in _ALAB:
        m = re.match(pat, s)
        if m:
            rest = s[m.end():] if pat.endswith(r'\s*') else s
            return ar, en, rest
    return None

def finalize(r, kind, a='', b='', c='', d=''):
    sympy_ctx = r.pop('_sympy_ctx', None) if isinstance(r, dict) else None
    ctx = FinalizeContext(a, b, c, d, sympy_ctx=sympy_ctx, seg_step_fn=lambda txt: seg_step(txt))
    steps = []
    for s in r.get('steps', []) or []:
        if isinstance(s, dict):
            steps.append(s)
        else:
            ar, en = rule_of(s)
            if kind == 'analyze':
                lb = _alabel(s)
                if lb:
                    steps.append(dict(t=lb[2], ar=lb[0], en=lb[1], segs=[dict(k='t', v=lb[2])])); continue
            if _should_defer_segs(s, en):
                steps.append(dict(t=s, ar=ar, en=en, segs=None, _defer_segs=True))
            else:
                steps.append(dict(t=s, ar=ar, en=en, segs=seg_step(s)))
    steps = [s for s in steps if s.get('_defer_segs') or any(g.get('k') == 'm' for g in (s.get('segs') or [])) or re.search(r'[=∫→≈^√′∑]', str(s.get('t', '')))]
    r['steps'] = add_how(add_why(steps), ctx=ctx)
    res = r.get('result', '')
    if isinstance(res, str) and res and 'latex' not in r:
        try:
            core = res.split('|')[0].split('،')[0].strip()
            core = re.sub(r'\s*\+\s*C$', '', core)
            if core.startswith('y = '): core = core[4:]
            if core.startswith('f(x) ≈ '): core = core[7:]
            if re.fullmatch(r"[A-Za-z0-9_\s+\-*/^().·√∞π,]+", core) and 'x =' not in core:
                obj = ctx.parse_pr(core)
                if not obj.free_symbols and (obj.has(sp.E) or obj.has(sp.exp)):
                    try:
                        _t = sp.powsimp(sp.expand(obj))
                        if sp.count_ops(_t) <= sp.count_ops(obj) and not _t.has(sp.zoo):
                            new_core = S(_t)
                            r['result'] = r['result'].replace(core, new_core, 1); obj = _t
                            ctx.set_pr(new_core, obj)
                    except Exception:
                        pass
                r['latex'] = ctx.latex_of(obj)
                if not obj.free_symbols and not obj.has(sp.zoo):
                    _n = sp.N(obj, 15)
                    if _n.is_real and obj.is_Number is False:
                        r['decimal'] = _decfmt(_n)
        except Exception as exc:
            log_suppressed(_LOG, "post_format_result", exc)
    r['textbook'] = textbook(r, kind, a, b)
    try:
        _pedagogy().enrich_response(r, kind, a, b, c, d, ctx=ctx)
    except Exception as exc:
        _LOG.error(
            "pedagogy.enrich_response failed (kind=%s, exc_type=%s): %s",
            kind,
            type(exc).__name__,
            exc,
            exc_info=True,
        )
        for st_item in r.get('steps') or []:
            if isinstance(st_item, dict) and st_item.pop('_defer_segs', False):
                if st_item.get('segs') is None:
                    st_item['segs'] = seg_step(str(st_item.get('t', '')))
        if _STRICT_PEDAGOGY:
            raise
    else:
        for st_item in r.get('steps') or []:
            if isinstance(st_item, dict) and '_defer_segs' in st_item:
                st_item.pop('_defer_segs', None)
    return r

# ------------------------------------------------------------ رسم
def plot_ext(a, lo, hi, opts):
    a = a.strip()
    if re.match(r'(?i)^r\s*=', a):
        f = P(a.split('=', 1)[1])
        th = sp.Symbol('theta')
        f = f.subs(t, th) if f.has(t) else f
        pts = []
        fn = sp.lambdify(th, f, 'math')
        try:
            t0, t1 = float(sp.N(P(str(lo)))), float(sp.N(P(str(hi))))
            if not t1 > t0: t0, t1 = 0.0, 2 * math.pi
        except Exception:
            t0, t1 = 0.0, 2 * math.pi
        for i in range(721):
            tv = t0 + (t1 - t0) * i / 720
            try:
                rv = float(fn(tv)); pts.append([rv * math.cos(tv), rv * math.sin(tv)])
            except Exception:
                pts.append([None, None])
        return dict(ok=True, title="رسم قطبي r = " + S(f), steps=[], result="", curves=[dict(label="r=" + S(f), points=pts, xy=True)], equal=True)
    L, H = float(P(str(lo))), float(P(str(hi)))
    if not H > L: raise InputError('⚠ المدى مقلوب أو صفر')
    r = E.plot(a, lo, hi)
    if opts.get('deriv'):
        f = P(a.split(';')[0])
        d = sp.diff(f, x)
        fn = sp.lambdify(x, d, 'math')
        pts = []
        for i in range(401):
            xv = L + (H - L) * i / 400
            try:
                v = float(fn(xv)); pts.append([xv, v if abs(v) < 1e6 else None])
            except Exception:
                pts.append([xv, None])
        r['curves'].append(dict(label="f'(x) = " + S(sp.simplify(d)), points=pts, dash=True))
    if opts.get('shade'):
        sa, sb = opts['shade']
        r['shade'] = dict(lo=float(P(str(sa))), hi=float(P(str(sb))), curve=0)
        f = P(a.split(';')[0])
        try:
            val = sp.integrate(f, (x, P(str(sa)), P(str(sb))))
            r['steps'] = list(r.get('steps', [])) + [f"المساحة المظللة (التكامل المحدد من {sa} إلى {sb}) = {S(sp.simplify(val))} ≈ {float(val):.6g}"]
        except Exception:
            pass
    return r

def plot3d(a, rng):
    f = P(a)
    _pp = (rng or '-3,3,-3,3').split(',')
    if len(_pp) != 4: raise InputError('⚠ المدى ناقص (4 قيم)')
    xs0, xs1, ys0, ys1 = [float(P(q)) for q in _pp]
    if not (xs1 > xs0 and ys1 > ys0): raise InputError('⚠ المدى مقلوب أو صفر')
    n = 28
    fn = sp.lambdify((x, y), f, 'math')
    zs = []
    vals = []
    for j in range(n + 1):
        row = []
        for i in range(n + 1):
            xv = xs0 + (xs1 - xs0) * i / n; yv = ys0 + (ys1 - ys0) * j / n
            try:
                v = float(fn(xv, yv))
                if math.isnan(v) or math.isinf(v) or abs(v) > 1e6: v = None
            except Exception:
                v = None
            row.append(v); vals.append(v) if v is not None else None
        zs.append(row)
    return dict(ok=True, title="سطح z = " + S(f), steps=["اسحب بإصبعك لتدوير السطح"], result="", surface=dict(n=n, x=[xs0, xs1], y=[ys0, ys1], z=zs, zmin=min(vals) if vals else 0, zmax=max(vals) if vals else 1))

def region(spec_json):
    spec = json.loads(spec_json)
    (v1, l1, h1), (v2, l2, h2) = spec[0], spec[1]
    V2 = sp.Symbol(v2)
    L2, H2 = float(P(l2)), float(P(h2))
    lo, hi = P(l1), P(h1)
    fl = sp.lambdify(V2, lo, 'math'); fh = sp.lambdify(V2, hi, 'math')
    lower, upper = [], []
    for i in range(101):
        u = L2 + (H2 - L2) * i / 100
        lower.append([u, float(fl(u))]); upper.append([u, float(fh(u))])
    return dict(ok=True, title=f"منطقة التكامل (المحور الأفقي {v2}، الرأسي {v1})", steps=[], result="", region=dict(lower=lower, upper=upper, hx=v2, vy=v1))

# ------------------------------------------------------------ تحليل ذكي للمدخلات
KW = [
    ('iztrans', ['معكوس z', 'iztrans', 'inverse z']),
    ('ztrans', ['ztrans', 'z-transform', 'تحويل z']),
    ('iftrans', ['ifourier', 'inverse fourier transform', 'معكوس فورييه']),
    ('ftrans', ['ftrans', 'fourier transform', 'تحويل فورييه']),
    ('conv', ['convolution', 'التفاف', 'conv']),
    ('ilaplace', ['معكوس لابلاس', 'ilaplace', 'inverse laplace']),
    ('fourier', ['فورييه', 'fourier']),
    ('diff', ['اشتق', 'اشتقاق', 'تفاضل', 'مشتقة', 'مشتقه', 'differentiate', 'derivative', 'diff', 'd/dx']),
    ('int', ['كامل', 'تكامل', 'integrate', 'integral', 'int', '∫']),
    ('limit', ['نهاية', 'نهايه', 'lim', 'limit']),
    ('simplify', ['بسط', 'تبسيط', 'simplify']),
    ('apart', ['كسور جزئية', 'تفكيك', 'apart', 'partial fractions']),
    ('together', ['وحد', 'توحيد', 'together']),
    ('factor', ['حلل', 'تحليل', 'factor']),
    ('expand', ['فك', 'expand']),
    ('solve', ['حل', 'solve']),
    ('plot', ['ارسم', 'رسم', 'plot', 'graph']),
    ('taylor', ['تايلور', 'ماكلورين', 'taylor', 'maclaurin']),
    ('analyze', ['تحليل الدالة', 'حلل الدالة', 'analyze', 'analyse', 'analysis']),
    ('crit', ['عظمى', 'صغرى', 'critical']),
    ('laplace', ['لابلاس', 'laplace']),
    ('det', ['محدد', 'det', 'determinant']),
    ('inv', ['معكوس', 'inverse', 'inv']),
]
WORDS = [('تربيع', '^2'), ('تكعيب', '^3'), ('أس', '^'), ('اس', '^'), ('جذر', 'sqrt'), ('في', '*'), ('ضرب', '*'), ('زائد', '+'), ('ناقص', '-'), ('على', '/'),
         ('جيب', 'sin'), ('جا', 'sin'), ('جتا', 'cos'), ('ظل', 'tan'), ('ظا', 'tan'), ('لوغاريتم', 'ln'), ('باي', 'pi'), ('مالانهاية', 'oo'), ('لانهاية', 'oo'),
         ('يساوي', '='), ('اكبر من', '>'), ('أكبر من', '>'), ('اصغر من', '<'), ('أصغر من', '<'), ('و', ' ')]
ARABIC = re.compile(r'[\u0600-\u06FF]')

def arabic_to_math(s):
    # كلمات عربية → رموز، مع الحفاظ على الباقي
    toks = re.split(r'(\s+)', s)
    out = []
    for tk in toks:
        rep = None
        for w, m in WORDS:
            if tk == w:
                rep = m; break
        out.append(rep if rep is not None else tk)
    s2 = ''.join(out)
    s2 = re.sub(r'\bsin\s*\*?\s*', 'sin ', s2)
    return s2

def strip_kw(text):
    s = text.strip().rstrip('؟?')
    low = s.lower()
    for kind, words in KW:
        for w in sorted(words, key=len, reverse=True):
            if low.startswith(w.lower()) and (len(s) == len(w) or not s[len(w)].isalpha() or ARABIC.match(w[0]) or w in ('∫', 'd/dx')):
                raw_rest = s[len(w):]
                if w.lower() in ('diff', 'integral', 'limit') and raw_rest.startswith('('):
                    depth = 0
                    end_i = -1
                    for idx, ch in enumerate(raw_rest):
                        if ch == '(': depth += 1
                        elif ch == ')':
                            depth -= 1
                            if depth == 0:
                                end_i = idx
                                break
                    if end_i != -1 and ',' in raw_rest[1:end_i] and raw_rest[end_i + 1:].strip():
                        continue
                return kind, re.sub(r'(?i)^of\s+(?=\S)', '', s[len(w):].strip(' :'))
    return None, s

def suggestions(expr_text):
    base = [dict(l='اشتق', k='diff', a=expr_text), dict(l='كامل', k='int', a=expr_text), dict(l='بسّط', k='simplify', a=expr_text),
            dict(l='حلل', k='factor', a=expr_text), dict(l='ارسم', k='plot', a=expr_text, b='-10', c='10'), dict(l='تايلور', k='taylor', a=expr_text, b='0', c='5'),
            dict(l='جذور f=0', k='solve', a=expr_text + '=0'), dict(l='عظمى/صغرى', k='crit', a=expr_text)]
    return base

def E_split_args(t):
    return split_top_level(t, seps=',', strip=False, drop_empty=False)

ROUTINES = {}   # name -> (params, steps)

def _rt_clean(res):
    s = str(res).strip()
    if re.search(r'^[⚠∄؟⏱]|متباعد|مفيش|تعذّر|مقدرتش', s): return None
    s = s.split(' ، ')[0]
    s = re.sub(r'^[A-Za-z]\w*\s*=\s*', '', s)
    s = s.replace('≈', '').replace(' + C', '').replace('∞', 'oo').replace('·', '*').replace('^', '**') if False else s.replace('≈', '').replace(' + C', '')
    return s.strip()

def _routine_route(raw):
    m = re.match(r'^\s*(?:routine|def|دالة_مركبة|برنامج|روتين)\s+([A-Za-z]\w*)\s*\(([^)]*)\)\s*[:=]\s*(.+)$', raw, re.S | re.I)
    if m:
        nm = m.group(1)
        params = [p.strip() for p in m.group(2).split(',') if p.strip()]
        steps = [q.strip() for q in re.split(r'[;\n]', m.group(3)) if q.strip()]
        if not params and False: pass
        if not all(re.fullmatch(r'[A-Za-z]\w*', p) for p in params) or len(params) > 6:
            raise InputError("⚠ أسماء المتغيرات غلط")
        if not (1 <= len(steps) <= 10): raise InputError("⚠ الخطوات من 1 لـ 10")
        if nm in E._safe_globals() or nm in E.FUNCS or nm in E.DEFS or nm.lower() in ('int', 'diff', 'lim', 'solve', 'sum', 'integral', 'routine', 'def', 'analyze', 'analyse', 'c', 'p'):
            raise InputError("⚠ الاسم %s محجوز" % nm)
        return dict(route='routine', args=('def', nm, json.dumps([params, steps], ensure_ascii=False)))
    m = re.match(r'^\s*([A-Za-z]\w*)\s*\((.*)\)\s*$', raw, re.S)
    if m and m.group(1) in ROUTINES:
        return dict(route='routine', args=('call', m.group(1), json.dumps(E_split_args(m.group(2)) if m.group(2).strip() else [], ensure_ascii=False)))
    m = re.match(r'^\s*(?:delete|امسح|احذف)\s+([A-Za-z]\w*)\s*$', raw, re.I)
    if m and (m.group(1) in ROUTINES or m.group(1) in E.DEFS):
        return dict(route='routine', args=('del', m.group(1), '[]'))
    if re.match(r'^\s*(?:my functions|functions|دوالي|الدوال)\s*$', raw, re.I):
        return dict(route='routine', args=('list', '', '[]'))
    return None

def _routine_exec(op, nm, js):
    if op == 'def':
        params, steps = json.loads(js)
        ROUTINES[nm] = (params, steps)
        st = [f"{nm}({', '.join(params)})"] + [f"{i+1}) {s}" for i, s in enumerate(steps)]
        return dict(ok=True, title="تم تعريف دالة مركبة", steps=st, result=f"{nm}({', '.join(params)}) ✓", check="")
    if op == 'del':
        ROUTINES.pop(nm, None); E.DEFS.pop(nm, None)
        return dict(ok=True, title="اتمسحت", steps=[], result=f"{nm} اتمسحت", check="")
    if op == 'list':
        st = [f"{k}({', '.join(str(q) for q in v[0])}) = {E.S(v[1])}" for k, v in E.DEFS.items()] + [f"{k}({', '.join(v[0])}) : " + " ; ".join(v[1]) for k, v in ROUTINES.items()]
        return dict(ok=True, title="دوالي", steps=st, result=(" ، ".join(list(E.DEFS) + list(ROUTINES)) or "مفيش دوال متعرفة"), check="")
    params, steps = ROUTINES[nm]
    args = json.loads(js)
    if len(args) != len(params): raise InputError(f"⚠ {nm} محتاجة {len(params)} قيمة")
    if getattr(_RT_DEPTH, 'n', 0) >= 3: raise InputError("⚠ استدعاءات متداخلة كتير")
    _RT_DEPTH.n = getattr(_RT_DEPTH, 'n', 0) + 1
    try:
        res = []; st = []; t0 = time.time()
        for i, s in enumerate(steps):
            if time.time() - t0 > 40: raise InputError("⏱ وقت طويل")
            for p, ar in zip(params, args):
                _a = ar.strip(); _a = _a if re.fullmatch(r'-?[\w.]+', _a) and not _a.startswith('-') else '(' + _a + ')'
                s = re.sub(r'(?<![A-Za-z0-9_])' + re.escape(p) + r'(?![A-Za-z0-9_(])', lambda _m, _a=_a: _a, s)
            def sub_k(mk):
                k = int(mk.group(1))
                if not (1 <= k <= len(res)) or res[k - 1] is None: raise InputError(f"⚠ ${k} مش متاحة (الخطوة {k} لازم تنجح الأول)")
                return '(' + res[k - 1] + ')' if not re.fullmatch(r'-?[\w.]+', res[k - 1]) else res[k - 1]
            s = re.sub(r'\$(\d+)', sub_k, s)
            r = json.loads(run_limited('smart', s, '', '', '', 10))
            out = str(r.get('result', ''))
            st.append(f"{i+1}) {s}  ⇒  {out}")
            if r.get('error') or not r.get('ok', True):
                raise InputError(f"⚠ الخطوة {i+1} فشلت: {out}")
            res.append(_rt_clean(out))
        return dict(ok=True, title=f"{nm}({', '.join(a.strip() for a in args)})", steps=st, result=str(out), check="")
    finally:
        _RT_DEPTH.n -= 1

import threading as _th
_RT_DEPTH = _th.local()

def _partial_route(raw):
    r = raw.strip().replace('∂', 'd').replace('²', '^2').replace('∇', 'nabla')
    r = re.sub(r'\s+', ' ', r)
    # chain: d/dx d/dy f
    m = re.match(r'^((?:d\s*/\s*d\s*[a-z]\s*)+)(.+)$', r)
    if m and m.group(1).count('d/d') + m.group(1).count('d /d') >= 1 and len(re.findall(r'd\s*/\s*d\s*[a-z]', m.group(1))) >= 2:
        vs = re.findall(r'd\s*/\s*d\s*([a-z])', m.group(1))[::-1]
        return dict(route='partial', args=(m.group(2).strip(), 'seq', ','.join(vs)))
    # d^2/dxdy , d2/dx dy , d^2/dx^2 , d/dy
    m = re.match(r'^d\s*\^?\s*(\d*)\s*/\s*((?:d\s*[a-z](?:\^?\d)?\s*)+)(.+)$', r)
    if m and (m.group(1) or len(re.findall(r'd\s*[a-z]', m.group(2))) >= 2 or '^' in m.group(2) or (m.group(2).strip()[-1:] != 'x')):
        den = re.findall(r'd\s*([a-z])(?:\^?(\d))?', m.group(2))
        vs = []
        for v, p in den: vs += [v] * (int(p) if p else 1)
        body = m.group(3).strip()
        if vs and body and not (len(vs) == 1 and vs[0] == 'x' and not m.group(1)):
            return dict(route='partial', args=(body, 'seq', ','.join(vs)))
    m = re.match(r'^(?:diff|derivative|differentiate)\s*\((.+)\)\s*$', r, re.I)
    if m:
        parts = E_split_args(m.group(1))
        if len(parts) >= 3 or (len(parts) == 2 and re.fullmatch(r'\s*[a-z]\s*', parts[1])):
            vs = []
            for q_ in parts[1:]:
                q_ = q_.strip()
                if re.fullmatch(r'\d+', q_) and vs: vs += [vs[-1]] * (int(q_) - 1)
                elif re.fullmatch(r'[a-z]', q_): vs.append(q_)
                else: return None
            if vs == ['x']: return None
            return dict(route='partial', args=(parts[0].strip(), 'seq', ','.join(vs)))
    m = re.match(r'^(?:partial|derivative of|مشتقة|اشتق)?\s*(.+?)\s+(?:wrt|w\.r\.t\.?|with respect to|بالنسبة (?:ل|إلى|الى)ـ?)\s*([a-z](?:\s*,?\s*[a-z])*)\s*$', r, re.I)
    if m:
        vs = re.findall(r'[a-z]', m.group(2))
        return dict(route='partial', args=(re.sub(r'^(?:of)\s+', '', m.group(1)).strip(), 'seq', ','.join(vs)))
    m = re.match(r'^(?:gradient|grad|nabla|تدرج|التدرج)\s*(?:of\s*)?(.+)$', r, re.I)
    if m: return dict(route='partial', args=(m.group(1).strip('() ') if False else m.group(1).strip(), 'grad', ''))
    m = re.match(r'^(?:laplacian|laplace operator|nabla\^2|nabla2|لابلاسيان)\s*(?:of\s*)?(.+)$', r, re.I)
    if m: return dict(route='partial', args=(m.group(1).strip(), 'lap', ''))
    m = re.match(r'^(?:hessian|هيسيان)\s*(?:of\s*)?(.+)$', r, re.I)
    if m: return dict(route='partial', args=(m.group(1).strip(), 'hess', ''))
    return None

def _temp_conv(v, a, b):
    a = a.upper()
    b = b.upper()
    v = sp.Rational(str(v).replace('−', '-'))
    if a == b:
        r = v
    else:
        k = {'C': v + sp.Rational(27315, 100), 'K': v, 'F': (v - 32) * 5 / 9 + sp.Rational(27315, 100)}[a]
        r = {'C': k - sp.Rational(27315, 100), 'K': k, 'F': (k - sp.Rational(27315, 100)) * 9 / 5 + 32}[b]
    nm = {'C': '°C', 'F': '°F', 'K': 'K'}
    res = '%s %s' % (S(r), nm[b])
    return dict(ok=True, title='تحويل حرارة', steps=['%s %s → %s' % (S(v), nm[a], nm[b])], result=res, check='', kind='units')

def smart(text, opts=None):
    opts = opts or {}
    raw = text.strip()
    raw = re.sub(r'(?i)\s+as\s+([A-Za-z]\s*(?:->|→))', r' \1', raw)
    if '=' in raw and 'd' in raw: raw = _odes().canon_deriv(raw, partial=False)
    _o, _c = raw.count('('), raw.count(')')
    if _o != _c: raise InputError("⚠ الأقواس مش متساوية: %d فتح و %d قفل" % (_o, _c))
    if re.search(r'__|[`"]|\.\s*[A-Za-z_]', raw): raise InputError("فيه رموز مش مسموحة في المدخل (مثل ' \" أو نقطة قبل حرف). اكتب المعادلة بالصيغة العادية.")
    _m2 = re.match(r'(?is)^\s*([+−-]?\d+(?:\.\d+)?)\s*(?:°\s*)?([FCK])\s+(?:to|in|->|الى|إلى)\s+°?\s*([FCK])\s*$', raw)
    if _m2: return _temp_conv(_m2.group(1), _m2.group(2), _m2.group(3))
    # درجات وغراديان: 30° أو 30 deg أو 100 grad
    _ang = E.SESSION.get('angle')
    if _ang == 'deg' and not getattr(E._TL, 'rad', False):
        raw = re.sub(r'(?<=[\d)])\s*(?:°|(?<![A-Za-z])deg(?![A-Za-z]))', '', raw)
        raw = re.sub(r'(?<=[\d)])\s*(?<![A-Za-z])grad(?![A-Za-z])', '*(180/200)', raw)
    elif _ang == 'grad' and not getattr(E._TL, 'rad', False):
        raw = re.sub(r'(?<=[\d)])\s*(?<![A-Za-z])grad(?![A-Za-z])', '', raw)
        raw = re.sub(r'(?<=[\d)])\s*(?:°|(?<![A-Za-z])deg(?![A-Za-z]))', '*(200/180)', raw)
    else:
        raw = re.sub(r'(?<=[\d)])\s*(?:°|(?<![A-Za-z])deg(?![A-Za-z]))', '*(pi/180)', raw)
        raw = re.sub(r'(?<=[\d)])\s*(?<![A-Za-z])grad(?![A-Za-z])', '*(pi/200)', raw)
    _m2 = re.match(r'(?is)^\s*(?:(?:the\s+)?derivative\s+of|differentiate|diff|d\s*/\s*d([a-z])|slope\s+of)\s*(.+?)\s+(?:at|@|when)\s+(?:([a-z])\s*=\s*)?(-?[0-9.]+(?:/[0-9]+)?|pi|e|-pi)\s*$', raw)
    if _m2 and not re.search(r'(?i)\b(?:at|when)\b', _m2.group(2)):
        return dict(route='diffat', args=(_m2.group(2).strip(), _m2.group(4)))
    _m2 = re.match(r'(?is)^\s*(second|third|2nd|3rd)\s+derivative\s+(?:of\s+)?(.+)$', raw)
    if _m2: raw = 'diff ' + _m2.group(2).strip() + (' second' if _m2.group(1).lower() in ('second', '2nd') else ' third')
    _m2 = re.match(r'(?is)^\s*(\d+)\s*(?:nCr|C)\s*(\d+)\s*$', raw)
    if _m2: return dict(route='comb', args=('C(%s,%s)' % _m2.groups(),))
    _m2 = re.match(r'(?is)^\s*(\d+)\s*(?:nPr|P)\s*(\d+)\s*$', raw)
    if _m2: return dict(route='comb', args=('P(%s,%s)' % _m2.groups(),))
    _m2 = re.match(r'(?is)^\s*(?:mean|average|avg|المتوسط|متوسط)\s+([\d\s.,;\-]+)$', raw)
    if _m2: return dict(route='stats', args=(_m2.group(1).strip(),))
    if re.match(r'^\s*[0-9A-Fa-f]+\s*\(\s*\d+\s*\)\s*(to|->|الى|إلى)\s*\d+\s*$', raw):
        return dict(route='base', args=(raw,))
    if re.fullmatch(r'[\d\s.]*\d\s*\.\s*\.+\s*\d[\d\s.]*', raw): raise InputError("⚠ نقطتين ورا بعض")
    if re.fullmatch(r'\s*\d+,\d+\s*[+\-*/^]\s*[\d,]+(?:\s*[+\-*/^]\s*[\d,]+)*\s*', raw) and raw.count(',') == 1:
        raw = raw.replace(',', '.')
    _ct = _ctrl().ctrl_parse(raw) if _CTRL_HINT_RE.match(raw) else None
    if _ct: return dict(route='ctrl', args=(_ct[0], _ct[1]))
    _nf = _adv().numfacts_parse(raw) if _NUMFACTS_HINT_RE.match(raw) else None
    if _nf: return dict(route='numfacts', args=(_nf[0], str(_nf[1])))
    _pr = _routine_route(raw) or _partial_route(raw)
    if _pr: return _pr
    raw = E.natwords(E.natlang(raw))
    E._check_words(raw)
    if '=' not in raw and re.fullmatch(r'\s*\(?\s*d\d?\^?\d?[xyzt]\s*\)?\s*/\s*\(?\s*d[xyzt]\^?\d?\s*\)?\s*', raw): raise InputError("⚠ dy/dx من غير معادلة")
    if not raw:
        raise InputError("اكتب المسألة الأول.")
    # شكل الدالة: integral(f, x) / integral(f, (x, a, b)) / integral(f, x, a, b) / diff(f, x)
    _fm = re.match(r'(?is)^\s*(integral|int|integrate|diff|derivative|differentiate)\s*\((.*)\)\s*$', raw)
    if _fm:
        _args = E_split_args(_fm.group(2))
        _nm = _fm.group(1).lower()
        if len(_args) >= 2 and re.fullmatch(r'[A-Za-z]', _args[1].strip().strip('()').split(',')[0].strip() or ''):
            _v = _args[1].strip()
            _bd = None
            if _v.startswith('(') and _v.endswith(')'):
                _p = E_split_args(_v[1:-1])
                if len(_p) == 3: _bd = (_p[1], _p[2])
                _v = _p[0]
            elif len(_args) == 4: _bd = (_args[2], _args[3])
            if _nm.startswith('int'):
                return dict(route='int', args=(_args[0].strip(), _bd[0].strip() if _bd else '', _bd[1].strip() if _bd else ''))
            if _bd is None and len(_args) == 2:
                return dict(route='diff', args=(_args[0].strip(), 1))
    # تعريف دالة
    d = E.define(raw) if re.match(r"^\s*[A-Za-zΑ-Ωα-ω][\wΑ-Ωα-ω]*\s*\([^)]*\)\s*=", raw) and not re.search(r"y'", raw) else None
    if d:
        name, args, expr = d
        return dict(ok=True, title="تعريف دالة", steps=[f"تم تعريف {name}({', '.join(map(str, args))}) = {S(expr)}", f"دلوقتي تقدر تكتب {name}(3) أو {name}'(x) أو {name}(x)+1"], result=f"{name}({', '.join(map(str, args))}) = {S(expr)}", check="", kind='define')
    _ms = re.match(r'^\s*(sum|prod|Σ|Π|مجموع|ضرب)\s*\(\s*(.+?)\s*,\s*([A-Za-z])\s*,\s*([^,]+?)\s*,\s*([^,]+?)\s*\)\s*$', raw, re.I) or \
          re.match(r'^\s*(sum|prod|Σ|Π|مجموع|ضرب)\s+([A-Za-z])\s*(?:from|=|من)\s*(\S+)\s*(?:to|الى|إلى)\s*(\S+)\s+(?:of\s+)?(.+?)\s*$', raw, re.I)
    if _ms:
        g_ = _ms.groups(); _pr = g_[0].lower() in ('prod', 'π', 'ضرب')
        if '(' in raw[:len(g_[0]) + 3]: return dict(route='series', args=(g_[1], g_[3], g_[4], g_[2], _pr))
        return dict(route='series', args=(g_[4], g_[2], g_[3], g_[1], _pr))
    _fv = None
    _md = re.match(r'^\s*d\s*/\s*d\s*([a-z])(?![A-Za-z0-9])\s*(.*)$', raw, re.S)
    if _md and _md.group(1) != 'x' and _md.group(2).strip():
        _fv = _md.group(1); raw = 'diff ' + _md.group(2)
    raw = re.sub(r'(?i)^\s*the\s+', '', raw)
    kind, rest = strip_kw(raw)
    s = re.sub(r'(?i)^\s*(of|the)\s+', '', rest)
    if ARABIC.search(s):
        s = arabic_to_math(s)
    # نص عربي: تنظيف كلمات الربط
    s = re.sub(r'(?<![A-Za-z])(الدالة|دالة|معادلة|المعادلة|التعبير|المقدار|بالنسبة|لـ)(?![A-Za-z])', ' ', s).strip()
    E.set_forcevar(_fv)
    _nnum, _rule = None, None
    if kind == 'int':
        _nreq = False
        _mn = re.search(r'(?i)(?:with\s+|بـ?\s*)?\bn\s*=\s*(\d{1,3})\b', s)
        if _mn:
            _nnum = int(_mn.group(1)); _nreq = True; s = (s[:_mn.start()] + ' ' + s[_mn.end():])
        if re.search(r'(?i)\bsimpson\b|سمبسون', s):
            _rule = 'simpson'; s = re.sub(r'(?i)\bsimpson\b|سمبسون', ' ', s)
        elif re.search(r'(?i)trapezoid(al)?|شبه\s*المنحرف', s):
            _rule = 'trap'; s = re.sub(r'(?i)trapezoid(al)?|شبه\s*المنحرف', ' ', s)
        elif re.search(r'(?i)\bnumerical?\b|عددي', s):
            _rule = 'num'; s = re.sub(r'(?i)\bnumerical?\b|عددي', ' ', s)
        _dv = re.findall(r'(?<![A-Za-z_])d([a-zA-Z])(?![A-Za-z_(])', s)
        if _dv:
            E.set_forcevar(_dv[-1])
            s = re.sub(r'(?<![A-Za-z_])d[a-zA-Z](?![A-Za-z_(])', '', s)
    if kind == 'diff':
        order = 1
        if re.search(r'مرتين|ثاني|second', raw): order = 2
        if re.search(r'ثالث|third', raw): order = 3
        s = re.sub(r'(مرتين|المرتبة الثانية|الثانية|ثانية|second|الثالثة|ثالثة|third)', '', s).strip()
        return dict(route='diff', args=(s, order))
    if kind == 'int':
        def _int_ret(body, lo, hi):
            body = re.sub(r'(?i)^\s*(?:of|the)\s+', '', (body or '').strip())
            if _nreq or _rule:
                return dict(route='numint', args=(body, lo, hi, _nnum or 4, _rule))
            return dict(route='int', args=(body, lo, hi))
        m = re.match(r'^(?:from|من)\s*(.+?)\s*(?:to|الى|إلى)\s*(.+?)\s+(?:of|لـ|ل)\s+(.+)$', s)
        if m:
            _lo = re.sub(r'^[A-Za-z]\s*=\s*', '', m.group(1).strip())
            _hi = re.sub(r'^[A-Za-z]\s*=\s*', '', m.group(2).strip())
            return _int_ret(m.group(3).strip(), _lo, _hi)
        m = re.search(r'(?:من|from)\s*(.+?)\s*(?:الى|إلى|to)\s*(.+)$', s)
        if m:
            body = s[:m.start()].strip() or ''
            _lo = re.sub(r'^[A-Za-z]\s*=\s*', '', m.group(1).strip())
            _hi = re.sub(r'^[A-Za-z]\s*=\s*', '', m.group(2).strip())
            return _int_ret(body, _lo, _hi)
        m = re.match(r'^(-?[\w.]+)\s+(?:to|الى|إلى)\s+(-?[\w.]+)\s+(.+)$', s)
        if m and re.match(r'^-?[\d.]+$|^-?(?:pi|oo)$', m.group(1)) and re.match(r'^-?[\d.]+$|^-?(?:pi|oo)$', m.group(2)):
            return _int_ret(m.group(3), m.group(1), m.group(2))
        m = re.match(r'^_?\(?\s*(-?[\w.]+)\s*\)?\s*\^\s*\(?\s*(-?[\w.]+)\s*\)?\s+(.+)$', s)
        if m and re.match(r'^-?(?:[\d.]+|pi|oo)$', m.group(1)) and re.match(r'^-?(?:[\d.]+|pi|oo)$', m.group(2)):
            return _int_ret(m.group(3), m.group(1), m.group(2))
        return _int_ret(s, '', '')
    if kind == 'limit':
        _mm = re.search(r'^\s*\(?\s*([a-z])\s*,\s*([a-z])\s*\)?\s*(?:->|→|=>)\s*\(?\s*([^,()]+(?:\([^()]*\))?[^,()]*?)\s*,\s*([^()]+?(?:\([^()]*\))?[^()]*?)\s*\)?\s+(.+)$', s)
        if _mm:
            return dict(route='limit2', args=(_mm.group(5).strip(), _mm.group(1) + _mm.group(2), _mm.group(3), _mm.group(4)))
    if kind == 'limit':
        m = re.search(r'([a-z])\s*(?:->|→|=>|تقرب من|تقترب من|تؤول إلى|تؤول الى|عند|=)\s*([^\s]+)\s*(من اليمين|من اليسار)?', s)
        if m:
            body = (s[:m.start()] + ' ' + s[m.end():]).strip(' ,:')
            body = re.sub(r'(عندما|عند|لما|حينما)', '', body).strip()
            dr = ''
            _p2 = m.group(2)
            if m.group(3) is None and len(_p2) > 1 and _p2[-1] in '+-' and re.search(r'[0-9a-z)]$', _p2[:-1]):
                dr = _p2[-1]; return dict(route='limit', args=(body, _p2[:-1], dr, m.group(1)))
            if m.group(3):
                dr = '+' if m.group(3) == 'من اليمين' else '-'
            return dict(route='limit', args=(body, m.group(2), dr, m.group(1)))
        raise InputError("اكتب النهاية زي: lim x->2 (x^2-4)/(x-2)  أو  نهاية (x^2-4)/(x-2) عندما x تقرب من 2")
    if kind == 'taylor':
        _m = re.match(r'^(.*\S)\s+(-?\d+(?:\.\d+)?)\s+(\d+)$', s)
        if _m: return dict(route='taylor', args=(_m.group(1), _m.group(2), str(min(int(_m.group(3)), 30))))
    if kind in ('apart', 'together', 'conv', 'simplify', 'factor', 'expand', 'plot', 'taylor', 'crit', 'analyze', 'laplace', 'ilaplace', 'fourier', 'ztrans', 'iztrans', 'ftrans', 'iftrans'):
        return dict(route=kind, args=(s,))
    if kind == 'solve':
        return dict(route='solve', args=(s,))
    if kind in ('det', 'inv'):
        return dict(route='matrix', args=(kind, s, ''))
    # بدون كلمة مفتاحية
    s = rest
    if ARABIC.search(s):
        s = arabic_to_math(s)
    st = s.strip().replace('MATRIX|', 'MAT')
    st = re.sub(r'MAT\s+(?=\[)', 'MAT', st)
    _av = E.SESSION.get('ans')
    if isinstance(_av, sp.MatrixBase) and re.search(r'(?<![A-Za-z_0-9])Ans(?![A-Za-z_0-9])', st):
        _lit = 'MAT[' + ','.join('[' + ','.join(S(v) for v in _av.row(i_)) + ']' for i_ in range(_av.rows)) + ']'
        st = re.sub(r'(?<![A-Za-z_0-9])Ans(?![A-Za-z_0-9])', _lit, st)
        if re.fullmatch(r'MAT\[.*\]', st): return dict(route='matrix', args=('eval', st, ''))
    _ML = r'\[(?:\s*\[[^\[\]]*\]\s*,?)+\s*\]'
    if (st.startswith('[[') or re.search(_ML, st)) and not re.fullmatch(_ML, st):
        if re.search(_ML, st):
            return dict(route='matrix', args=('eval', re.sub(r'(?<!MAT)' + _ML, lambda m_: 'MAT' + m_.group(0), st), ''))
        raise InputError("⚠ مصفوفة ناقصة")
    if st.startswith('[['):
        M = _adv().parse_matrix(st)
        return dict(route='matrix', args=('det' if M.is_square else 'rref', st, ''), suggest=[dict(l=n_, k='matrix', a=st, b=n_) for n_ in ('det', 'inv', 'rank', 'rref', 'eig', 'transpose', 'lu', 'qr')])
    if '∂' in st or ('/' in st and 'd' in st):
        st = _odes().canon_deriv(st)
    if '=' in st and 'd' in st:
        st = _odes().fixdp(st)
    if '=' in st and (re.search(_ODE_DRE + r'|(?<![A-Za-z])d\d?[xyzt]\s*\)?\s*/', st) or re.search(r'(?<![A-Za-z])d\d?\(?([A-Za-z])\)?\s*/\s*\(?d\(?([A-Za-z])\)?(?![A-Za-z0-9(])', st)):
        raw_ = st
        st = _odes().diffnorm(st)
        return dict(route='ode_ivp' if _is_ivp(st) else 'ode', args=(raw_,) if _is_ivp(st) else (raw_, ''))
    if re.search(r"[a-z]'\s*=.*;", st):
        return dict(route='odesys', args=(st,))
    if _is_ivp(st) or re.search(r"y'|y''|y'''|y\s*\(x\)'", st) and '=' in st and not re.search(r"[a-z]'\s*=.*;", st):
        return dict(route='ode_ivp', args=(st,))
    if re.search(r"y'|y''|y\s*\(x\)'", st) and '=' in st:
        return dict(route='ode', args=(st, ''))
    _a = _assign(st, commit=False)
    if _a is not None: return dict(route='assign', args=(st,))
    st = _vsub(st)
    if re.search(r'(?i)^(c|p|ncr|npr)\(\d+\s*,\s*\d+\)$|^\d+!$', st.replace(' ', '')):
        return dict(route='comb', args=(st,))
    if re.match(r'^\s*[0-9A-Fa-f]+\s*\(\s*\d+\s*\)\s*(to|->|الى|إلى)\s*\d+\s*$', st):
        return dict(route='base', args=(st,))
    if _UNIT_HINT_RE.search(st) and not re.search(r'[xyz]\b', st) and _units().looks_like_units(st):
        return dict(route='units', args=(st,))
    if ';' in st and not re.search(r'[A-Za-z=<>≤≥]', st): raise InputError('⚠ ; من غير معادلات')
    if re.search(r'<=|>=|<|>|≤|≥', st) or '=' in st or ';' in st:
        return dict(route='solve', args=(st,))
    _ms = re.match(r'(?i)^\s*(?:stats|إحصاء|احصاء)\s+([\d\s.,;\-]+)$', st)
    if _ms: return dict(route='stats', args=(_ms.group(1).strip(),))
    if ',' in st and re.fullmatch(r'[\d\s.,\-]+', st):
        return dict(route='stats', args=(st,))
    # تعبير عادي
    obj = P(st)
    if not obj.free_symbols or obj.free_symbols <= {sp.Symbol('i')}:
        return dict(route='calc', args=(st,))
    return dict(route='overview', args=(st,), suggest=suggestions(st))

_VNAME = re.compile(r'^\s*([a-wA-W])\s*(?::=|=|→|->)\s*(.+?)\s*$')
def _vsub(st):
    """عوّض المتغيّرات المخزّنة (a=5) في النص قبل الحساب. كلمة معروفة (sin, pi, ...) ما بتتلمسش."""
    vs = E.SESSION.get('vars') or {}
    if not vs: return st
    def rep(m):
        w = m.group(0)
        if w in E.FUNCS or w in ('pi', 'oo', 'inf', 'Ans', 'ans', 'abs', 'Abs', 'exp', 'lambda', 'sqrt', 'cbrt', 'mod', 'to', 'from', 'integral', 'diff', 'solve', 'stats', 'int', 'lim', 'limit', 'sum', 'det', 'inv') or w in E.DEFS:
            return w
        if len(w) > 1 and not all(c in vs for c in w): return w
        return ''.join(('(' + str(vs[c]) + ')') if c in vs else c for c in w)
    return re.sub(r'(?<![A-Za-z_\\])[A-Za-z]+(?![A-Za-z_(])', rep, st)

def _assign(st, commit=True):
    m = _VNAME.match(st)
    if not m or re.search(r'[<>≤≥]|==', st) or ';' in st: return None
    name, rhs = m.group(1), m.group(2)
    if re.search(r'=', rhs): return None
    try:
        v = P(_vsub(rhs))
    except Exception:
        return None
    if v.free_symbols or v.has(sp.zoo, sp.nan, sp.oo, -sp.oo): return None
    v = sp.nsimplify(v) if v.is_Float else sp.simplify(v)
    if commit:
        E.SESSION.setdefault('vars', {})[name] = v
    return dict(ok=True, title="تخزين متغيّر", steps=[], result=f"{name} = {S(v)}", check="")


def _doit_budget(v, secs=6):
    """تقييم رمزي (doit) بسقف وقت: تكاملات/مجاميع صعبة ممكن تعلّق — عند السقف نسيب الصيغة زي ما هي والناتج الرقمي بيتجاب بـ N."""
    res, err = E._run_capped(v.doit, secs)
    if err == 'timeout':
        return v
    if err is not None:
        if isinstance(err, Exception):
            log_suppressed(_LOG, "_doit_budget", err)
            return v
        raise err
    return res

def calc(text):
    v = P(text)
    if sp.Symbol('i') in v.free_symbols and v.free_symbols <= {sp.Symbol('i')}:
        v = v.subs(sp.Symbol('i'), sp.I)
    if not v.free_symbols and v.has(sp.Integral, sp.Sum, sp.Product, sp.Limit, sp.Derivative):
        v = _doit_budget(v)
    if v.has(sp.I) and not v.free_symbols - {sp.I}:
        ex = sp.expand(v)
        if ex.has(sp.Pow) or ex.has(sp.exp):
            try:
                ex = ex.replace(lambda e_: e_.is_Pow and not e_.exp.is_Rational, lambda e_: sp.exp(e_.exp * sp.log(e_.base)))
                ex = sp.simplify(sp.expand_complex(ex))
            except Exception: pass
    else: ex = sp.simplify(v)
    st = [f"نحسب القيمة: {S(v)}"]
    dec = complex(sp.N(ex, 15))
    if S(ex) != S(v):
        st.append(f"القيمة الدقيقة: {S(ex)}")
    res = S(ex)
    r = dict(ok=True, title="حساب", steps=st, result=res, check="")
    _n = sp.N(ex, 15)
    if _n.is_real and not ex.is_Integer:
        r['decimal'] = _decfmt(_n)
    if re.fullmatch(r'\s*\d{2,15}\s*', text) and ex.is_Integer:
        try:
            _f = sp.factorint(int(ex)); _tau = 1
            for _e in _f.values(): _tau *= (_e + 1)
            _sec = []
            if len(_f) == 1 and list(_f.values())[0] == 1: _sec.append(dict(title="عدد أولي", value="✓"))
            else: _sec.append(dict(title="عوامل أولية", latex=_adv()._nf_tex(_f)))
            _sec.append(dict(title="عدد القواسم", value=str(_tau)))
            r['sections'] = _sec
        except Exception:
            pass
    return r

def overview(text, quick=False, only=None):
    f = P(text)
    # استدعاء دالة معرّفة جسمها تكامل محدد (زي L(t^2)) بيرجع Integral — قيّمه بنفس مسار
    # التكامل العادي (مع افتراض الثوابت موجبة لو لزم) بدل ما يظهر خام من غير قيمة.
    _forig = f
    _osteps = []
    _risteps = []
    # أي تكامل محدد جوه الناتج (من استدعاء دالة معرّفة زي L(t^2)) يتقيّم بنفس مسار التكامل
    # العادي — بما فيه افتراض الثوابت موجبة — بدل ما يفضل خام من غير قيمة.
    if isinstance(f, sp.Basic) and f.has(sp.Integral):
        for _it in list(f.atoms(sp.Integral)):
            if not (len(_it.limits) == 1 and len(_it.limits[0]) == 3):
                continue
            try:
                _fv0 = E.get_forcevar()
                E.set_forcevar(str(_it.variables[0]))
                try:
                    _ri, _rei = E._run_capped(lambda q=_it: E.integral(str(q.function), str(q.limits[0][1]), str(q.limits[0][2])), 10)
                finally:
                    E.set_forcevar(_fv0)
                if _rei is None and _ri and _ri.get('ok'):
                    _rs = str(_ri.get('result', '')).split('≈')[0].strip()
                    if 'Integral' not in _rs and _rs:
                        _ev = P(_rs)
                        if _ev is not None and not _ev.has(sp.Integral):
                            f = f.subs(_it, _ev) if f != _it else _ev
                            _risteps.extend(_ri.get('steps') or [])
            except Exception:
                pass
    if f != _forig:
        _osteps.append("استدعاء الدالة المعرّفة: " + text.strip() + " = " + S(_forig))
        _osteps.extend(_risteps)
    # لو فضل تكامل محدد من غير قيمة بعد المحاولة: نقولها بوضوح بدل ما يتعرض خام من غير كلام.
    if isinstance(f, sp.Basic) and f.has(sp.Integral):
        _left = [_it for _it in f.atoms(sp.Integral) if len(_it.limits) == 1 and len(_it.limits[0]) == 3]
        if _left:
            _it0 = _left[0]
            _osteps.append("التكامل بعد التعويض: ∫ " + S(_it0.function) + " d" + str(_it0.variables[0]) + " من " + S(_it0.limits[0][1]) + " إلى " + S(_it0.limits[0][2]))
            _osteps.append("⚠ تعذّر التقييم الرمزي → التكامل إما متباعد على الفترة دي أو مالوش صيغة مغلقة")
            return dict(ok=True, title="نظرة شاملة على: " + S(_forig), steps=_osteps,
                        result="⚠ مقدرتش أحسب التكامل الناتج — التفاصيل في الخطوات", check="",
                        sections=[], suggest=suggestions(text), kind='overview')
    secs = []
    import time as _tm
    _t0 = _tm.time()
    if only is None or only == 0 or quick:
        _sv, _ = E._run_capped(lambda: sp.simplify(f), 0.7 if quick else 2)
    else:
        _sv = None
    SF = f if _sv is None else _sv
    _cnt = [0]
    if quick:
        r = dict(ok=True, title="نظرة شاملة على: " + S(_forig), steps=_osteps, result=S(SF), check="", sections=[], suggest=suggestions(text), kind='overview', pending_ov=True, ov_arg=text, ov_n=(7 if f.has(x) else 5))
        try: r['latex'] = fixtex(sp.latex(SF))
        except Exception: pass
        return r
    def add(title, fn):
        _i = _cnt[0]; _cnt[0] += 1
        if only is not None and _i != only: return
        if _tm.time() - _t0 > 7:
            secs.append(dict(title=title, value="⏱ وقت طويل")); return
        try:
            val, _ex = E._run_capped(fn, 1.5)
            if _ex == 'timeout':
                secs.append(dict(title=title, value="⏱ وقت طويل")); return
            if isinstance(_ex, BaseException): return
            sec = dict(title=title, value=val)
            try:
                core = re.sub(r'\s*\+\s*C$', '', str(val))
                if re.fullmatch(r"[A-Za-z0-9_\s+\-*/^().·√∞π,]+", core):
                    sec['latex'] = fixtex(sp.latex(PR(core))) + (' + C' if str(val).endswith('+ C') else '')
            except Exception:
                pass
            secs.append(sec)
        except Exception:
            pass
    add("الصورة المبسطة", lambda: S(SF))
    add("المشتقة", lambda: S(sp.simplify(sp.diff(f, x))) if f.has(x) else S(sp.simplify(sp.diff(f, sorted(f.free_symbols, key=str)[0]))))
    def integ():
        F = sp.integrate(f, x if f.has(x) else sorted(f.free_symbols, key=str)[0])
        if F.has(sp.Integral): raise ValueError
        return S(sp.simplify(F)) + " + C"
    add("التكامل غير المحدد", integ)
    add("الجذور (f = 0)", lambda: " ، ".join(S(q) for q in sp.solve(f, x))[:200] or None)
    def lim_inf():
        v = sp.limit(f, x, sp.oo)
        if v.has(sp.I) or v.has(sp.AccumBounds) or v.has(sp.nan):
            return "مش موجودة (الدالة مش معرّفة عند ∞)"
        return S(v)
    add("النهاية عند ∞", lim_inf)
    try:
        from sympy.calculus.util import continuous_domain, function_range
        fx = f if f.has(x) else None
        if fx is not None:
            def dom():
                D = sp.S.Reals
                for e in fx.atoms(sp.asin, sp.acos):
                    D = D.intersect(sp.solveset(sp.Abs(e.args[0]) <= 1, x, sp.S.Reals))
                for e in fx.atoms(sp.log):
                    D = D.intersect(sp.solveset(e.args[0] > 0, x, sp.S.Reals))
                for e in fx.atoms(sp.Pow):
                    if e.exp.is_Rational and e.exp.q % 2 == 0 and e.exp > 0:
                        D = D.intersect(sp.solveset(e.base >= 0, x, sp.S.Reals))
                return S(D.intersect(continuous_domain(fx, x, sp.S.Reals)))
            add("المجال (Domain)", dom)
            add("المدى (Range)", lambda: S(function_range(fx, x, continuous_domain(fx, x, sp.S.Reals))))
    except Exception:
        pass
    r = dict(ok=True, title="نظرة شاملة على: " + S(_forig), steps=_osteps, result=S(SF), check="", sections=secs, suggest=suggestions(text), kind='overview', ov_n=_cnt[0])
    try:
        r['latex'] = fixtex(sp.latex(SF))
    except Exception:
        pass
    return r

def preview(text):
    try:
        raw = text.strip()
        if not raw:
            return dict(ok=True, latex='')
        try:
            sm = smart(raw)
            if sm.get('route') in ('diff', 'int', 'limit', 'simplify', 'apart', 'together', 'factor', 'expand', 'taylor', 'crit', 'laplace'):
                ex = P(sm['args'][0])
                lt = fixtex(sp.latex(ex))
                if sm['route'] == 'limit' and len(sm['args']) > 1:
                    lt = r'\lim_{' + (sm['args'][3] if len(sm['args']) > 3 else 'x') + r' \to ' + sp.latex(P(sm['args'][1])) + '} ' + lt
                return dict(ok=True, latex=lt)
            if sm.get('route') in ('ode', 'ode_ivp'):
                lt = _odes().preview_tex(sm['args'][0])
                if lt: return dict(ok=True, latex=lt)
        except Exception:
            pass
        kind, rest = strip_kw(raw)
        if kind == 'int':
            rest = re.split(r'\s+(?:من|from)\s', rest)[0]
            rest = re.sub(r'\s*d[a-z]\s*$', '', rest.strip())
        elif kind == 'diff':
            rest = re.split(r'\s+(?:بالنسبة|wrt)\s', rest)[0]
        s = arabic_to_math(rest) if ARABIC.search(rest) else rest
        if '=' in s and not re.search(r'<=|>=', s):
            parts = [q for q in re.split(r';', s)]
            ls = []
            for p_ in parts:
                if '=' in p_:
                    l_, r_ = p_.split('=', 1)
                    ls.append(sp.latex(P(l_)) + '=' + sp.latex(P(r_)))
                else:
                    ls.append(sp.latex(P(p_)))
            return dict(ok=True, latex=r' \;;\; '.join(ls))
        if s.strip().startswith('[['):
            return dict(ok=True, latex=sp.latex(_adv().parse_matrix(s)))
        if _UNIT_HINT_RE.search(s) and _units().looks_like_units(s):
            return dict(ok=True, latex=r'\text{' + s.replace('_', ' ') + '}')
        if re.search(r'<=|>=|<|>', s):
            return dict(ok=True, latex=s.replace('<=', r'\le ').replace('>=', r'\ge '))
        obj = P(s)
        return dict(ok=True, latex=fixtex(sp.latex(obj)))
    except InputError as e:
        return dict(ok=False, err=str(e))
    except Exception as e:
        return dict(ok=False, err=E.explain_error(text, e))

# ------------------------------------------------------------ تنفيذ
def auto_curves(route, args, r):
    """رسم تلقائي في صفحة التفاصيل: الدالة (والتكامل/المشتقة/منطقة التظليل) لما تكون دالة في x بس."""
    if not r.get('ok') or r.get('curves') or route not in ('int', 'diff', 'limit'):
        return
    f = P(args[0])
    if f.free_symbols - {x} or not f.free_symbols:
        return
    lo, hi, shade, expr = -6.0, 6.0, None, None
    if route == 'int':
        b, c = (args[1] if len(args) > 1 else ''), (args[2] if len(args) > 2 else '')
        if b and c:
            try:
                A_, B_ = float(sp.N(P(str(b)))), float(sp.N(P(str(c))))
                if math.isfinite(A_) and math.isfinite(B_) and B_ > A_:
                    w = (B_ - A_) or 1.0
                    lo, hi, shade = A_ - 0.4 * w, B_ + 0.4 * w, (A_, B_)
            except Exception:
                pass
            expr = str(args[0])
        else:
            res = re.sub(r'\s*\+\s*C$', '', str(r.get('result', ''))).replace('·', '*')
            expr = str(args[0]) + (('; ' + res) if res and len(res) < 200 else '')
    elif route == 'diff':
        expr = str(args[0]) + '; ' + str(r.get('result', '')).replace('·', '*') if len(str(r.get('result', ''))) < 200 else str(args[0])
    else:
        try:
            p0 = float(sp.N(P(str(args[2] if len(args) > 2 else args[1]))))
            if math.isfinite(p0): lo, hi = p0 - 3, p0 + 3
        except Exception:
            pass
        expr = str(args[0])
    pl = E.plot(expr, lo, hi)
    cur = pl.get('curves') or []
    if not cur: return
    if len(cur) > 1 and route == 'int': cur[1]['dash'] = True
    r['curves'] = cur
    if shade: r['shade'] = dict(lo=shade[0], hi=shade[1], curve=0)


def _la_route(op, a, b=''):
    import la
    if not op and ('MAT[' in (a or '') or 'MATRIX|' in (a or '')): op = 'eval'
    def lit(x):
        x = (x or '').strip()
        if 'MAT[' in x or 'MATRIX|' in x: return x
        _adv_mod = _adv()
        return 'MAT' + _adv_mod.MS(_adv_mod.parse_matrix(x))
    if op in ('det', 'inv', 'rref', 'rank', 'eig', 'transpose', 'trace', 'lu', 'qr') and not b and 'MAT' not in a:
        return la.run(op, lit(a))
    t = lit(a) + ((',' + lit(b)) if b else '')
    return la.run(op, t)


def exec_route(route, args, kind_hint=None):
    if route == 'diffat':
        return E.derivative_at(args[0], args[1]), 'diff', args[0]
    if route == 'diff':
        return E.derivative(args[0], int(args[1])), 'diff', args[0]
    if route == 'numint':
        body, lo, hi, n_, rule_ = args
        r = E.numeric_integral(body, lo, hi, n_, rule_)
        if not r:
            r = E.integral(body, lo, hi)
        return r, 'int', body
    if route == 'int':
        a, b, c = args
        r = E.integral(a, b or None, c or None)
        if not r.get('ok') and b:
            try:
                f = P(a); v = sp.Integral(f, (E.autovar(f), P(b), P(c))).evalf(15)
                r = dict(ok=True, title="تكامل محدد (عددي)", steps=r.get('steps', []) + ["الحل الرمزي مش متاح، فبنحسب التكامل عددياً (mpmath)"], result="≈ " + str(v), check="حل تقريبي")
            except Exception:
                pass
        return r, 'int', a
    if route == 'series':
        return E.series_sum(*args), 'series', args[0]
    if route == 'routine':
        return _routine_exec(*args), 'routine', args[1]
    if route == 'partial':
        return E.partial_ops(args[1], args[0], args[2].split(',') if args[2] else None), 'diff', args[0]
    if route == 'limit2':
        return E.limit_multi(args[0], (args[1][0], args[1][1]), (args[2], args[3])), 'limit', args[0]
    if route == 'limit':
        a, b, c = args[:3]
        return E.limit(a, b, c, args[3] if len(args) > 3 else None), 'limit', a
    if route == 'simplify': return E.simplify(args[0]), 'simplify', args[0]
    if route == 'apart':
        import pf; return pf.apart_steps(args[0]), 'apart', args[0]
    if route == 'together':
        import pf; return pf.together_steps(args[0]), 'together', args[0]
    if route == 'factor': return _adv().factor_expand('factor', args[0]), 'factor', args[0]
    if route == 'expand': return _adv().factor_expand('expand', args[0]), 'expand', args[0]
    if route == 'solve': return _adv().solve_any(args[0]), 'solve', args[0]
    if route == 'taylor':
        n = args[2] if len(args) > 2 else 5
        return E.taylor(args[0], args[1] if len(args) > 1 else '0', n), 'taylor', args[0]
    if route == 'crit': return E.critical(args[0]), 'crit', args[0]
    if route == 'analyze': return E.analyze(args[0]), 'analyze', args[0]
    if route == 'laplace': return _trans().laplace(args[0]), 'laplace', args[0]
    if route == 'ilaplace': return _trans().ilaplace(args[0]), 'ilaplace', args[0]
    if route == 'ztrans': return _trans().ztransform(args[0]), 'ztrans', args[0]
    if route == 'iztrans': return _trans().ztransform(args[0], True), 'iztrans', args[0]
    if route == 'ftrans': return _trans().ftransform(args[0]), 'ftrans', args[0]
    if route == 'iftrans': return _trans().ftransform(args[0], True), 'iftrans', args[0]
    if route == 'fourier': return _adv().fourier(args[0]), 'fourier', args[0]
    if route == 'matrix': return _la_route(*args), 'matrix', args[1]
    if route == 'ode_ivp': return _odes().solve_ode(args[0]), 'ode', args[0]
    if route == 'odesolve': return _odes().solve_ode(args[0]), 'ode', args[0]
    if route == 'conv': return _trans().convolution(args[0]), 'laplace', args[0]
    if route == 'ode': return _odes().solve_ode(args[0] + (', ' + args[1] if len(args) > 1 and args[1] else '')), 'ode', args[0]
    if route == 'odesys': return _odes().solve_system(args[0]), 'odesys', args[0]
    if route == 'comb': return _adv().comb(args[0]), 'comb', args[0]
    if route == 'ctrl': return _ctrl().run(args[0], args[1]), 'ctrl', args[1]
    if route == 'numfacts': return _adv().numfacts(args[0], int(args[1])), 'numfacts', args[1]
    if route == 'base': return _adv().base_conv(args[0]), 'base', args[0]
    if route == 'units':
        _u = _units()
        try:
            return _u.evaluate(args[0]), 'units', args[0]
        except _u.UnitError as e:
            raise InputError(str(e))
    if route == 'stats': return _adv().stats(args[0]), 'stats', args[0]
    if route == 'assign': return _assign(args[0]), 'assign', args[0]
    if route == 'calc': return calc(args[0]), 'calc', args[0]
    if route == 'overview': return overview(args[0], True), 'overview', args[0]
    if route == 'ovsec': return overview(args[0], False, int(args[1]) if len(args) > 1 and str(args[1]).isdigit() else None), 'overview', args[0]
    if route == 'plot':
        return plot_ext(args[0], args[1] if len(args) > 1 and args[1] else -10, args[2] if len(args) > 2 and args[2] else 10, json.loads(args[3]) if len(args) > 3 and args[3] else {}), 'plot', args[0]
    raise InputError("عملية غير معروفة")

def _label(msg):
    m = str(msg or '')
    if re.search(r'خانة|□', m): return '□ خانة فاضية'
    if 'الأقواس' in m and 'فاضية' not in m: return '⚠ الأقواس'
    if re.search(r'محتاجة قيمة', m): return '⚠ ( ) فاضية'
    if 'ناقصة' in m: return '⚠ ناقص'
    if 'علامتين' in m: return '⚠ علامتين'
    mm = re.search(r'تقصد\s+([A-Za-z0-9_]+)', m)
    if mm: return '؟ ' + mm.group(1) + '(…)'
    if re.search(r'وقت طويل|اتوقفت|أخد وقت|أخدت وقت', m): return '⏱ وقت طويل'
    if re.search(r'مقدرتش ألاقي دالة أولية', m): return '∄ مفيش دالة أولية'
    if 'مفيش صيغة مغلقة للمجموع' in m: return '∄ مفيش صيغة مغلقة للمجموع'
    if re.search(r'مقدرتش أحسب التكامل|مفيش صيغة مغلقة', m): return '∄ مفيش دالة أولية'
    if 'وحدات' in m or 'وحدة' in m: return '⚠ وحدات'
    if 'متباعد' in m: return 'متباعد'
    if 'غير معرّف' in m: return 'غير معرّف'
    if m.strip().startswith('⚠') and len(m.strip()) < 40 and 'تعذّر' not in m: return m.strip().split('  ')[0]
    if 'دالة تحويل' in m or 'دالة كسرية' in m: return '⚠ دالة التحويل'
    if 'المعادلتين' in m: return '⚠ المعادلتان'
    if 'درجة المقام' in m: return '⚠ درجة المقام'
    if 'المتغيرات x و y' in m: return '⚠ المتغيرات'
    if 'الدرجة كبيرة' in m: return '⚠ درجة كبيرة'
    if 'العدد كبير جداً' in m: return '⚠ عدد كبير'
    if 'عدد صحيح موجب' in m: return '⚠ عدد صحيح موجب'
    if 'الأس كبير' in m: return '⚠ الأس كبير'
    if 'det = 0' in m or 'det=0' in m: return '⚠ det = 0 (مفيش معكوس)'
    if 'التقطير' in m or 'not diagonalizable' in m: return '⚠ مش قابلة للتقطير'
    if 'مفيش حل' in m: return '∄ مفيش حل'
    return '⚠ تعذّر الحساب'

def _terse(out):
    """ممنوع أي جمل شرح: أخطاء وملاحظات اتحولت لعناوين قصيرة"""
    if not out.get('ok'):
        out['err_raw'] = str(out.get('result') or '') + ' ' + str(out.get('check') or '')
        out['result'] = _label(out['err_raw']); out['check'] = ''; out['title'] = ''
        return out
    chk = str(out.get('check') or '')
    if '⚠' in chk: out['check'] = '⚠ مش متأكد'
    elif 'مركب' in chk: pass
    elif '✓' in chk or 'تحقق' in chk: out['check'] = '✓'
    else: out['check'] = ''
    r = out.get('result')
    if isinstance(r, str):
        if r.startswith('التكامل متباعد'): out['result'] = 'التكامل متباعد'
        elif r.startswith('غير معرّف'): out['result'] = 'غير معرّف'
    return out

def _roots_tex(out):
    """Multi-root solve results: one typeset root per line plus a decimal approximation (numerically checked)."""
    r = out.get('result')
    if not (out.get('ok') and out.get('kind') == 'solve' and isinstance(r, str) and ' ، ' in r): return
    parts = r.split(' ، ')
    rows = []
    for p in parts:
        m = re.fullmatch(r'\s*([A-Za-z]\w*)\s*(=|≈)\s*(.+)', p)
        if not m: return
        v, sep = m.group(1), m.group(2)
        if sep == '≈':
            # جذور عددية تقريبية: القيمة المعروضة هي نفسها الناتج، تُنسَّق كما هي.
            t = m.group(3).replace('−', '-').replace('·', '*').replace(' ', '')
            t = re.sub(r'(?<![A-Za-z])i(?![A-Za-z])', 'I', t)
            z = complex(sp.N(sp.sympify(t, locals={'I': sp.I}), 15))
            if abs(z.imag) < 1e-12 * max(1, abs(z.real)): dec = '%.8g' % z.real
            else: dec = '%.8g %s %.8g i' % (z.real, '+' if z.imag >= 0 else '-', abs(z.imag))
            rows.append((v, dec.replace('-', '{-}'), dec, True))
            continue
        v, e = v, PR(m.group(3))
        tx = fixtex(sp.latex(e))
        z = complex(sp.N(e.subs(sp.Symbol('i'), sp.I), 15))
        if abs(z.imag) < 1e-12 * max(1, abs(z.real)): dec = '%.8g' % z.real
        else: dec = '%.8g %s %.8g i' % (z.real, '+' if z.imag >= 0 else '-', abs(z.imag))
        if len(tx) > 400: tx = r'\text{(see decimal)}'
        rows.append((v, tx, dec, False))
    lines = []
    for i, (v, tx, dec, apx) in enumerate(rows):
        lines.append(v + '_{' + str(i + 1) + '} = ' + tx)
        if not apx and not re.fullmatch(r'-?\d+', tx.replace(' ', '')) and not re.fullmatch(r'-?\\frac\{\d+\}\{\d+\}', tx.replace(' ', '')):
            lines.append(r'\quad\approx ' + dec.replace('-', '{-}'))
    out['rootsTex'] = r'\begin{array}{l}' + r' \\ '.join(lines) + r'\end{array}'
    out['roots'] = [dict(v=v, dec=dec) for v, tx, dec, apx in rows]
    out.pop('decimal', None)

_ANS_RE = re.compile(r'(?<![A-Za-z_0-9])ans(?![A-Za-z_0-9])', re.I)

def _uses_ans(a, b, c, d):
    for s_ in (a, b, c, d):
        if s_ and _ANS_RE.search(str(s_)):
            return True
    return False

def _cache_key(kind, a="", b="", c="", d="", include_curves=True):
    ans_key = str(SESSION['ans']) if _uses_ans(a, b, c, d) else ''
    return (
        kind, a, b, c, d,
        SESSION['angle'],
        ans_key,
        tuple(sorted((k, str(v[1])) for k, v in E.DEFS.items())),
        tuple(sorted((k, str(v)) for k, v in ROUTINES.items())),
        tuple(sorted((k, str(v)) for k, v in (E.SESSION.get('vars') or {}).items())),
        bool(include_curves),
    )

def _cache_lookup(key, kind, live=False):
    with _LOCK:
        if key in _CACHE:
            entry = _CACHE.pop(key)
            _CACHE[key] = entry
            if isinstance(entry, tuple):
                s, ans_res = entry
            else:
                s, ans_res = entry, None
            if kind == 'smart' and not live and ans_res:
                try:
                    SESSION['ans'] = _ans_value(ans_res)
                except Exception:
                    pass
            return s
        _fc = _FAILCACHE.get(key)
        if _fc is not None and (time.time() - _fc[1]) < 600:
            return _fc[0]
    return None

def run(kind, a="", b="", c="", d="", include_curves=True):
    if kind != 'smart' and kind not in ('live', 'overview', 'ovsec'): E.set_forcevar(None)
    key = _cache_key(kind, a, b, c, d, include_curves)
    cached = _cache_lookup(key, kind, getattr(_TL, 'live', False))
    if cached is not None:
        return cached
    try:
        out = _run(kind, a, b, c, d, include_curves=include_curves)
    except InputError as e:
        out = dict(ok=False, title="خطأ في المدخل", steps=[], result=str(e), check="", error=True)
    except Exception as e:
        _umod = sys.modules.get('units')
        if _umod is not None and isinstance(e, _umod.UnitError):
            out = dict(ok=False, title="خطأ في الوحدات", steps=[], result=str(e), check="", error=True)
        else:
            out = dict(ok=False, title="مقدرتش أحل المسألة دي", steps=[], result="جرّب تبسّط المسألة أو راجع الكتابة. (" + type(e).__name__ + ": " + str(e)[:70] + ")", check="", error=True)
    _m = re.fullmatch(r'\(-(\d+(?:\.\d+)?)\)(?:\^|\*\*)\(1/(\d+)\)', a.replace(' ', '')) if kind == 'smart' else None
    if _m and int(_m.group(2)) % 2 == 1 and out.get('ok'):
        _b, _k = sp.Rational(_m.group(1)), int(_m.group(2))
        _real = -sp.real_root(_b, _k); _pr = sp.N((-_b) ** sp.Rational(1, _k), 10)
        out['check'] = "حقيقي = %s ، مركب = %s" % (S(_real), str(_pr).replace('*I', 'i'))
    if out.get('ok') and isinstance(out.get('result'), str) and re.search(r'(?<![A-Za-z])(zoo|nan)(?![A-Za-z])', out['result']):
        if out['result'].startswith('التكامل متباعد'): out['result'] = 'التكامل متباعد (مفيش قيمة محدودة)'
        else: out['result'] = 'غير معرّف (قسمة على صفر أو خارج مجال الدالة)'
        out.pop('latex', None); out.pop('decimal', None)
    elif out.get('ok') and isinstance(out.get('latex'), str) and re.search(r'\\tilde\{\\infty\}|\\text\{NaN\}|NaN', out['latex']):
        out['latex'] = ''; out['result'] = 'غير معرّف (قسمة على صفر أو خارج مجال الدالة)'
    try: _roots_tex(out)
    except Exception: out.pop('rootsTex', None)
    if kind not in ('check', 'practice_hint', 'practice_reveal'):
        out = _terse(out)
    if kind == 'smart' and not (isinstance(out.get('result'), str) and out['result'].strip()):
        out['result'] = 'مفيش ناتج للعملية دي. جرّب تكتب المسألة بشكل تاني.' if not out.get('ok') else 'النتيجة في الخطوات'
        out['latex'] = ''
    if isinstance(out, dict):
        out.pop('_sympy_ctx', None)
    s = json.dumps(out, ensure_ascii=False, default=str)
    if out.get('ok') and kind not in ('practice',) and out.get('kind') != 'assign' and out.get('title') != "تخزين متغيّر":
        ans_res = out['result'] if (kind == 'smart' and out.get('result') and not out.get('curves')) else None
        with _LOCK:
            while len(_CACHE) > 200: _CACHE.pop(next(iter(_CACHE)))
            _CACHE[key] = (s, ans_res)
            _FAILCACHE.pop(key, None)
    elif kind == 'smart' and not out.get('ok'):
        with _LOCK:
            while len(_FAILCACHE) > 100: _FAILCACHE.pop(next(iter(_FAILCACHE)))
            _FAILCACHE[key] = (s, time.time())
    return s

def _run(kind, a, b, c, d, include_curves=True):
    if kind == 'settings':
        o = json.loads(a or '{}')
        SESSION['angle'] = o.get('angle', 'rad')
        return dict(ok=True, title='', steps=[], result='')
    if kind == 'defs':
        DEFS.clear()
        for line in json.loads(a or '[]'):
            try: E.define(line)
            except Exception: pass
        return dict(ok=True, title='', steps=[], result='')
    if kind == 'preview':
        return preview(a)
    if kind == 'smart':
        res = smart(a)
        if 'route' not in res:
            return finalize(res, res.get('kind', 'smart'), a)
        r, k, aa = exec_route(res['route'], res['args'])
        r = finalize(
            r,
            k,
            aa,
            res['args'][1] if len(res['args']) > 1 else '',
            res['args'][2] if len(res['args']) > 2 else '',
            res['args'][3] if len(res['args']) > 3 else '',
        )
        if 'suggest' in res: r['suggest'] = res['suggest']
        r['kind'] = k
        r['input'] = a
        try:
            if r.get('ok') and r.get('result') and not r.get('curves') and not getattr(_TL, 'live', False):
                SESSION['ans'] = _ans_value(r['result'])
        except Exception:
            pass
        if include_curves:
            try: auto_curves(res['route'], res['args'], r)
            except Exception: pass
        return r
    # أنواع مباشرة من النماذج
    if kind == 'diff':
        r, k, aa = exec_route('diff', (a, int(b or 1)))
    elif kind == 'limit': r, k, aa = exec_route('limit', (a, b, c))
    elif kind == 'int': r, k, aa = exec_route('int', (a, b, c))
    elif kind == 'multi':
        spec = json.loads(b)
        if isinstance(spec, dict):
            coord = spec.get('coord', 'cart')
            if coord != 'cart':
                r, k, aa = _adv().multi_coords(a, spec['spec'], coord), 'multi', a
            else:
                r, k, aa = E.multi_integral(a, spec['spec']), 'multi', a
        else:
            r, k, aa = E.multi_integral(a, spec), 'multi', a
    elif kind == 'swap': r, k, aa = _adv().swap_order(a, json.loads(b)), 'multi', a
    elif kind == 'plot': r, k, aa = exec_route('plot', (a, b, c, d))
    elif kind == 'plot3d': r, k, aa = plot3d(a, b), 'plot3d', a
    elif kind == 'region': r, k, aa = region(b), 'region', a
    elif kind == 'ovsec': r, k, aa = exec_route('ovsec', (a, b))
    elif kind in ('apart', 'together', 'simplify', 'factor', 'expand', 'solve', 'crit', 'analyze', 'laplace', 'ilaplace', 'ztrans', 'iztrans', 'ftrans', 'iftrans', 'ode', 'odesys', 'comb', 'base', 'units', 'stats'):
        r, k, aa = exec_route('ode_ivp' if (kind == 'ode' and _is_ivp(a)) else kind, (a, b) if (kind == 'ode' and not _is_ivp(a)) else (a,))
    elif kind == 'taylor': r, k, aa = exec_route('taylor', (a, b or '0', c or 5))
    elif kind == 'matrix': r, k, aa = exec_route('matrix', (b, a, c))
    elif kind == 'grad': r, k, aa = E.gradient(a, b or 'x,y'), 'grad', a
    elif kind == 'tangent': r, k, aa = E.tangent(a, b), 'tangent', a
    elif kind == 'implicit': r, k, aa = E.implicit(a), 'implicit', a
    elif kind == 'series': r, k, aa = E.series_sum(a, b or '1', c or 'oo', d or 'n', False), 'series', a
    elif kind == 'product': r, k, aa = E.series_sum(a, b or '1', c or 'oo', d or 'n', True), 'series', a
    elif kind == 'area': r, k, aa = E.area(a, b, c, d), 'area', a
    elif kind == 'fourier': r, k, aa = _adv().fourier(a, b or 'pi', c or 3), 'fourier', a
    elif kind == 'vec': r, k, aa = _adv().vec(b, a, c or 'x,y,z'), 'vec', a
    elif kind == 'vecb': r, k, aa = _adv().vector_basic(b, a, c), 'vecb', a
    elif kind == 'complex': r, k, aa = _adv().complex_op(a), 'complex', a
    elif kind == 'line': r, k, aa = _adv().line_int(b, a, c, d.split('|')[0], d.split('|')[1], d.split('|')[2]), 'line', a
    elif kind == 'forces': r, k, aa = _adv().forces(a), 'forces', a
    elif kind == 'beam': r, k, aa = _adv().beam(a), 'beam', a
    elif kind == 'suvat': r, k, aa = _adv().suvat(a), 'suvat', a
    elif kind == 'proj': r, k, aa = _adv().projectile(a), 'proj', a
    elif kind == 'equiv': r, k, aa = _adv().equiv(a, b), 'equiv', a
    elif kind == 'practice': return finalize(_adv().practice(a), 'practice', a)
    elif kind == 'practice_hint': return _adv().practice_hint(a, b)
    elif kind == 'practice_reveal': return _adv().practice_reveal(a, b)
    elif kind == 'check': return _adv().check_answer(a, b, c)
    else:
        raise InputError("نوع غير معروف")
    return finalize(r, k, aa, b, c, d)


def _decfmt(n):
    try:
        f = float(n)
        if f == f and abs(f) != float('inf'): return "%.12g" % f
    except Exception: pass
    return str(sp.N(n, 12))

def _ans_value(txt):
    """قيمة Ans من نص النتيجة: مصفوفة [[..] ; [..]] تتحول لـ Matrix، وغير كده تتحلل كتعبير."""
    t0 = txt.split('|')[0].strip()
    if t0.startswith('[['):
        import adv
        return adv.parse_matrix(t0.replace(' ; ', ','))
    return PR(re.sub(r'\s*\+\s*C$', '', t0.split('،')[0].strip()))

_TL = threading.local()

def _commit_ans(res):
    try: SESSION['ans'] = _ans_value(str(res))
    except Exception: pass

def _clear_top_tls():
    _TL.__dict__.clear()
    E._TLS.__dict__.clear()
    E._TL.__dict__.clear()


_TOP_POOL = BoundedWorkerPool(
    "top",
    max_workers=4,
    deadline_exc=E._Deadline,
    cleanup=_clear_top_tls,
)


def run_limited(kind, a="", b="", c="", d="", secs=22, include_curves=True, request_token=None):
    if kind == 'commit':
        _commit_ans(a); return json.dumps(dict(ok=True, title='', steps=[], result='', check=''))
    """يشغّل run في خيط من حوض الخيوط ويوقفه فعلاً (استثناء داخل الخيط) لو عدّى الوقت، عشان ما يفضلش يستهلك المعالج.
    kind='live' = حساب تلقائي أثناء الكتابة: بيتلغي لو اتضغط = ، وأي فشل بيرجع صامت."""
    live = (kind == 'live')
    inner = 'smart' if live else kind
    if live and b in ('laplace', 'ilaplace', 'ftrans', 'iftrans', 'ztrans', 'iztrans'): inner = b; b = ''
    key = _cache_key(inner, a, b, c, d, include_curves)
    cached = _cache_lookup(key, inner, live)
    if cached is not None:
        if inner != 'smart' and inner not in ('live', 'overview', 'ovsec'): E.set_forcevar(None)
        return cached
    if not live:
        clean_max = (request_token - 1) if (request_token is not None and request_token > 0) else None
        precompute_clean(max_token=clean_max)

    def w():
        _TL.live = live
        try:
            return run(inner, a, b, c, d, include_curves=include_curves)
        finally:
            _TL.__dict__.pop('live', None)

    lst = _LIVE if live else _ACTIVE
    hlst = _LIVE_HANDLES if live else _ACTIVE_HANDLES

    def _on_start(handle):
        with _LOCK:
            lst.append(handle.thread)
            hlst.append(handle)

    def _on_finish(handle):
        with _LOCK:
            if handle.thread in lst:
                lst.remove(handle.thread)
            if handle in hlst:
                hlst.remove(handle)

    res, err, timed_out = _TOP_POOL.run(
        w,
        timeout=secs,
        deadline_exc=E._Deadline,
        grace_rounds=1,
        grace_timeout=2.0,
        request_token=request_token,
        on_start=_on_start,
        on_finish=_on_finish,
    )
    silent = json.dumps(dict(ok=False, live_skip=True, title='', steps=[], result='', check=''), ensure_ascii=False)
    if timed_out:
        if live: return silent
        return json.dumps(dict(ok=False, title="المسألة أخدت وقت طويل", steps=[], result="⏱ وقت طويل", check="", error=True), ensure_ascii=False)
    if err is not None and isinstance(err, E._Deadline):
        if live: return silent
        return json.dumps(dict(ok=False, title="اتوقفت", steps=[], result="■", check="", error=True), ensure_ascii=False)
    if err is not None:
        if live: return silent
        return json.dumps(dict(ok=False, title="مقدرتش أحل المسألة دي", steps=[], result="⚠ تعذّر الحساب", check="", error=True), ensure_ascii=False)
    return res


_LIVE = []
_ACTIVE = []
_LIVE_HANDLES = []
_ACTIVE_HANDLES = []


def precompute_clean(max_token=None):
    # قبل أي حساب عادي (مش live): يقتل خيوط live القديمة وأي خيط حساب يتيم،
    # زي ما بيحصل على الموبايل مع أول ضغطة بعد توقف الحساب المباشر.
    with _LOCK:
        live_handles = [
            h for h in _LIVE_HANDLES
            if h.is_active() and token_matches(h.request_token, max_token)
        ]
        active_tokens = {
            h.request_token for h in _ACTIVE_HANDLES
            if h.is_active() and h.request_token is not None
        }
    for h_ in live_handles:
        h_.interrupt(E._Deadline)
    E._kill_compute(max_token=max_token, exclude_tokens=active_tokens)


def cancel_all(max_token=None):
    """زرار الإيقاف: يوقف كل الحسابات الشغالة فعلاً ضمن الرمز المطلوب (استثناء داخل الخيوط)."""
    n = 0
    with _LOCK:
        active_handles = [
            h for h in _ACTIVE_HANDLES
            if h.is_active() and token_matches(h.request_token, max_token)
        ]
    for h in active_handles:
        if h.interrupt(E._Deadline) == 1:
            n += 1
    return n + E._kill_compute(max_token=max_token)
