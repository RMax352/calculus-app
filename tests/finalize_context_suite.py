# -*- coding: utf-8 -*-
"""Verification suite for shared FinalizeContext, deferred seg_step, and hoisted hot paths."""

import ast
import concurrent.futures
import inspect
import json
import sys
import sympy as sp

import api
import engine
import pedagogy
import runtime_utils

fails = 0


def check(cond, msg):
    global fails
    if not cond:
        fails += 1
        print('FAIL:', msg)


def _spy_calls(mod, attr_name):
    orig = getattr(mod, attr_name)
    calls = []

    def wrapper(*args, **kwargs):
        calls.append((args, kwargs))
        return orig(*args, **kwargs)

    setattr(mod, attr_name, wrapper)
    return orig, calls


def _count_arg(calls, target):
    t = str(target).strip()
    return sum(1 for args, _ in calls if args and str(args[0]).strip() == t)


# ---------------------------------------------------------------------------
# 1. api.finalize() parses a_str at most once across diff/int/limit/analyze/solve
# ---------------------------------------------------------------------------
def test_single_parse_across_finalize():
    cases = [
        ('diff', 'x^3 + 2*x', '', '', dict(ok=True, title='المشتقة', steps=[], result='3*x^2 + 2', check='')),
        ('int', 'x^2 + 1', '', '', dict(ok=True, title='تكامل', steps=[], result='x^3/3 + x + C', check='')),
        ('limit', '(x^2 - 1)/(x - 1)', '1', '', dict(ok=True, title='النهاية', steps=[], result='2', check='')),
        ('analyze', 'x^3 - 3*x', '', '', dict(ok=True, title='تحليل الدالة', steps=[], result='المجال: Reals', check='')),
        ('solve', 'x^2 - 4', '', '', dict(ok=True, title='حل معادلة', steps=[], result='x = -2 ، x = 2', check='')),
        ('solve', 'x^2 - 4 = 0', '', '', dict(ok=True, title='حل معادلة', steps=[], result='x = -2 ، x = 2', check='')),
    ]

    for use_defs in (False, True):
        engine.DEFS.clear()
        if use_defs:
            engine.define('k = 5')
        try:
            for kind, a_str, b_str, c_str, base_r in cases:
                r = dict(base_r)
                orig_p, p_calls = _spy_calls(engine, 'P')
                orig_pr, pr_calls = _spy_calls(engine, 'PR')
                try:
                    out = api.finalize(r, kind, a_str, b_str, c_str)
                finally:
                    engine.P = orig_p
                    engine.PR = orig_pr

                check(out.get('ok') is True, f'single_parse({kind}, defs={use_defs}): ok not True')
                check(bool(out.get('problemLatex')), f'single_parse({kind}, defs={use_defs}): missing problemLatex')
                check(bool(out.get('verificationLatex')), f'single_parse({kind}, defs={use_defs}): missing verificationLatex')

                if kind == 'solve' and '=' in a_str:
                    lhs_s, rhs_s = [s.strip() for s in engine.norm(a_str).split('=', 1)]
                    c_lhs = _count_arg(p_calls, lhs_s)
                    c_rhs = _count_arg(p_calls, rhs_s)
                    check(c_lhs <= 1, f'single_parse(solve lhs, defs={use_defs}): P({lhs_s!r}) called {c_lhs} times')
                    check(c_rhs <= 1, f'single_parse(solve rhs, defs={use_defs}): P({rhs_s!r}) called {c_rhs} times')
                else:
                    norm_a = engine.norm(a_str).strip()
                    c_a = _count_arg(p_calls, a_str) + (0 if norm_a == a_str.strip() else _count_arg(p_calls, norm_a))
                    check(c_a <= 1, f'single_parse({kind}, defs={use_defs}): P({a_str!r}) called {c_a} times')

                if kind == 'int':
                    core_res = 'x^3/3 + x'
                    c_pr = _count_arg(pr_calls, core_res)
                    check(c_pr <= 1, f'single_parse(int, defs={use_defs}): PR({core_res!r}) called {c_pr} times')
        finally:
            engine.DEFS.clear()


