#!/usr/bin/env python3
"""Shared stdlib-only Python 3.10 CI runner for SymPy math & pedagogy suites.

Performs:
1. Strict Python 3.10 AST syntax validation across app/src/main/python/ and tests/.
2. Static exit-code guard audit across all active scripts in tests/, rejecting
   scripts whose only assert/raise statements sit inside try/except blocks without
   a real failing exit path.
3. Manifest completeness audit against tests/ci_manifest.json (failing if any
   top-level tests/*.py file other than tests/run_ci_suites.py is unregistered)
   plus FAST_SUITES/FULL_SUITES drift audit.
4. Unbuffered subprocess execution of configured tier/shard or explicit suites
   with PYTHONPATH=app/src/main/python and per-suite timeout enforcement,
   printing a per-suite PASS/FAIL/TIMEOUT summary with exit code and elapsed time.
"""
import argparse
import ast
import glob
import io
import json
import os
import shlex
import subprocess
import sys
import time
import tokenize

_FSTRING_START = getattr(tokenize, 'FSTRING_START', None)
_FSTRING_MIDDLE = getattr(tokenize, 'FSTRING_MIDDLE', None)
_FSTRING_END = getattr(tokenize, 'FSTRING_END', None)
_HAS_PEP701_TOKENS = (
    _FSTRING_START is not None
    and _FSTRING_MIDDLE is not None
    and _FSTRING_END is not None
)

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PYTHON_DIR = os.path.join(REPO_ROOT, 'app', 'src', 'main', 'python')
TESTS_DIR = os.path.join(REPO_ROOT, 'tests')
MANIFEST_PATH = os.path.join(TESTS_DIR, 'ci_manifest.json')
RUNNER_REL = 'tests/run_ci_suites.py'
VALID_TIERS = ('fast', 'extended')
DEFAULT_TIMEOUT = 300

TIMEOUT_EXIT_CODE = 124


def _norm_rel(path):
    return path.replace(os.sep, '/')


def _is_nonzero_exit_call(node):
    if not isinstance(node, ast.Call):
        return False
    fn = node.func
    is_exit = (
        (isinstance(fn, ast.Attribute) and fn.attr == 'exit')
        or (isinstance(fn, ast.Name) and fn.id in ('exit', 'SystemExit'))
    )
    if not is_exit:
        return False
    # Treat unconditional literal exit(0) or exit() as non-failing.
    if not node.args and not node.keywords:
        return False
    if len(node.args) == 1 and not node.keywords:
        arg = node.args[0]
        if isinstance(arg, ast.Constant) and arg.value in (0, None, False):
            return False
    return True


CORE_SUITES = [
    'tests/pedagogy_suite.py',
    'tests/valid_suite.py',
    'tests/step_suite.py',
    'tests/ode_suite.py',
    'tests/laplace_suite.py',
]

# 23 fast-tier PR suites executed in .github/workflows/ci.yml.
FAST_SUITES = [
    'tests/run_ci_suites_suite.py',
    'tests/runtime_utils_suite.py',
    'tests/finalize_context_suite.py',
    'tests/pedagogy_suite.py',
    'tests/words_suite.py',
    'tests/why_typeset_suite.py',
    'tests/valid_suite.py',
    'tests/step_suite.py',
    'tests/analyze_suite.py',
    'tests/pf_suite.py',
    'tests/ineq_suite.py',
    'tests/same_tol_suite.py',
    'tests/ode_famok_unit.py',
    'tests/ode_suite.py',
    'tests/ode_steps_suite.py',
    'tests/laplace_suite.py',
    'tests/la_suite.py',
    'tests/ctrl_suite.py',
    'tests/lazy_import_suite.py',
    'tests/cross_layer_contract_suite.py',
    'tests/temp_conv_suite.py',
    'tests/auto_curves_cache_suite.py',
    'tests/bridge_fastpath_cancel_suite.py',
]

