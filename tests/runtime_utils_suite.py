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

    def test_doit_budget_reraises_unexpected_base_exception(self):
        class _CustomBase(BaseException):
            pass

        class _FatalExpr:
            def doit(self):
                raise _CustomBase("fatal")

        with self.assertRaises(_CustomBase):
            api._doit_budget(_FatalExpr(), secs=1)

    def test_doit_budget_interrupted_by_cancel_all(self):
        import threading
        import time

        started = threading.Event()
        out = {}

        class _SlowExpr:
            def doit(self):
                started.set()
                t0 = time.time()
                while time.time() - t0 < 5.0:
                    time.sleep(0.02)
                return "done"

        expr = _SlowExpr()

        def worker():
            out["res"] = api._doit_budget(expr, secs=5.0)

        th = threading.Thread(target=worker, daemon=True)
        th.start()
        self.assertTrue(started.wait(2.0))
        t0 = time.time()
        killed = api.cancel_all()
        th.join(2.0)
        elapsed = time.time() - t0

        self.assertFalse(th.is_alive())
        self.assertGreaterEqual(killed, 1)
        self.assertLess(elapsed, 1.5)
        self.assertIs(out.get("res"), expr)
        with E._CAPPED_LOCK:
            self.assertEqual([t for t in E._CAPPED if t.is_alive()], [])

    def test_unreachable_functions_removed(self):
        for name in ("_op_count", "_rref_steps", "matrix_op", "_lap_rule", "laplace", "ode_system"):
            self.assertFalse(hasattr(adv, name), msg="Expected adv." + name + " to be removed")
        self.assertTrue(hasattr(adv, "_ilap_rule"))
        self.assertFalse(hasattr(E, "partial"))


class TestDeadlinePropagationAndExitGuard(unittest.TestCase):
    def test_integral_sym_propagates_deadline_without_calling_sp_integrate(self):
        import sympy as sp

        with mock.patch.object(E, "_run_capped", side_effect=E._Deadline()):
            with mock.patch.object(sp, "integrate") as mock_integrate:
                with self.assertRaises(E._Deadline):
                    E._integral_sym("x^2 + 1")
                mock_integrate.assert_not_called()

    def test_integral_sym_checks_tls_deadline_before_sp_integrate(self):
        import time
        import sympy as sp

        prev = getattr(E._TLS, "end", None)
        E._TLS.end = time.time() - 1.0
        try:
            with mock.patch.object(E, "_run_capped", return_value=(None, "timeout")):
                with mock.patch.object(sp, "integrate") as mock_integrate:
                    with self.assertRaises(E._Deadline):
                        E._integral_sym("x^2 + 1")
                    mock_integrate.assert_not_called()
        finally:
            if prev is None:
                E._TLS.__dict__.pop("end", None)
            else:
                E._TLS.end = prev

    def test_definite_integral_fallback_checks_tls_deadline(self):
        import time
        import sympy as sp

        prev = getattr(E._TLS, "end", None)
        E._TLS.end = time.time() + 10.0
        call_count = {"n": 0}
        orig_integrate = sp.integrate

        def guarded_integrate(*args, **kwargs):
            call_count["n"] += 1
            if call_count["n"] == 1:
                # First call is indefinite sp.integrate(f, x); expire deadline before definite check
                E._TLS.end = time.time() - 1.0
                return orig_integrate(*args, **kwargs)
            raise AssertionError("sp.integrate fallback should not be called after deadline expired")

        try:
            with mock.patch.object(E, "_run_capped", return_value=(None, "steps")):
                with mock.patch.object(sp, "integrate", side_effect=guarded_integrate):
                    with self.assertRaises(E._Deadline):
                        E._integral_sym("x^2", "0", "oo")
            self.assertEqual(call_count["n"], 1)
        finally:
            if prev is None:
                E._TLS.__dict__.pop("end", None)
            else:
                E._TLS.end = prev

    def test_simp_separates_local_deadline_from_outer_deadline(self):
        import time
        import sympy as sp

        # 1) Local with_deadline timeout raises _LocalDeadline, which _simp catches
        def slow_fn():
            for _ in range(1000000):
                pass
            return 1

        with self.assertRaises(E._LocalDeadline):
            E.with_deadline(slow_fn, 0.001)

        # 2) Outer _Deadline raised inside _simp propagates out of _integral_sym
        with mock.patch.object(E, "with_deadline", side_effect=E._Deadline()):
            with self.assertRaises(E._Deadline):
                E._integral_sym("x^2", "0", "1")

        # 3) Local _LocalDeadline raised inside _simp is caught and returns a valid result
        with mock.patch.object(E, "with_deadline", side_effect=E._LocalDeadline()):
            res = E._integral_sym("x^2", "0", "1")
            self.assertTrue(res.get("ok"))

        # 4) with_deadline honors expired outer _TLS.end by raising _Deadline
        prev = getattr(E._TLS, "end", None)
        E._TLS.end = time.time() - 1.0
        try:
            with self.assertRaises(E._Deadline):
                E.with_deadline(lambda: 42, 5)
        finally:
            if prev is None:
                E._TLS.__dict__.pop("end", None)
            else:
                E._TLS.end = prev

    def test_run_capped_integral_sym_unwinds_cleanly_with_no_orphan_threads(self):
        import time
        import sympy as sp
        from sympy.integrals import manualintegrate as mi

        def hang_steps(_f, _x):
            while True:
                time.sleep(0.02)

        with mock.patch.object(mi, "integral_steps", side_effect=hang_steps):
            with mock.patch.object(sp, "integrate") as mock_integrate:
                res, err = E._run_capped(lambda: E._integral_sym("x^2 + 1"), 0.25)
                self.assertIsNone(res)
                self.assertEqual(err, "timeout")
                mock_integrate.assert_not_called()
        E._kill_compute()
        alive = [t for t in E._CAPPED if t.is_alive()]
        self.assertEqual(alive, [])

    def test_has_exit_guard_rejects_caught_assert_and_raise(self):
        import ast

        tests_dir = os.path.dirname(os.path.abspath(__file__))
        if tests_dir not in sys.path:
            sys.path.insert(0, tests_dir)
        import run_ci_suites

        caught_assert = ast.parse("try:\n    assert False\nexcept Exception:\n    pass\n")
        self.assertFalse(run_ci_suites._has_exit_guard(caught_assert))

        caught_raise = ast.parse("try:\n    raise RuntimeError('x')\nexcept Exception:\n    pass\n")
        self.assertFalse(run_ci_suites._has_exit_guard(caught_raise))

        bare_except = ast.parse("try:\n    assert False\nexcept:\n    pass\n")
        self.assertFalse(run_ci_suites._has_exit_guard(bare_except))

        with_sys_exit = ast.parse("import sys\ntry:\n    assert False\nexcept Exception:\n    pass\nsys.exit(1)\n")
        self.assertTrue(run_ci_suites._has_exit_guard(with_sys_exit))

        uncaught_assert = ast.parse("assert 1 == 1\n")
        self.assertTrue(run_ci_suites._has_exit_guard(uncaught_assert))


