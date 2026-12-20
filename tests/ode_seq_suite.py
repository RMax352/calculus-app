# sequential-query state regression: run queries in one process, compare with fresh-process result
import sys,subprocess,json
sys.path.insert(0,'.')
import odes
Q=["y' = (y^2-1)*x","y'=x*y","y' = y*(1-y)","y'=x*y, y(0)=2","y' = (y^2-1)*x, y(0)=1","y'+2*y=x","y' = (y^2-1)*x"]
bad=0
for q in Q:
    try: a=odes._solve_ode(q)['result']
    except Exception as e: a='ERR '+str(e)
    f=subprocess.run([sys.executable,'-c',"import sys;sys.path.insert(0,'.');import odes\ntry: print(odes._solve_ode(sys.argv[1])['result'])\nexcept Exception as e: print('ERR '+str(e))",q],capture_output=True,text=True).stdout.strip()
    if a!=f: bad+=1;print('DIFF',q,'|',a,'|',f)
print(len(Q),'queries, state diffs',bad)
sys.exit(1 if bad else 0)