# All 58 active SymPy suites executed in .github/workflows/nightly-sympy.yml.
FULL_SUITES = [
    'tests/analyze_suite.py',
    'tests/auto_curves_cache_suite.py',
    'tests/bigprod_suite.py',
    'tests/bridge_fastpath_cancel_suite.py',
    'tests/cross_layer_contract_suite.py',
    'tests/ctrl_suite.py',
    'tests/diffform_suite.py',
    'tests/equiv_suite.py',
    'tests/failcache_suite.py',
    'tests/finalize_context_suite.py',
    'tests/frac_suite.py',
    'tests/gen_suite.py',
    'tests/ineq_suite.py',
    'tests/input_ode_suite.py',
    'tests/la_suite.py',
    'tests/laplace_suite.py',
    'tests/lazy_import_suite.py',
    'tests/limvar_suite.py',
    'tests/lsys_suite.py',
    'tests/numfacts_suite.py',
    'tests/ode_branch_suite.py',
    'tests/ode_cap_unit.py',
    'tests/ode_compact_suite.py',
    'tests/ode_cover_unit.py',
    'tests/ode_dxdy_suite.py',
    'tests/ode_exact_suite.py 0 10',
    'tests/ode_famok_unit.py',
    'tests/ode_form_suite.py',
    'tests/ode_implicit_suite.py 0 8',
    'tests/ode_letters_suite.py',
    'tests/ode_lincomb_ic_suite.py',
    'tests/ode_notation_suite.py',
    'tests/ode_realconst_suite.py',
    'tests/ode_rootsym_suite.py',
    'tests/ode_sepfast_suite.py',
    'tests/ode_seq_suite.py',
    'tests/ode_steps_suite.py',
    'tests/ode_suite.py',
    'tests/paste_suite.py',
    'tests/pedagogy_suite.py',
    'tests/pf_suite.py',
    'tests/poly_roots_suite.py',
    'tests/practice_suite.py',
    'tests/rep_suite.py',
    'tests/run_ci_suites_suite.py',
    'tests/runtime_utils_suite.py',
    'tests/same_tol_suite.py',
    'tests/share_suite.py',
    'tests/step_suite.py',
    'tests/tan_class_suite.py',
    'tests/temp_conv_suite.py',
    'tests/tricks2_suite.py',
    'tests/tricks_suite.py',
    'tests/valid_suite.py',
    'tests/var_suite.py',
    'tests/why_suite.py',
    'tests/why_typeset_suite.py',
    'tests/words_suite.py',
]

# 14 legacy WebView/OCR/headless suites deliberately excluded from active CI tiers.
LEGACY_EXCLUDED_SUITES = frozenset({
    'tests/dxocr_sync_suite.py',
    'tests/i18n_suite.py',
    'tests/nested_int_suite.py',
    'tests/scan_app_suite.py',
    'tests/scan_browser_suite.py',
    'tests/scan_dydx_suite.py',
    'tests/scan_expe_suite.py',
    'tests/scan_expfrac_suite.py',
    'tests/scan_fnpow_suite.py',
    'tests/scan_real_suite.py',
    'tests/scan_suite.py',
    'tests/scan_supword_suite.py',
    'tests/steps_clarity_suite.py',
    'tests/ui_suite.py',
})

TIER_SUITES = {
    'fast': FAST_SUITES,
    'full': FULL_SUITES,
}


NON_TEST_SCRIPTS = {
    'tests/mixed/gen_deriv.py',
    'tests/mixed/gen_mixed.py',
}


def load_manifest():
    with open(MANIFEST_PATH, encoding='utf-8') as fh:
        data = json.load(fh)
    tiers = data.get('tiers')
    if not isinstance(tiers, dict):
        raise ValueError('ci_manifest.json must contain a top-level "tiers" object')
    return tiers


def _parse_suite_spec(spec):
    """Parse a suite spec (string with optional args or tuple) into (rel_path, args, label)."""
    if isinstance(spec, (tuple, list)):
        if not spec:
            raise ValueError('Empty suite specification')
        rel_path = str(spec[0]).replace('\\', '/')
        if len(spec) == 2 and isinstance(spec[1], (tuple, list)):
            suite_args = [str(a) for a in spec[1]]
        else:
            suite_args = [str(a) for a in spec[1:]]
    else:
        parts = shlex.split(str(spec))
        if not parts:
            raise ValueError('Empty suite specification')
        rel_path = parts[0].replace('\\', '/')
        suite_args = parts[1:]
    label = rel_path if not suite_args else rel_path + ' ' + ' '.join(suite_args)
    return rel_path, suite_args, label


