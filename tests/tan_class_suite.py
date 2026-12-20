import sys,json,re
sys.path.insert(0,'app/src/main/python')
import api
def run(c):
    sm=api.smart(c); sm=json.loads(sm) if isinstance(sm,str) else sm
    return json.loads(api.run_limited('live',c,sm['route'],'','',25))
tot=bad=0
NS=[1,2,3,4,5,6,7,8,9,10,11,12,20,50,100,1000,6000,9999]
for n in NS:
    for tpl in ("integral of ((1)/(1+ tan ^(%d)(x))) from 0 to ((pi)/(2)) dx","integral of ((1)/(1+tan(x)^%d)) from 0 to pi/2 dx","integral of 1/(1+ tan ^(%d)x) from 0 to ((pi)/(2)) dx","integral (1)/(1+tan^%d x) from 0 to pi/2 dx"):
        c=tpl%n; tot+=1
        try: r=run(c)
        except Exception as e: r={'ok':False,'result':repr(e)}
        if not r.get('ok') or 'π/4' not in r['result'].replace(' ','') and 'pi/4' not in r['result']: bad+=1; print('FAIL',c,r.get('result','')[:80])
# class: "of (" prefix words with parenthesised integrands must parse
for c in ("integral of (x)/(2) from 0 to 1 dx","integral of (x+1)^2 from 0 to 1 dx","integral of ((1)/(x+1)) from 0 to 1 dx","integral of (sin(x))^2 from 0 to pi dx","integral of (x)*(x+1) dx"):
    tot+=1; r=run(c)
    if not r.get('ok'): bad+=1; print('FAIL',c,r.get('result','')[:80])
print('tan_class',tot-bad,'/',tot)
sys.exit(1 if bad else 0)
