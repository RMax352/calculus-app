import sys,json
sys.path.insert(0,'app/src/main/python')
import api
fs="sin cos tan cot sec csc arcsin arccos arctan arccot arcsec arccsc sinh cosh tanh coth sech csch arcsinh arccosh arctanh arccoth ln log exp floor".split()
bad=0
for f in fs:
    for e in ['%s(x)'%f,'%s(2*x+1)'%f]:
        for op in ['diff']:
            r=json.loads(api.run_limited(op,e,'',''))
            if not r.get('result') or '⚠' in r['result'] or 'مقدرتش' in r['result']: bad+=1;print('BAD',op,e,r.get('result'))
e='|x|';print('total',len(fs)*2,'bad',bad)
sys.exit(1 if bad else 0)
