# -*- coding: utf-8 -*-
"""Comprehensive verification suite for Component 1: Pedagogical Feynman Engine & Structured LaTeX."""

import json
import re
import sys

import api
import pedagogy

ARABIC_RE = re.compile(r'[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]')
EMOJI_RE = re.compile(r'[\U0001F300-\U0001FAFF\u2600-\u27BF]')

fails = 0


def check(cond, msg):
    global fails
    if not cond:
        fails += 1
        print('FAIL:', msg)


def run_smart(q):
    return json.loads(api.run_limited('smart', q, '', '', ''))


def check_invariants(label, r):
    check(r.get('ok') is True, f'{label}: ok not True ({r.get("result")})')
    prob = r.get('problemLatex', '')
    check(bool(prob), f'{label}: missing problemLatex')
    check(not ARABIC_RE.search(prob), f'{label}: Arabic in problemLatex: {prob}')

    v_pt = r.get('verificationPt', '')
    v_en = r.get('verificationEn', '')
    v_tex = r.get('verificationLatex', '')
    check(bool(v_pt) and bool(v_en), f'{label}: missing verificationPt/En')
    check('!' not in v_pt and '!' not in v_en, f'{label}: exclamation mark in verification prose')
    check(not EMOJI_RE.search(v_pt) and not EMOJI_RE.search(v_en), f'{label}: emoji in verification prose')
    check(not ARABIC_RE.search(v_pt) and not ARABIC_RE.search(v_en) and not ARABIC_RE.search(v_tex),
          f'{label}: Arabic in verification fields')

    steps = r.get('steps') or []
    check(len(steps) >= 1, f'{label}: expected at least 1 step')
    for i, s in enumerate(steps):
        en = s.get('en', '')
        check(en and en != 'Step', f'{label} step[{i}]: vague or empty en={en!r} (t={s.get("t")!r})')
        check(not ARABIC_RE.search(en), f'{label} step[{i}]: Arabic in en={en!r}')
        for k in ('formulaLatex', 'substitutionLatex', 'stepLatex', 'laymanPt', 'laymanEn'):
            val = s.get(k, '')
            check(not ARABIC_RE.search(val), f'{label} step[{i}].{k}: Arabic leaked: {val!r}')
        lp, le = s.get('laymanPt', ''), s.get('laymanEn', '')
        check(bool(lp) and bool(le), f'{label} step[{i}]: empty laymanPt/En for rule={en!r}')
        check('!' not in lp and '!' not in le, f'{label} step[{i}]: exclamation mark in layman prose')
        check(not EMOJI_RE.search(lp) and not EMOJI_RE.search(le), f'{label} step[{i}]: emoji in layman prose')


# ---------------------------------------------------------------------------
# 1. Deterministic ascii_math_to_latex unit checks
# ---------------------------------------------------------------------------
check(
    pedagogy.ascii_math_to_latex("(e^u)' = e^u·u'") == r"\frac{d}{dx}\left(e^{u}\right) = e^{u}\cdot u'",
    f"ascii_math_to_latex (e^u)' got: {pedagogy.ascii_math_to_latex('(e^u)\' = e^u·u\'')!r}",
)
check(
    pedagogy.ascii_math_to_latex("(exp(x))' = exp(x)") == r"\frac{d}{dx}\left(e^{x}\right) = e^{x}",
    f"ascii_math_to_latex (exp(x))' got: {pedagogy.ascii_math_to_latex('(exp(x))\' = exp(x)')!r}",
)
check(
    r'\sqrt{' in pedagogy.ascii_math_to_latex('sqrt(x+1)'),
    f"ascii_math_to_latex sqrt got: {pedagogy.ascii_math_to_latex('sqrt(x+1)')!r}",
)
check(
    pedagogy.ascii_math_to_latex('± √Δ)/(2a)') == r'x = \frac{-b \pm \sqrt{\Delta}}{2a}',
    f"ascii_math_to_latex broken quadratic got: {pedagogy.ascii_math_to_latex('± √Δ)/(2a)')!r}",
)
check(
    pedagogy.ascii_math_to_latex('Δ = b² - 4ac') == r'\Delta = b^{2} - 4ac',
    f"ascii_math_to_latex discriminant got: {pedagogy.ascii_math_to_latex('Δ = b² - 4ac')!r}",
)
check(
    pedagogy.ascii_math_to_latex('u^(n-1)') == 'u^{n - 1}' or pedagogy.ascii_math_to_latex('u^(n-1)') == 'u^{n-1}',
    f"ascii_math_to_latex power got: {pedagogy.ascii_math_to_latex('u^(n-1)')!r}",
)
check(
    r'\nabla' in pedagogy.ascii_math_to_latex('∇f'),
    f"ascii_math_to_latex nabla got: {pedagogy.ascii_math_to_latex('∇f')!r}",
)

