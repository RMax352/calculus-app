import sys,json,re
import sympy as sp
import api, engine as E
f=0
def steps_of(q):
    r=json.loads(api.run_limited('smart',q,'','',''))
    return r, [s['t'] if isinstance(s,dict) else s for s in (r.get('steps') or [])]
# A: derivatives
DIFF=[("x^2*sin(x)",4),("(x^2+1)/(x-1)",4),("sin(x^2)",3),("e^(3x)*cos(x)",4),("ln(x^2+1)",3),("sqrt(x)*x^3",2),("x^x",1),("tan(x)/x",3),("arctan(2x)",3),("(2x+1)^5",3),("x^3+2x^2-5x+7",3),("sin(cos(x))",3)]
for q,mn in DIFF:
    r,st=steps_of('d/dx '+q)
    want=sp.diff(E.P(q),E.x)
    ok=r.get('ok') and E.same(E.PR(r['result'].replace('·','*').replace('^','**')),want)
    if not ok: f+=1;print('DIFF-ANSWER',q,r.get('result'))
    if len(st)<mn: f+=1;print('DIFF-FEW-STEPS',q,len(st))
    if any(re.search(r'nan|zoo|None|\bDerivative\b',s) for s in st): f+=1;print('DIFF-BAD-STEP',q)
# fault injection: a wrong rule must be dropped, answer stays right
orig=E._d_raw
def bad(fx,v,st,depth=0):
    if fx.has(sp.sin) and not fx.is_Atom and depth==1:
        st.append('WRONG-RULE'); return sp.cos(v)*7
    return orig(fx,v,st,depth)
E._d_raw=bad
E.STEP_STATS['dropped']=0
api._CACHE.clear()
r,st=steps_of('d/dx x*sin(x)')
E._d_raw=orig
if any('WRONG-RULE' in s for s in st) or E.STEP_STATS['dropped']<1: f+=1;print('FAULT-NOT-DROPPED',st)
if not E.same(E.PR(r['result'].replace('·','*').replace('^','**')),sp.diff(E.x*sp.sin(E.x),E.x)): f+=1;print('FAULT-ANSWER-CHANGED',r['result'])

def ans(r): return E.PR(r['result'].replace('·','*').replace('^','**'))
BAD=lambda st: any(re.search(r'nan|zoo|None|Integral\(|Derivative|Limit\(',t) for t in st) or any(not t.strip() for t in st)
# B: integrals (answer = antiderivative; check by differentiation)
INT=["x*e^x","x^2*sin(x)","sin(x)^2","1/(x^2-1)","x*cos(x^2)","ln(x)","1/(x^2+4)","x/(x^2+1)","(2x+1)^4","e^(2x)","cos(x)^3","x^2*e^(-x)","1/sqrt(1-x^2)","tan(x)","x^3+2x"]
for q in INT:
    r,st=steps_of('integral '+q+' dx')
    try:
        F=E.PR(r['result'].replace(' + C','').replace('·','*').replace('^','**').replace('Abs','abs')); ok=r.get('ok') and E._num_same(sp.diff(F,E.x),E.P(q),E.x) is not False
    except Exception as ex: ok=False
    if not ok: f+=1;print('INT-ANSWER',q,r.get('result'))
    if len(st)<3: f+=1;print('INT-FEW',q,len(st))
    if BAD(st): f+=1;print('INT-BAD-STEP',q)
# integral fault injection: wrong rewrite must be dropped
from sympy.integrals import manualintegrate as mi
orig_raw=E._rule_ar_raw
def badraw(r,st,lvl=0):
    orig_raw(r,st,lvl)
    if type(r).__name__=='RewriteRule': r.rewritten=r.rewritten*3
