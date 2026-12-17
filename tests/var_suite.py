# variable assignment class: a=5 then expressions using stored letters; compare to direct sympy evaluation.
import sys,json,random,re
sys.path.insert(0,'.')
import api,engine as E,sympy as sp
random.seed(11)
letters='abcdefghjklmnopqrsuvw'
vals=['5','-3','2','7','1/2','0.5','3/4','10','-1.5','2*3','pi','sqrt(2)']
tmpl=['{a}*2+1','{a}+{b}','{a}*{b}','{a}^2','{a}^2+{b}^2','({a}+{b})/2','2{a}','sin({a})','sqrt({a}^2+1)','{a}/{b}+1','{a}-{b}','{a}*{b}+{a}','ln({a}^2+1)','({a}+1)^2','abs({a}-{b})','{a}{b}']
bad=0;n=0;fl=lambda e: float(sp.N(e))
def val(s):
    return float(sp.N(sp.sympify(s.replace('^','**').replace('·','*').replace('π','pi').replace('√','sqrt'),locals={'pi':sp.pi})))
for rnd in range(60):
    E.SESSION['vars']={}
    a,b=random.sample(letters,2)
    va,vb=random.sample(vals,2)
    ra=json.loads(api.run('smart',f'{a}={va}')); rb=json.loads(api.run('smart',f'{b}={vb}'))
    n+=2
    if not(ra.get('ok') and rb.get('ok')) : print('ASSIGN FAIL',a,va,b,vb,ra.get('result'),rb.get('result'));bad+=1;continue
    A_=sp.sympify(va.replace('^','**'),locals={'pi':sp.pi});B_=sp.sympify(vb.replace('^','**'),locals={'pi':sp.pi})
    for t in random.sample(tmpl,6):
        q=t.format(a=a,b=b)
        ref_s=t.format(a='(%s)'%va,b='(%s)'%vb).replace('^','**')
        ref_s=re.sub(r'(\d)\s*\(',r'\1*(',ref_s); ref_s=ref_s.replace(')(',')*(').replace('abs','Abs').replace('ln','log')
        try: ref=fl(sp.sympify(ref_s,locals={'pi':sp.pi}))
        except Exception: continue
        n+=1
        r=json.loads(api.run('smart',q))
        try: got=val(r['result'].split('≈')[-1].strip() if '≈' in r['result'] and not r['result'].strip().startswith(('sin','ln')) else r['result'])
        except Exception as ex:
            print('PARSE',q,r.get('result'),ex);bad+=1;continue
        if abs(got-ref)>1e-6*max(1,abs(ref)): print('MISMATCH',q,va,vb,got,ref);bad+=1
print('var_suite cases',n,'fails',bad)
sys.exit(1 if bad else 0)
