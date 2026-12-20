import sys,json
sys.path.insert(0,'app/src/main/python')
import api, sympy as sp, mpmath as mp
cases=[]
for a in (1,2,3,-1): cases.append(('abs(x-%d)'%a,'-2','4'))
for c in (1,4,9): cases.append(('abs(x^2-%d)'%c,'-4','4'))
for k in (1,2,3): cases.append(('abs(sin(%d*x))'%k,'0','2*pi'))
for k in (1,2): cases.append(('abs(cos(%d*x))'%k,'0','pi'))
cases += [('x*abs(x)','-2','3'),('abs(x)*e^x','-1','2'),('abs(x^3)','-2','2'),('abs(2*x-3)','0','5'),('abs(sin(x))*cos(x)','0','pi'),
          ('ln(sin(x))','0','pi/2'),('ln(cos(x))','0','pi/2')]
bad=0
for f,a,b in cases:
    r=json.loads(api.run_limited('int',f,a,b,''))
    res=r.get('result') or ''
    try:
        v=complex(sp.N(sp.sympify(res.replace('·','*').replace('^','**').replace('E','E'),locals={'pi':sp.pi,'ln':sp.log})))
        fn=sp.lambdify(sp.Symbol('x'),sp.sympify(f.replace('^','**'),locals={'e':sp.E}),'mpmath')
        pts=[float(sp.N(sp.sympify(a))),float(sp.N(sp.sympify(b)))]
        q=mp.quad(fn,mp.linspace(pts[0],pts[1],25))
        ok=abs(v-complex(q))<1e-5*(1+abs(q)) and len(r['steps'])>=4 and '✓' in str(r.get('check'))
    except Exception as e: ok=False
    if not ok: bad+=1;print('BAD',f,a,b,res,len(r.get('steps',[])))
print('tricks2 total',len(cases),'bad',bad)
sys.exit(1 if bad else 0)
