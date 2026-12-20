import sys,json,re
import api, engine as E
f=0
def run(q,k='smart',*a):
    a=list(a)+['']*(3-len(a))
    return json.loads(api.run_limited(k,q,*a))
def chk(name,q,pat,ok=None,k='smart',*a):
    global f
    r=run(q,k,*a); s=str(r.get('result'))
    good=bool(re.search(pat,s)) and (ok is None or bool(r.get('ok'))==ok)
    if not good: f+=1; print('FAIL',name,repr(q),'->',s[:90],r.get('ok'))
E.SESSION['angle']='rad'
# 3.1 unknown words
for w in ['hello','true','second thing','255 to 2']:
    chk('unknown word',w,r'مش معروفة|⚠|تعذّر',False)
chk('nCr infix','5 nCr 2','^10$',True)
chk('sum of','sum k from 1 to 10 of k','^55$',True)
chk('second derivative','second derivative of x^4','12',True)
chk('sin(30 deg)','sin(30 deg)','^1/2$',True)
chk('sin(30°)','sin(30°)','^1/2$',True)
# 3.2 coords
chk('polar r','r','2·pi/3',True,'multi',json.dumps(dict(coord='polar',spec=[['r','0','1'],['theta','0','2*pi']])))
chk('cyl z','z','pi/2',True,'multi',json.dumps(dict(coord='cyl',spec=[['z','0','1'],['r','0','1'],['theta','0','2*pi']])))
chk('sph rho','rho',r'^pi$',True,'multi',json.dumps(dict(coord='sph',spec=[['rho','0','1'],['phi','0','pi'],['theta','0','2*pi']])))
chk('polar x2+y2','x^2+y^2','pi/2',True,'multi',json.dumps(dict(coord='polar',spec=[['r','0','1'],['theta','0','2*pi']])))
# 3.3 equiv
chk('equiv ln','ln(x^2)','الموجبة فقط',None,'equiv','2ln(x)')
chk('equiv sqrt','sqrt(x^2)','الموجبة فقط',None,'equiv','x')
chk('equiv ok','(x+1)^2','متكافئتان ✓',True,'equiv','x^2+2x+1')
chk('equiv trig','sin(x)^2+cos(x)^2','متكافئتان ✓',True,'equiv','1')
chk('equiv no','x^2','غير متكافئتين',True,'equiv','x^3')
# 3.6
chk('2=2','2=2','متطابقة',True)
chk('x=x','x=x','متطابقة',True)
chk('2=3','2=3','مفيش حل',True)
chk('abs eq','|x-1|=3',r'x = -2 ، x = 4',True)
# 3.7
chk('sqrt tan solves','integral sqrt(tan(x)) dx',r'sqrt\(2\)',True)
chk('no closed form wording','integral sqrt(tan(x^2)) dx','∄ مفيش دالة أولية',False)
chk('x^x still known','integral x^x dx','∄|؟',False)
chk('tan abs','integral tan(x) dx','Abs\(cos',True)
chk('bounds first','integral 0 to 1 x dx','^1/2$',True)
chk('abs integral','integral abs(x) from -1 to 1','^1$',True)
chk('sum factorial','sum(x^n/n!,n,0,oo)','exp\(x\)',True)
chk('sum 1/n!','sum(1/n!,n,0,oo)','^E$|^e$',True)
# section 4
chk('50+10%','50+10%','^55$',True)
chk('200-10%','200-10%','^180$',True)
chk('10%','10%','1/10|0.1',True)
chk('3,5+1','3,5+1','9/2',True)
chk('stats keep','1,2,3','المتوسط',True)
chk('1..2','1..2','⚠',False)
chk('1;2','1;2','⚠',False)
chk('sqrt i','sqrt(i)','sqrt\(2\)',True)
chk('i^i','i^i','exp\(-pi/2\)',True)
chk('sign','sign(-3)','^-1$',True)
chk('max','max(1,2)','^2$',True)
chk('min','min(4,2,9)','^2$',True)
chk('conj','conj(3+2i)','3',True)
chk('root','root(27,3)','^3$',True)
chk('mile','1 mile to km','1.609344 km',True)
chk('mph','60 mph to km/h','96.56',True)
chk('F to C','32 F to C','0 °C',True)
chk('C to F','100 C to F','212 °F',True)
chk('base FF','FF (16) to 10','255',True)
chk('mean','mean 1,2,3,4','5/2',True)
chk('d/dx simplified','d/dx (x^2+1)/(x-1)',r'\(x - 1\)\^2',True)
E.SESSION['angle']='deg'
chk('deg sin=1/2','solve sin(x)=1/2','360·n \+ 30°',True)
E.SESSION['angle']='rad'
chk('plot reversed','x^2','⚠',False,'plot','5','1')
chk('plot sin(y)','sin(y)','',True,'plot','-3','3')
chk('3d bad range','x*y','⚠',False,'plot3d','1,2')
# regression guards for words
for q in ['2sin(x)','x*pi','sin(pi/6)','alpha+1','theta*2','a*b*c','abc','xyz','e^x','Ans+1','sqrt(2)','arctan(1)','cosh(0)','floor(2.5)','ln(e)','exp(1)','factorial(5)','5!','gamma(5)']:
    r=run(q)
    if not r.get('ok') and not re.search('Ans',q): f+=1;print('GUARD-REJECT',q,r.get('result'))
print('rep_suite fails',f)
sys.exit(1 if f else 0)