def _collect_signal_handlers(tree):
    handlers = set()
    for node in ast.walk(tree):
        if not isinstance(node, ast.Call):
            continue
        fn = node.func
        is_signal_call = (
            (isinstance(fn, ast.Attribute) and fn.attr == 'signal')
            or (isinstance(fn, ast.Name) and fn.id == 'signal')
        )
        if not is_signal_call:
            continue
        handler_node = None
        if len(node.args) >= 2:
            handler_node = node.args[1]
        else:
            for kw in node.keywords:
                if kw.arg == 'handler':
                    handler_node = kw.value
                    break
        if isinstance(handler_node, ast.Name):
            handlers.add(handler_node.id)
    return handlers


def _is_system_exit_expr(exc):
    if isinstance(exc, ast.Name) and exc.id == 'SystemExit':
        return True
    if isinstance(exc, ast.Attribute) and exc.attr == 'SystemExit':
        return True
    if isinstance(exc, ast.Call):
        fn = exc.func
        if isinstance(fn, ast.Name) and fn.id == 'SystemExit':
            return True
        if isinstance(fn, ast.Attribute) and fn.attr == 'SystemExit':
            return True
    return False


def _has_exit_guard(tree):
    signal_handlers = _collect_signal_handlers(tree)

    def _visit(node, in_try=False, in_signal_handler=False):
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            is_sig = in_signal_handler or (node.name in signal_handlers)
            for stmt in node.body:
                if _visit(stmt, in_try=False, in_signal_handler=is_sig):
                    return True
            return False

        if isinstance(node, ast.Try):
            body_in_try = in_try or bool(node.handlers)
            for stmt in node.body:
                if _visit(stmt, in_try=body_in_try, in_signal_handler=in_signal_handler):
                    return True
            for handler in node.handlers:
                for stmt in handler.body:
                    if _visit(stmt, in_try=in_try, in_signal_handler=in_signal_handler):
                        return True
            for stmt in node.orelse:
                if _visit(stmt, in_try=in_try, in_signal_handler=in_signal_handler):
                    return True
            for stmt in node.finalbody:
                if _visit(stmt, in_try=in_try, in_signal_handler=in_signal_handler):
                    return True
            return False

        if isinstance(node, ast.Assert):
            if not in_try:
                return True

        elif isinstance(node, ast.Raise):
            if _is_system_exit_expr(node.exc):
                return True
            if not in_try and not in_signal_handler:
                return True

        elif isinstance(node, ast.Call):
            if _is_nonzero_exit_call(node):
                return True
            fn = node.func
            if isinstance(fn, ast.Attribute) and isinstance(fn.value, ast.Name):
                if fn.value.id == 'unittest' and fn.attr == 'main':
                    return True

        for child in ast.iter_child_nodes(node):
            if _visit(child, in_try=in_try, in_signal_handler=in_signal_handler):
                return True
        return False

    return _visit(tree)


def _fstring_quote(start_tok_str):
    if start_tok_str.endswith('"""'):
        return '"""'
    if start_tok_str.endswith("'''"):
        return "'''"
    return start_tok_str[-1]


def _extract_source_slice(lines, start, end):
    s_line, s_col = start
    e_line, e_col = end
    if s_line < 1 or e_line < s_line or e_line > len(lines):
        return ''
    if s_line == e_line:
        return lines[s_line - 1][s_col:e_col]
    parts = [lines[s_line - 1][s_col:]]
    for line_no in range(s_line + 1, e_line):
        parts.append(lines[line_no - 1])
    parts.append(lines[e_line - 1][:e_col])
    return ''.join(parts)


