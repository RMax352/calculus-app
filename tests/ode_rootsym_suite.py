# characteristic-root symbol must never clash with the independent variable or a parameter. usage: python ode_rootsym_suite.py [pydir]
import sys, json, re, itertools
sys.path.insert(0, sys.argv[1] if len(sys.argv) > 1 else '.')
import api
bad = n = 0
for dep, ind, par, form in itertools.product("SQPN", "rmpqs", "kab", ["d{D}/d{I} = {K}*{D}", "d{D}/d{I} + {K}*{D} = 0", "d{D}/d{I} = {K}*{D}*2"]):
    if par == ind or dep == ind: continue
    q = form.format(D=dep, I=ind, K=par); n += 1
    try: r = json.loads(api.run_limited('smart', q, '', '', ''))
    except Exception as e: print('ERR', q, e); bad += 1; continue
    if not r.get('ok'): print('FAIL', q, r.get('result')); bad += 1; continue
    ch = [s for s in r.get('steps', []) if s.get('ar') == 'المعادلة المميزة']
    ro = [s for s in r.get('steps', []) if s.get('ar') == 'الجذور']
    if not ch or not ro: continue   # path without a characteristic step: nothing to check
    segs = lambda s: ' '.join(g['v'] for g in s['segs'] if g.get('k') == 'm')
    rt = segs(ro[0]).split('=')[0].strip()
    if rt == ind or rt == par:
        bad += 1; print('CLASH', q, 'root symbol', rt)
print('cases', n, 'bad', bad)
sys.exit(1 if bad else 0)
