import sys,json,re
import api
bad=["diff (2y+5)+(5-2x)diff","diff","integral","d/dy","d/dx","(5-2x)d/dy","2+","*3","(2+3","2+3)","1/0","ln(0)","sin","sin+1","2*sqrt","x/","2**","()","lim","solve","cos*2","1/(x-x)","log(0)","0/0","tan(pi/2)","laplace","diff+1","d/dx+1","x+*2","3+*4","(()","sin(","diff(x^2","2x+","+","/2","laplace+1","integral+x","lim x->","[[1,2],[3]]","x^","^2","5-2x d/dy","d/dx d/dy","integral dx"]
good=["sin x","2sin(x)cos(x)","sin(x)^2","sin^2(x)","d/dx(x^2)","diff x^2","diff(sin(x),x)","integral x^2 dx","3+4","sqrt(2)","exp(x)","ln(x)+1","det [[1,2],[3,4]]","x^2+2x+1=0","lim x->0 sin(x)/x"]
f=0
for q in bad:
    r=json.loads(api.run_limited('smart',q,'','',''))
    junk=re.search(r'\bd\s*f|·i|i·|d·',str(r.get('result')))
    ok=((not r.get('ok')) or r.get('result')=='غير معرّف') and not junk
    if not ok: f+=1;print('BAD-ACCEPTED',repr(q),r.get('result'))
for q in good:
    r=json.loads(api.run_limited('smart',q,'','',''))
    if not r.get('ok'): f+=1;print('GOOD-REJECTED',repr(q),r.get('result'))
print('valid_suite fails',f)
# v0.6.27: huge exponents on symbols, split overview
import time
f2=0
for q in ["x^(10^6)","(x+1)^5e3","(x+1)^(2^20)","x^(10^4)"]:
    r=json.loads(api.run_limited('smart',q,'','',''))
    if r.get('ok'): f2+=1;print('EXP-ACCEPTED',q)
t0=time.time();r=json.loads(api.run_limited('smart','(x+1)^999','','',''))
if not(r.get('ok') and r.get('pending_ov') and r.get('sections')==[] and time.time()-t0<3): f2+=1;print('SPLIT-QUICK FAIL')
r=json.loads(api.run_limited('ovsec','x^2+2x+1','','',''))
if not(r.get('ok') and len(r.get('sections',[]))>=5): f2+=1;print('SPLIT-SECTIONS FAIL')
print('valid_suite v0.6.35 fails',f2)
# sequential sections
f3=0
q='x^2+2x+1'; r0=json.loads(api.run_limited('smart',q,'','',''))
n=r0.get('ov_n'); got=[]
for i in range(n):
    x=json.loads(api.run_limited('ovsec',q,str(i),'',''))
    got+=x.get('sections',[])
full=json.loads(api.run_limited('ovsec',q,'','',''))
if n!=7 or [s['title'] for s in got]!=[s['title'] for s in full['sections']] or [s['value'] for s in got]!=[s['value'] for s in full['sections']]: f3+=1;print('SEQ MISMATCH',n,len(got),len(full['sections']))
r5=json.loads(api.run_limited('smart','y^2+1','','',''))
print('sequential-sections fails',f3)

def _v28():
    import json, api
    bad = 0
    cases = [("log10(100)","2"),("cbrt(-8)","-2"),("log2(8)","3"),("ceil(2.3)","3"),("7 mod 3","1"),
             ("d/dy sin(x*y)","x·cos(x·y)"),("d/dt t^2*x","2·t·x"),("lim x->0 1/x","∄"),("lim x->0 abs(x)/x","∄"),
             ("lim x->0+ 1/x","∞"),("lim x->0- 1/x","-∞"),("lim x->0 1/x^2","∞"),("lim x->0 -1/x^2","-∞"),("lim x->0 -1/x","-∞"),("sin(x)=1/2","n ∈"),("cos(x)=2","∄"),("int 1/x","Abs(x)"),("d/dx abs(x)","sign(x)"),("1e-3","0.001"),("sum n from 1 to oo 1/n^2","pi^2/6"),("solve |x-1|<2","(-1 , 3)"),("solve log_2(x - 1) < 3","(1 , 9)"),("solve sin(x) > 1/2 for 0 <= x <= 2*pi","(pi/6"),("foo(2)","⚠"),("d/dx f(x)*g(x)","⚠")]
    for q, w in cases:
        r = json.loads(api.run_limited('smart', q, '', '', ''))
        if w not in str(r.get('result')): bad += 1; print('V28 FAIL', q, r.get('result'))
    print('v28 claims fails', bad)
    return bad
f_v28 = _v28()

def _stale():
    import json, api
    api.run_limited('smart','d/dt t^2*x','','','')
    r = json.loads(api.run_limited('diff','x^2','','',''))
    bad = 0 if r.get('result') == '2·x' else 1
    print('stale FORCEVAR fails', bad)
    return bad
f_stale = _stale()

def _multi():
    import json, api
    bad = 0
    for q, w in [("lim x,y->0,1 (2x^2*y^2)/(x*y)","0"),("lim (x,y)->(0,0) x*y/(x^2+y^2)","∄"),("lim (x,y)->(0,0) (x^2-y^2)/(x^2+y^2)","∄"),
                 ("lim (x,y)->(0,0) x^2*y/(x^2+y^2)","0"),("lim (x,y)->(1,2) x^2+y","3"),("lim (x,y)->(0,0) x*y^2/(x^2+y^4)","∄")]:
        r = json.loads(api.run_limited('smart', q, '', '', ''))
        if w not in str(r.get('result')): bad += 1; print('MULTI FAIL', q, r.get('result'))
    print('multi-limit fails', bad)
    return bad