# ---------------------------------------------------------------------------
# 2. analyze() attaches _sympy_ctx and build_verification() skips sp.diff()
# ---------------------------------------------------------------------------
def test_analyze_skips_sp_diff_in_verification():
    raw = engine.analyze('x^3 - 3*x')
    check('_sympy_ctx' in raw, 'engine.analyze() did not attach _sympy_ctx')
    sctx = raw.get('_sympy_ctx') or {}
    for key in ('f', 'v', 'd1', 'd2'):
        check(key in sctx, f'engine.analyze() _sympy_ctx missing {key}')

    orig_diff, diff_calls = _spy_calls(sp, 'diff')
    orig_p, p_calls = _spy_calls(engine, 'P')
    try:
        out = api.finalize(raw, 'analyze', 'x^3 - 3*x')
    finally:
        sp.diff = orig_diff
        engine.P = orig_p

    check('_sympy_ctx' not in out, 'api.finalize() did not pop _sympy_ctx from analyze response')
    check(len(diff_calls) == 0, f'analyze finalize invoked sp.diff() {len(diff_calls)} times')
    check(_count_arg(p_calls, 'x^3 - 3*x') == 0, f'analyze finalize re-parsed a_str via engine.P: {p_calls}')
    v_tex = out.get('verificationLatex', '')
    check("f'(x)" in v_tex and "f''(x)" in v_tex, f'analyze verificationLatex unexpected: {v_tex!r}')


# ---------------------------------------------------------------------------
# 3. seg_step() is skipped on the 4 patterns overwritten by _upgrade_segs()
# ---------------------------------------------------------------------------
def test_seg_step_skipped_for_upgraded_patterns():
    r = dict(
        ok=True,
        title='اختبار',
        steps=[
            'مشتقة x = 1',
            'مشتقة الثابت 5 = 0',
            'إذن: x = 2',
            'المميّز Δ = b² − 4ac = 16 : جذران حقيقيان',
            'القانون العام x = (−b ± √Δ)/(2a)',
        ],
        result='x = 2',
        check='',
    )
    orig_seg, seg_calls = _spy_calls(api, 'seg_step')
    try:
        out = api.finalize(r, 'solve', 'x^2 - 4 = 0')
    finally:
        api.seg_step = orig_seg

    check(len(seg_calls) == 0, f'seg_step() was called {len(seg_calls)} times for deferred patterns: {seg_calls}')
    steps = out.get('steps') or []
    check(len(steps) == 5, f'expected 5 steps, got {len(steps)}')
    for idx, st in enumerate(steps):
        check('_defer_segs' not in st, f'step[{idx}] leaked _defer_segs')
        segs = st.get('segs') or []
        check(len(segs) == 1 and segs[0].get('k') == 'm' and bool(segs[0].get('v')),
              f'step[{idx}] expected upgraded math seg, got {segs!r}')


# ---------------------------------------------------------------------------
# 4. Serialized JSON from api.run_limited() has no _sympy_ctx or SymPy objects
# ---------------------------------------------------------------------------
def test_serialized_json_clean_and_thread_isolated():
    api._CACHE.clear()
    queries = [
        ('analyze', 'x^3 - 3*x', '', '', ''),
        ('int', 'x*exp(x)', '', '', ''),
        ('int', 'x^2', '0', '2', ''),
        ('int', 'sin(2*x)', '', '', ''),
        ('diff', 'x^4 + 3*x^2', '1', '', ''),
    ]
    for kind, a, b, c, d in queries:
        raw_json = api.run_limited(kind, a, b, c, d)
        check('_sympy_ctx' not in raw_json, f'run_limited({kind}, {a}) leaked _sympy_ctx in JSON')
        check('_defer_segs' not in raw_json, f'run_limited({kind}, {a}) leaked _defer_segs in JSON')
        data = json.loads(raw_json)
        check(data.get('ok') is True, f'run_limited({kind}, {a}) failed: {data.get("result")}')
        check('_sympy_ctx' not in data, f'parsed JSON for ({kind}, {a}) has _sympy_ctx')

    # Verify per-call isolation across concurrent finalize() calls
    def _worker(expr_s):
        raw = dict(ok=True, title='المشتقة', steps=[], result='2*x', check='')
        out = api.finalize(raw, 'diff', expr_s)
        return expr_s, out.get('problemLatex', '')

    exprs = ['x^2', 't^3', 'y^4', 'z^5', 'x^2 + 1', 't^2 - 1']
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        results = list(pool.map(_worker, exprs))
    for expr_s, prob_tex in results:
        expected_var = expr_s[0]
        check(f'd{expected_var}' in prob_tex, f'thread isolation mismatch for {expr_s}: {prob_tex!r}')


