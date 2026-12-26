# -*- coding: utf-8 -*-
"""Self-test suite for tests/run_ci_suites.py AST 3.10 and exit-guard audits."""
import ast
import os
import sys
import tempfile
import unittest
from unittest import mock

TESTS_DIR = os.path.dirname(os.path.abspath(__file__))
if TESTS_DIR not in sys.path:
    sys.path.insert(0, TESTS_DIR)

import run_ci_suites


def _parse(src):
    return ast.parse(src, '<fixture>', feature_version=(3, 10))


class TestHasExitGuard(unittest.TestCase):
    def test_rejects_caught_assert_in_try_except(self):
        src = (
            "bad = []\n"
            "for x in [1, 2]:\n"
            "    try:\n"
            "        assert x == 1\n"
            "    except Exception as e:\n"
            "        bad.append(e)\n"
            "print('FAILS', len(bad))\n"
        )
        self.assertFalse(run_ci_suites._has_exit_guard(_parse(src)))

    def test_rejects_caught_raise_in_try_except(self):
        src = (
            "bad = 0\n"
            "try:\n"
            "    if True:\n"
            "        raise ValueError('not extremum')\n"
            "except ValueError:\n"
            "    bad += 1\n"
            "print('fails', bad)\n"
        )
        self.assertFalse(run_ci_suites._has_exit_guard(_parse(src)))

    def test_rejects_raise_inside_signal_handler(self):
        src = (
            "import signal\n"
            "class TO(Exception): pass\n"
            "def _h(*a):\n"
            "    raise TO()\n"
            "signal.signal(signal.SIGALRM, _h)\n"
            "print('done')\n"
        )
        self.assertFalse(run_ci_suites._has_exit_guard(_parse(src)))

    def test_rejects_signal_handler_keyword_arg_and_caught_asserts(self):
        src = (
            "import signal\n"
            "class TO(Exception): pass\n"
            "def on_alarm(*a):\n"
            "    raise TO()\n"
            "signal.signal(signal.SIGALRM, handler=on_alarm)\n"
            "try:\n"
            "    assert False\n"
            "    raise RuntimeError('nope')\n"
            "except Exception:\n"
            "    pass\n"
        )
        self.assertFalse(run_ci_suites._has_exit_guard(_parse(src)))

    def test_rejects_script_without_any_guard(self):
        src = "x = 1 + 1\nprint(x)\n"
        self.assertFalse(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_uncaught_assert(self):
        src = "assert 1 + 1 == 2\n"
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_uncaught_assert_in_function(self):
        src = "def check():\n    assert 2 * 2 == 4\ncheck()\n"
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_assert_in_try_finally_without_except(self):
        src = "try:\n    assert True\nfinally:\n    pass\n"
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_uncaught_raise(self):
        src = "if False:\n    raise RuntimeError('boom')\n"
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_explicit_sys_exit(self):
        src = (
            "import sys\n"
            "bad = 0\n"
            "try:\n"
            "    assert False\n"
            "except AssertionError:\n"
            "    bad += 1\n"
            "sys.exit(1 if bad else 0)\n"
        )
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_raise_system_exit(self):
        src = "if True:\n    raise SystemExit(1)\n"
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_raise_system_exit_class(self):
        src = "if True:\n    raise SystemExit\n"
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))

    def test_accepts_unittest_main(self):
        src = (
            "import unittest\n"
            "class T(unittest.TestCase):\n"
            "    def test_ok(self):\n"
            "        self.assertEqual(1, 1)\n"
            "if __name__ == '__main__':\n"
            "    unittest.main()\n"
        )
        self.assertTrue(run_ci_suites._has_exit_guard(_parse(src)))


