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


def run_direct(kind, a, b='', c='', d=''):
    return json.loads(api.run_limited(kind, a, b, c, d))


def check_sections(label, r, require_non_empty=False):
    secs = r.get('sections') or []
    if require_non_empty:
        check(len(secs) >= 1, f'{label}: expected non-empty sections')
    for idx, sec in enumerate(secs):
        t_pt = sec.get('titlePt', '')
        t_en = sec.get('titleEn', '')
        s_tex = sec.get('latex', '')
        check(bool(t_pt) and bool(t_en), f'{label} section[{idx}]: missing titlePt/titleEn ({sec!r})')
        check(not ARABIC_RE.search(t_pt) and not ARABIC_RE.search(t_en),
              f'{label} section[{idx}]: Arabic in titlePt/titleEn ({t_pt!r}, {t_en!r})')
        check(bool(s_tex), f'{label} section[{idx}]: missing latex ({sec!r})')
        check(not ARABIC_RE.search(s_tex), f'{label} section[{idx}]: Arabic in latex ({s_tex!r})')
        for vk in ('value', 'valuePt', 'valueEn'):
            if vk in sec and sec.get(vk) is not None:
                v_str = str(sec.get(vk))
                check(not ARABIC_RE.search(v_str), f'{label} section[{idx}].{vk}: Arabic leaked: {v_str!r}')


def check_invariants(label, r, require_steps=True, require_verification=True, require_sections=False):
    check(r.get('ok') is True, f'{label}: ok not True ({r.get("result")})')
    prob = r.get('problemLatex', '')
    check(bool(prob), f'{label}: missing problemLatex')
    check(not ARABIC_RE.search(prob), f'{label}: Arabic in problemLatex: {prob}')

    if require_verification:
        v_pt = r.get('verificationPt', '')
        v_en = r.get('verificationEn', '')
        v_tex = r.get('verificationLatex', '')
        check(bool(v_pt) and bool(v_en), f'{label}: missing verificationPt/En')
        check(bool(v_tex), f'{label}: missing verificationLatex')
        check('!' not in v_pt and '!' not in v_en, f'{label}: exclamation mark in verification prose')
        check(not EMOJI_RE.search(v_pt) and not EMOJI_RE.search(v_en), f'{label}: emoji in verification prose')
        check(not ARABIC_RE.search(v_pt) and not ARABIC_RE.search(v_en) and not ARABIC_RE.search(v_tex),
              f'{label}: Arabic in verification fields')

    steps = r.get('steps') or []
    if require_steps:
        check(len(steps) >= 1, f'{label}: expected at least 1 step')
    for i, s in enumerate(steps):
        en = s.get('en', '')
        rule = s.get('rule', '')
        why_en = s.get('whyEn', '')
        check(en and en != 'Step', f'{label} step[{i}]: vague or empty en={en!r} (t={s.get("t")!r})')
        check(bool(rule) and rule != 'Step', f'{label} step[{i}]: vague or empty rule={rule!r}')
        check(bool(why_en), f'{label} step[{i}]: empty whyEn for rule={en!r}')
        check(not ARABIC_RE.search(en), f'{label} step[{i}]: Arabic in en={en!r}')
        check(not ARABIC_RE.search(rule), f'{label} step[{i}]: Arabic in rule={rule!r}')
        check(not ARABIC_RE.search(why_en), f'{label} step[{i}]: Arabic in whyEn={why_en!r}')
        for k in ('formulaLatex', 'substitutionLatex', 'stepLatex', 'laymanPt', 'laymanEn'):
            val = s.get(k, '')
            check(not ARABIC_RE.search(val), f'{label} step[{i}].{k}: Arabic leaked: {val!r}')
        for j, seg in enumerate(s.get('segs') or []):
            sv = str(seg.get('v', ''))
            check(not ARABIC_RE.search(sv), f'{label} step[{i}].segs[{j}]: Arabic leaked: {seg!r}')
        lp, le = s.get('laymanPt', ''), s.get('laymanEn', '')
        check(bool(lp) and bool(le), f'{label} step[{i}]: empty laymanPt/En for rule={en!r}')
        check('!' not in lp and '!' not in le, f'{label} step[{i}]: exclamation mark in layman prose')
        check(not EMOJI_RE.search(lp) and not EMOJI_RE.search(le), f'{label} step[{i}]: emoji in layman prose')

    check_sections(label, r, require_non_empty=require_sections)


