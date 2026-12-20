# -*- coding: utf-8 -*-
"""Python 3.10 unit tests for signed and same-unit temperature routing in api.py."""
import json
import sys

import api


def _run_smart(query):
    raw = api.run('smart', query)
    return json.loads(raw)


def main():
    cases = [
        ('-40 C to F', '-40 °F'),
        ('-40 F to C', '-40 °C'),
        ('+100 C to F', '212 °F'),
        ('0 C to F', '32 °F'),
        ('0 C to C', '0 °C'),
        ('-40 C to C', '-40 °C'),
        ('-40 F to F', '-40 °F'),
        ('25 K to K', '25 K'),
        ('-273.15 C to K', '0 K'),
        ('32 F to C', '0 °C'),
        ('-40 c to f', '-40 °F'),
        ('-10.5 °C to °F', '131/10 °F'),
    ]

    failures = []
    for query, expected in cases:
        res = _run_smart(query)
        if not res.get('ok'):
            failures.append((query, 'expected ok=True, got: %r' % (res,)))
            continue
        actual = res.get('result', '')
        if actual != expected:
            failures.append((query, 'expected %r, got %r' % (expected, actual)))
            continue
        if res.get('kind') != 'units':
            failures.append((query, 'expected kind=units, got %r' % (res.get('kind'),)))

    if failures:
        for q, msg in failures:
            print('FAIL [%s]: %s' % (q, msg))
        sys.exit(1)

    print('temp_conv_suite: %d/%d passed' % (len(cases), len(cases)))


if __name__ == '__main__':
    main()