def _audit_pep701_fstrings(src):
    if not _HAS_PEP701_TOKENS:
        return []

    violations = []
    lines = src.splitlines(keepends=True)
    fstring_stack = []
    prev_end = None
    prev_tok_type = None

    try:
        tokens = tokenize.generate_tokens(io.StringIO(src).readline)
        for tok in tokens:
            tok_type = tok.type
            tok_str = tok.string
            line_no = tok.start[0]

            in_top_expr = bool(
                fstring_stack
                and fstring_stack[-1]['expr_stack']
                and not fstring_stack[-1]['expr_stack'][-1]['in_format_spec']
            )
            in_expr = in_top_expr or len(fstring_stack) > 1
            in_single_quoted_expr = any(
                (not frame['is_triple']) and frame['expr_stack']
                for frame in fstring_stack
            )

            # Check explicit line-continuation backslashes between tokens inside an expression.
            if in_expr and prev_end is not None and prev_end[0] != tok.start[0]:
                gap = _extract_source_slice(lines, prev_end, tok.start)
                if '\\' in gap:
                    violations.append(
                        'f-string expression part cannot include a backslash (line %d)' % prev_end[0]
                    )

            if tok_type == _FSTRING_START:
                quote = _fstring_quote(tok_str)
                for outer in fstring_stack:
                    if outer['quote'] in quote:
                        violations.append(
                            'f-string expression cannot reuse outer quote %r (line %d)'
                            % (outer['quote'], line_no)
                        )
                        break
                fstring_stack.append({
                    'quote': quote,
                    'is_triple': len(quote) == 3,
                    'expr_stack': [],
                })
            elif tok_type == _FSTRING_END:
                if fstring_stack:
                    fstring_stack.pop()
            elif tok_type == tokenize.COMMENT:
                if fstring_stack:
                    violations.append(
                        "f-string expression part cannot include '#' comment (line %d)" % line_no
                    )
            else:
                if in_expr and '\\' in tok_str:
                    violations.append(
                        'f-string expression part cannot include a backslash (line %d)' % line_no
                    )
                elif tok_type == tokenize.STRING and in_expr:
                    for outer in fstring_stack:
                        if outer['quote'] in tok_str:
                            violations.append(
                                'f-string expression cannot reuse outer quote %r (line %d)'
                                % (outer['quote'], line_no)
                            )
                            break
                elif tok_type == _FSTRING_MIDDLE and len(fstring_stack) > 1:
                    for outer in fstring_stack[:-1]:
                        if outer['quote'] in tok_str:
                            violations.append(
                                'f-string expression cannot reuse outer quote %r (line %d)'
                                % (outer['quote'], line_no)
                            )
                            break

                if in_single_quoted_expr:
                    if tok_type == tokenize.NL:
                        if prev_tok_type != tokenize.COMMENT:
                            violations.append(
                                'single-quoted f-string expression cannot include a newline (line %d)'
                                % line_no
                            )
                    elif '\n' in tok_str or '\r' in tok_str:
                        violations.append(
                            'single-quoted f-string expression cannot include a newline (line %d)'
                            % line_no
                        )

                if fstring_stack and tok_type == tokenize.OP:
                    expr_stack = fstring_stack[-1]['expr_stack']
                    if tok_str == '{':
                        if not expr_stack or expr_stack[-1]['in_format_spec']:
                            expr_stack.append({'in_format_spec': False, 'nest_depth': 0})
                        else:
                            expr_stack[-1]['nest_depth'] += 1
                    elif tok_str == '}':
                        if expr_stack:
                            if expr_stack[-1]['in_format_spec'] or expr_stack[-1]['nest_depth'] == 0:
                                expr_stack.pop()
                            else:
                                expr_stack[-1]['nest_depth'] -= 1
                    elif tok_str in ('(', '['):
                        if expr_stack and not expr_stack[-1]['in_format_spec']:
                            expr_stack[-1]['nest_depth'] += 1
                    elif tok_str in (')', ']'):
                        if expr_stack and not expr_stack[-1]['in_format_spec'] and expr_stack[-1]['nest_depth'] > 0:
                            expr_stack[-1]['nest_depth'] -= 1
                    elif tok_str == ':':
                        if (
                            expr_stack
                            and not expr_stack[-1]['in_format_spec']
                            and expr_stack[-1]['nest_depth'] == 0
                        ):
                            expr_stack[-1]['in_format_spec'] = True

            prev_end = tok.end
            prev_tok_type = tok_type
    except tokenize.TokenError as exc:
        violations.append('tokenize error: %s' % (exc,))

    return violations


