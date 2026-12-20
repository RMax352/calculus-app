# regression: sp.checkodesol hung (no cap) on Lambert-W families -> whole query timed out (Menoufia Ex1.1 #8).
# now capped; the query must return a family within 40 s and the family must satisfy the ODE (mpmath residual, corroboration only).
import sys, json, time
sys.path.insert(0, '.')
import api
from mpmath import mp, mpf, lambertw, exp, diff
mp.dps = 40
t = time.time(); r = json.loads(api.run('smart', "e^x*y*y'=e^(-y)+e^(-2*x-y)", '', '', '')); dt = time.time() - t
ok = r.get('ok') and 'LambertW' in str(r.get('result')) and dt < 40
print('result', str(r.get('result'))[:100], 'secs', round(dt, 1))
C = mpf(2); y = lambda x: lambertw(C - exp(-3 * x - 1) / 3 - exp(-x - 1)).real + 1
res = [abs(exp(x) * y(x) * diff(y, x) - (exp(-y(x)) + exp(-2 * x - y(x)))) for x in (mpf('0.3'), mpf('1.1'), mpf('-0.2'))]
print('residual max', max(res), 'PASS' if ok and max(res) < 1e-30 else 'FAIL')
sys.exit(0 if (ok and max(res) < 1e-30) else 1)
