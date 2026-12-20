import json, sys, api
C=[("x^2<4","(-2 , 2)"),("x^2-4>0","(-∞ , -2) ∪ (2 , ∞)"),("2x<=6","(-∞ , 3]"),("x^2-4>0, x<5","(-2 , 2)|(2 , 5)"),("2x+1<3x-2<10","(3 , 4)"),("x>1;x<=4","(1 , 4]"),("x<1,x>2","∅"),
("x+y=3, x-y=1","x = 2"),("x+y=3;x-y=1","y = 1"),("x+y+z=6, x-y=0, z=2","z = 2"),("stats 1,2,3,4","المتوسط = 5/2"),("stats 2 4 4 5","المتوسط = 15/4")]
bad=0
for c,exp in C:
    r=api.run_limited('live',c,'','','',20); d=json.loads(r) if isinstance(r,str) else r
    res=str(d.get('result'))
    ok=d.get('ok') and (exp.split('|')[0] in res) if c!="x^2-4>0, x<5" else d.get('ok') and res=="(-2 , 2) ∪ (2 , 5)" or False
    if c=="x^2-4>0, x<5": ok = d.get('ok') and res=="(-∞ , -2) ∪ (2 , 5)"
    if not ok: bad+=1; print('FAIL',c,res)
print(len(C)-bad,'/',len(C))
sys.exit(1 if bad else 0)
