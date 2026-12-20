import json, time, sympy as sp, api, engine as E
x=E.x; bad=0
f=(x**7+3*x**5+2*x**4+5*x**2+7)/((x**2+1)**3*(x**2+4)*(x-1)**2)
for c in ["integral((x^7+3x^5+2x^4+5x^2+7)/((x^2+1)^3*(x^2+4)*(x-1)^2), x)","integral (x^7+3x^5+2x^4+5x^2+7)/((x^2+1)^3*(x^2+4)*(x-1)^2) dx"]:
    t=time.time(); r=api.run_limited('live',c,'','','',30); d=json.loads(r) if isinstance(r,str) else r
    res=d.get('result','')
    ok=d.get('ok') and time.time()-t<5
    if ok:
        F=E.PR(res.replace('·','*').replace('^','**').replace(' + C','').replace('Abs','Abs'))
        import mpmath as mp; Fl=sp.lambdify(x,F,'mpmath'); fl=sp.lambdify(x,f,'mpmath'); ok=all(abs(mp.diff(Fl,v)-fl(v))<1e-9 for v in (0.37,2.9,-1.6,5.2))
    if not ok: bad+=1; print('FAIL',c[:40],str(d)[:200])
for c,route in [("integral(x^2,(x,0,1))",'int'),("int(sin(x), x, 0, pi)",'int'),("diff(x^3, x)",'diff')]:
    if api.smart(c)['route']!=route: bad+=1; print('FAIL route',c)
for c,exp in [("integral(x^2,(x,0,1))","1/3"),("diff(x^3, x)","3")]:
    r=api.run_limited('live',c,'','','',30); d=json.loads(r) if isinstance(r,str) else r
    if exp not in str(d.get('result')): bad+=1; print('FAIL',c,d.get('result'))
for c,lo,hi in [("integral x^(2) e^(x) dx",'',''),("integral x^2 e^x dx",'',''),("integral 2^3 x dx",'2','3'),("integral _0^pi sin(x) dx",'0','pi')]:
    a=api.smart(c)['args']
    if (a[1],a[2])!=(lo,hi): bad+=1; print('FAIL limits',c,a)
print('paste_suite fails',bad)
import sys
sys.exit(1 if bad else 0)
