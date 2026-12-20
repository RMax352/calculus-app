# -*- coding: utf-8 -*-
"""Unit tests for runtime_utils, async cancellation guards, splitters, and pedagogy logging."""
import ctypes
import glob
import logging
import os
import sys
import unittest
from unittest import mock

PY_DIR = os.path.abspath(
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "python")
)
if PY_DIR not in sys.path:
    sys.path.insert(0, PY_DIR)

import adv
import api
import engine as E
import la
import pedagogy
import runtime_utils
import trans


class _FakeThread:
    def __init__(self, ident):
        self.ident = ident


class _ListHandler(logging.Handler):
    def __init__(self):
        super().__init__()
        self.records = []

    def emit(self, record):
        self.records.append(record)


class TestInjectAsyncExc(unittest.TestCase):
    def test_none_thread_and_none_ident_are_ignored(self):
        with mock.patch.object(ctypes.pythonapi, "PyThreadState_SetAsyncExc") as mock_set:
            self.assertEqual(runtime_utils.inject_async_exc(None, E._Deadline), 0)
            self.assertEqual(runtime_utils.inject_async_exc(_FakeThread(None), E._Deadline), 0)
            mock_set.assert_not_called()

    def test_return_code_zero_and_one(self):
        with mock.patch.object(ctypes.pythonapi, "PyThreadState_SetAsyncExc", return_value=0) as mock_set:
            self.assertEqual(runtime_utils.inject_async_exc(_FakeThread(12345), E._Deadline), 0)
            self.assertEqual(mock_set.call_count, 1)

        with mock.patch.object(ctypes.pythonapi, "PyThreadState_SetAsyncExc", return_value=1) as mock_set:
            self.assertEqual(runtime_utils.inject_async_exc(_FakeThread(12345), E._Deadline), 1)
            self.assertEqual(mock_set.call_count, 1)
            tid_arg, exc_arg = mock_set.call_args[0]
            self.assertEqual(tid_arg.value, 12345)
            self.assertIs(exc_arg.value, E._Deadline)

    def test_return_code_gt_one_triggers_rollback(self):
        handler = _ListHandler()
        logger = runtime_utils.get_logger("runtime_utils")
        logger.addHandler(handler)
        try:
            with mock.patch.object(
                ctypes.pythonapi, "PyThreadState_SetAsyncExc", side_effect=[2, 0]
            ) as mock_set:
                res = runtime_utils.inject_async_exc(_FakeThread(99999), E._Deadline)
                self.assertEqual(res, 0)
                self.assertEqual(mock_set.call_count, 2)
                first_tid, first_exc = mock_set.call_args_list[0][0]
                second_tid, second_exc = mock_set.call_args_list[1][0]
                self.assertEqual(first_tid.value, 99999)
                self.assertIs(first_exc.value, E._Deadline)
                self.assertEqual(second_tid.value, 99999)
                self.assertIsNone(second_exc.value)
        finally:
            logger.removeHandler(handler)
        self.assertTrue(any(r.levelno == logging.ERROR for r in handler.records))

    def test_no_raw_set_async_exc_outside_runtime_utils(self):
        for path in sorted(glob.glob(os.path.join(PY_DIR, "*.py"))):
            if os.path.basename(path) == "runtime_utils.py":
                continue
            src = open(path, encoding="utf-8").read()
            self.assertNotIn("PyThreadState_SetAsyncExc", src, msg="Raw call found in " + path)


