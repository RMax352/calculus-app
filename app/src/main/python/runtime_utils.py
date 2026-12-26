# -*- coding: utf-8 -*-
"""Shared runtime helpers for the offline Python 3.10 symbolic math engine."""
import ctypes
import logging
import queue
import re
import threading
import time


_POWFN_RE = re.compile(r'\\(ln|sin|cos|tan|cot|sec|csc|sinh|cosh|tanh)\{\\left\(')


def _powfn(t):
    pos = 0
    while True:
        m = _POWFN_RE.search(t, pos)
        if not m:
            return t
        i = m.end()
        depth = 1
        while i < len(t) and depth:
            if t.startswith('\\left(', i):
                depth += 1
                i += 6
            elif t.startswith('\\right)', i):
                depth -= 1
                i += 7
            else:
                i += 1
        if depth:
            return t
        inner_end = i - 7
        if t[i:i + 1] == '}' and t[i + 1:i + 3] == '^{':
            k = t.find('}', i + 3)
            if k > 0 and t[i + 3:k].isdigit():
                inner = t[m.end():inner_end].strip()
                rep = '\\%s^{%s}\\left(%s\\right)' % (m.group(1), t[i + 3:k], inner)
                t = t[:m.start()] + rep + t[k + 1:]
                pos = m.start() + len(rep)
                continue
        pos = m.end()


def fixtex(t):
    t = t.replace('\\log', '\\ln')
    t = _powfn(t)
    for a_, b_ in (
        ('acos', 'arccos'),
        ('asin', 'arcsin'),
        ('atan', 'arctan'),
        ('acot', 'arccot'),
        ('asinh', 'arcsinh'),
        ('acosh', 'arccosh'),
    ):
        t = t.replace('\\operatorname{%s}' % a_, '\\%s' % b_).replace('\\%s{' % a_, '\\%s{' % b_)
    return t


def get_logger(name):
    """Return a logger under the calculus namespace."""
    if not name:
        return logging.getLogger("calculus")
    if name == "calculus" or name.startswith("calculus."):
        return logging.getLogger(name)
    return logging.getLogger("calculus." + name)


_LOG = get_logger("runtime_utils")


def log_suppressed(logger, context, exc):
    """Record a suppressed exception at debug level with exception type and message."""
    logger.debug("%s suppressed (%s): %s", context, type(exc).__name__, exc)


def inject_async_exc(thread, exc_type):
    """Safely inject an asynchronous exception into a Python thread.

    Guards against ``thread is None`` or ``thread.ident is None`` and rolls back
    CPython thread state with ``ctypes.py_object(None)`` if
    ``PyThreadState_SetAsyncExc`` reports more than one affected thread.

    Returns ``1`` if the exception was injected into exactly one thread,
    otherwise ``0``.
    """
    if thread is None:
        return 0
    tid = getattr(thread, "ident", None)
    if tid is None:
        return 0
    try:
        res = ctypes.pythonapi.PyThreadState_SetAsyncExc(
            ctypes.c_ulong(tid),
            ctypes.py_object(exc_type),
        )
    except Exception as exc:
        _LOG.warning(
            "PyThreadState_SetAsyncExc failed for tid=%s (%s): %s",
            tid,
            type(exc).__name__,
            exc,
        )
        return 0
    if res == 1:
        return 1
    if res == 0:
        _LOG.debug("PyThreadState_SetAsyncExc found no active thread for tid=%s", tid)
        return 0
    if res > 1:
        _LOG.error(
            "PyThreadState_SetAsyncExc affected %d threads for tid=%s; rolling back",
            res,
            tid,
        )
        try:
            ctypes.pythonapi.PyThreadState_SetAsyncExc(
                ctypes.c_ulong(tid),
                ctypes.py_object(None),
            )
        except Exception as exc:
            _LOG.error(
                "PyThreadState_SetAsyncExc rollback failed for tid=%s (%s): %s",
                tid,
                type(exc).__name__,
                exc,
            )
        return 0
    return 0


def split_top_level(text, seps=",", strip=False, drop_empty=False):
    """Split *text* on any character in *seps* at bracket depth 0.

    Tracks ``()``, ``[]``, and ``{}`` nesting depth. Preserves caller-specific
    stripping and empty-token filtering via *strip* and *drop_empty*.
    """
    out = []
    depth = 0
    cur = ""
    for ch in text:
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
        if ch in seps and depth == 0:
            out.append(cur)
            cur = ""
        else:
            cur += ch
    out.append(cur)
    if strip:
        out = [part.strip() for part in out]
    if drop_empty:
        out = [part for part in out if part.strip()]
    return out


_TASK_TLS = threading.local()


def get_request_token():
    """Return the current thread's active request generation token, or None."""
    return getattr(_TASK_TLS, "request_token", None)