f_multi = _multi()

def _partials():
    import json, api
    bad = 0
    def R(q): return str(json.loads(api.run_limited('smart', q, '', '', '')).get('result'))
    cases = [("d/dy x^2*y^3","3·x^2·y^2"),("d^2/dxdy x^2*y^3","6·x·y^2"),("d2/dx2 x^4","12·x^2"),("∂/∂y x^2*y^3","3·x^2·y^2"),
             ("diff(x^2*y^3, y)","3·x^2·y^2"),("diff(x^2*y^3, x, y)","6·x·y^2"),("d/dx d/dy x^2*y^3","6·x·y^2"),
             ("gradient x^2*y+z","(2·x·y ، x^2 ، 1)"),("grad(x^2*y+z)","(2·x·y ، x^2 ، 1)"),("laplacian x^2+y^2+z^2","6"),
             ("hessian x^2*y+y^3","[[2·y, 2·x], [2·x, 6·y]]"),("partial x^2*y wrt y","x^2"),("d/dx sin(x)","cos(x)"),("diff(x^3)","3·x^2")]
    for q, w in cases:
        if w not in R(q): bad += 1; print('PARTIAL FAIL', q, R(q))
    print('partials fails', bad)
    partials_bad = bad
    bad = 0
    R("routine area(f,a,b) = int f from a to b ; $1*2")
    for q, w in [("area(x^2, 0, 3)","18")]:
        if R(q) != w: bad += 1; print('ROUTINE FAIL', q, R(q))
    R("routine crit(f) = d/dx f ; solve $1 = 0")
    if 'x = -1' not in R("crit(x^3-3*x)"): bad += 1; print('ROUTINE FAIL crit')
    for q in ["routine sin(x) = x", "routine bad(f) = d/dx f ; solve $5 = 0"]:
        R(q)
    if 'الخطوة' not in R("bad(x^2)") and '⚠' not in R("bad(x^2)"): bad += 1; print('ROUTINE FAIL bad')
    if 'محجوز' not in R("routine sin(x) = x") and '⚠' not in R("routine sin(x) = x"): bad += 1
    api.run_limited('smart','delete area','','',''); api.run_limited('smart','delete crit','','',''); api.run_limited('smart','delete bad','','','')
    print('routine fails', bad)
    return partials_bad + bad
f_partials = _partials()
def _log10():
    bad = 0
    def R(q): return str(json.loads(api.run_limited('smart',q,'','','')).get('result'))
    exp = {"log(100)":"2","log(1000)+ln(e)":"4","log(8,2)":"3","log_2(8)":"3","log10(1000)":"3","ln(e^2)":"2","d/dx log(x)":"1/(x·ln(10))","solve log(x)=2":"x = 100","lim x->oo log(x)/x":"0","log(x^2+1)":"ln(x^2 + 1)/ln(10)","int log(x)":"x·(ln(x) - 1)/ln(10) + C","lim x->0 2x+1":"1","lim x->2 5x":"10"}
    for q,e in exp.items():
        if R(q)!=e: bad+=1; print('LOG FAIL',q,R(q),'expected',e)
    print('log10 fails',bad)
    return bad
f_log10 = _log10()
def _abs_deriv():
    bad = 0
    def R(q): return str(json.loads(api.run_limited('smart',q,'','','')).get('result'))
    exp = {"d/dx x*abs(x)":"2·Abs(x)","d/dx abs(x)":"sign(x)","d/dx x^2*abs(x)":"3·x·Abs(x)","d/dx x^3":"3·x^2","d^2/dx^2 x*abs(x)":"2·sign(x)"}
    for q,e in exp.items():
        if R(q)!=e: bad+=1; print('ABS-DERIV FAIL',q,R(q),'expected',e)
    print('abs-deriv fails',bad)
    return bad
f_abs_deriv = _abs_deriv()
def _sigma_i():
    bad = 0
    def R(q): return str(json.loads(api.run_limited('smart',q,'','','')).get('result'))
    exp = {"i*i":"-1","(2+i)*(2-i)":"5","3+i":"3 + i","sum t from 0 to 10 1/x^t":"(x^11 - 1)/(x^10·(x - 1)) (r ≠ 1)","sum(1/x^t,t,0,10)":"(x^11 - 1)/(x^10·(x - 1)) (r ≠ 1)","sum n from 1 to 5 n^2":"55","sum k from 1 to 4 k":"10","prod n from 1 to 5 n":"120","prod(n,n,1,5)":"120","sum n from 0 to oo 1/2^n":"2"}
    for q,e in exp.items():
        if R(q)!=e: bad+=1; print('SIGMA/I FAIL',q,R(q),'expected',e)
    print('sigma-i fails',bad)
    return bad
f_sigma_i = _sigma_i()
total_fails = f + f2 + f3 + f_v28 + f_stale + f_multi + f_partials + f_log10 + f_abs_deriv + f_sigma_i
sys.exit(1 if total_fails else 0)
