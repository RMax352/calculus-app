# asserts the ACTUAL separable steps (not just result status) and surfaces step exceptions.
# every case runs in its own subprocess with an external time limit; per-case JSON logs persist in /tmp/steps_log/
import sys, json, os, subprocess, tempfile
CASES = [  # query, required step titles (in order), required substrings in step latex
 ("y'=y^2*cos(x)", ["نفصل المتغيرات","نكامل كل طرف"], ["dy","\\cos"]),
 ("y'=(y^2-1)*x", ["نفصل المتغيرات","نكامل كل طرف","حلول ثابتة"], ["dy","y=-1","neq 0","mathbb{R}"]),
 ("y'=sin(y)*x", ["نفصل المتغيرات","نكامل كل طرف","حلول ثابتة"], ["\\sin","y=0"]),
 ("y'=(y^2-1)*x, y(0)=2", ["نفصل المتغيرات","نكامل كل طرف"], ["dy"]),
 ("y'=(y^2-1)*x, y(0)=1", ["نفصل المتغيرات","حلول ثابتة"], ["y(0)=1"]),
 ("y'=y*(1-y)", ["نفصل المتغيرات","نكامل كل طرف"], ["dy"]),
 ("y'=x*y^2", ["نفصل المتغيرات","نكامل كل طرف"], ["dy"]),
 ("GENERAL:y'=(y^2-1)*x", [], []),
 ("y''-3y'+2y=0", ["المعادلة المميزة","الجذور","الحل المتجانس"], ["r^{2}"]),
 ("y''+4y=0, y(0)=1, y'(0)=0", ["المعادلة المميزة","الجذور","الحل المتجانس","الثوابت"], ["\\cos"]),
 ("x*y'+y=x^2", ["خطية من الرتبة الأولى","معامل التكامل","نضرب ونكامل"], ["mu"]),
 ("y''+2y'+y=e^x", ["المعادلة المميزة","الجذور","الحل المتجانس","حل خاص","الحل العام"], ["y_p"]),
]
CHILD = r'''
def sp_eq(a, b):
    import re
    n = lambda z: re.sub(r"\\left|\\right|\s", "", z)
    if n(a) == n(b): return True
    return False

import sys, json; sys.path.insert(0, sys.argv[2])
import odes; odes._STEP_STRICT = True
q = sys.argv[1]; gen = q.startswith("GENERAL:"); q = q.replace("GENERAL:", "")
try:
    r = odes._solve_ode(q)
    out = {"steps": [x["t"] for x in r["steps"]], "txt": json.dumps(r["steps"], ensure_ascii=False), "result": r["result"], "check": r.get("check", "")}
    import re
    hid = []
    for x in r["steps"]:
        sg = x.get("segs") or []
        if any(g["k"] == "m" for g in sg):
            for g in sg:
                v = g.get("v", "")
                if g["k"] == "t" and not (re.search(r"[\u0600-\u06ff]{2,}", v) and not re.search(r"[A-Za-z0-9=+*/^()\\]", v)): hid.append(v)
    out["hidden"] = hid
    out["nonreal"] = [g["v"] for x in r["steps"] if x["t"] == "الثوابت" for g in x["segs"] if g["k"] == "m" and re.search(r"(?<![A-Za-z\\])i(?![A-Za-z])", g["v"])]
    out["trail"] = [g["v"] for x in r["steps"] for g in x["segs"] if g["k"] == "m" and g["v"].rstrip().endswith(",")]
    _t = [x["t"] for x in r["steps"]]
    if "الحل المتجانس" in _t and "حل خاص" not in _t and "الحل العام" in _t:
        _a = [x for x in r["steps"] if x["t"] == "الحل المتجانس"][0]["segs"][0]["v"][4:]
        _b = [x for x in r["steps"] if x["t"] == "الحل العام"][0]["segs"][0]["v"][2:]
        out["yh_gen_mismatch"] = [] if sp_eq(_a, _b) else [_a, _b]
    out["step1"] = r["steps"][0]["segs"][0]["v"] if not gen else ""
    if gen:
        g = [x for x in r["steps"] if x["t"] == "الحل العام"][0]["segs"][0]["v"]; out["general"] = g
    print(json.dumps(out, ensure_ascii=False))
except Exception as e:
    print(json.dumps({"exc": repr(e)}))
'''
PY_DIR = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'python'))
LOG_DIR = os.path.join(tempfile.gettempdir(), 'steps_log')
os.makedirs(LOG_DIR, exist_ok=True); bad = 0
LO, HI = (int(sys.argv[1]), int(sys.argv[2])) if len(sys.argv) > 2 else (0, len(CASES))
for k, (q, titles, needs) in enumerate(CASES):
    if not LO <= k < HI: continue
    log = {"q": q}
    try:
        p = subprocess.run([sys.executable, '-c', CHILD, q, PY_DIR], capture_output=True, text=True, timeout=100)
        log["stderr"] = p.stderr[-500:]; o = json.loads(p.stdout.strip().splitlines()[-1]) if p.stdout.strip() else {"exc": "no output"}
    except subprocess.TimeoutExpired: o = {"exc": "TIMEOUT>100s (external limit)"}
    log.update(o); ok = False
    if 'exc' in o: why = o['exc']
    elif q.startswith("GENERAL:"):
        g = o.get('general', ''); ok = g.count('y=') >= 4 and 'tanh' in g and 'y=-1' in g and 'y=1' in g; why = 'general step lists fewer branches than result'
    else:
        st = o['steps']; pos = [st.index(t) if t in st else -1 for t in titles]
        ok = all(p_ >= 0 for p_ in pos) and pos == sorted(pos) and all(n.replace('\\', '\\\\') in o['txt'] or n in o['txt'] for n in needs); why = 'steps %s pos %s' % (st, pos)
    if ok and 'y{\\left(' in o.get('step1', ''): ok = False; why = 'step 1 shows y(x) notation: %s' % o.get('step1')
    if ok and o.get('yh_gen_mismatch'): ok = False; why = 'homogeneous step and general solution step disagree: %s' % o['yh_gen_mismatch']
    if ok and o.get('nonreal'): ok = False; why = 'constants step shows a non-real constant: %s' % o['nonreal']
    if ok and o.get('trail'): ok = False; why = 'math ends with a trailing comma: %s' % o['trail']
    if ok and o.get('hidden'): ok = False; why = 'reason text would be hidden by renderer filter (mirror of REASON_OK rule): %s' % o['hidden']
    log['ok'] = ok; log['why'] = '' if ok else why
    json.dump(log, open(os.path.join(LOG_DIR, 'case%d.json' % k), 'w'), ensure_ascii=False)
    if not ok: bad += 1; print('FAIL', q, why)
print(len(CASES), 'cases, bad', bad)
sys.exit(1 if bad else 0)
