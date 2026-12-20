import sys, json, random, re
import sympy as sp
import api
random.seed(7)
fails = 0; n_cases = 0
def run(q):
    return json.loads(api.run_limited('smart', q, '', '', ''))
nums = list(range(1, 301)) + [random.randint(301, 10**6) for _ in range(120)] + [random.randint(10**6, 10**12) for _ in range(60)] + [2**31-1, 10**9+7, 999999999989, 600851475143, 10**15, 2**49]
phr_pf = ["factor %d", "prime factors of %d", "prime factorization of %d", "factorize %d", "حلل %d"]
phr_pr = ["is %d prime", "isprime %d", "%d prime?", "هل %d اولي"]
phr_dv = ["divisors of %d", "divisors %d", "قواسم %d"]
def parse_pf(res):
    out = 1
    for tok in res.split('·'):
        m = re.fullmatch(r'(\d+)(?:\^(\d+))?', tok)
        if not m: return None
        out *= int(m.group(1)) ** int(m.group(2) or 1)
    return out
for n in nums:
    q = random.choice(phr_pf) % n; r = run(q); n_cases += 1
    if n == 1:
        ok = r.get('ok') and r['result'] == '1'
    else:
        ok = r.get('ok') and parse_pf(r['result']) == n and r['result'] == '·'.join(("%d^%d" % (p, e)) if e > 1 else str(p) for p, e in sorted(sp.factorint(n).items()))
        secs = {s['title']: s.get('value') for s in r.get('sections', [])}
        tau = len(sp.divisors(n)) if n < 10**9 else None
        if ok and tau is not None and secs.get('عدد القواسم') != str(tau): ok = False
        if ok and sp.isprime(n) != ('عدد أولي' in secs): ok = False
    if ok and n > 1:
        for stp in r['steps']:
            for g in stp['segs']:
                if g['k'] == 'm':
                    m = re.fullmatch(r'(\d+) \\div (\d+) = (\d+)', g['v'])
                    if m and int(m.group(1)) != int(m.group(2)) * int(m.group(3)): ok = False
                    if re.fullmatch(r'(\d+) = (\d+)', g['v']) and g['v'].split(' = ')[0] == g['v'].split(' = ')[1] and not sp.isprime(n): pass
        if not any(g['k'] == 'm' and g['v'].startswith('%d = ' % n) for stp in r['steps'] for g in stp['segs']): ok = False
    if not ok: fails += 1; print('PF FAIL', q, r.get('result'))
    q = random.choice(phr_pr) % n; r = run(q); n_cases += 1
    want = ("%d عدد أولي" % n) if sp.isprime(n) else ("%d مش عدد أولي" % n)
    if not (r.get('ok') and r['result'] == want): fails += 1; print('PRIME FAIL', q, r.get('result'))
    if n <= 10**7:
        q = random.choice(phr_dv) % n; r = run(q); n_cases += 1
        ds = sp.divisors(n); want = ", ".join(map(str, ds[:200])) + (" …" if len(ds) > 200 else "")
        secs = {s['title']: s.get('value') for s in r.get('sections', [])}
        if not (r.get('ok') and r['result'] == want and secs.get('عدد القواسم') == str(len(ds)) and secs.get('مجموع القواسم') == str(sum(ds))): fails += 1; print('DIV FAIL', q, r.get('result'))
for n in [11, 10, 97, 360, 5040, 10**6, 999983]:
    r = run(str(n)); n_cases += 1
    secs = {s['title'] for s in r.get('sections', [])}
    if r['result'] != str(n) or 'عدد القواسم' not in secs: fails += 1; print('LONE FAIL', n, r.get('result'), secs)
for q in ["factor x^2-1", "gcd(12,18)", "5!", "factor 0", "factor 1000000000000001"]:
    r = run(q); n_cases += 1
    if q == "factor x^2-1" and r['result'] != '(x - 1)·(x + 1)': fails += 1; print('REGRESS', q, r['result'])
    if q == "gcd(12,18)" and r['result'] != '6': fails += 1; print('REGRESS', q)
    if q == "5!" and r['result'] != '120': fails += 1; print('REGRESS', q)
    if q == "factor 0" and r['result'] != '⚠ عدد صحيح موجب': fails += 1; print('ERR', q, r['result'])
    if q == "factor 1000000000000001" and r['result'] != '⚠ عدد كبير': fails += 1; print('ERR', q, r['result'])
print('numfacts cases', n_cases, 'fails', fails)

# step rendering class: division steps must keep "a \div p = q" with correct arithmetic
import json as _j, re as _r
import api as _a
_bad = 0; _cnt = 0
for _n in list(range(4, 400)) + [1001, 5040, 999999, 123456789]:
    _res = _j.loads(_a.run_limited('smart', 'factor %d' % _n, '', '', ''))
    for _s in _res['steps']:
        for _g in _s['segs']:
            _m = _r.fullmatch(r'(\d+) \\div (\d+) = (\d+)', _g['v']) if _g['k'] == 'm' else None
            if _m:
                _cnt += 1
                if int(_m[1]) != int(_m[2]) * int(_m[3]): _bad += 1
print('step render cases', _cnt, 'fails', _bad)
sys.exit(1 if (fails + _bad) else 0)
