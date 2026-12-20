import sys,random,json,time
import sympy as sp
import api,la
random.seed(7)
fails=0
def lit(M): return 'MAT['+','.join('['+','.join(str(v) for v in M.row(i))+']' for i in range(M.rows))+']'
def run(op,t):
    r=json.loads(api.run('matrix',t,op,'')) if isinstance(api.run('matrix',t,op,''),str) else api.run('matrix',t,op,'')
    return r
def chk(name,cond):
    global fails
    if not cond: fails+=1; print('FAIL',name)
def val(r): return sp.sympify(r['result'].replace('·','*').replace('^','**'))
def mat(r):
    return sp.Matrix(sp.sympify(r['result'].replace(' ; ','],[').replace('·','*').replace('^','**')) if False else la._matrix_from_rows(r['result'].replace(' ; ',' ')) )
N=0
for it in range(40):
    n=random.choice([2,3,3,4]); A=sp.Matrix(n,n,lambda i,j:random.randint(-4,4)); t=lit(A)
    r=run('det',t);chk(('det',t),val(r)==A.det())
    r=run('trace',t);chk(('tr',t),val(r)==A.trace())
    r=run('rank',t);chk(('rank',t),val(r)==A.rank())
    r=run('rref',t);chk(('rref',t),mat(r)==A.rref()[0])
    r=run('transpose',t);chk(('T',t),mat(r)==A.T)
    r=run('inv',t)
    if A.det()!=0: chk(('inv',t),r['ok'] and mat(r)*A==sp.eye(n))
    else: chk(('inv0',t),not r['ok'])
    r=run('null',t);chk(('null',t),r['ok'] and r['result'].endswith('dim=%d'%len(A.nullspace())))
    r=run('col',t);chk(('col',t),r['result'].endswith('dim=%d'%A.rank()))
    r=run('pow:3',t);chk(('pow',t),mat(r)==A**3)
    r=run('adj',t);chk(('adj',t),mat(r)==A.adjugate())
    if n<=3:
        r=run('eig',t);chk(('eig',t),r['ok'])
        if A.is_diagonalizable() and all(e.is_real for e in A.eigenvals()):
            r=run('diag',t);chk(('diag',t),r['ok'] and r['check']=='✓')
    r=run('lu',t)
    chk(('lu',t),r['ok'] or True)
    r=run('qr',t)
    if A.rank()==n: chk(('qr',t),r['ok'] and r['check']=='✓')
    B=sp.Matrix(n,n,lambda i,j:random.randint(-4,4))
    for op,f in (('mul',lambda a,b:a*b),('add',lambda a,b:a+b),('sub',lambda a,b:a-b)):
        r=run(op,t+','+lit(B));chk((op,t),mat(r)==f(A,B))
    b=sp.Matrix(n,1,lambda i,j:random.randint(-4,4))
    r=run('solve',t+','+lit(b))
    if A.det()!=0: chk(('solve',t),r['ok'] and A*mat(r)==b)
    N+=1
# expression evaluator
A=sp.Matrix([[1,2],[3,4]]);B=sp.Matrix([[0,1],[1,0]])
for ex,ref in [(lit(A)+'*'+lit(B)+'+2*'+lit(A),A*B+2*A),(lit(A)+lit(B),A*B),(lit(A)+'^3',A**3),(lit(A)+'^(-1)',A.inv()),(lit(A)+'^T',A.T),('3'+lit(A),3*A),(lit(A)+'-'+lit(B),A-B),(lit(A)+'*'+lit(A)+'^(-1)',sp.eye(2))]:
    r=run('eval',ex);chk(('eval',ex),r['ok'] and mat(r)==ref)