def audit_python310_ast():
    py_files = sorted(glob.glob(os.path.join(PYTHON_DIR, '**', '*.py'), recursive=True))
    py_files += sorted(glob.glob(os.path.join(TESTS_DIR, '**', '*.py'), recursive=True))
    errors = []
    for path in py_files:
        rel = _norm_rel(os.path.relpath(path, REPO_ROOT))
        try:
            with open(path, encoding='utf-8') as fh:
                src = fh.read()
            ast.parse(src, rel, feature_version=(3, 10))
        except SyntaxError as exc:
            errors.append((rel, str(exc)))
            continue
        if _HAS_PEP701_TOKENS:
            for msg in _audit_pep701_fstrings(src):
                errors.append((rel, msg))
    return len(py_files), errors


def audit_exit_guards():
    all_scripts = sorted(glob.glob(os.path.join(TESTS_DIR, '**', '*.py'), recursive=True))
    n_scripts = 0
    unguarded = []
    for path in all_scripts:
        rel = _norm_rel(os.path.relpath(path, REPO_ROOT))
        if rel in NON_TEST_SCRIPTS or rel.startswith('tests/tools/'):
            continue
        n_scripts += 1
        with open(path, encoding='utf-8') as fh:
            tree = ast.parse(fh.read(), rel, feature_version=(3, 10))
        if not _has_exit_guard(tree):
            unguarded.append(rel)
    return n_scripts, unguarded


def audit_manifest():
    errors = []
    try:
        tiers = load_manifest()
    except Exception as exc:
        return 0, ['manifest load error: %s' % exc]

    seen = {}
    for tier_name, entries in tiers.items():
        if tier_name not in VALID_TIERS:
            errors.append('unknown tier %r in ci_manifest.json' % tier_name)
            continue
        if not isinstance(entries, list):
            errors.append('tier %r must be a list' % tier_name)
            continue
        for entry in entries:
            if not isinstance(entry, dict) or 'path' not in entry or 'timeout' not in entry:
                errors.append('invalid entry in tier %r: %r' % (tier_name, entry))
                continue
            rel = _norm_rel(entry['path'])
            timeout = entry['timeout']
            if not isinstance(timeout, (int, float)) or timeout <= 0:
                errors.append('invalid timeout for %s: %r' % (rel, timeout))
            if rel in seen:
                errors.append('duplicate manifest entry %s (in %s and %s)' % (rel, seen[rel], tier_name))
            else:
                seen[rel] = tier_name
            if not os.path.isfile(os.path.join(REPO_ROOT, rel)):
                errors.append('missing file listed in manifest: %s' % rel)

    top_level = sorted(
        _norm_rel(os.path.relpath(p, REPO_ROOT))
        for p in glob.glob(os.path.join(TESTS_DIR, '*.py'))
    )
    for rel in top_level:
        if rel == RUNNER_REL:
            continue
        if rel not in seen:
            errors.append('UNREGISTERED %s' % rel)

    return len(seen), errors


def audit_suite_manifests(fast_suites=None, full_suites=None, legacy_excluded=None):
    """Audit FAST_SUITES, FULL_SUITES, and LEGACY_EXCLUDED_SUITES for drift."""
    fast_list = FAST_SUITES if fast_suites is None else fast_suites
    full_list = FULL_SUITES if full_suites is None else full_suites
    legacy_set = set(LEGACY_EXCLUDED_SUITES if legacy_excluded is None else legacy_excluded)

    errors = []

    fast_paths = []
    fast_seen = set()
    for spec in fast_list:
        rel, _, _ = _parse_suite_spec(spec)
        if rel in fast_seen:
            errors.append('DUPLICATE in FAST_SUITES: %s' % rel)
        fast_seen.add(rel)
        fast_paths.append(rel)

    full_paths = []
    full_seen = set()
    for spec in full_list:
        rel, _, _ = _parse_suite_spec(spec)
        if rel in full_seen:
            errors.append('DUPLICATE in FULL_SUITES: %s' % rel)
        full_seen.add(rel)
        full_paths.append(rel)

    for rel in sorted(fast_seen - full_seen):
        errors.append('FAST_SUITE missing from FULL_SUITES: %s' % rel)

    for rel in sorted((fast_seen | full_seen) & legacy_set):
        errors.append('ACTIVE suite also in LEGACY_EXCLUDED_SUITES: %s' % rel)

    for rel in sorted(fast_seen | full_seen):
        abs_path = os.path.join(REPO_ROOT, *rel.split('/'))
        if not os.path.isfile(abs_path):
            errors.append('MANIFEST suite not found on disk: %s' % rel)

    discovered = sorted(glob.glob(os.path.join(TESTS_DIR, '**', '*.py'), recursive=True))
    active_on_disk = []
    for path in discovered:
        rel = os.path.relpath(path, REPO_ROOT).replace(os.sep, '/')
        if rel in NON_TEST_SCRIPTS or rel.startswith('tests/tools/'):
            continue
        base = os.path.basename(path)
        if base.endswith('_suite.py') or base.endswith('_unit.py'):
            active_on_disk.append(rel)
            if rel not in full_seen and rel not in legacy_set:
                errors.append('UNCATEGORIZED suite missing from FULL_SUITES: %s' % rel)

    counts = {
        'fast': len(fast_paths),
        'full': len(full_paths),
        'legacy_excluded': len(legacy_set),
        'discovered': len(active_on_disk),
    }
    return counts, errors