class TestRecursiveAudits(unittest.TestCase):
    def test_audit_python310_ast_scans_nested_python_dir(self):
        with tempfile.TemporaryDirectory() as tmp:
            py_dir = os.path.join(tmp, 'app', 'src', 'main', 'python')
            nested_py = os.path.join(py_dir, 'nested')
            tests_dir = os.path.join(tmp, 'tests')
            os.makedirs(nested_py)
            os.makedirs(tests_dir)

            with open(os.path.join(py_dir, 'ok.py'), 'w', encoding='utf-8') as fh:
                fh.write("x = 1\n")
            # Backslash inside f-string expression is invalid in Python 3.10.
            with open(os.path.join(nested_py, 'bad310.py'), 'w', encoding='utf-8') as fh:
                fh.write("s = f\"{'a\\nb'}\"\n")

            with mock.patch.object(run_ci_suites, 'REPO_ROOT', tmp), \
                    mock.patch.object(run_ci_suites, 'PYTHON_DIR', py_dir), \
                    mock.patch.object(run_ci_suites, 'TESTS_DIR', tests_dir):
                n_files, errors = run_ci_suites.audit_python310_ast()

            self.assertEqual(n_files, 2)
            self.assertEqual(len(errors), 1)
            self.assertEqual(errors[0][0].replace(os.sep, '/'), 'app/src/main/python/nested/bad310.py')

    def test_audit_exit_guards_scans_recursively_and_excludes_non_tests(self):
        with tempfile.TemporaryDirectory() as tmp:
            tests_dir = os.path.join(tmp, 'tests')
            mixed_dir = os.path.join(tests_dir, 'mixed')
            sub_dir = os.path.join(tests_dir, 'sub')
            os.makedirs(mixed_dir)
            os.makedirs(sub_dir)

            with open(os.path.join(tests_dir, 'ok_suite.py'), 'w', encoding='utf-8') as fh:
                fh.write("assert True\n")
            with open(os.path.join(sub_dir, 'silent_suite.py'), 'w', encoding='utf-8') as fh:
                fh.write("print('silent')\n")
            with open(os.path.join(mixed_dir, 'gen_deriv.py'), 'w', encoding='utf-8') as fh:
                fh.write("print('generator')\n")
            with open(os.path.join(mixed_dir, 'gen_mixed.py'), 'w', encoding='utf-8') as fh:
                fh.write("print('generator')\n")

            with mock.patch.object(run_ci_suites, 'REPO_ROOT', tmp), \
                    mock.patch.object(run_ci_suites, 'TESTS_DIR', tests_dir):
                n_scripts, unguarded = run_ci_suites.audit_exit_guards()

            self.assertEqual(n_scripts, 2)
            self.assertEqual(unguarded, ['tests/sub/silent_suite.py'])


