# -*- coding: utf-8 -*-
"""Cross-layer Kotlin <-> Python 3.10 contract regression suite.

Verifies:
1. All 15 ToolsCatalog tools and default payloads.
2. All 8 UnitCategory groups (including inches 'in', negative & lowercase temperatures).
3. Nested ExprBuffer.toSympyCmd() calculus expressions (diff, integral, limit, sum).
4. Matrix suggestion chips (a=matrix, b=op) execute cleanly.
5. Overview lazy ovsec section fetching and multi-root rootsTex generation.
"""
import json
import os
import sys

_HERE = os.path.dirname(os.path.abspath(__file__))
_PY_DIR = os.path.abspath(os.path.join(_HERE, '..', 'app', 'src', 'main', 'python'))
if _PY_DIR not in sys.path:
    sys.path.insert(0, _PY_DIR)

import api  # noqa: E402


def _call(kind, a='', b='', c='', d=''):
    raw = api.run(kind, a, b, c, d)
    return json.loads(raw) if isinstance(raw, str) else raw


def main():
    failures = []

    def check(label, cond, detail=''):
        if not cond:
            failures.append('%s: %s' % (label, detail))
            print('FAIL [%s] %s' % (label, detail))

    # 1. All 15 ToolsCatalog tools
    tool_cases = [
        ('FUNC_ANALYZE', ('analyze', 'x^3 - 3*x')),
        ('TAYLOR', ('taylor', 'sin(x)', '0', '5')),
        ('FOURIER', ('fourier', 'x', 'pi', '3')),
        ('TANGENT', ('tangent', 'x^2 + 1', '2')),
        ('AREA', ('area', 'x', 'x^2', '0', '1')),
        ('MULTI_INTEGRAL', ('multi', 'x*y', '{"coord":"cart","spec":[["y","0","x"],["x","0","1"]]}')),
        ('VECTOR_CALC_GRAD', ('grad', 'x^2*y + y*z^2', 'x,y,z')),
        ('VECTOR_CALC_DIV', ('vec', 'x^2, y^2, z^2', 'div', 'x,y,z')),
        ('VECTOR_CALC_CURL', ('vec', '-y, x, 0', 'curl', 'x,y,z')),
        ('VECTORS_3D_DOT', ('vecb', '1, 2, 3', 'dot', '4, -1, 2')),
        ('VECTORS_3D_ANGLE', ('matrix', '[[1],[2],[3]]', 'angle', '[[4],[-1],[2]]')),
        ('MATRIX_DET', ('matrix', '[[1,2],[3,4]]', 'det')),
        ('MATRIX_SOLVE', ('matrix', '[[2,1],[1,3]]', 'solve', '[[5],[7]]')),
        ('BEAM', ('beam', 'L=6; P=10@2; w=3@3-6')),
        ('FORCES', ('forces', '100 30; 80 120')),
        ('KINEMATICS_SUVAT', ('suvat', 'u=0; a=9.81; t=3')),
        ('KINEMATICS_PROJ', ('proj', 'v0=25; angle=45; h0=0; g=9.81')),
        ('ODE', ('ode', "y' + 2*y = e^(-x)")),
        ('LAPLACE', ('laplace', 't^2')),
        ('COMPLEX_PHASOR', ('complex', '(3 + 4*i)/(1 - 2*i)')),
        ('STATS', ('stats', '12, 15, 18, 22, 22, 25, 30')),
        ('UNITS_DEFAULT', ('units', '10 MPa to psi')),
        ('PRACTICE_GEN', ('practice', 'diff:2')),
        ('PRACTICE_CHECK', ('check', 'diff', 'x^2', '2*x')),
    ]
    for name, args in tool_cases:
        res = _call(*args)
        check('tool:' + name, res.get('ok') is True, json.dumps(res, ensure_ascii=False)[:240])

    # 2. All 8 UnitCategory groups + inch & temperature edge cases
    unit_cases = [
        ('PRESSURE', 'units', '10 MPa to psi', 'psi'),
        ('POWER', 'units', '50 kW to hp', 'hp'),
        ('FORCE', 'units', '10 kN to lbf', 'lbf'),
        ('ENERGY', 'units', '5 kN * 3 m to N*m', 'N*m'),
        ('SPEED', 'units', '100 km/h to m/s', 'm/s'),
        ('LENGTH_IN_TO_CM', 'units', '10 in to cm', '25.4 cm'),
        ('LENGTH_CM_TO_IN', 'units', '10 cm to in', 'in'),
        ('LENGTH_IN_ARROW_CM', 'units', '10 in -> cm', '25.4 cm'),
        ('LENGTH_CM_IN_M', 'units', '10 cm in m', '0.1 m'),
        ('LENGTH_IN_ADD', 'units', '10 in + 5 cm', '0.304 m'),
        ('LENGTH_FT_TO_M', 'units', '6 ft to m', 'm'),
        ('MASS', 'units', '10 kg to lb', 'lb'),
        ('TEMP_NEG_C_TO_F', 'smart', '-40 C to F', '-40 °F'),
        ('TEMP_LOWER_C_TO_F', 'smart', '100 c to f', '212 °F'),
        ('TEMP_ABS_ZERO', 'smart', '-273.15 C to K', '0 K'),
        ('TEMP_LOWER_F_TO_C', 'smart', '32 f to c', '0 °C'),
    ]
    for name, kind, query, expected_sub in unit_cases:
        res = _call(kind, query)
        ok = res.get('ok') is True and expected_sub in str(res.get('result', ''))
        check('units:' + name, ok, 'expected %r in %r' % (expected_sub, res))

    # 3. Nested ExprBuffer.toSympyCmd() calculus expressions
    nested_cases = [
        ('NESTED_DIFF', 'x + diff(x^2, x)', '3'),
        ('NESTED_INDEF_INT', '2 * integral(x^2, x)', 'x^3'),
        ('NESTED_DEF_INT', '1 + integral(x^2, (x, 0, 1))', '4/3'),
        ('NESTED_LIMIT', '1 + limit(sin(x)/x, x, 0)', '2'),
        ('NESTED_SUM', '1 + sum(1/n^2, n, 1, oo)', '6'),
        ('DOUBLE_DIFF', 'diff(x^2, x) + diff(x^3, x)', '3'),
    ]
    for name, expr, expected_sub in nested_cases:
        res = _call('smart', expr)
        ok = res.get('ok') is True and expected_sub in str(res.get('result', ''))
        check('nested:' + name, ok, json.dumps(res, ensure_ascii=False)[:240])

    # 4. Matrix suggestion chips contract
    mat_expr = '[[1,2],[3,4]]'
    mat_res = _call('smart', mat_expr)
    check('matrix:root', mat_res.get('ok') is True, str(mat_res)[:240])
    suggests = mat_res.get('suggest') or []
    check('matrix:has_suggests', len(suggests) >= 8, 'got %d' % len(suggests))
    for chip in suggests:
        check(
            'matrix:chip_args:' + str(chip.get('l')),
            chip.get('k') == 'matrix' and chip.get('a') == mat_expr and chip.get('b') == chip.get('l'),
            str(chip),
        )
        chip_res = _call(chip.get('k', ''), chip.get('a', ''), chip.get('b', ''), chip.get('c', ''))
        check(
            'matrix:chip_exec:' + str(chip.get('l')),
            chip_res.get('ok') is True,
            json.dumps(chip_res, ensure_ascii=False)[:240],
        )

    # 5. Overview lazy ovsec contract & multi-root rootsTex contract
    ov_res = _call('smart', 'x^2 - 4')
    check('overview:ok', ov_res.get('ok') is True and ov_res.get('kind') == 'overview', str(ov_res)[:240])
    check(
        'overview:pending_fields',
        ov_res.get('pending_ov') is True and ov_res.get('ov_arg') == 'x^2 - 4' and int(ov_res.get('ov_n', 0)) > 0,
        str({k: ov_res.get(k) for k in ('pending_ov', 'ov_arg', 'ov_n')}),
    )
    collected_sections = []
    for idx in range(int(ov_res.get('ov_n', 0))):
        sec_res = _call('ovsec', ov_res['ov_arg'], str(idx))
        check('overview:ovsec_%d' % idx, sec_res.get('ok') is True, str(sec_res)[:200])
        collected_sections.extend(sec_res.get('sections') or [])
    check('overview:sections_loaded', len(collected_sections) >= 4, 'loaded %d sections' % len(collected_sections))

    roots_res = _call('smart', 'x^2 - 4 = 0')
    roots_tex = str(roots_res.get('rootsTex') or '')
    check(
        'solve:rootsTex',
        roots_res.get('ok') is True and 'x_{1}' in roots_tex and 'x_{2}' in roots_tex,
        'rootsTex=%r' % roots_tex,
    )

    total_failed = len(failures)
    if total_failed:
        print('CROSS_LAYER_CONTRACT_SUITE FAILED (%d failures)' % total_failed)
        sys.exit(1)
    print('CROSS_LAYER_CONTRACT_SUITE PASSED (all checks OK)')


if __name__ == '__main__':
    main()