class TestCappedRunnerAndThreadLocalState(unittest.TestCase):
    def test_run_limited_delegates_to_run_capped(self):
        import time

        self.assertEqual(E._run_limited(lambda: 42, 1.0), 42)

        def raise_value_error():
            raise ValueError("nonelem")

        with self.assertRaises(ValueError):
            E._run_limited(raise_value_error, 1.0)

        def raise_deadline():
            raise E._Deadline()

        with self.assertRaises(TimeoutError):
            E._run_limited(raise_deadline, 1.0)

        def slow():
            while True:
                time.sleep(0.02)

        with self.assertRaises(TimeoutError):
            E._run_limited(slow, 0.15)

        E._kill_compute()
        with E._CAPPED_LOCK:
            self.assertEqual([t for t in E._CAPPED if t.is_alive()], [])

    def test_run_capped_propagates_and_restores_forcevar(self):
        import sympy as sp

        x, t = sp.symbols("x t")
        prev = E.get_forcevar()
        E.set_forcevar("t")
        try:
            def outer():
                seen_outer = (E.get_forcevar(), E.autovar(x + t))
                inner_res, inner_err = E._run_capped(
                    lambda: (E.get_forcevar(), E.autovar(x + t), E.set_forcevar("u"), E.get_forcevar()),
                    1.0,
                )
                return seen_outer, inner_res, inner_err, E.get_forcevar()

            res, err = E._run_capped(outer, 2.0)
            self.assertIsNone(err)
            seen_outer, inner_res, inner_err, after_inner = res
            self.assertEqual(seen_outer, ("t", t))
            self.assertIsNone(inner_err)
            self.assertEqual(inner_res[0], "t")
            self.assertEqual(inner_res[1], t)
            self.assertEqual(inner_res[3], "u")
            self.assertEqual(after_inner, "t")
            self.assertEqual(E.get_forcevar(), "t")
        finally:
            E.set_forcevar(prev)

    def test_concurrent_forcevar_and_lasth_isolated(self):
        import threading
        import sympy as sp

        self.assertFalse(hasattr(E, "FORCEVAR"))
        self.assertFalse(hasattr(E, "_LASTH"))

        x, t, y = sp.symbols("x t y")
        b1 = threading.Barrier(2)
        b2 = threading.Barrier(2)
        results = {}
        errors = []

        def worker(name, var_name, expr, sym):
            try:
                E.set_forcevar(var_name)
                b1.wait(timeout=5.0)
                fv_before = E.get_forcevar()
                av = E.autovar(x + t + y)
                us = E.try_usub(expr, sym)
                b2.wait(timeout=5.0)
                last_h = getattr(E._TLS, "last_h", None)
                fv_after = E.get_forcevar()
                results[name] = (fv_before, av, us is not None, last_h[1] if last_h else None, fv_after)
            except BaseException as exc:
                errors.append((name, repr(exc)))
            finally:
                E.set_forcevar(None)

        th_a = threading.Thread(target=worker, args=("A", "t", sp.sin(2 * t + 1), t), daemon=True)
        th_b = threading.Thread(target=worker, args=("B", "y", sp.cos(3 * y + 2), y), daemon=True)
        th_a.start()
        th_b.start()
        th_a.join(10.0)
        th_b.join(10.0)

        self.assertEqual(errors, [])
        self.assertEqual(results["A"], ("t", t, True, 2 * t + 1, "t"))
        self.assertEqual(results["B"], ("y", y, True, 3 * y + 2, "y"))


