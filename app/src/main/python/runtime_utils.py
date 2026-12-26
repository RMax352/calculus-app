# -*- coding: utf-8 -*-
"""Shared runtime helpers for the offline Python 3.10 symbolic math engine."""
import ctypes
import logging
import re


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
