# -*- coding: utf-8 -*-
"""Shared runtime helpers for the offline Python 3.10 symbolic math engine."""
import ctypes
import logging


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
