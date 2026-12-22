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


NON_TEST_SCRIPTS = {
    'tests/mixed/gen_deriv.py',
    'tests/mixed/gen_mixed.py',
}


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
            fn = node.func
            if isinstance(fn, ast.Attribute) and isinstance(fn.value, ast.Name):
                if fn.value.id == 'sys' and fn.attr == 'exit':
                    return True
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
        rel = os.path.relpath(path, REPO_ROOT)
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
        rel = os.path.relpath(path, REPO_ROOT).replace(os.sep, '/')
        if rel in NON_TEST_SCRIPTS:
            continue
        n_scripts += 1
        with open(path, encoding='utf-8') as fh:
            tree = ast.parse(fh.read(), rel, feature_version=(3, 10))
        if not _has_exit_guard(tree):
            unguarded.append(rel)
    return n_scripts, unguarded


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
