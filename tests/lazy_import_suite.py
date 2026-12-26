# -*- coding: utf-8 -*-
"""Verify lazy domain module imports in api.py and exact rational units in units.py."""
import json
import sys
import sympy as sp

LAZY_MODULES = ('odes', 'adv', 'ctrl', 'trans', 'units')


def main():
    for mod in LAZY_MODULES + ('pedagogy',):
        assert mod not in sys.modules, 'Pre-existing module in sys.modules: %s' % mod

    import api

    loaded = [m for m in LAZY_MODULES + ('pedagogy',) if m in sys.modules]
    assert not loaded, 'Modules eagerly imported with api: %s' % loaded
    assert not hasattr(api, 'warmup'), 'api.warmup should be removed'

    # Basic calculus routes must not trigger lazy domain module imports,
    # while finalize() loads pedagogy lazily on the first solve.
    for expr in ('diff x^3', 'integral x^2 dx', '2 + 3 * 4'):
        res = json.loads(api.run('smart', expr, '', '', ''))
        assert res.get('ok'), 'Expected ok for %s: %s' % (expr, res)
    assert 'pedagogy' in sys.modules, 'pedagogy should load lazily on first finalize()'
    loaded = [m for m in LAZY_MODULES if m in sys.modules]
    assert not loaded, 'Basic routes triggered lazy imports: %s' % loaded

    # Units route loads units lazily and uses exact Rational factors
    res = json.loads(api.run('smart', '5 kN * 3 m', '', '', ''))
    assert res.get('ok'), res
    assert 'units' in sys.modules
    assert 'odes' not in sys.modules and 'ctrl' not in sys.modules
    import units
    assert units.UNITS['cm'][0] == sp.Rational(1, 100)
    assert units.UNITS['in'][0] == sp.Rational(254, 10000)
    assert units.UNITS['lb'][0] == sp.Rational(45359237, 100000000)
    assert units.UNITS['psi'][0] == sp.Rational(689475729, 100000)

    # Laplace route loads trans lazily
    res = json.loads(api.run('smart', 'laplace t^2', '', '', ''))
    assert res.get('ok'), res
    assert 'trans' in sys.modules

    # ODE route loads odes lazily
    res = json.loads(api.run('smart', "y' + y = 0", '', '', ''))
    assert res.get('ok'), res
    assert 'odes' in sys.modules

    # Solve route loads adv lazily
    res = json.loads(api.run('smart', 'x^2 - 4 = 0', '', '', ''))
    assert res.get('ok'), res
    assert 'adv' in sys.modules

    # Control route loads ctrl lazily
    res = json.loads(api.run('smart', 'bode 1/(s+1)', '', '', ''))
    assert res.get('ok'), res
    assert 'ctrl' in sys.modules

    print('lazy_import_suite OK')


if __name__ == '__main__':
    main()