def _parse_shard(shard_spec):
    parts = shard_spec.split('/')
    if len(parts) != 2:
        raise ValueError('shard must be INDEX/TOTAL (e.g. 1/4)')
    idx = int(parts[0])
    total = int(parts[1])
    if total < 1 or idx < 1 or idx > total:
        raise ValueError('shard %r out of range (1 <= INDEX <= TOTAL)' % shard_spec)
    return idx - 1, total


def _resolve_suites(args, tiers):
    timeout_by_path = {}
    for tier_name in VALID_TIERS:
        for entry in tiers.get(tier_name, []):
            timeout_by_path[_norm_rel(entry['path'])] = entry['timeout']

    if args.suites:
        selected = [
            (
                s,
                args.timeout if args.timeout is not None else timeout_by_path.get(_parse_suite_spec(s)[0], DEFAULT_TIMEOUT),
            )
            for s in args.suites
        ]
    elif args.tier == 'full':
        selected = [
            (
                spec,
                args.timeout if args.timeout is not None else timeout_by_path.get(_parse_suite_spec(spec)[0], DEFAULT_TIMEOUT),
            )
            for spec in FULL_SUITES
        ]
    else:
        tier = args.tier or 'fast'
        if tier == 'all':
            entries = list(tiers.get('fast', [])) + list(tiers.get('extended', []))
        else:
            entries = list(tiers.get(tier, []))
        selected = [
            (_norm_rel(e['path']), args.timeout if args.timeout is not None else e['timeout'])
            for e in entries
        ]

    if args.shard:
        shard_idx, shard_total = _parse_shard(args.shard)
        selected = selected[shard_idx::shard_total]

    return selected


def _format_status(rc):
    if rc == TIMEOUT_EXIT_CODE:
        return 'TIMEOUT'
    if rc == 0:
        return 'PASS'
    return 'FAIL'


def run_suite(suite_spec, timeout=None):
    suite_rel, suite_args, label = _parse_suite_spec(suite_spec)
    suite_abs = os.path.join(REPO_ROOT, *suite_rel.split('/'))
    env = os.environ.copy()
    existing_pp = env.get('PYTHONPATH', '')
    env['PYTHONPATH'] = PYTHON_DIR if not existing_pp else PYTHON_DIR + os.pathsep + existing_pp
    env['PYTHONUNBUFFERED'] = '1'
    cmd = [sys.executable, '-u', suite_abs] + list(suite_args)
    print('=== RUN %s ===' % label, flush=True)
    t0 = time.time()
    try:
        proc = subprocess.run(cmd, cwd=REPO_ROOT, env=env, timeout=timeout)
        rc = proc.returncode
    except subprocess.TimeoutExpired:
        rc = TIMEOUT_EXIT_CODE
    elapsed = time.time() - t0
    status = _format_status(rc)
    print('%s: %s (rc=%d, %.1fs)' % (status, label, rc, elapsed), flush=True)
    return label, rc, elapsed


