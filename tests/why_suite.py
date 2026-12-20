# v0.10: "why this step" notes. Every step with a known rule gets a non-empty ar+en reason; report coverage and unmapped rule names.
import json, random, collections
import api
random.seed(10); n = 0; steps = 0; withwhy = 0; bad = []; unmapped = collections.Counter()
def run(t):
    r = api.run_limited('live', t, '', '', '', 40); return json.loads(r) if isinstance(r, str) else r
fs = ['sin(x)', 'cos(x)', 'e^x', 'ln(x)', 'x^2', 'tan(x)', 'sqrt(x)', '1/x', 'arctan(x)', 'x^3+1']
cases = []
for _ in range(30):
    a, b = random.sample(fs, 2); cases += ['d/dx %s*%s' % (a, b), 'd/dx (%s)/(%s)' % (a, b), 'd/dx %s(%s)' % (a.split('(')[0] if '(' in a else 'sin', b)]
for _ in range(15):
    cases += ['integral x*%s dx' % random.choice(['sin(x)', 'cos(x)', 'e^x']), 'integral %d*x^%d dx' % (random.randint(1, 9), random.randint(1, 5))]
for _ in range(10): cases.append('%d*x^2+%d*x-%d=0' % (random.randint(1, 5), random.randint(-9, 9), random.randint(1, 9)))
cases += ['limit x->0 sin(x)/x', 'limit x->2 (x^2-4)/(x-2)', 'limit x->oo (3x^2+1)/(x^2-5)', 'limit x->0 (e^x-1)/x', 'limit x->0 (1-cos(x))/x^2']
for t in cases:
    try: r = run(t)
    except Exception as e: bad.append((t, 'EXC')); continue
    n += 1
    for s in r.get('steps') or []:
        steps += 1
        if 'why' in s:
            withwhy += 1
            if not s['why'].strip() or not s.get('whyEn', '').strip(): bad.append((t, s.get('en')))
        else: unmapped[s.get('en')] += 1
print('cases', n, 'steps', steps, 'with why', withwhy, 'coverage %.0f%%' % (100 * withwhy / max(1, steps)), 'bad', len(bad))
print(unmapped.most_common(12)); print(bad[:5])
import sys
sys.exit(1 if bad else 0)
