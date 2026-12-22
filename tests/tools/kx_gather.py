import json,os,re,api,sys
qs=[l.split('|')[0] for l in []]
_AUDIT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','audit.py')
with open(_AUDIT,encoding='utf-8') as _fh:
    exec(_fh.read().split('for k,q in C:')[0])
Q=[q for k,q in C]+['integral x^9*ln(x^2+1)^3/(x^2+1)^5 dx','integral x^5*ln(x^2+1)/(x^2+1)^3 dx','integral x^7*ln(x^2+3)/(x^2+3)^4 dx','d/dx x^2*sin(x)/(1+x^2)','limit sin(x)/x x->0','integral e^(-x^2) dx']
L=[]
for q in Q:
    try: r=json.loads(api.run('smart',q,'','',''))
    except Exception as e: continue
    if r.get('latex'): L.append(r['latex'])
    for s in r.get('steps',[]):
        for g in s.get('segs',[]) if isinstance(s,dict) else []:
            if g['k']=='m': L.append(g['v'])
    for sec in r.get('sections',[]) or []:
        if sec.get('latex'): L.append(sec['latex'])
print(json.dumps(L))
sys.exit(1 if not L else 0)
