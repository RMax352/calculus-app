import sys,os,json,re
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'python'))
import api
C=[("dy/dx = x + y",r"C1\*?·?exp\(x\)|exp\(x\)"),("(dy)/(dx) = 2y","exp\\(2·x\\)"),("d^2y/dx^2 + y = 0","sin\\(x\\)"),("2xy dx + (x^2+1) dy = 0","C1/\\(x\\^2 \\+ 1\\)"),("y dx - x dy = 0","C1·x"),("dy/dx = y/x, y(1)=2","y = 2·x"),("dy/dx + 2y = 0","exp\\(-2·x\\)"),("2xydx+(x^2+1)dy=0","C1/\\(x\\^2 \\+ 1\\)"),("ydx-xdy=0","C1·x"),("dx/dt=y, dy/dt=-x","sin\\(t\\)"),("(2x+y)dx + (x+2y)dy = 0",r"x\^2 \+ x·y \+ y\^2 = C1|sqrt\(C1 - 3·x\^2\)")]
f=0
for q,pat in C:
    r=json.loads(api.run_limited('smart',q,'','',''))
    if not (r.get('ok') and re.search(pat,r['result'])): f+=1;print('FAIL',q,r.get('result'))
for q in ["dy/dx","dy/dx =","dx + = 0","dx dy = 0","dy/dx = ,"]:
    r=json.loads(api.run_limited('smart',q,'','',''))
    if r.get('ok'): f+=1;print('ACCEPTED',q,r.get('result'))
print('ode_form fails',f)
sys.exit(1 if f else 0)