# ---------------------------------------------------------------------------
# 2. Specific bug fixes: d/dx exp(x), integral x*e^x dx, x^2-5x+6=0
# ---------------------------------------------------------------------------
r_exp = run_smart('d/dx exp(x)')
check_invariants('d/dx exp(x)', r_exp)
check(
    r_exp.get('problemLatex') == r'\frac{d}{dx}\left(e^{x}\right)',
    f"d/dx exp(x) problemLatex={r_exp.get('problemLatex')!r}",
)
inner_steps = [s for s in r_exp['steps'] if s.get('t', '').strip() == 'مشتقة x = 1']
check(len(inner_steps) == 1, f"d/dx exp(x) missing inner step: {r_exp['steps']}")
if inner_steps:
    st_in = inner_steps[0]
    check(
        st_in.get('stepLatex') == r'\frac{d}{dx}\left(x\right) = 1',
        f"Inner derivative stepLatex={st_in.get('stepLatex')!r}",
    )
    check(st_in.get('en') == 'Inner derivative', f"Inner derivative en={st_in.get('en')!r}")
    # Ensure segs never show bare 'x = 1'
    m_vals = [g['v'] for g in st_in.get('segs', []) if g.get('k') == 'm']
    check(m_vals == [r'\frac{d}{dx}\left(x\right) = 1'], f"Inner derivative segs={st_in.get('segs')}")

concl_steps = [s for s in r_exp['steps'] if s.get('t', '').strip().startswith('إذن:')]
check(len(concl_steps) >= 1, 'd/dx exp(x) missing conclusion step')
if concl_steps:
    st_c = concl_steps[-1]
    check(
        st_c.get('stepLatex') == r'\frac{d}{dx}\left(e^{x}\right) = e^{x}',
        f"Conclusion stepLatex={st_c.get('stepLatex')!r}",
    )
    check(st_c.get('en') == 'Final conclusion', f"Conclusion en={st_c.get('en')!r}")

r_int = run_smart('integral x*e^x dx')
check_invariants('integral x*e^x dx', r_int)
check(r_int.get('problemLatex') == r'\int x e^{x}\,dx', f"int problemLatex={r_int.get('problemLatex')!r}")
check(
    r'\frac{d}{dx}\left[' in r_int.get('verificationLatex', '') and '= x e^{x}' in r_int.get('verificationLatex', ''),
    f"int verificationLatex={r_int.get('verificationLatex')!r}",
)
check(
    'primitiva' in r_int.get('verificationPt', '').lower(),
    f"int verificationPt={r_int.get('verificationPt')!r}",
)

r_quad = run_smart('x^2-5x+6=0')
check_invariants('x^2-5x+6=0', r_quad)
check('x^{2}' in r_quad.get('problemLatex', '') and '= 0' in r_quad.get('problemLatex', ''),
      f"quad problemLatex={r_quad.get('problemLatex')!r}")
qf_steps = [s for s in r_quad['steps'] if s.get('en') == 'Quadratic formula']
check(len(qf_steps) == 1, f"quad missing Quadratic formula step: {[s.get('en') for s in r_quad['steps']]}")
if qf_steps:
    check(
        qf_steps[0].get('stepLatex') == r'x = \frac{-b \pm \sqrt{\Delta}}{2a}',
        f"quad stepLatex={qf_steps[0].get('stepLatex')!r}",
    )
    raw_seg_txt = ' '.join(g.get('v', '') for g in qf_steps[0].get('segs', []) if g.get('k') == 't')
    check('√Δ)/(2a)' not in raw_seg_txt, f"broken quadratic leaked into segs: {qf_steps[0].get('segs')}")

# ---------------------------------------------------------------------------
# 3. Broad coverage across all core mathematical domains
# ---------------------------------------------------------------------------
BROAD_CASES = [
    'd/dx x^2*sin(x)',
    'd/dx (x^2+1)/(x-1)',
    'd/dx ln(x^2+1)',
    'd/dx (2x+1)^5',
    'd/dx sin(cos(x))',
    'integral sin(x)^2 dx',
    'integral 0 to 1 x^2 dx',
    'lim x->0 sin(x)/x',
    'lim x->2 (x^2-4)/(x-2)',
    'lim x->0 (sqrt(x+1)-1)/x',
    'lim x->oo (3x^2+1)/(2x^2-x)',
    '2x+3=11',
    'x^2-4>0',
    'x+y=5; x-y=1',
    'factor x^2-5x+6',
    'expand (x+1)^3',
    'simplify (x^2-1)/(x-1)',
    'taylor cos(x)',
    'det [[1,2],[3,4]]',
    "y''+3y'+2y=0, y(0)=1, y'(0)=0",
    "y'=x*y",
    'laplace sin(2*t)',
    'ilaplace 1/(s*(s+1))',
]

for q in BROAD_CASES:
    res = run_smart(q)
    check_invariants(q, res)

print('pedagogy_suite fails', fails)
sys.exit(1 if fails else 0)
