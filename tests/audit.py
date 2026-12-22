import json,time,sys,api
C=[('sub','integral x*e^(x^2) dx'),('sub','integral cos(x)*sin(x)^3 dx'),('sub','integral 1/(x*ln(x)) dx'),
('parts','integral x^2*e^x dx'),('parts','integral e^x*sin(x) dx'),('parts','integral x^3*ln(x) dx'),('parts','integral arctan(x) dx'),('parts','integral x^4*cos(x) dx'),
('partial','integral 1/(x^2-1) dx'),('partial','integral (x+3)/(x^3+x) dx'),('partial','integral 1/(x^2*(x+1)) dx'),('partial','integral (x^2+1)/((x-1)^2*(x+2)) dx'),
('trigsub','integral sqrt(1-x^2) dx'),('trigsub','integral 1/sqrt(x^2+1) dx'),('trigsub','integral x^2/sqrt(4-x^2) dx'),('trigsub','integral sqrt(x^2-9)/x dx'),
('trigpow','integral sin(x)^3*cos(x)^2 dx'),('trigpow','integral sin(x)^4 dx'),('trigpow','integral tan(x)^3 dx'),('trigpow','integral sec(x)^3 dx'),('trigid','integral sin(3*x)*cos(2*x) dx'),
('weier','integral 1/(2+cos(x)) dx'),('weier','integral 1/(1+sin(x)) dx'),('weier','integral 1/(3+5*sin(x)) dx'),
('reduc','integral 1/(x^2+1)^3 dx'),('reduc','integral sin(x)^6 dx'),('reduc','integral x^5*e^x dx'),
('improper','integral 1/x^2 from 1 to oo dx'),('improper','integral e^(-x^2) from -oo to oo dx'),('improper','integral 1/sqrt(x) from 0 to 1 dx'),('improper','integral ln(x) from 0 to 1 dx'),('improper','integral 1/x from 0 to 1 dx'),
('special','integral sin(x)/x dx'),('special','integral e^(x^2) dx'),('special','integral e^x/x dx'),('special','integral e^(-x^2) dx'),('special','integral 1/ln(x) dx'),('special','integral x^(5*x) dx'),
('numeric','integral sin(x)/x from 0 to 1 dx'),('numeric','integral e^(x^2) from 0 to 1 dx'),('numeric','integral x^x from 0 to 1 dx')]
bad = 0
for k,q in C:
    t=time.time()
    try: r=json.loads(api.run('smart',q,'','',''))
    except Exception as e: r=dict(ok=False,result='EXC '+str(e)[:40])
    if not r.get('ok') and not str(r.get('result') or '').startswith(('\u2204', '\u23f1')): bad += 1
    print(k,'|',q[9:],'|',round(time.time()-t,1),r.get('ok'),str(r.get('result'))[:70],'|','V' if '✓' in (r.get('check') or '') else ('W' if '⚠' in (r.get('check') or '') else '-'),flush=True)
sys.exit(1 if bad else 0)
