# variable assignment class: a=5 then expressions using stored letters; compare to direct sympy evaluation.
import sys,json,random,re
sys.path.insert(0,'.')
import api,engine as E,sympy as sp
random.seed(11)
letters='abcdefghjklmnopqrsuvw'
vals=['5','-3','2','7','1/2','0.5','3/4','10','-1.5','2*3','pi','sqrt(2)']
tmpl=['{a}*2+1','{a}+{b}','{a}*{b}','{a}^2','{a}^2+{b}^2','({a}+{b})/2','2{a}','sin({a})','sqrt({a}^2+1)','{a}/{b}+1','{a}-{b}','{a}*{b}+{a}','ln({a}^2+1)','({a}+1)^2','abs({a}-{b})','{a}{b}']
bad=0;n=0;fl=lambda e: float(sp.N(e))
def val(s):
    return float(sp.N(sp.sympify(s.replace('^','**').replace('·','*').replace('π','pi').replace('√','sqrt'),locals={'pi':sp.pi})))
for rnd in range(60):
    E.SESSION['vars']={}
    a,b=random.sample(letters,2)
    va,vb=random.sample(vals,2)
    ra=json.loads(api.run('smart',f'{a}={va}')); rb=json.loads(api.run('smart',f'{b}={vb}'))
    n+=2
    if not(ra.get('ok') and rb.get('ok')) : print('ASSIGN FAIL',a,va,b,vb,ra.get('result'),rb.get('result'));bad+=1;continue
    A_=sp.sympify(va.replace('^','**'),locals={'pi':sp.pi});B_=sp.sympify(vb.replace('^','**'),locals={'pi':sp.pi})
    for t in random.sample(tmpl,6):
        q=t.format(a=a,b=b)
        ref_s=t.format(a='(%s)'%va,b='(%s)'%vb).replace('^','**')
        ref_s=re.sub(r'(\d)\s*\(',r'\1*(',ref_s); ref_s=ref_s.replace(')(',')*(').replace('abs','Abs').replace('ln','log')
        try: ref=fl(sp.sympify(ref_s,locals={'pi':sp.pi}))
        except Exception: continue
        n+=1
        r=json.loads(api.run('smart',q))
        try: got=val(r['result'].split('≈')[-1].strip() if '≈' in r['result'] and not r['result'].strip().startswith(('sin','ln')) else r['result'])
        except Exception as ex:
            print('PARSE',q,r.get('result'),ex);bad+=1;continue
        if abs(got-ref)>1e-6*max(1,abs(ref)): print('MISMATCH',q,va,vb,got,ref);bad+=1

# Self-referencing assignments, preview purity, session reset, and cache/failcache behavior
api._CACHE.clear(); api._FAILCACHE.clear(); E.SESSION['vars'] = {}

# preview() must not mutate E.SESSION['vars']
api.preview('a = 99')
n += 1
if E.SESSION.get('vars'):
    print('PREVIEW MUTATED VARS', E.SESSION.get('vars')); bad += 1

# a = 5 then a = a + 1 -> 6 (single commit), then a = 2*a + 1 -> 13 (single commit)
r1 = json.loads(api.run('smart', 'a = 5'))
r2 = json.loads(api.run('smart', 'a = a + 1'))
r3 = json.loads(api.run('smart', 'a = 2*a + 1'))
n += 3
if not (r1.get('ok') and r1.get('result') == 'a = 5' and r2.get('ok') and r2.get('result') == 'a = 6' and r3.get('ok') and r3.get('result') == 'a = 13' and E.SESSION['vars'].get('a') == 13):
    print('SELF-REF ASSIGN FAIL', r1.get('result'), r2.get('result'), r3.get('result'), E.SESSION.get('vars')); bad += 1

# Repeated assignment after session reset must re-commit (not served from _CACHE)
E.SESSION['vars'] = {}
r_rep = json.loads(api.run('smart', 'a = 5'))
n += 1
if not (r_rep.get('ok') and E.SESSION['vars'].get('a') == 5):
    print('RESET RE-ASSIGN FAIL', r_rep.get('result'), E.SESSION.get('vars')); bad += 1

# Single-letter equation with free symbol caches under current vars snapshot, then assigns once t is defined
E.SESSION['vars'] = {}
api._CACHE.clear(); api._FAILCACHE.clear()
r_eq = json.loads(api.run('smart', 'v = 3*t + 1'))
n += 1
if not (r_eq.get('ok') and r_eq.get('kind') == 'solve' and any(k[1] == 'v = 3*t + 1' for k in api._CACHE)):
    print('SINGLE-LETTER EQ CACHE FAIL', r_eq.get('ok'), r_eq.get('kind'), list(api._CACHE.keys())); bad += 1

r_t = json.loads(api.run('smart', 't = 2'))
r_v = json.loads(api.run('smart', 'v = 3*t + 1'))
n += 2
if not (r_t.get('ok') and r_v.get('ok') and r_v.get('kind') == 'assign' and E.SESSION['vars'].get('v') == 7):
    print('EQ-TO-ASSIGN TRANSITION FAIL', r_t.get('result'), r_v.get('result'), E.SESSION.get('vars')); bad += 1

# Successful assignments and equations must never populate _FAILCACHE
n += 1
if api._FAILCACHE:
    print('FAILCACHE NOT EMPTY', list(api._FAILCACHE.keys())); bad += 1

print('var_suite cases',n,'fails',bad)
sys.exit(1 if bad else 0)