class TestBoundedWorkerPool(unittest.TestCase):
    def test_pool_reuses_workers_and_clears_tls_after_deadline(self):
        import threading
        import time

        class _TestDeadline(BaseException):
            pass

        pool = runtime_utils.BoundedWorkerPool("unit", max_workers=2, deadline_exc=_TestDeadline)
        seen_tids = set()
        seen_tokens = []

        # 1) Normal tasks reuse bounded threads and observe their request token
        for i in range(6):
            res, err, timed_out = pool.run(
                lambda: (threading.get_ident(), runtime_utils.get_request_token()),
                timeout=2.0,
                request_token=100 + i,
            )
            self.assertFalse(timed_out)
            self.assertIsNone(err)
            seen_tids.add(res[0])
            seen_tokens.append(res[1])
        self.assertLessEqual(len(seen_tids), 2)
        self.assertEqual(seen_tokens, [100 + i for i in range(6)])

        # 2) Timed-out task that unwinds on _TestDeadline returns worker to pool with cleared TLS
        def slow_interruptible():
            for _ in range(500):
                time.sleep(0.01)
            return "never"

        res, err, timed_out = pool.run(
            slow_interruptible,
            timeout=0.05,
            deadline_exc=_TestDeadline,
            grace_rounds=2,
            grace_timeout=0.3,
            request_token=999,
        )
        self.assertTrue(timed_out)
        self.assertIsNone(res)
        self.assertLessEqual(pool.worker_count(), 2)

        # Next task without token must NOT see stale token 999
        res2, err2, timed_out2 = pool.run(
            lambda: runtime_utils.get_request_token(),
            timeout=2.0,
            request_token=None,
        )
        self.assertFalse(timed_out2)
        self.assertIsNone(err2)
        self.assertIsNone(res2)

    def test_pool_retires_stuck_worker_and_replaces_lazily(self):
        import threading

        release_stuck = threading.Event()

        class _TestDeadline(BaseException):
            pass

        pool = runtime_utils.BoundedWorkerPool("retire", max_workers=1, deadline_exc=_TestDeadline)

        def stuck_task():
            # Simulate a C-extension or uninterruptible wait that ignores _TestDeadline until released
            while not release_stuck.is_set():
                try:
                    release_stuck.wait(0.05)
                except _TestDeadline:
                    pass
            return "done"

        try:
            res, err, timed_out = pool.run(
                stuck_task,
                timeout=0.03,
                deadline_exc=_TestDeadline,
                grace_rounds=1,
                grace_timeout=0.05,
                request_token=1,
            )
            self.assertTrue(timed_out)
            self.assertEqual(pool.worker_count(), 0)

            # Pool lazily spawns a replacement worker up to max_workers=1
            res2, err2, timed_out2 = pool.run(lambda: 123, timeout=2.0, request_token=2)
            self.assertFalse(timed_out2)
            self.assertIsNone(err2)
            self.assertEqual(res2, 123)
            self.assertEqual(pool.worker_count(), 1)
        finally:
            release_stuck.set()


if __name__ == "__main__":
    suite = unittest.defaultTestLoader.loadTestsFromModule(sys.modules[__name__])
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    sys.exit(0 if result.wasSuccessful() else 1)