def set_request_token(token):
    """Set the current thread's active request generation token."""
    _TASK_TLS.request_token = token


def clear_request_token():
    """Clear the current thread's request generation token metadata."""
    _TASK_TLS.__dict__.pop("request_token", None)


def token_matches(task_token, max_token):
    """Return True if *task_token* is eligible for cancellation by *max_token*.

    ``max_token is None`` matches every active task. Otherwise, untokened tasks
    (``task_token is None``) are treated as token 0 and match any ``max_token >= 0``.
    """
    if max_token is None:
        return True
    eff = 0 if task_token is None else task_token
    return eff <= max_token


class _DoneSignal:
    """Async-exception-safe one-shot signal backed by C queue.SimpleQueue."""

    __slots__ = ("_set", "_q")

    def __init__(self):
        self._set = False
        self._q = queue.SimpleQueue()

    def is_set(self):
        return self._set

    def set(self):
        if not self._set:
            self._set = True
            self._q.put(True)

    def wait(self, timeout=None):
        if self._set:
            return True
        try:
            self._q.get(timeout=timeout)
            self._q.put(True)
            return True
        except queue.Empty:
            return self._set


class _PoolTask:
    __slots__ = ("fn", "request_token", "done_event", "result", "error", "has_error")

    def __init__(self, fn, request_token):
        self.fn = fn
        self.request_token = request_token
        self.done_event = _DoneSignal()
        self.result = None
        self.error = None
        self.has_error = False


class _PoolTaskHandle:
    """Handle to a running task inside a BoundedWorkerPool."""

    __slots__ = ("_worker", "_task", "thread", "request_token")

    def __init__(self, worker, task):
        self._worker = worker
        self._task = task
        self.thread = worker.thread
        self.request_token = task.request_token

    def is_active(self):
        return (not self._task.done_event.is_set()) and self._worker.is_running(self._task)

    def interrupt(self, exc_type):
        return self._worker.interrupt(self._task, exc_type)

    def wait(self, timeout=None):
        return self._task.done_event.wait(timeout)


class _PooledWorker:
    def __init__(self, pool, name, deadline_exc, cleanup, ephemeral=False):
        self._pool = pool
        self._deadline_exc = deadline_exc
        self._cleanup = cleanup
        self._ephemeral = ephemeral
        self._lock = threading.Lock()
        self._inbox = queue.SimpleQueue()
        self._current_task = None
        self._retired = ephemeral
        self.thread = threading.Thread(target=self._loop, name=name, daemon=True)
        self.thread.start()

    def assign(self, task):
        with self._lock:
            self._current_task = task
        self._inbox.put(task)

    def is_running(self, task):
        with self._lock:
            return self._current_task is task

    def interrupt(self, task, exc_type):
        with self._lock:
            if self._current_task is not task:
                return 0
            return inject_async_exc(self.thread, exc_type)

    def retire(self, task):
        with self._lock:
            if self._current_task is not task:
                return False
            self._retired = True
            self._current_task = None
        self._inbox.put(None)
        return True

    def _loop(self):
        try:
            while True:
                with self._lock:
                    task = self._current_task
                    retired = self._retired
                if task is None:
                    if retired:
                        break
                    try:
                        msg = self._inbox.get(timeout=0.5)
                    except queue.Empty:
                        continue
                    except BaseException:
                        continue
                    if msg is None:
                        with self._lock:
                            if self._retired and self._current_task is None:
                                break
                        continue
                    task = msg

                was_retired = False
                try:
                    try:
                        set_request_token(task.request_token)
                        try:
                            task.result = task.fn()
                        except BaseException as exc:
                            task.error = exc
                            task.has_error = True
                        finally:
                            if self._cleanup is not None:
                                try:
                                    self._cleanup()
                                except BaseException:
                                    pass
                            clear_request_token()
                    except BaseException as exc:
                        if not task.has_error:
                            task.error = exc
                            task.has_error = True
                finally:
                    # Detach task atomically; retry if a late async exception lands mid-cleanup.
                    while True:
                        try:
                            with self._lock:
                                if self._current_task is task:
                                    self._current_task = None
                                was_retired = self._retired
                            break
                        except BaseException:
                            continue
                    # Flush any async exception injected just before detaching task.
                    try:
                        for _ in (0, 1):
                            pass
                    except BaseException:
                        pass
                    while True:
                        try:
                            task.done_event.set()
                            break
                        except BaseException:
                            continue

                if was_retired:
                    break
                while True:
                    try:
                        self._pool._release(self)
                        break
                    except BaseException:
                        continue
        finally:
            self._pool._on_worker_exit(self)


