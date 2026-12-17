# random cubic/quartic equations: every displayed root satisfies f(root)~0, and all distinct roots are shown.
import sys,json,random,re
sys.path.insert(0,'.')
import api,sympy as sp
random.seed(3)
x=sp.Symbol('x');bad=0;n=0
def parse(t):
    t=t.replace('−','-').replace('·i','*I').replace('·','*').replace('^','**').replace(' ','');t=re.sub(r'(?<![A-Za-z])-?i(?![A-Za-z])',lambda m:m.group(0).replace('i','I'),t)
    return complex(sp.N(sp.sympify(t,locals={'I':sp.I,'sqrt':sp.sqrt})))
for _i in range(120):
    if len(sys.argv)>2 and not (int(sys.argv[1])<=_i<int(sys.argv[2])): continue
    deg=random.choice([3,3,4]);co=[random.randint(1,3)]+[random.randint(-6,6) for _ in range(deg)]
    if co[-1]==0: co[-1]=1
    f=sum(c*x**(deg-i) for i,c in enumerate(co))
    txt=str(f).replace('**','^').replace('*','')
    q=txt+'=0';n+=1
    r=json.loads(api.run('smart',q))
    if not r.get('ok'): print('FAIL',q,r.get('result'));bad+=1;continue
    items=[p for p in r['result'].split('،') if '=' in p or '≈' in p]
    vals=[]
    try:
        for it in items:
            rhs=re.split(r'≈|=',it,1)[1].strip(); vals.append(parse(rhs))
    except Exception as ex: print('PARSE',q,r['result'],ex);bad+=1;continue
    fl=sp.lambdify(x,f,'mpmath')
    if any(abs(complex(fl(v)))>1e-5*max(1,abs(v))**deg*10 for v in vals): print('RESIDUAL',q,r['result'][:80]);bad+=1;continue
    nd=len(sp.Poly(f,x).nroots(n=12));
    nd=len(set(round(complex(z).real,5)+1j*round(complex(z).imag,5) for z in sp.Poly(f,x).nroots(n=12)))
    if len(set((round(v.real,4),round(v.imag,4)) for v in vals))!=nd: print('COUNT',q,len(vals),nd,r['result'][:80]);bad+=1
print('poly_roots_suite cases',n,'fails',bad)
sys.exit(1 if bad else 0)
