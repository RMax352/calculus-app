import json,sys,time,re,mpmath as mp,sympy as sp,api,engine as E
P=E.P;x=E.x
F=['x^9*ln(x^2+1)^3/(x^2+1)^5','(x^7*ln(x^2+3))/((x^2+3)^4)','x^2/(x+1)','sin(x)/x','(x^5*ln(x^2+1))/((x^2+1)^3)','ln(x)/x','1/(1+1/x)','(x+1)/(x^2+1)','x*sin(x)/(1+x^2)','e^x/(1+e^x)','sin(x)/cos(x)^2','(x^2+1)/(x^2-1)','1/(x*ln(x))','sqrt(x)/(1+x)','x^3/(x^2+1)','cos(x)/(1+sin(x)^2)','ln(x)/sqrt(x)','1/(x^2+4)','x/(x^2+1)^2','(2*x+3)/(x^2+3*x+5)','x*e^x/(1+x)^2','tan(x)']
import signal
bad=[];slow=[];tmo=[]
class TO(Exception):pass
def _h(*a):raise TO()
signal.signal(signal.SIGALRM,_h)
TL=int(__import__('os').environ.get('TL','12'))
def res(q):
    t=time.time();signal.alarm(TL)
    try: r=json.loads(api.run('smart',q,'','',''))
    except TO:
        tmo.append(q);r={'ok':False,'result':'TIMEOUT'}
    finally: signal.alarm(0)
    dt=time.time()-t
    if dt>10: slow.append((q,round(dt,1)))
    return r
def val(s,v):
    s=s.replace('+ C','').replace('·','*')
    return complex(sp.N(P(s).subs(x,v)))
pts=[0.7,1.9,2.6]
for f in F:
    fx=P(f); fn=sp.lambdify(x,fx,'mpmath')
    # derivative
    r=res('d/dx '+f)
    try:
        for v in pts:
            ref=mp.diff(fn,v); got=val(r['result'],v)
            assert abs(got-complex(ref))<1e-6*(1+abs(ref)),(got,ref)
    except Exception as e: bad.append(('diff',f,r.get('result'),repr(e)[:80]))
    # integral
    r=res('integral '+f+' dx')
    try:
        if not r.get('ok'): raise Exception('notok '+str(r.get('result'))[:50])
        Fn=lambda t: val(r['result'],t)
        for v in pts:
            h=1e-5; ref=complex(fn(v)); got=(Fn(v+h)-Fn(v-h))/(2*h)
            assert abs(got-ref)<1e-5*(1+abs(ref)),(got,ref)
    except Exception as e: bad.append(('int',f,r.get('result'),repr(e)[:80]))
    # definite
    r=res('integral '+f+' from 2 to 3 dx')
    try:
        ref=mp.quad(fn,[2,3]); got=complex(sp.N(P(r['result'].replace('·','*').replace('≈','').strip())))
        assert abs(got-complex(ref))<1e-6*(1+abs(ref)),(got,ref)
    except Exception as e: bad.append(('defint',f,r.get('result'),repr(e)[:80]))
lims=[('sin(x)/x','0',1),('(1-cos(x))/x^2','0',0.5),('(e^x-1)/x','0',1),('ln(x)/x','oo',0),('(x^2+1)/(2*x^2-3)','oo',0.5),('(1+1/x)^x','oo',2.718281828),('x/(e^x)','oo',0),('(sin(x)/x)^2','0',1),('(x^2-1)/(x-1)','1',2),('ln(1+x)/x','0',1)]
for f,p,ref in lims:
    r=res('limit %s x->%s'%(f,p))
    try:
        s=r['result'].replace('∞','oo');got=complex(sp.N(P(s)))
        assert abs(got-ref)<1e-4,(got,ref)
    except Exception as e: bad.append(('lim',f,r.get('result'),repr(e)[:80]))
print('FAILS',len(bad));[print(b) for b in bad];print('slow',slow);print('TIMEOUTS',len(tmo));[print(' ',q) for q in tmo]
sys.exit(1 if (bad or tmo) else 0)
