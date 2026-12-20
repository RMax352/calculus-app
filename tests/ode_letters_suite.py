# class: first-order ODEs whose dependent/independent letters are NOT y/x (textbook dS/dr, dQ/dt, dP/dt ...).
# every case is run through api.run('smart') (the app path). Expect the exact closed form with the user's letters.
# before the fix: dS/dr=k*S returned the WRONG answer "S = 0" (ok=True, check mark); dQ/dt, dP/dt, dN/dt were parse failures.
import sys, json, re, time
sys.path.insert(0, '.')
import api
As = list("SQPNvmVuwTLC"); Bs = list("trhnspu")
pairs = [(a, b) for i, a in enumerate(As) for b in Bs if a != b and (ord(a) + ord(b) + i) % 3 == 0][:24]
T = [("d{A}/d{B}=k*{A}", "{A} = C1·exp(k·{B})"), ("d{A}/d{B}=k*({A}-70)", "{A} = C1·exp(k·{B}) + 70"), ("d{A}/d{B}={A}-{A}^2", "{A} = 1/(C1·exp(-{B}) + 1)"), ("d{A}/d{B}=k*{A}, {A}(0)=5", "{A} = 5·exp(k·{B})")]
LO, HI = (int(sys.argv[1]), int(sys.argv[2])) if len(sys.argv) > 2 else (0, len(pairs))
bad = 0; n = 0
for a, b in pairs[LO:HI]:
    for q, exp in T:
        q = q.format(A=a, B=b); exp = exp.format(A=a, B=b); n += 1
        try: r = json.loads(api.run('smart', q, '', '', ''))
        except Exception as e: r = {'ok': False, 'result': repr(e)}
        res = str(r.get('result'))
        if not (r.get('ok') and exp in res.split('،')[0].replace('  ', ' ') or r.get('ok') and exp in res):
            bad += 1; print('FAIL', q, '->', res[:100])
print('cases', n, 'bad', bad, 'pairs', len(pairs))
sys.exit(1 if bad else 0)
