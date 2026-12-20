import sys,json,sympy as sp
import api, engine as E
A=["(3x+5)/(x^2-1)","(x^3+2)/(x^2-1)","1/(x^2*(x^2+1))","(s+3)/((s+1)^2*(s+2))","1/(x^3-x)","(2x+1)/(x^2+2x+5)","x^4/(x^2-1)","1/((x-1)^3)","(x^2+1)/((x+2)(x-3)(x+4))","5/(x^2+x-6)","1/(x^4-1)","(3x^2+2x+1)/((x+1)(x^2+x+1))"]
T=["1/(x-1)+1/(x+1)","2/x-3/(x^2+1)+1","1/x+1/x^2+1/x^3","x/(x+1)-1/(x-1)","1/(s+1)+2/(s+2)+3/(s+3)","a/b+c/d"]
bad=0
def go(k,c):
    r=api.run_limited('live',k+' '+c,'','','',20)
    return json.loads(r) if isinstance(r,str) else r
for k,L in (('apart',A),('together',T)):
    for c in L:
        r=go(k,c); f=E.PR(c); ok=r.get('ok') and r.get('check')=='✓'
        if ok:
            g=E.PR(r['result'].replace('·','*').replace('^','**'))
            ok=all(abs(complex((f-g).subs({sp.Symbol(n):v for n,v in zip('xsabcd',(1.7,1.7,2.1,0.9,1.3,2.7))}).evalf()))<1e-9 for _ in [0])
        if not ok: bad+=1; print('FAIL',k,c,str(r)[:200])
print(len(A)+len(T)-bad,'/',len(A)+len(T))
sys.exit(1 if bad else 0)
