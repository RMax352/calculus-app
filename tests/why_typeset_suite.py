# v0.13.1: the "?" explanations must hold math only inside $...$ (typeset by KaTeX), never as plain text like x^2, inf, int, sqrt.
import re, sys
import api
bad = 0; n = 0
for k, (ar, en) in api.WHY.items():
    for t in (ar, en):
        n += 1
        plain = re.sub(r'\$[^$]+\$', '', t).replace("L'H", 'LH')
        if re.search(r"[\^*²√∞∫·]|\binf\b|\bint\b|\bsqrt\b|[A-Za-z]'|\b\d+/\d+", plain): bad += 1; print('PLAIN', k, plain)
        if t.count('$') % 2: bad += 1; print('ODD $', k)
print('why texts', n, 'plain-math fails', bad)
sys.exit(1 if bad else 0)
