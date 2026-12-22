#!/usr/bin/env python3
"""Shared stdlib-only Python 3.10 CI runner for SymPy math & pedagogy suites.

Performs:
1. Strict Python 3.10 AST syntax validation across app/src/main/python/ and tests/.
2. Static exit-code guard audit across all active scripts in tests/.
3. Subprocess execution of configured suites with PYTHONPATH=app/src/main/python,
   printing a per-suite pass/fail summary and exiting 1 if any check or suite fails.
"""
import argparse
import ast
import glob
import os
import subprocess
import sys
import time

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PYTHON_DIR = os.path.join(REPO_ROOT, 'app', 'src', 'main', 'python')
TESTS_DIR = os.path.join(REPO_ROOT, 'tests')

CORE_SUITES = [
    'tests/pedagogy_suite.py',
    'tests/valid_suite.py',
    'tests/step_suite.py',
    'tests/ode_suite.py',
    'tests/laplace_suite.py',
]


def _handler_catches(handler):
    """Return (catches_base, catches_exception, catches_assertion) for an ExceptHandler."""
    if handler.type is None:
        return True, True, True
    names = set()

    def _collect(node):
        if isinstance(node, ast.Name):
            names.add(node.id)
        elif isinstance(node, ast.Tuple):
            for elt in node.elts:
                _collect(elt)

    _collect(handler.type)
    catches_base = 'BaseException' in names
    catches_exc = catches_base or 'Exception' in names
    catches_assert = catches_exc or 'AssertionError' in names
    return catches_base, catches_exc, catches_assert


def _is_system_exit_raise(node):
    exc = node.exc
    if isinstance(exc, ast.Name) and exc.id == 'SystemExit':
        return True
    if isinstance(exc, ast.Call) and isinstance(exc.func, ast.Name) and exc.func.id == 'SystemExit':
        return True
    return False


def _has_exit_guard(tree):
    def _walk(node, caught_base=False, caught_exc=False, caught_assert=False):
        if isinstance(node, ast.Assert):
            if not caught_assert:
                return True
        elif isinstance(node, ast.Raise):
            if _is_system_exit_raise(node):
                if not caught_base:
                    return True
            elif not caught_exc:
                return True
        elif isinstance(node, ast.Call):
            fn = node.func
            if isinstance(fn, ast.Attribute) and fn.attr == 'exit' and not caught_base:
                return True
            if isinstance(fn, ast.Name) and fn.id in ('exit', 'SystemExit') and not caught_base:
                return True
        elif isinstance(node, ast.Try):
            h_base = caught_base
            h_exc = caught_exc
            h_assert = caught_assert
            for h in node.handlers:
                cb, ce, ca = _handler_catches(h)
                h_base = h_base or cb
                h_exc = h_exc or ce
                h_assert = h_assert or ca
            for stmt in node.body:
                if _walk(stmt, h_base, h_exc, h_assert):
                    return True
            for h in node.handlers:
                for stmt in h.body:
                    if _walk(stmt, caught_base, caught_exc, caught_assert):
                        return True
            for stmt in node.orelse:
                if _walk(stmt, caught_base, caught_exc, caught_assert):
                    return True
            for stmt in node.finalbody:
                if _walk(stmt, caught_base, caught_exc, caught_assert):
                    return True
            return False

        for child in ast.iter_child_nodes(node):
            if _walk(child, caught_base, caught_exc, caught_assert):
                return True
        return False

    return _walk(tree)


def audit_python310_ast():
    py_files = sorted(glob.glob(os.path.join(PYTHON_DIR, '*.py')))
    py_files += sorted(glob.glob(os.path.join(TESTS_DIR, '**', '*.py'), recursive=True))
    errors = []
    for path in py_files:
        rel = os.path.relpath(path, REPO_ROOT)
        try:
            with open(path, encoding='utf-8') as fh:
                ast.parse(fh.read(), rel, feature_version=(3, 10))
        except SyntaxError as exc:
            errors.append((rel, str(exc)))
    return len(py_files), errors


def audit_exit_guards():
    scripts = sorted(glob.glob(os.path.join(TESTS_DIR, '*.py')))
    unguarded = []
    for path in scripts:
        rel = os.path.relpath(path, REPO_ROOT)
        with open(path, encoding='utf-8') as fh:
            tree = ast.parse(fh.read(), rel, feature_version=(3, 10))
        if not _has_exit_guard(tree):
            unguarded.append(rel)
    return len(scripts), unguarded


def run_suite(suite_rel):
    suite_abs = os.path.join(REPO_ROOT, suite_rel)
    env = os.environ.copy()
    existing_pp = env.get('PYTHONPATH', '')
    env['PYTHONPATH'] = PYTHON_DIR if not existing_pp else PYTHON_DIR + os.pathsep + existing_pp
    print('=== RUN %s ===' % suite_rel, flush=True)
    t0 = time.time()
    proc = subprocess.run([sys.executable, suite_abs], cwd=REPO_ROOT, env=env)
    elapsed = time.time() - t0
    return suite_rel, proc.returncode, elapsed


def main(argv=None):
    parser = argparse.ArgumentParser(description='Run Python 3.10 AST/guard checks and CI suites.')
    parser.add_argument('--audit-only', action='store_true', help='Only run AST 3.10 and exit-guard audits.')
    parser.add_argument('suites', nargs='*', help='Optional suite paths relative to repo root.')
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
        print('EXIT-GUARD AUDIT FAIL (%d/%d scripts missing exit guard):' % (len(unguarded), n_scripts))
        for rel in unguarded:
            print('  UNGUARDED %s' % rel)
    else:
        print('EXIT-GUARD AUDIT OK (%d active scripts)' % n_scripts)

    if args.audit_only:
        sys.exit(1 if any_fail else 0)

    suites = args.suites if args.suites else CORE_SUITES
    results = []
    for suite_rel in suites:
        res = run_suite(suite_rel)
        results.append(res)
        if res[1] != 0:
            any_fail = True

    print('\n=== CI SUITE SUMMARY ===')
    for suite_rel, rc, elapsed in results:
        status = 'PASS' if rc == 0 else 'FAIL'
        print('  %-4s %-30s (rc=%d, %.1fs)' % (status, suite_rel, rc, elapsed))

    sys.exit(1 if any_fail else 0)


if __name__ == '__main__':
    main()
