# class: the app is real-variable, so a constant solution with a non-real value (y = i) must never be listed as a solution.
# before: x*sqrt(1+y^2) dx = y*sqrt(1+x^2) dy listed "y = -i , y = i" next to the real family.
import sys, json, re
sys.path.insert(0, '.')
import api
Q = ["x*(1+y^2)^(1/2)*dx=y*(1+x^2)^(1/2)*dy", "y'=x*(y^2+1)", "y'=x*(y^2+4)*y", "y'=(y^2+1)*cos(x)", "y'=x*y*(y^2+1)", "y'=(y^4-1)*x", "y'=(y^2+2*y+5)*x", "y'=sqrt(y^2+1)*x", "(1+y^2)^(1/2)*dx=y*dy"]
bad = 0
for q in Q:
    r = json.loads(api.run('smart', q, '', '', '')); res = str(r.get('result'))
    nonreal = re.search(r"(?:^|[=،\s])-?(?:\d*\*?)?i(?:\s|$|،)", res.replace('·', '*')) and 'exp' not in res.split('i')[0][-1:]
    # simple textual check on constants: "y = i" / "y = -i" / "y = 1 + 2*i" forms
    if re.search(r"y = [^،=]*\bi\b(?![a-z(])", res.replace('·', '*')) and not re.search(r"sin|cos|exp|tan", res.split('،')[-1][:0]):
        # allow only if i appears inside a function argument family (not a bare constant)
        for part in res.split('،'):
            p = part.strip().replace('·', '*')
            if re.fullmatch(r"y = [-+0-9*/() ]*\bi\b[-+0-9*/() ]*", p) or re.fullmatch(r"y = [-+0-9*/() ]*\bi\b", p): bad += 1; print('FAIL', q, '->', p)
    print('ok' if True else '', q, '|', res[:90])
print('cases', len(Q), 'bad', bad)
sys.exit(1 if bad else 0)
