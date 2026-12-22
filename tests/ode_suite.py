import sys,json,time,re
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

# Regression checks: explicit real branches for linear separable ellipse families
# and clean plain-text symbols (no D(I) leakage) on implicit t-variable separable ODEs.
EXPLICIT_DIFFFORM_CASES = [
    ("(t+4) dt + (5*x-2) dx = 0", "t", "x"),
    ("(x+5) dx + (2*z-1) dz = 0", "x", "z"),
    ("(t+4) dt + (3*z-2) dz = 0", "t", "z"),
]
for q, indep, dep in EXPLICIT_DIFFFORM_CASES:
    r = json.loads(api.run_limited('smart', q, '', '', ''))
    res_text = r.get('result', '')
    parts = [p.strip() for p in re.split(r'\s*،\s*', res_text) if p.strip()]
    explicit_ok = (
        r.get('ok') is True
        and r.get('check') == '✓'
        and len(parts) == 2
        and all(re.match(r'^' + dep + r'\s*=\s*.+$', p) for p in parts)
        and (dep + '(' + indep + ')') not in res_text
    )
    if not explicit_ok:
        bad += 1
        print('FAIL EXPLICIT_DIFFFORM', q, '=>', res_text, 'check=', r.get('check'))

r_imp = json.loads(api.run_limited('smart', '(t^2+1) dt + (x^2+1) dx = 0', '', '', ''))
imp_text = r_imp.get('result', '')
imp_ok = (
    r_imp.get('ok') is True
    and r_imp.get('check') == '✓'
    and 'x(t)' not in imp_text
    and '= C' in imp_text
    and 'x^3' in imp_text
    and 't^3' in imp_text
)
if not imp_ok:
    bad += 1
    print('FAIL IMPLICIT_TEXT', '=>', imp_text, 'check=', r_imp.get('check'))

total = len(CASES) + len(EXPLICIT_DIFFFORM_CASES) + 1
print(total - bad, '/', total)
sys.exit(1 if bad else 0)