def main(argv=None):
    parser = argparse.ArgumentParser(description='Run Python 3.10 AST/guard/manifest checks and tiered CI suites.')
    parser.add_argument('--audit-only', action='store_true', help='Only run AST 3.10, exit-guard, and manifest audits.')
    parser.add_argument(
        '--tier',
        choices=('fast', 'extended', 'all', 'full'),
        default=None,
        help='Predefined suite tier to execute (fast, extended, all from ci_manifest.json, or full nightly suites).',
    )
    parser.add_argument('--shard', help='Run deterministic shard INDEX/TOTAL (1-indexed, e.g. 1/4).')
    parser.add_argument(
        '--timeout',
        type=float,
        default=None,
        help='Override per-suite timeout in seconds (timed-out suites exit with code 124).',
    )
    parser.add_argument('suites', nargs='*', help='Optional suite specs/paths relative to repo root.')
    args = parser.parse_args(argv)

    if args.timeout is not None and args.timeout <= 0:
        parser.error('--timeout must be a positive number of seconds')
    if args.tier and args.suites:
        parser.error('Cannot specify both --tier and positional suite arguments')

    any_fail = False

    n_files, ast_errors = audit_python310_ast()
    if ast_errors:
        any_fail = True
        print('AST 3.10 FAIL (%d errors across %d files):' % (len(ast_errors), n_files), flush=True)
        for rel, msg in ast_errors:
            print('  SYNTAX ERROR %s: %s' % (rel, msg), flush=True)
    else:
        print('AST 3.10 OK (%d files)' % n_files, flush=True)

    n_scripts, unguarded = audit_exit_guards()
    if unguarded:
        any_fail = True
        print('EXIT-GUARD AUDIT FAIL (%d/%d scripts missing failing exit guard):' % (len(unguarded), n_scripts), flush=True)
        for rel in unguarded:
            print('  UNGUARDED %s' % rel, flush=True)
    else:
        print('EXIT-GUARD AUDIT OK (%d active scripts)' % n_scripts, flush=True)

    manifest_counts, manifest_errors = audit_suite_manifests()
    if manifest_errors:
        any_fail = True
        print('MANIFEST AUDIT FAIL (%d issues):' % len(manifest_errors), flush=True)
        for msg in manifest_errors:
            print('  %s' % msg, flush=True)
    else:
        print(
            'MANIFEST AUDIT OK (fast=%d, full=%d, legacy_excluded=%d)'
            % (manifest_counts['fast'], manifest_counts['full'], manifest_counts['legacy_excluded']),
            flush=True,
        )

    n_manifest, manifest_errors = audit_manifest()
    if manifest_errors:
        any_fail = True
        print('MANIFEST AUDIT FAIL (%d issues):' % len(manifest_errors))
        for err in manifest_errors:
            print('  %s' % err)
    else:
        print('MANIFEST AUDIT OK (%d registered suites, 0 unclassified)' % n_manifest)

    if args.audit_only:
        sys.exit(1 if any_fail else 0)

    if any_fail:
        print('Aborting suite execution due to audit failures.', flush=True)
        sys.exit(1)

    tiers = load_manifest()
    try:
        selected = _resolve_suites(args, tiers)
    except ValueError as exc:
        print('ERROR: %s' % exc, flush=True)
        sys.exit(2)

    results = []
    for suite_spec, timeout_s in selected:
        res = run_suite(suite_spec, timeout=timeout_s)
        results.append(res)
        if res[1] != 0:
            any_fail = True

    n_pass = sum(1 for _, rc, _ in results if rc == 0)
    n_timeout = sum(1 for _, rc, _ in results if rc == TIMEOUT_EXIT_CODE)
    n_fail = sum(1 for _, rc, _ in results if rc != 0 and rc != TIMEOUT_EXIT_CODE)

    print('\n=== CI SUITE SUMMARY ===', flush=True)
    for label, rc, elapsed in results:
        status = _format_status(rc)
        print('  %-7s %-40s (rc=%d, %.1fs)' % (status, label, rc, elapsed), flush=True)
    print(
        'Total suites: %d | Passed: %d | Failed: %d | Timed out: %d'
        % (len(results), n_pass, n_fail, n_timeout),
        flush=True,
    )

    sys.exit(1 if any_fail else 0)


if __name__ == '__main__':
    main()
