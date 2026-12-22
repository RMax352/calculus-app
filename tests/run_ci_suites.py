#!/usr/bin/env python3
"""Shared stdlib-only Python 3.10 CI runner for SymPy math & pedagogy suites.

Performs:
1. Strict Python 3.10 AST syntax validation across app/src/main/python/ and tests/.
2. Static exit-code guard audit across all top-level scripts in tests/, rejecting
   scripts whose only assert/raise statements sit inside try/except blocks without
   a real failing exit path.
3. Manifest completeness audit against tests/ci_manifest.json, failing if any
   top-level tests/*.py file (other than tests/run_ci_suites.py) is unregistered.
4. Subprocess execution of configured tier/shard or explicit suites with
   PYTHONPATH=app/src/main/python and explicit per-suite timeouts, exiting 1 if
   any check or suite fails or times out.
"""
import argparse
import ast
import glob
import json
import os
import subprocess
import sys
import time

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PYTHON_DIR = os.path.join(REPO_ROOT, 'app', 'src', 'main', 'python')
TESTS_DIR = os.path.join(REPO_ROOT, 'tests')
MANIFEST_PATH = os.path.join(TESTS_DIR, 'ci_manifest.json')
RUNNER_REL = 'tests/run_ci_suites.py'
VALID_TIERS = ('fast', 'extended')
DEFAULT_TIMEOUT = 300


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


def audit_python310_ast():
    py_files = sorted(glob.glob(os.path.join(PYTHON_DIR, '**', '*.py'), recursive=True))
    py_files += sorted(glob.glob(os.path.join(TESTS_DIR, '**', '*.py'), recursive=True))
    errors = []
    for path in py_files:
        rel = _norm_rel(os.path.relpath(path, REPO_ROOT))
        try:
            with open(path, encoding='utf-8') as fh:
                ast.parse(fh.read(), rel, feature_version=(3, 10))
        except SyntaxError as exc:
            errors.append((rel, str(exc)))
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
            (_norm_rel(s), args.timeout or timeout_by_path.get(_norm_rel(s), DEFAULT_TIMEOUT))
            for s in args.suites
        ]
    else:
        tier = args.tier or 'fast'
        if tier == 'all':
            entries = list(tiers.get('fast', [])) + list(tiers.get('extended', []))
        else:
            entries = list(tiers.get(tier, []))
        selected = [
            (_norm_rel(e['path']), args.timeout or e['timeout'])
            for e in entries
        ]

    if args.shard:
        shard_idx, shard_total = _parse_shard(args.shard)
        selected = selected[shard_idx::shard_total]

    return selected


def run_suite(suite_rel, timeout_s):
    suite_abs = os.path.join(REPO_ROOT, suite_rel)
    env = os.environ.copy()
    existing_pp = env.get('PYTHONPATH', '')
    env['PYTHONPATH'] = PYTHON_DIR if not existing_pp else PYTHON_DIR + os.pathsep + existing_pp
    print('=== RUN %s (timeout=%ss) ===' % (suite_rel, timeout_s), flush=True)
    t0 = time.time()
    try:
        proc = subprocess.run([sys.executable, suite_abs], cwd=REPO_ROOT, env=env, timeout=timeout_s)
        rc = proc.returncode
    except subprocess.TimeoutExpired:
        elapsed = time.time() - t0
        print('TIMEOUT %s after %.1fs (limit=%ss)' % (suite_rel, elapsed, timeout_s), flush=True)
        return suite_rel, 124, elapsed
    elapsed = time.time() - t0
    return suite_rel, rc, elapsed


def main(argv=None):
    parser = argparse.ArgumentParser(description='Run Python 3.10 AST/guard/manifest checks and tiered CI suites.')
    parser.add_argument('--audit-only', action='store_true', help='Only run AST 3.10, exit-guard, and manifest audits.')
    parser.add_argument('--tier', choices=('fast', 'extended', 'all'), help='Run suites from a manifest tier.')
    parser.add_argument('--shard', help='Run deterministic shard INDEX/TOTAL (1-indexed, e.g. 1/4).')
    parser.add_argument('--timeout', type=float, help='Override per-suite timeout in seconds.')
    parser.add_argument('suites', nargs='*', help='Optional explicit suite paths relative to repo root.')
    args = parser.parse_args(argv)

    any_fail = False

    n_files, ast_errors = audit_python310_ast()
    if ast_errors:
        any_fail = True
        print('AST 3.10 FAIL (%d errors across %d files):' % (len(ast_errors), n_files))
        for rel, msg in ast_errors:
            print('  SYNTAX ERROR %s: %s' % (rel, msg))
    else:
        print('AST 3.10 OK (%d files)' % n_files)

    n_scripts, unguarded = audit_exit_guards()
    if unguarded:
        any_fail = True
        print('EXIT-GUARD AUDIT FAIL (%d/%d scripts missing failing exit guard):' % (len(unguarded), n_scripts))
        for rel in unguarded:
            print('  UNGUARDED %s' % rel)
    else:
        print('EXIT-GUARD AUDIT OK (%d active scripts)' % n_scripts)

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
        print('Aborting suite execution due to audit failures.')
        sys.exit(1)

    tiers = load_manifest()
    try:
        selected = _resolve_suites(args, tiers)
    except ValueError as exc:
        print('ERROR: %s' % exc)
        sys.exit(2)

    results = []
    for suite_rel, timeout_s in selected:
        res = run_suite(suite_rel, timeout_s)
        results.append(res)
        if res[1] != 0:
            any_fail = True

    print('\n=== CI SUITE SUMMARY ===')
    for suite_rel, rc, elapsed in results:
        status = 'PASS' if rc == 0 else ('TMO ' if rc == 124 else 'FAIL')
        print('  %-4s %-36s (rc=%d, %.1fs)' % (status, suite_rel, rc, elapsed))

    sys.exit(1 if any_fail else 0)


if __name__ == '__main__':
    main()