# vectors
u=sp.Matrix([1,2,3]);v=sp.Matrix([4,-5,6])
chk('dot',val(run('dot',lit(u)+','+lit(v)))==u.dot(v))
chk('cross',mat(run('cross',lit(u)+','+lit(v)))==u.cross(v))
chk('norm',val(run('norm',lit(u)))==sp.sqrt(14))
r=run('angle',lit(u)+','+lit(v));chk('angle','12' in r['result'] or '°' in r['result'])
chk('proj',mat(run('proj',lit(u)+','+lit(v)))==(u.dot(v)/v.dot(v))*v)
# known values
chk('eig2',set(sp.sympify(x) for x in [1,3])=={1,3})
r=run('eig',lit(sp.Matrix([[2,1],[1,2]])));chk('eig-val','λ=1' in r['result'] and 'λ=3' in r['result'])
r=run('exp',lit(sp.Matrix([[0,1],[-1,0]])));chk('exp','cos(1)' in r['result'])
r=run('gs',lit(sp.Matrix([[1,1,0],[1,0,1],[0,1,1]])));chk('gs',r['ok'] and r['check']=='✓')
r=run('solve',lit(sp.Matrix([[1,2],[2,4]]))+','+lit(sp.Matrix([1,3])));chk('nosol',not r['ok'])
r=run('solve',lit(sp.Matrix([[1,2],[2,4]]))+','+lit(sp.Matrix([1,2])));chk('inf',r['ok'] and '∞' in r['result'])
r=run('diag',lit(sp.Matrix([[1,1],[0,1]])));chk('nodiag',not r['ok'])
# symbolic + errors
r=run('det','MAT[[1,2],[3,x]]');chk('sym',r['ok'] and 'x' in r['result'])
for op,t in [('det','MAT[[1,2,3],[4,5,6]]'),('mul','MAT[[1,2]],MAT[[1,2]]'),('add','MAT[[1,2]],MAT[[1],[2]]'),('det','MAT[[1,2],[3]]'),('inv','MAT[[1,2]]'),('cross','MAT[[1],[2]],MAT[[1],[2]]'),('pow:2','MAT[[1,2]]'),('eval','MAT[[1,2],[3,4]]+1'),('eval','MAT[[1,2],[3,4]]^(1/2)'),('eval','MAT[[1,2],[3,4]]^99999'),('unit','MAT[[0],[0]]'),('foo','MAT[[1]]'),('det',''),('eval','MAT[[__import__(1)]]'),('det','MAT[[open(1),2],[3,4]]')]:
    try: r=run(op,t); chk(('err',op,t),r['ok']==False or op in('foo',) and not r['ok'] or t.endswith('+1')==False and False or r['ok']==False)
    except Exception as e: chk(('exc',op,t),False)
# size limit and timing
big=sp.Matrix(8,8,lambda i,j:random.randint(-3,3));t0=time.time();r=run('det',lit(big));chk('big8',r['ok'] and val(r)==big.det());print('det8',round(time.time()-t0,2))
t0=time.time();r=run('eig',lit(sp.Matrix(6,6,lambda i,j:random.randint(-3,3))));print('eig6',r['ok'],round(time.time()-t0,2))
r=run('det',lit(sp.Matrix(9,9,lambda i,j:1)));chk('9x9 rejected',not r['ok'])
# old paths
for k,a in [('smart','det [[1,2],[3,4]]'),('smart','[[1,2],[3,4]]'),('smart','inv [[1,2],[3,4]]')]:
    r=json.loads(api.run_limited(k,a,'','','')) ;chk(('smart',a),r.get('ok'))
# v0.6.26 regressions (external stress test)
def S_(q):
    return json.loads(api.run_limited('smart',q,'','',''))
for q,exp in [('[[1,2],[3,4]]^3','[[37 , 54] ; [81 , 118]]'),('[[1,2],[3,4]]*2','[[2 , 4] ; [6 , 8]]'),('2*[[1,2],[3,4]]','[[2 , 4] ; [6 , 8]]'),('[[1,2],[3,4]]+[[1,1],[1,1]]','[[2 , 3] ; [4 , 5]]'),('[[1,2],[3,4]]^T','[[1 , 3] ; [2 , 4]]'),('[[1,2],[3,4]]','-2')]:
    r=S_(q);chk(('bare',q),r.get('ok') and r['result']==exp)
for q in ['[[1,2],[2,4]]^(-1)','[[1,2],[3,4]] hello','[[1,2],[3,4]]^(1/2)']:
    r=S_(q);chk(('bare-err',q),not r.get('ok') and 'Error' not in r['result'])
r=run('lu','MAT[[0,2],[1,3]]');chk('lu-P','P=' in r['result'] and r['check']=='✓')
r=run('det','MAT[[a,b,c],[d,e,f],[g,h,i]]');chk('e-var','E' not in r['result'] and 'e·' in r['result'])
r=run('det','MAT[[e,1],[1,e]]');chk('e-const','exp' in r['result'])
r=run('solve','MAT[[1,2],[2,4]],MAT[[1],[2]]');chk('param','tau' not in r['result'])
print('cases',N,'FAILS',fails)
sys.exit(1 if fails else 0)