# ---------------------------------------------------------------------------
# 1. Deterministic ascii_math_to_latex unit checks
# ---------------------------------------------------------------------------
_exp_u_tex = pedagogy.ascii_math_to_latex("(e^u)' = e^u·u'")
check(
    _exp_u_tex == r"\frac{d}{dx}\left(e^{u}\right) = e^{u}\cdot u'",
    f"ascii_math_to_latex (e^u)' got: {_exp_u_tex!r}",
)
_exp_x_tex = pedagogy.ascii_math_to_latex("(exp(x))' = exp(x)")
check(
    _exp_x_tex == r"\frac{d}{dx}\left(e^{x}\right) = e^{x}",
    f"ascii_math_to_latex (exp(x))' got: {_exp_x_tex!r}",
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
# 1b. Direct RULE_PEDAGOGY catalog invariants (all entries)
# ---------------------------------------------------------------------------
check(
    len(pedagogy.RULE_PEDAGOGY) >= 159,
    f'RULE_PEDAGOGY expected at least 159 entries, got {len(pedagogy.RULE_PEDAGOGY)}',
)
_ESCAPED_PRIME = r"\'"
for rule_key, entry in pedagogy.RULE_PEDAGOGY.items():
    check(
        isinstance(entry, tuple) and len(entry) == 3,
        f'RULE_PEDAGOGY[{rule_key!r}]: expected 3-tuple, got {entry!r}',
    )
    if not (isinstance(entry, tuple) and len(entry) == 3):
        continue
    formula_tex, layman_pt, layman_en = entry
    check(
        not ARABIC_RE.search(rule_key),
        f'RULE_PEDAGOGY key has Arabic: {rule_key!r}',
    )
    for field_name, val in (
        ('formula', formula_tex),
        ('layman_pt', layman_pt),
        ('layman_en', layman_en),
    ):
        check(
            isinstance(val, str),
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: expected str, got {type(val).__name__}',
        )
        if not isinstance(val, str):
            continue
        check(
            val.count('$') % 2 == 0,
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: unbalanced $ delimiters in {val!r}',
        )
        check(
            _ESCAPED_PRIME not in val,
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: escaped prime in {val!r}',
        )
        check(
            not ARABIC_RE.search(val),
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: Arabic leaked in {val!r}',
        )
    for field_name, prose in (('layman_pt', layman_pt), ('layman_en', layman_en)):
        check(
            bool(prose.strip()),
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: empty prose',
        )
        check(
            '!' not in prose,
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: exclamation mark in {prose!r}',
        )
        check(
            not EMOJI_RE.search(prose),
            f'RULE_PEDAGOGY[{rule_key!r}].{field_name}: emoji in {prose!r}',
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

# ---------------------------------------------------------------------------
# 4. Extended routes: analyze, ctrl (bode, nyquist, phase), overview, numfacts, la, pf, series
# ---------------------------------------------------------------------------
ANALYZE_CASES = [
    'analyze x^3 - 3*x',
    'analyze x^2 - 4',
    'analyze 1/(x - 1)',
]
for q in ANALYZE_CASES:
    r_an = run_smart(q)
    check_invariants(q, r_an)
    check(r"f'" in r_an.get('verificationLatex', ''), f"{q}: expected derivative in verificationLatex={r_an.get('verificationLatex')!r}")

CTRL_CASES = [
    'bode 1/(s+1)',
    'bode 1/(s-1)',
    'bode 1/(s^2+1)',
    'nyquist 1/(s+1)',
    'nyquist 10/(s-1)',
    "phase x'=y; y'=-x",
    "phase x'=x; y'=-y",
]
for q in CTRL_CASES:
    r_ct = run_smart(q)
    check_invariants(q, r_ct, require_steps=False, require_verification=True, require_sections=True)

# Overview sections (via ovsec)
r_ov = run_direct('ovsec', 'x^2 - 1')
check_invariants('ovsec x^2 - 1', r_ov, require_steps=False, require_verification=False, require_sections=True)

# Number facts & integer sections
for q in ('prime factors 360', 'prime factors 17', 'divisors 36', '360'):
    r_nf = run_smart(q)
    check_invariants(q, r_nf, require_steps=True, require_verification=True, require_sections=True)

# Partial fractions (apart / together)
for q in ('apart (3x+5)/(x^2-1)', 'together 1/(x-1)+1/(x+1)'):
    r_pf = run_smart(q)
    check_invariants(q, r_pf)

# Series & sums
for q in ('sum n=1 to oo 1/n^2', 'sum n=1 to 10 n^2'):
    r_sr = run_smart(q)
    check_invariants(q, r_sr)

# Linear algebra (smart + direct matrix ops)
for q in ('det [[1,2],[3,4]]', 'inv [[1,2],[3,4]]'):
    r_la = run_smart(q)
    check_invariants(q, r_la)
for op, mat in (('eig', 'MAT[[2,1],[1,2]]'), ('rref', 'MAT[[1,2],[3,4]]'), ('transpose', 'MAT[[1,2],[3,4]]')):
    r_la = run_direct('matrix', mat, op)
    check_invariants(f'matrix {op} {mat}', r_la)

print('pedagogy_suite fails', fails)
sys.exit(1 if fails else 0)
