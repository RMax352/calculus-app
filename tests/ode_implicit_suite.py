"""Class: first-order ODEs whose general solution is implicit G(x,y)=C. The engine must never return a
constant/explicit non-solution reported as ok. Independent check: residual by implicit differentiation, nonconstant."""
import json,itertools,os,sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'python'))
import sympy as sp,api
x,y=sp.symbols('x y')
Gs=['exp(y)+y*exp(-y)+exp(-y)+2*cos(x)','y**3+y+x**2','y*exp(y)-x**3','y**5+y-x','y+exp(y)+sin(x)','y**3-3*y+x**2','exp(2*y)-y+cos(x)','y*exp(y)+exp(x)']
def numok(e,sub=None):
    for xv in (0.3,0.7,1.1):
        v=complex(sp.N(e.subs(sub or {}).subs({x:xv,sp.Symbol('C1'):1.3}),20));
        if abs(v)>1e-8: return False
    return True
bad=[];n=0;unsolved=[]
lo = int(sys.argv[1]) if len(sys.argv) > 1 else 0
hi = int(sys.argv[2]) if len(sys.argv) > 2 else len(Gs)
for g in Gs[lo:hi]:
    G=sp.sympify(g)
    dy=sp.simplify(-sp.diff(G,x)/sp.diff(G,y))
    num,den=sp.fraction(sp.together(dy))
    for form in ('(%s)*y\' = %s'%(sp.sstr(den),sp.sstr(num)),'(%s)*dy = (%s)*dx'%(sp.sstr(den),sp.sstr(num)))[:1]:
        n+=1
        r=json.loads(api.run('smart',form.replace('**','^'),'','',''))
        if not r.get('ok'): unsolved.append((form,r.get('result')));continue
        res=r['result']
        for part in res.split('،'):
            if '=' not in part: bad.append((form,res));continue
            L,R=part.split('=',1)
            try:
                if L.strip()=='y':
                    ys=sp.sympify(R.replace('·','*').replace('^','**'))
                    if not ys.has(x) or not numok(sp.diff(ys,x)-dy.subs(y,ys)): bad.append((form,part))
                else:
                    Gx=sp.sympify(L.replace('·','*').replace('^','**'))
                    d=sp.simplify(-sp.diff(Gx,x)/sp.diff(Gx,y))
                    if not numok(d-dy,{y:sp.Rational(1,3)}): bad.append((form,part))
            except Exception as e: unsolved.append((form,part))
print('cases',n,'BAD(wrong answer)',len(bad),'unsolved/other',len(unsolved))
for b in bad:print('BAD',b)
for u in unsolved[:10]:print('UNS',u)
sys.exit(1 if (bad or unsolved) else 0)
