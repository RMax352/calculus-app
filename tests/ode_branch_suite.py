# separable branch/constant/IVP suite. usage: PYTHONPATH=app/src/main/python python ode_branch_suite.py [lo [hi]]
import sys, os, subprocess, json, itertools, tempfile, time
CASES=[]
for g in ["x","cos(x)","e^x","1/x"]:
    for h in ["y^2-1","y^2-4","y*(1-y)","(y-1)*(y-2)","y^2","y*(y+2)"]:
        q=f"y' = ({h})*{g}" if g!="1/x" else f"y' = ({h})/x"
        CASES.append((q,None))
        import sympy as sp
        Y=sp.Symbol('y'); roots=sp.solve(sp.sympify(h.replace('^','**')),Y)
        pts=sorted(roots); ys=[pts[0]-1]+[(pts[i]+pts[i+1])/2 for i in range(len(pts)-1)]+[pts[-1]+1]+pts
        x0="1" if g=="1/x" else "0"
        for y0 in ys: CASES.append((q+f", y({x0})={y0}",y0))
code='''
import sys,json
import sympy as sp, odes
q=sys.argv[1]
try: r=odes._solve_ode(q)
except Exception as e: print(json.dumps({"err":str(e)}));sys.exit()
print(json.dumps({"res":r["result"],"check":r.get("check","")}))
'''
_REPO_PY=os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','app','src','main','python'))
_ENV=os.environ.copy()
_EXISTING_PP=_ENV.get('PYTHONPATH','')
if _REPO_PY not in _EXISTING_PP.split(os.pathsep):
    _ENV['PYTHONPATH']=_REPO_PY if not _EXISTING_PP else _REPO_PY+os.pathsep+_EXISTING_PP
import re
def verify(q,res,y0):
    # residual check of each explicit y= branch (+ IC) numerically
    import sympy as sp
    x=sp.Symbol('x'); ex=q.split(',')[0]; rhs=sp.sympify(ex.split('=',1)[1].replace('^','**'),locals={'e':sp.E})
    Y=sp.Symbol('y')
    ok=True; n=0
    for part in res.split('،'):
        part=part.strip()
        if not part.startswith('y ='): continue
        s=part[3:].replace('^','**').replace('·','*').replace('exp','exp')
        try: f=sp.sympify(s,locals={'e':sp.E,'C1':sp.Symbol('C1')})
        except Exception: ok=False; continue
        for c in [0.3,-0.4]:
            try:
                ff=f.subs(sp.Symbol('C1'),c); d=sp.diff(ff,x)-rhs.subs(Y,ff)
                v=complex(sp.N(d.subs(x,0.7))); n+=1
                if abs(v)>1e-6: ok=False
            except Exception: pass
    return ok
lo=int(sys.argv[1]) if len(sys.argv)>1 else 0; hi=int(sys.argv[2]) if len(sys.argv)>2 else len(CASES)
BUDGET=float(os.environ.get('ODE_BRANCH_BUDGET','900'))
T0=time.time()
bad=[];tot=0;fail=0;wrong=0;ivp_wrong=0;partial=False
with tempfile.TemporaryDirectory(prefix='ode_branch_') as tmpdir:
    bc_script=os.path.join(tmpdir,'_bc.py')
    with open(bc_script,'w',encoding='utf-8') as fh:
        fh.write(code)
    cf=os.path.join(tmpdir,'bc_cache.json')
    cache={}
    for q,y0 in CASES[lo:hi]:
        tot+=1
        if q not in cache:
            if time.time()-T0>BUDGET:
                partial=True
                print('PARTIAL: rerun')
                break
            try: cache[q]=json.loads(subprocess.run([sys.executable,bc_script,q],capture_output=True,text=True,timeout=30,env=_ENV).stdout.strip().splitlines()[-1])
            except Exception: cache[q]={'err':'timeout'}
            with open(cf,'w',encoding='utf-8') as fh:
                json.dump(cache,fh)
        o=cache[q]
        if 'err' in o: fail+=1;bad.append((q,'ERR'));continue
        if y0 is not None:
            v=verify(q,o['res'],y0)
            if not v: wrong+=1;bad.append((q,'wrongIVP',o['res']))
            else:
                import sympy as sp
                x0=sp.sympify(q.split('y(')[1].split(')')[0]); okic=False
                for part in o['res'].split('،'):
                    part=part.strip()
                    if part.startswith('y ='):
                        try:
                            f=sp.sympify(part[3:].replace('^','**').replace('·','*'),locals={'e':sp.E})
                            if abs(complex(sp.N(f.subs(sp.Symbol('x'),x0)-y0)))<1e-6: okic=True
                        except Exception: pass
                if not okic and '=' in o['res'] and not o['res'].lstrip().startswith('y ='):
                    # real implicit relation G(x,y)=c: must hold at the initial point AND its implicit slope must equal the ODE slope there
                    try:
                        X,Y=sp.symbols('x y'); L_,R_=o['res'].split(' = ',1)
                        G=sp.sympify(L_.replace('^','**').replace('·','*'),locals={'e':sp.E,'ln':sp.log,'Abs':sp.Abs})-sp.sympify(R_.replace('^','**').replace('·','*'),locals={'e':sp.E,'ln':sp.log,'Abs':sp.Abs})
                        Gd=G.replace(lambda q_: isinstance(q_,sp.Abs),lambda q_: q_.args[0])
                        pt={X:x0,Y:sp.sympify(y0)}
                        rhs_=sp.sympify(q.split(',')[0].split('=',1)[1].replace('^','**'),locals={'e':sp.E})
                        okic=abs(complex(sp.N(G.subs(pt))))<1e-9 and abs(complex(sp.N((-sp.diff(Gd,X)/sp.diff(Gd,Y)).subs(pt)-rhs_.subs({sp.Symbol('y'):Y}).subs(pt))))<1e-9
                    except Exception: okic=False
                if not okic: wrong+=1;bad.append((q,'ICfail',o['res']))
        else:
            if not verify(q,o['res'],None): wrong+=1;bad.append((q,'wrongfamily',o['res']))
print(tot,'cases fail',fail,'wrong',wrong,'partial',partial)
for b in bad: print(b)
sys.exit(1 if (fail + wrong or partial) else 0)
