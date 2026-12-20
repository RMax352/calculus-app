import sys,json,time
sys.path.insert(0,'app/src/main/python')
import api
CASES=[
"y''+3y'+2y=0,y(0)=1,y'(0)=0","y'=x*y","y'=y^2,y(0)=1","x^2*y''+x*y'-y=0","y''-2y'+y=exp(x)","y'''-y=0",
"y''''-y=0","y'+2y=exp(-x)","y'+y=sin(x),y(0)=0","y''+y=0,y(0)=0,y'(0)=1","y''+4y=sin(2x)","y''+y=Heaviside(t-1),y(0)=0,y'(0)=0",
"y'=(x+y)/x","y'+y/x=y^2","y'=x/y","y''-y=0,y(0)=0,y(1)=1","y''+2y'+5y=0,y(0)=1,y'(0)=0","y'=3y,y(0)=2",
"y''+y'=x","y'=y(1-y),y(0)=1/2","(2x+y)+(x+2y)*y'=0","y''-4y'+4y=0,y(0)=1,y'(0)=1",
"x'=y;y'=-x,x(0)=1,y(0)=0","x'=2x+y;y'=x+2y,x(0)=1,y(0)=0","x'=x;y'=2y",
]
bad=0
for c in CASES:
    t=time.time()
    try: sm=json.loads(api.smart(c)) if isinstance(api.smart(c),str) else api.smart(c); r=api.run_limited('live',c,sm['route'],'','',20)
    except Exception as e: r={'err':repr(e)}
    s=json.dumps(r,ensure_ascii=False)
    ok=('✓' in s) and 'Traceback' not in s
    dt=time.time()-t
    if not ok or dt>12: bad+=1; print('FAIL',c,round(dt,1),s[:300])
print(len(CASES)-bad,'/',len(CASES))
sys.exit(1 if bad else 0)
