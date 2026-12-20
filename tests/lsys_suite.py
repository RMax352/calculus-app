import sys,json,random,time
sys.path.insert(0,'app/src/main/python')
import api
random.seed(7)
def run(c):
    sm=api.smart(c); sm=json.loads(sm) if isinstance(sm,str) else sm
    return json.loads(api.run_limited('live',c,sm['route'],'','',40))
def sysstr(A,F,names):
    n=len(names); eq=[]
    for i in range(n):
        terms=[]
        for j in range(n):
            a=A[i][j]
            if a: terms.append(("%d*%s"%(a,names[j])))
        if F[i]!='0': terms.append("(%s)"%F[i])
        eq.append("%s'=%s"%(names[i],"+".join(terms) if terms else "0"))
    return ";".join(eq)
Fs2=["0","t","1-t","t^2","exp(t)","exp(-t)","sin(t)","cos(2*t)","t*exp(t)","3"]
fixed=[ [[0,-1],[1,0]], [[2,-1],[1,0]], [[1,2],[2,1]], [[3,0],[0,3]], [[1,1],[0,1]], [[0,1],[-2,-3]], [[1,-1],[1,1]], [[4,-2],[1,1]], [[0,0],[0,0]], [[2,0],[0,5]] ]
cases=[]
for A in fixed:
    for F in Fs2: cases.append((A,[F,"0"] if F!="0" else ["0","0"],['x','y']))
for _ in range(25):
    A=[[random.randint(-3,3) for _ in range(2)] for _ in range(2)]
    F=[random.choice(Fs2),random.choice(Fs2)]
    cases.append((A,F,['x','y']))
import sympy as _sp
_lam=_sp.Symbol('l')
while len([c for c in cases if len(c[2])==3])<10:
    A=[[random.randint(-2,2) for _ in range(3)] for _ in range(3)]
    if any(_sp.degree(fc,_lam)>2 for fc,_m in _sp.factor_list(_sp.Matrix(A).charpoly(_lam).as_expr())[1]): continue
    F=[random.choice(["0","0","t","exp(t)"]) for _ in range(3)]
    cases.append((A,F,['x','y','z']))
tot=det=bad=0; slow=0
lo=int(sys.argv[1]) if len(sys.argv)>1 else 0; hi=int(sys.argv[2]) if len(sys.argv)>2 else len(cases)
for A,F,nm in cases[lo:hi]:
    c=sysstr(A,F,nm); tot+=1; t0=time.time()
    try: r=run(c)
    except Exception as e: r={'ok':False,'result':repr(e)[:80]}
    dt=time.time()-t0
    if dt>8: print('SLOW',c,round(dt,1),flush=True)
    if dt>20: slow+=1
    if not r.get('ok') or r.get('check')!='✓': bad+=1; print('FAIL',c,round(dt,1),str(r.get('result'))[:80]); continue
    if any(s.get('ar')=='المعادلة المميزة' for s in r['steps']): det+=1
print('cases',len(cases),'slice',lo,hi);print('lsys total',tot,'detailed',det,'bad',bad,'slow',slow)
sys.exit(1 if bad else 0)
