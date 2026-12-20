import sys,json,itertools
sys.path.insert(0,'app/src/main/python')
import api
# class: derivative notation variants must all solve; same answer as the canonical form
def run(c):
    sm=api.smart(c); sm=json.loads(sm) if isinstance(sm,str) else sm
    return json.loads(api.run_limited('live',c,sm['route'],'','',25))
SYS=[("2x-y","x"),("y","-x"),("x+y","x-y"),("3x","2y"),("-2x+y","x-2y")]
FIRST=["y''+y=0","y'=x+y"]
def forms(n,d,v):
    return [f"({n})/({d})", f"(({n})/({d}))", f"((({n})/({d})))", f"{n}/{d}", f"({n}/{d})", f"(({n})/({d}))"]
tot=bad=0
for a,b in SYS:
    ref=run(f"x'={a};y'={b}")
    for fx,fy in itertools.product(forms('dx','dt','x'),forms('dy','dt','y')):
        c=f"{fx}={a},{fy}={b}"; r=run(c); tot+=1
        if not r.get('ok') or r['result']!=ref['result']: bad+=1; print('FAIL',c,r.get('result','')[:60],'| ref',ref['result'][:60])
    for c in (f"d/dt(x)={a}, d/dt(y)={b}",f"∂x/∂t={a},∂y/∂t={b}"):
        r=run(c); tot+=1
        if not r.get('ok') or r['result']!=ref['result']: bad+=1; print('FAIL',c,r.get('result','')[:60])
for n,rhs in (("dy","x+y"),("dy","y"),("dy","x*y")):
    ref=run(f"y'={rhs}")
    for f in forms(n,'dx','y'):
        c=f"{f}={rhs}"; r=run(c); tot+=1
        if not r.get('ok') or r['result']!=ref['result']: bad+=1; print('FAIL',c,r.get('result','')[:60],'| ref',ref['result'][:60])
print('ode_notation',tot-bad,'/',tot)
sys.exit(1 if bad else 0)
