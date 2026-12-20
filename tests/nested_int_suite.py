# nested integrals: LaTeX (as mf.value) -> t2e (headless) -> MULTI spec -> engine vs numeric. usage: python3 nested_int_suite.py tri_cases.json tri_out.txt
import sys,os,json,ast,re
_HERE=os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0,os.path.join(_HERE,'..','app','src','main','python'))
sys.path.insert(0,'.')
import engine,sympy as sp,mpmath as mp
cases_path=sys.argv[1] if len(sys.argv)>1 else os.path.join(_HERE,'tri_cases.json')
out_path=sys.argv[2] if len(sys.argv)>2 else os.path.join(_HERE,'tri_out.txt')
cases=json.load(open(cases_path))
rows=[ast.literal_eval(l) for l in open(out_path) if l.startswith("['x'")]
bad=0
A=int(sys.argv[3]) if len(sys.argv)>3 else 0;B=int(sys.argv[4]) if len(sys.argv)>4 else len(cases)
for (lat,f,spec),r in list(zip(cases,rows))[A:B]:
    e=r[2]
    if not e.startswith('MULTI|'): print('NOMULTI',lat,e);bad+=1;continue
    _,f0,js=e.split('|',2);sj=json.loads(js)
    # reference: original spec outer-first -> numeric nested quad using sympy parse of the ORIGINAL latex-free spec
    try:
        res=engine.multi_integral(f0,sj)
        val=float(res['result'][1:]) if res['result'].startswith('≈') else complex(sp.N(engine.P(res['result']))).real
        fl=sp.lambdify([sp.Symbol(v) for v in 'xyz'],engine.P(f0),'mpmath')
        def rec(i,env):
            v,lo,hi=sj[i]
            L=sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(lo),'mpmath');H=sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(hi),'mpmath')
            a=L(*[env.get(c,0) for c in 'xyz']);b=H(*[env.get(c,0) for c in 'xyz'])
            if i==0: return mp.quad(lambda t:fl(*[ (t if c==v else env.get(c,0)) for c in 'xyz']),[a,b])
            return mp.quad(lambda t:rec(i-1,dict(env,**{v:t})),[a,b])
        # sj is innermost first: rec over index len-1 outermost
        try:
            import numpy as np
            X,W=np.polynomial.legendre.leggauss(48)
            FL=sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(f0),'numpy')
            BL=[(sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(lo),'numpy'),sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(hi),'numpy')) for _,lo,hi in sj]
            def go(i,env):
                v=sj[i][0];a=float(BL[i][0](*[env.get(c,0.0) for c in 'xyz']));b=float(BL[i][1](*[env.get(c,0.0) for c in 'xyz']))
                t=(b-a)/2*X+(a+b)/2
                if i==0:
                    e=[(t if c==v else env.get(c,0.0)) for c in 'xyz']
                    return float(np.sum(W*np.broadcast_to(FL(*e),t.shape))*(b-a)/2)
                return float(sum(w*go(i-1,dict(env,**{v:tt})) for w,tt in zip(W,t))*(b-a)/2)
            ref=float(go(len(sj)-1,{}))
        except ImportError:
            if '_GL' not in globals():
                from sympy.integrals.quadrature import gauss_legendre
                _xs,_ws=gauss_legendre(12,15)
                globals()['_GL']=([float(u) for u in _xs],[float(u) for u in _ws])
            _X,_W=globals()['_GL']
            FL=sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(f0),'math')
            BL=[(sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(lo),'math'),sp.lambdify([sp.Symbol(c) for c in 'xyz'],engine.P(hi),'math')) for _,lo,hi in sj]
            def go_py(i,env,X=_X,W=_W):
                v=sj[i][0];a=float(BL[i][0](*[env.get(c,0.0) for c in 'xyz']));b=float(BL[i][1](*[env.get(c,0.0) for c in 'xyz']))
                mid=(a+b)*0.5;half=(b-a)*0.5
                if i==0:
                    return sum(w*float(FL(*[(mid+half*xx if c==v else env.get(c,0.0)) for c in 'xyz'])) for w,xx in zip(W,X))*half
                return sum(w*go_py(i-1,dict(env,**{v:mid+half*xx}),X,W) for w,xx in zip(W,X))*half
            ref=float(go_py(len(sj)-1,{}))
            if abs(val-ref)>1e-6*max(1,abs(ref)):
                if '_GL48' not in globals():
                    from sympy.integrals.quadrature import gauss_legendre
                    _xs48,_ws48=gauss_legendre(48,15)
                    globals()['_GL48']=([float(u) for u in _xs48],[float(u) for u in _ws48])
                ref=float(go_py(len(sj)-1,{},*globals()['_GL48']))
    except Exception as ex: print('ERR',lat,ex);bad+=1;continue
    # also structural check: variables/limits order equals the original spec (outer-first)
    orig=[(v,lo,hi) for v,lo,hi in spec]
    got=[(v,) for v,_,_ in reversed(sj)]
    if [o[0] for o in orig]!=[g[0] for g in got]: print('ORDER',lat,sj);bad+=1;continue
    if abs(val-ref)>1e-6*max(1,abs(ref)): print('MISMATCH',lat,val,ref);bad+=1
print(len(list(zip(cases,rows))[A:B]),"cases bad",bad)
sys.exit(1 if bad else 0)