# ---------------------------------------------------------------------------
# 5. AST check: no re.compile() inside _powfn, _replace_call_balanced, ascii_math_to_latex
#    and no `import api` inside _fixtex
# ---------------------------------------------------------------------------
def _function_ast(fn):
    src = inspect.getsource(fn)
    return ast.parse(src)


def _has_re_compile_call(fn):
    tree = _function_ast(fn)
    for node in ast.walk(tree):
        if isinstance(node, ast.Call):
            f = node.func
            if isinstance(f, ast.Attribute) and f.attr == 'compile':
                return True
    return False


def _has_import_api(fn):
    tree = _function_ast(fn)
    for node in ast.walk(tree):
        if isinstance(node, ast.Import):
            if any(alias.name == 'api' for alias in node.names):
                return True
        if isinstance(node, ast.ImportFrom) and node.module == 'api':
            return True
    return False


def test_hot_path_ast_invariants():
    check(not _has_re_compile_call(api._powfn), '_powfn() still calls re.compile()')
    check(not _has_re_compile_call(runtime_utils._powfn), 'runtime_utils._powfn() still calls re.compile()')
    check(not _has_re_compile_call(pedagogy._replace_call_balanced), '_replace_call_balanced() still calls re.compile()')
    check(not _has_re_compile_call(pedagogy.ascii_math_to_latex), 'ascii_math_to_latex() still calls re.compile()')
    check(not _has_import_api(pedagogy._fixtex), '_fixtex() still imports api')


# ---------------------------------------------------------------------------
# 6. Integration _sympy_ctx reused in add_how() and build_verification()
# ---------------------------------------------------------------------------
def test_integration_sympy_ctx_reuse():
    # Integration by parts: int(x * exp(x))
    raw_ibp = engine.integral('x*exp(x)')
    check('_sympy_ctx' in raw_ibp, 'engine.integral(x*exp(x)) missing _sympy_ctx')
    orig_int, int_calls = _spy_calls(sp, 'integrate')
    try:
        out_ibp = api.finalize(raw_ibp, 'int', 'x*exp(x)')
    finally:
        sp.integrate = orig_int
    check(len(int_calls) == 0, f'IBP finalize re-called sp.integrate() {len(int_calls)} times')
    check(any(st.get('how') for st in out_ibp.get('steps', [])), 'IBP finalize missing how micro-steps')

    # Definite integral: int(x^2, 0, 2)
    raw_def = engine.integral('x^2', '0', '2')
    sctx_def = raw_def.get('_sympy_ctx') or {}
    for k in ('F', 'A', 'B', 'fb', 'fa'):
        check(k in sctx_def, f'definite integral _sympy_ctx missing {k}')
    out_def = api.finalize(raw_def, 'int', 'x^2', '0', '2')
    check('_sympy_ctx' not in out_def, 'definite integral leaked _sympy_ctx')
    check(any(st.get('how') for st in out_def.get('steps', [])), 'definite integral missing how micro-steps')


# ---------------------------------------------------------------------------
# 7. Fast-path integer exponent arithmetic in _classify_and_extract_step()
# ---------------------------------------------------------------------------
def test_integer_exponent_fast_path():
    step = {'t': "قاعدة القوة: (u^n)' = n·u^(n−1)·u' ، هنا u = x ، n = 5", 'en': 'Power rule', 'segs': []}
    orig_simp, simp_calls = _spy_calls(sp, 'simplify')
    try:
        sem_en, f_tex, sub_tex, st_tex = pedagogy._classify_and_extract_step(step, 0, 1, 'diff', default_var='x')
    finally:
        sp.simplify = orig_simp
    check(sem_en == 'Power rule', f'expected Power rule, got {sem_en!r}')
    check('x^{4}' in st_tex, f'expected x^{{4}} in stepLatex, got {st_tex!r}')
    check(len(simp_calls) == 0, f'integer exponent fast path called sp.simplify() {len(simp_calls)} times')


test_single_parse_across_finalize()
test_analyze_skips_sp_diff_in_verification()
test_seg_step_skipped_for_upgraded_patterns()
test_serialized_json_clean_and_thread_isolated()
test_hot_path_ast_invariants()
test_integration_sympy_ctx_reuse()
test_integer_exponent_fast_path()

print('finalize_context_suite fails', fails)
sys.exit(1 if fails else 0)