class TestPep701Audit(unittest.TestCase):
    def _audit_source(self, src, filename='sample.py'):
        with tempfile.TemporaryDirectory() as tmp:
            py_dir = os.path.join(tmp, 'app', 'src', 'main', 'python')
            tests_dir = os.path.join(tmp, 'tests')
            os.makedirs(py_dir)
            os.makedirs(tests_dir)
            with open(os.path.join(py_dir, filename), 'w', encoding='utf-8') as fh:
                fh.write(src)
            with mock.patch.object(run_ci_suites, 'REPO_ROOT', tmp), \
                    mock.patch.object(run_ci_suites, 'PYTHON_DIR', py_dir), \
                    mock.patch.object(run_ci_suites, 'TESTS_DIR', tests_dir):
                return run_ci_suites.audit_python310_ast()

    def test_rejects_backslash_in_fstring_expression_string(self):
        n_files, errors = self._audit_source('x = 1\ns = f"{\'a\\nb\'}"\n')
        self.assertEqual(n_files, 1)
        self.assertEqual(len(errors), 1)
        self.assertIn('2', errors[0][1])

    def test_rejects_raw_string_backslash_in_fstring_expression(self):
        n_files, errors = self._audit_source("s = f\"{r'\\frac{1}{2}'}\"\n")
        self.assertEqual(n_files, 1)
        self.assertEqual(len(errors), 1)
        self.assertIn('1', errors[0][1])

    def test_rejects_explicit_line_continuation_in_fstring_expression(self):
        for src in (
            's = f"{1 + \\\n2}"\n',
            's = f"""{1 + \\\n2}"""\n',
        ):
            n_files, errors = self._audit_source(src)
            self.assertEqual(n_files, 1)
            self.assertGreaterEqual(len(errors), 1, msg='Expected error for %r' % (src,))
            self.assertIn('backslash', errors[0][1])
            self.assertIn('line ', errors[0][1])

    def test_rejects_backslash_in_format_spec_nested_expression(self):
        n_files, errors = self._audit_source('s = f"{x:{\'\\n\'}}"\n')
        self.assertEqual(n_files, 1)
        self.assertEqual(len(errors), 1)

    def test_rejects_backslash_in_nested_fstring_literal(self):
        n_files, errors = self._audit_source('s = f"{rf\'\\n\'}"\n')
        self.assertEqual(n_files, 1)
        self.assertEqual(len(errors), 1)

    def test_rejects_reused_outer_quote_delimiters(self):
        cases = [
            's = f"{"hello"}"\n',
            "s = f'{'hello'}'\n",
            's = f"""{"""hello"""}"""\n',
            's = f"{f"{x}"}"\n',
            's = f"{f\'{f"{x}"}\'}"\n',
            's = f"{\'a"b\'}"\n',
            's = f"{f\'a"b\'}"\n',
        ]
        for src in cases:
            n_files, errors = self._audit_source(src)
            self.assertEqual(n_files, 1)
            self.assertGreaterEqual(len(errors), 1, msg='Expected error for %r' % (src,))

    def test_rejects_comments_in_fstring_expressions(self):
        for src in (
            's = f"{1 # comment\n}"\n',
            's = f"""{1 # comment\n}"""\n',
            's = f"""{x = # debug comment\n}"""\n',
        ):
            n_files, errors = self._audit_source(src)
            self.assertEqual(n_files, 1)
            self.assertGreaterEqual(len(errors), 1, msg='Expected error for %r' % (src,))

    def test_rejects_unescaped_newlines_in_single_quoted_fstring_expressions(self):
        for src in (
            's = f"{\n1\n}"\n',
            "s = f'{\n1 + 2\n}'\n",
            's = f"{\'\'\'a\nb\'\'\'}"\n',
            's = f"{f\'\'\'a\nb\'\'\'}"\n',
        ):
            n_files, errors = self._audit_source(src)
            self.assertEqual(n_files, 1)
            self.assertGreaterEqual(len(errors), 1, msg='Expected error for %r' % (src,))

    def test_accepts_valid_python310_fstrings(self):
        src = (
            'a, b, x, y = 1, 2, 3, 4\n'
            'd = {"k": 10}\n'
            'seq = [1, 2, 3]\n'
            's1 = rf"\\frac{{{a}}}{{{b}}} + \\int_{0}^{1} x\\,dx"\n'
            's2 = rf"{x:\\n}"\n'
            's3 = f"{x:{y:\\n}}"\n'
            's4 = f"{d[\'k\']:>10}"\n'
            's5 = f"{seq[1:2]}"\n'
            's6 = f"{(z := 5):d}"\n'
            's7 = f"{(lambda v: v + 1)(x)}"\n'
            's8 = f"""{"hello"} and {\'world\'}"""\n'
            's9 = f"""{f"{x}"}"""\n'
            's10 = f"""{\n'
            '    a +\n'
            '    b\n'
            '}"""\n'
            's11 = f"{f\'{x}\'}"\n'
            's12 = f"# literal {\'a#b\'} {x:#x}"\n'
            's13 = f"line \\\ncontinuation {x}"\n'
        )
        n_files, errors = self._audit_source(src)
        self.assertEqual(n_files, 1)
        self.assertEqual(errors, [])

    def test_pep701_helper_skips_cleanly_when_tokens_unavailable(self):
        with mock.patch.object(run_ci_suites, '_HAS_PEP701_TOKENS', False):
            self.assertEqual(run_ci_suites._audit_pep701_fstrings('s = f"{"hello"}"\n'), [])


if __name__ == '__main__':
    suite = unittest.defaultTestLoader.loadTestsFromModule(sys.modules[__name__])
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    sys.exit(0 if result.wasSuccessful() else 1)