E._rule_ar_raw=badraw
E.STEP_STATS['dropped']=0
api._CACHE.clear()
r,st=steps_of('integral sin(x)^2 dx')
E._rule_ar_raw=orig_raw
if E.STEP_STATS['dropped']<1: f+=1;print('INT-FAULT-NOT-DROPPED',st)
# definite
r,st=steps_of('integral 0 to 1 x^2 dx')
if '1/3' not in r['result']: f+=1;print('DEF-ANSWER',r['result'])
# C: limits
LIM=[("lim x->0 sin(x)/x","1"),("lim x->2 (x^2-4)/(x-2)","4"),("lim x->oo (3x^2+1)/(2x^2-x)","3/2"),("lim x->0 (sqrt(x+1)-1)/x","1/2"),("lim x->0 (e^x-1-x)/x^2","1/2"),("lim x->oo ln(x)/x","0"),("lim x->0 (1-cos(x))/x^2","1/2"),("lim x->3 (x^2-9)/(x-3)","6"),("lim x->1 (x^3-1)/(x-1)","3"),("lim x->oo (2x+1)/(x^2+3)","0"),("lim x->0 tan(x)/x","1"),("lim x->4 (sqrt(x)-2)/(x-4)","1/4")]
for q,w in LIM:
    r,st=steps_of(q)
    if r['result'].replace(' ','')!=w: f+=1;print('LIM-ANSWER',q,r['result'])
    if len(st)<2: f+=1;print('LIM-FEW',q)
    if BAD(st): f+=1;print('LIM-BAD',q)
# D: equations
EQ=["x^2-5x+6=0","2x+3=11","x^2-4>0","x+y=5; x-y=1","x^2+2x+5=0","3x-7=2x+1","|x-2|=3"]
for q in EQ:
    r,st=steps_of(q)
    if not r.get('ok') or len(st)<3: f+=1;print('EQ-FEW/ERR',q,len(st),r.get('result'))
    if BAD(st): f+=1;print('EQ-BAD',q)
# F: series/taylor/matrix
for q,mn in [("taylor e^x",3),("det [[1,2],[3,4]]",2)]:
    r,st=steps_of(q)
    if len(st)<mn or BAD(st): f+=1;print('MISC',q,len(st))

# E/F: expressions, series, taylor, matrices
def keysteps(q,mn,needs=None):
    global f
    r,st=steps_of(q)
    if not r.get('ok') or len(st)<mn or BAD(st): f+=1;print('EF',q,len(st),r.get('result'))
    if needs and not any(needs in t for t in st): f+=1;print('EF-MISSING',q,needs)
    return r,st
for q,mn,nd in [("factor x^2-5x+6",3,'عددين'),("factor x^2-9",3,'فرق مربعين'),("factor 2x^2+4x",3,'العامل المشترك'),("expand (x+1)^3",4,'ذات الحدين'),("expand (2x-3)^2",4,'ذات الحدين'),("simplify (x^2-1)/(x-1)",3,'نحذف'),("simplify sin(x)^2+cos(x)^2",2,None),("taylor cos(x)",5,'الحد'),("taylor e^x",5,None)]:
    r,st=keysteps(q,mn,nd)
# step equivalence for factor/expand results
for q,w in [("factor x^2-5x+6","(x-2)*(x-3)"),("expand (2x-3)^2","4*x^2-12*x+9"),("simplify (x^2+2x+1)/(x+1)","x+1")]:
    r,st=steps_of(q)
    if not E.same(E.PR(r['result'].replace('·','*').replace('^','**')),E.P(w)): f+=1;print('EF-ANS',q,r['result'])
import la
r=la.run('mul','MAT[[1,2],[3,4]],MAT[[0,1],[1,0]]')
if len(r['steps'])<3 or r['result']!='[[2 , 1] ; [4 , 3]]': f+=1;print('MATMUL',r['result'],len(r['steps']))
for a_,lo,w,nd in [('1/n^2','1','pi^2/6','متسلسلة p'),('(1/2)^n','0','2','هندسية'),('n/(n+1)','1','∞','الحد النوني'),('1/n','1','∞','متسلسلة p'),('1/factorial(n)','0','E','النسبة')]:
    r=json.loads(api.run_limited('series',a_,lo,'oo',''))
    t=[s['t'] for s in r['steps']]
    if r['result']!=w or not any(nd in z for z in t): f+=1;print('SERIES',a_,r['result'],t)
print('step_suite fails',f)
sys.exit(1 if f else 0)
