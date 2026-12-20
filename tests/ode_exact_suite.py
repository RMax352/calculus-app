"""Class: exact ODEs M dx + N dy = 0 built from known potentials. Answer must be an implicit relation whose
implicit derivative reproduces -M/N (numeric check), never a wrong/constant answer. Args: lo hi."""
import json,os,sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'python'))
import sympy as sp,api
x,y=sp.symbols('x y')
Ps=['x*exp(2*y)+y**2-sin(x*y)','x**2*y+cos(y)','x*y*exp(x*y)+y**2','sin(x*y)+x**2','x*cos(x*y)*0+x*y**2+exp(x)','exp(x*y)+x**2*y','x**3*y+sin(y)*x','cos(x*y)+y**3','x*exp(y)+y*exp(x)','x**2*y**2+sin(x*y)']
bad=[];uns=[];n=0
def numok(e):
    return all(abs(complex(sp.N(e.subs({x:a,y:b}),20)))<1e-8 for a,b in ((0.3,0.5),(0.7,0.2),(1.1,0.4)))
lo = int(sys.argv[1]) if len(sys.argv) > 1 else 0
hi = int(sys.argv[2]) if len(sys.argv) > 2 else len(Ps)
for g in Ps[lo:hi]:
    G=sp.sympify(g);M=sp.diff(G,x);N=sp.diff(G,y)
    q=('(%s)dx+(%s)dy=0'%(sp.sstr(M),sp.sstr(N))).replace('**','^');n+=1
    r=json.loads(api.run('smart',q,'','',''))
    if not r.get('ok'): uns.append((q,r.get('result')));continue
    res=r['result']
    for part in res.split('،'):
        if '=' not in part: bad.append((q,part));continue
        L,R=part.split('=',1)
        try:
            if L.strip()=='y':
                ys=sp.sympify(R.replace('·','*').replace('^','**').replace('C1','1.3'))
                ok=numok_y=all(abs(complex(sp.N((M+N*sp.diff(ys,x)).subs({y:ys}).subs(x,a),20)))<1e-8 for a in (0.3,0.7,1.1))
            else:
                H=sp.sympify(L.replace('·','*').replace('^','**'));ok=numok(sp.diff(H,x)*N-sp.diff(H,y)*M)
        except Exception as e: uns.append((q,part));continue
        if not ok: bad.append((q,part))
print('cases',n,'BAD',len(bad),'unsolved',len(uns))
for b in bad:print('BAD',b)
for u in uns:print('UNS',u)
sys.exit(1 if (bad or uns) else 0)