class TestSplitTopLevel(unittest.TestCase):
    def test_api_e_split_args_behavior(self):
        self.assertEqual(api.E_split_args(""), [""])
        self.assertEqual(api.E_split_args("a, ,b"), ["a", " ", "b"])
        self.assertEqual(api.E_split_args("a,"), ["a", ""])
        self.assertEqual(
            api.E_split_args("f(1,2), [3,4], {5,6};7"),
            ["f(1,2)", " [3,4]", " {5,6};7"],
        )

    def test_la_split_top_behavior(self):
        self.assertEqual(la._split_top(""), [])
        self.assertEqual(la._split_top("a, ,b; c,"), ["a", "b", "c"])
        self.assertEqual(
            la._split_top("[[1,2],[3,4]], [[5,6];[7,8]]"),
            ["[[1,2],[3,4]]", "[[5,6];[7,8]]"],
        )
        self.assertEqual(la._split_top("a|b(1|2)|", seps="|"), ["a", "b(1|2)"])

    def test_trans_split_top_behavior(self):
        self.assertEqual(trans._split_top(""), [])
        self.assertEqual(
            trans._split_top("y''+y=0, y(0)=1 ; y'(0)=0 , "),
            ["y''+y=0", "y(0)=1", "y'(0)=0"],
        )
        self.assertEqual(
            trans._split_top("f(a,b); g(c;d)"),
            ["f(a,b)", "g(c;d)"],
        )

    def test_adv_split_top_commas_behavior(self):
        self.assertEqual(adv._split_top_commas(""), [])
        self.assertEqual(
            adv._split_top_commas("x+y=1\nx-y=0, (a,b);\n "),
            ["x+y=1", "x-y=0", "(a,b)"],
        )
        self.assertEqual(
            adv._split_top_commas("a\n(b\nc); d"),
            ["a", "(b\nc)", "d"],
        )


class TestPedagogyLoggingAndStrictMode(unittest.TestCase):
    def test_enrich_response_logs_error_and_respects_strict_flag(self):
        handler = _ListHandler()
        logger = runtime_utils.get_logger("api")
        logger.addHandler(handler)
        orig_strict = api._STRICT_PEDAGOGY
        try:
            with mock.patch.object(pedagogy, "enrich_response", side_effect=RuntimeError("boom")):
                api._STRICT_PEDAGOGY = False
                res = api.finalize({"ok": True, "title": "t", "steps": [], "result": "2"}, "calc", "1+1")
                self.assertEqual(res["result"], "2")
                self.assertTrue(
                    any(
                        r.levelno == logging.ERROR
                        and "RuntimeError" in r.getMessage()
                        and "boom" in r.getMessage()
                        and r.exc_info is not None
                        for r in handler.records
                    )
                )

                handler.records.clear()
                api._STRICT_PEDAGOGY = True
                with self.assertRaises(RuntimeError):
                    api.finalize({"ok": True, "title": "t", "steps": [], "result": "2"}, "calc", "1+1")
                self.assertTrue(any(r.levelno == logging.ERROR for r in handler.records))
        finally:
            api._STRICT_PEDAGOGY = orig_strict
            logger.removeHandler(handler)


class TestDoitBudgetAndDeadCode(unittest.TestCase):
    def test_doit_budget_handles_deadline_and_exception(self):
        class _CancelledExpr:
            def doit(self):
                raise E._Deadline()

        class _BrokenExpr:
            def doit(self):
                raise ValueError("bad doit")

        c_expr = _CancelledExpr()
        self.assertIs(api._doit_budget(c_expr, secs=1), c_expr)

        b_expr = _BrokenExpr()
        handler = _ListHandler()
        logger = runtime_utils.get_logger("api")
        prev_level = logger.level
        logger.setLevel(logging.DEBUG)
        logger.addHandler(handler)
        try:
            self.assertIs(api._doit_budget(b_expr, secs=1), b_expr)
            self.assertTrue(
                any(r.levelno == logging.DEBUG and "ValueError" in r.getMessage() for r in handler.records)
            )
        finally:
            logger.removeHandler(handler)
            logger.setLevel(prev_level)

    def test_unreachable_functions_removed(self):
        for name in ("_op_count", "_rref_steps", "matrix_op", "_lap_rule", "laplace", "ode_system"):
            self.assertFalse(hasattr(adv, name), msg="Expected adv." + name + " to be removed")
        self.assertTrue(hasattr(adv, "_ilap_rule"))
        self.assertFalse(hasattr(E, "partial"))


if __name__ == "__main__":
    suite = unittest.defaultTestLoader.loadTestsFromModule(sys.modules[__name__])
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    sys.exit(0 if result.wasSuccessful() else 1)