class BoundedWorkerPool:
    """Python 3.10 bounded reusable daemon worker pool with async-exc recovery.

    Workers are created lazily up to *max_workers*, reused across tasks after
    clearing thread-local metadata, and retired/replaced if a timed-out task
    fails to unwind within the configured grace period. Uses C-implemented
    ``threading.Lock`` and ``queue.SimpleQueue`` so async exception injection
    cannot corrupt pure-Python ``threading.Condition`` internals.
    """

    def __init__(self, name, max_workers=4, deadline_exc=None, cleanup=None):
        self._name = name
        self._max_workers = max(1, int(max_workers))
        self._deadline_exc = deadline_exc
        self._cleanup = cleanup
        self._lock = threading.Lock()
        self._idle = queue.SimpleQueue()
        self._workers = set()
        self._worker_threads = set()
        self._seq = 0
        self._created_count = 0

    @property
    def max_workers(self):
        return self._max_workers

    def worker_count(self):
        with self._lock:
            return len(self._workers)

    def _is_pool_thread(self):
        cur = threading.current_thread()
        with self._lock:
            return cur in self._worker_threads

    def _on_worker_exit(self, worker):
        with self._lock:
            self._workers.discard(worker)
            self._worker_threads.discard(worker.thread)

    def _acquire(self, timeout):
        deadline = None if timeout is None else (time.monotonic() + max(0.0, timeout))
        reentrant = self._is_pool_thread()
        while True:
            try:
                worker = self._idle.get_nowait()
                if worker.thread.is_alive():
                    return worker
                with self._lock:
                    self._workers.discard(worker)
                    self._worker_threads.discard(worker.thread)
                continue
            except queue.Empty:
                pass

            new_worker = None
            with self._lock:
                dead = [w for w in self._workers if not w.thread.is_alive()]
                for w in dead:
                    self._workers.discard(w)
                    self._worker_threads.discard(w.thread)
                if len(self._workers) < self._max_workers:
                    self._seq += 1
                    self._created_count += 1
                    worker = _PooledWorker(
                        self,
                        "%s-worker-%d" % (self._name, self._seq),
                        self._deadline_exc,
                        self._cleanup,
                        ephemeral=False,
                    )
                    self._workers.add(worker)
                    self._worker_threads.add(worker.thread)
                    new_worker = worker
            if new_worker is not None:
                return new_worker

            if reentrant:
                try:
                    worker = self._idle.get(timeout=0.05)
                    if worker.thread.is_alive():
                        return worker
                    continue
                except queue.Empty:
                    with self._lock:
                        self._seq += 1
                        seq = self._seq
                    return _PooledWorker(
                        self,
                        "%s-overflow-%d" % (self._name, seq),
                        self._deadline_exc,
                        self._cleanup,
                        ephemeral=True,
                    )

            if deadline is None:
                wait_s = 0.05
            else:
                rem = deadline - time.monotonic()
                if rem <= 0:
                    return None
                wait_s = min(rem, 0.05)
            try:
                worker = self._idle.get(timeout=wait_s)
                if worker.thread.is_alive():
                    return worker
            except queue.Empty:
                continue

    def _release(self, worker):
        put_back = False
        with self._lock:
            if worker in self._workers and worker.thread.is_alive():
                put_back = True
            else:
                self._workers.discard(worker)
                self._worker_threads.discard(worker.thread)
        if put_back:
            self._idle.put(worker)

    def _retire_worker(self, worker, task):
        retired = worker.retire(task)
        if retired:
            with self._lock:
                self._workers.discard(worker)
                self._worker_threads.discard(worker.thread)
        return retired

    def run(
        self,
        fn,
        timeout,
        deadline_exc=None,
        grace_rounds=1,
        grace_timeout=2.0,
        request_token=None,
        on_start=None,
        on_finish=None,
    ):
        exc_type = deadline_exc if deadline_exc is not None else self._deadline_exc
        t0 = time.monotonic()
        worker = self._acquire(timeout)
        if worker is None:
            return None, None, True
        task = _PoolTask(fn, request_token)
        handle = _PoolTaskHandle(worker, task)
        worker.assign(task)
        if on_start is not None:
            on_start(handle)
        timed_out = False
        try:
            if timeout is None:
                finished = task.done_event.wait()
            else:
                elapsed = time.monotonic() - t0
                rem = max(0.0, timeout - elapsed)
                finished = task.done_event.wait(rem)
            if not finished:
                timed_out = True
                for _ in range(max(1, int(grace_rounds))):
                    if task.done_event.is_set():
                        break
                    if exc_type is not None:
                        handle.interrupt(exc_type)
                    if task.done_event.wait(grace_timeout):
                        break
                if not task.done_event.is_set():
                    self._retire_worker(worker, task)
        finally:
            if on_finish is not None:
                on_finish(handle)
        if timed_out:
            return None, None, True
        if task.has_error:
            return None, task.error, False
        return task.result, None, False

