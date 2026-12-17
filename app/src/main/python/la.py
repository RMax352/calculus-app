"""جبر خطي: مصفوفات ومتجهات. خطوات رياضية فقط (بدون نثر)."""
import re
import sympy as sp
from engine import P, S, InputError, safe_parse, _defs_locals
from trans import _st, _fx
from runtime_utils import get_logger, log_suppressed, split_top_level

_LOG = get_logger("la")

def _tex(M):
    return _fx(M)

def _ms(M):
    M = sp.Matrix(M)
    return "[" + " ; ".join("[" + " , ".join(S(v) for v in M.row(i)) + "]" for i in range(M.rows)) + "]"

def _split_top(s, seps=',;'):
    return split_top_level(s, seps=seps, strip=True, drop_empty=True)

def _matrix_from_rows(txt):
    rows = re.findall(r'\[([^\[\]]*)\]', txt)
    if not rows: raise InputError("⚠ مصفوفة ناقصة")
    M = [[P(v) for v in r.split(',') if v.strip()] for r in rows]
    _alltxt = ' '.join(rows)
    _words = re.sub(r'\b(exp|sqrt|sin|cos|tan|ln|log|abs|pi)\b', '', _alltxt)
    if re.search(r'(?<![A-Za-z])[a-df-zA-Z](?![A-Za-z])', _words) and not re.search(r'exp|e\s*\^', _alltxt):
        M = [[v.subs(sp.E, sp.Symbol('e')) for v in r_] for r_ in M]
    if not M or any(len(r) != len(M[0]) for r in M) or len(M[0]) == 0:
        raise InputError("⚠ صفوف مش متساوية")
    if len(M) > 8 or len(M[0]) > 8: raise InputError("⚠ الحجم أكبر من 8")
    return sp.Matrix(M)

def _extract(text):
    """يستخرج MAT[[..]] و MATRIX|[[..]] ويرجع النص مع رموز M1.. وقاموس المصفوفات."""
    env = {}; out = ''; i = 0; n = 0
    text = text.replace('MATRIX|', 'MAT')
    while i < len(text):
        if text.startswith('MAT[', i):
            if out and (out[-1].isalnum() or out[-1] in ')]'): out += '*'
            j = i + 3; d = 0
            while j < len(text):
                if text[j] == '[': d += 1
                elif text[j] == ']':
                    d -= 1
                    if d == 0: j += 1; break
                j += 1
            n += 1; nm = 'M%d' % n
            env[nm] = _matrix_from_rows(text[i + 3:j]); out += nm; i = j
            if i < len(text) and (text[i].isalnum() or text[i] == '('): out += '*'
        else:
            out += text[i]; i += 1
    return out, env

def _ev(e, env):
    if isinstance(e, sp.Symbol) and e.name in env: return env[e.name]
    if e.is_Add:
        vals = [_ev(a, env) for a in e.args]
        mats = [v for v in vals if isinstance(v, sp.MatrixBase)]
        if mats and len(mats) != len(vals): raise InputError("⚠ جمع مصفوفة مع رقم")
        r = vals[0]
        for v in vals[1:]:
            if isinstance(r, sp.MatrixBase) and r.shape != v.shape: raise InputError("⚠ الأحجام مش متطابقة")
            r = r + v
        return r
    if e.is_Mul:
        c, nc = e.args_cnc()
        r = sp.Mul(*c)
        for a in nc:
            v = _ev(a, env)
            if isinstance(r, sp.MatrixBase) and isinstance(v, sp.MatrixBase):
                if r.cols != v.rows: raise InputError("⚠ الأحجام مش متطابقة للضرب")
                r = r * v
            else: r = r * v
        return r
    if e.is_Pow:
        b = _ev(e.base, env)
        if isinstance(b, sp.MatrixBase):
            if e.exp == sp.Symbol('T'): return b.T
            if not b.is_square: raise InputError("⚠ القوة للمربعة بس")
            if not (e.exp.is_Integer): raise InputError("⚠ الأس لازم عدد صحيح")
            if abs(int(e.exp)) > 200: raise InputError("⚠ الأس كبير")
            try: return b ** int(e.exp)
            except Exception: raise InputError("⚠ det = 0")
        return b ** _ev(e.exp, env)
    return e

def _eval_expr(txt, env):
    for w in re.findall(r'[A-Za-z]+', re.sub(r'M\d+', '', txt)):
        if len(w) >= 2 and w not in ('exp', 'sqrt', 'sin', 'cos', 'tan', 'ln', 'log', 'abs', 'pi'):
            raise InputError("⚠ %s مش مفهومة" % w)
    t = re.sub(r'\^\(?T\)?', '^T', txt)
    ns = {k: sp.Symbol(k, commutative=False) for k in env}
    ns['T'] = sp.Symbol('T')
    e = safe_parse(t, dict(_defs_locals(), **ns))
    return _ev(e, env)

def _operands(text):
    txt, env = _extract(text)
    parts = _split_top(txt)
    ops = []
    for p_ in parts:
        v = _eval_expr(p_, env)
        ops.append(v)
    return ops

def _rref(M, st, aug_from=None):
    A = sp.Matrix(M).copy(); r = 0; rows, cols = A.shape
    st.append(_st("المصفوفة", ('m', _tex(A))))
    piv = []
    for c in range(cols if aug_from is None else aug_from):
        if r >= rows: break
        p_ = next((i for i in range(r, rows) if A[i, c] != 0), None)
        if p_ is None: continue
        if p_ != r:
            A.row_swap(p_, r)
            st.append(_st("R%d↔R%d" % (r + 1, p_ + 1), ('m', _tex(A))))
        if A[r, c] != 1:
            f = A[r, c]; A[r, :] = A[r, :] / f
            st.append(_st("R%d→(1/%s)R%d" % (r + 1, S(f), r + 1), ('m', _tex(A))))
        for i in range(rows):
            if i != r and A[i, c] != 0:
                f = A[i, c]; A[i, :] = (A[i, :] - f * A[r, :]).applyfunc(sp.cancel)
                if f.is_number:
                    lab = "R%d→R%d%s%sR%d" % (i + 1, i + 1, '−' if f > 0 else '+', S(abs(f)) if abs(f) != 1 else '', r + 1)
                else:
                    lab = "R%d→R%d−(%s)R%d" % (i + 1, i + 1, S(f), r + 1)
                st.append(_st(lab, ('m', _tex(A))))
        piv.append(c); r += 1
    return A, piv

def _res(title, steps, val, check=""):
    if isinstance(val, sp.MatrixBase):
        return dict(ok=True, title=title, steps=steps, result=_ms(val), latex=_tex(val), check=check)
    return dict(ok=True, title=title, steps=steps, result=S(val), latex=_fx(val), check=check)

def _sq(A):
    if not A.is_square: raise InputError("⚠ المصفوفة لازم تكون مربعة")

def _vec(A):
    if A.cols != 1 and A.rows != 1: raise InputError("⚠ المطلوب متجه")
    return A.reshape(A.rows * A.cols, 1)

def _cap(fn, secs=12):
    from engine import _run_capped
    r, ex = _run_capped(fn, secs)
    if r is None:
        if ex == 'timeout': raise InputError("⏱ وقت طويل")
        raise ex
    return r

def _nfmt(z):
    import mpmath as mp
    z = mp.mpmathify(z)
    re_, im_ = mp.nstr(z.real, 6), mp.nstr(z.imag, 6)
    if abs(z.imag) < 1e-9: return re_ if re_ != '-0.0' else '0'
    return "%s%s%si" % (re_ if abs(z.real) >= 1e-9 else '', '+' if z.imag >= 0 else '', im_)

def _num_mat(M):
    return "[" + " ; ".join("[" + " , ".join(_nfmt(M[i, j]) for j in range(M.cols)) + "]" for i in range(M.rows)) + "]"

def _num_tex(M):
    return r"\begin{bmatrix}" + r"\\".join("&".join(_nfmt(M[i, j]) for j in range(M.cols)) for i in range(M.rows)) + r"\end{bmatrix}"

def _numeric_exp(A, st):
    import mpmath as mp
    mp.mp.dps = 25
    M = mp.matrix(A.rows, A.cols)
    for i in range(A.rows):
        for j in range(A.cols): M[i, j] = mp.mpmathify(sp.N(A[i, j], 25))
    r = mp.expm(M)
    return dict(ok=True, title="e^A ≈", steps=st + [_st("≈", ('m', _num_tex(r)))], result="≈ " + _num_mat(r), latex=r"\approx " + _num_tex(r), check="")

def _numeric_diag(A, st):
    import mpmath as mp
    mp.mp.dps = 25
    M = mp.matrix(A.rows, A.cols)
    for i in range(A.rows):
        for j in range(A.cols): M[i, j] = mp.mpmathify(sp.N(A[i, j], 25))
    E, ER = mp.eig(M)
    D = mp.diag(E)
    err = mp.norm(ER * D * mp.inverse(ER) - M)
    st += [_st("P≈", ('m', _num_tex(ER))), _st("D≈", ('m', _num_tex(D)))]
    return dict(ok=True, title="PDP⁻¹ ≈", steps=st, result="≈ P=" + _num_mat(ER) + " ، D=" + _num_mat(D), latex=r"P\approx " + _num_tex(ER) + r",\ D\approx " + _num_tex(D), check="✓" if err < 1e-8 else "")

def _nice(A):
    try:
        lam = sp.Symbol('lambda')
        p_ = sp.Poly(A.charpoly(lam).as_expr(), lam)
        fl = sp.factor_list(p_.as_expr())[1]
        return all(sp.degree(f, lam) <= 2 for f, _m in fl)
    except Exception:
        return False

def run(op, text):
    opn = op.split(':')[0]
    ops = _operands(text)
    if not ops: raise InputError("⚠ ناقص")
    A = ops[0]
    if not isinstance(A, sp.MatrixBase):
        raise InputError("⚠ المدخل مش مصفوفة")
    sym = any(getattr(o, 'free_symbols', None) for o in ops)
    if sym:
        if any(o.rows > 4 or o.cols > 4 for o in ops if isinstance(o, sp.MatrixBase)): raise InputError("⚠ الرموز لحد 4×4")
        if opn in ('qr', 'gs', 'diag', 'exp', 'angle') or (opn == 'eig' and A.rows > 2): raise InputError("⚠ الأرقام بس هنا")
    st = [_st("المصفوفة", ('m', _tex(A)))]
    two = ('add', 'sub', 'mul', 'dot', 'cross', 'angle', 'proj', 'solve', 'gs2')
    if opn in two:
        if len(ops) < 2: raise InputError("⚠ محتاج مصفوفتين، افصل بينهم بفاصلة")
        B = ops[1]; st[0].update(t="المصفوفة الأولى", ar="المصفوفة الأولى", en="المصفوفة الأولى"); st.append(_st("المصفوفة الثانية", ('m', _tex(B))))
    if opn == 'eval':
        return _res("نتيجة", st[:0] + [_st("التعبير", ('m', _tex(A)))], A)
    if opn == 'add':
        if A.shape != B.shape: raise InputError("⚠ الأحجام مش متطابقة")
        return _res("A+B", st, A + B)
    if opn == 'sub':
        if A.shape != B.shape: raise InputError("⚠ الأحجام مش متطابقة")
        return _res("A−B", st, A - B)
    if opn == 'mul':
        if A.cols != B.rows: raise InputError("⚠ الأعمدة ≠ الصفوف")
        try:
            ent = sp.Matrix(A.rows, B.cols, lambda i, j: sp.Add(*[sp.Mul(A[i, k], B[k, j], evaluate=False) for k in range(A.cols)], evaluate=False))
            st.append(_st("cᵢⱼ = Σ aᵢₖ·bₖⱼ", ('m', _tex(ent))))
            if sp.Matrix(A.rows, B.cols, lambda i, j: sum(A[i, k] * B[k, j] for k in range(A.cols))) != A * B: st.pop()
        except Exception as exc:
            log_suppressed(_LOG, "matrix_mul_steps", exc)
        return _res("A·B", st, A * B, "")
    if opn == 'transpose': return _res("Aᵀ", st, A.T)
    if opn == 'trace':
        _sq(A); t = A.trace(); st.append(_st("tr", ('m', "+".join(_fx(A[i, i]) for i in range(A.rows)) + "=" + _fx(t)))); return _res("tr(A)", st, t)
    if opn == 'det':
        _sq(A)
        if A.rows == 1: d = A[0, 0]
        elif A.rows == 2:
            d = A[0, 0] * A[1, 1] - A[0, 1] * A[1, 0]
            st.append(_st("قاعدة المحدد 2×2", ('t', "المحدد = حاصل ضرب القطر الرئيسي − حاصل ضرب القطر الثانوي"), ('m', r"\begin{vmatrix}a&b\\c&d\end{vmatrix}=ad-bc")))
            st.append(_st("نعوّض بالقيم", ('m', _fx(A[0, 0]) + r"\cdot" + _fx(A[1, 1]) + "-" + _fx(A[0, 1]) + r"\cdot" + _fx(A[1, 0]) + "=" + _fx(d))))
        else:
            tm = []
            for j in range(A.cols):
                mn = A.minor_submatrix(0, j)
                tm.append(("+" if j % 2 == 0 else "-") + _fx(A[0, j]) + r"\cdot\det" + _tex(mn) )
            st.append(_st("فك الصف 1", ('m', "".join(tm))))
            d = sp.simplify(A.det())
        d = sp.simplify(A.det()) if A.rows > 2 else sp.simplify(d)
        return _res("det(A)", st + [_st("الناتج", ('m', "|A|=" + _fx(d)))], d)
    if opn == 'rref':
        R, piv = _rref(A, st)
        return _res("RREF", st, R, "⚠" if A.free_symbols else "")
    if opn == 'rank':
        R, piv = _rref(A, st)
        return _res("rank(A)", st, sp.Integer(len(piv)), "⚠" if A.free_symbols else "")
    if opn == 'inv':
        _sq(A)
        d = A.det()
        st.append(_st("الناتج", ('m', "\\det A=" + _fx(d))))
        if sp.simplify(d) == 0: return dict(ok=False, title="A⁻¹", steps=st, result="⚠ det = 0", latex="", check="", error=True, err_raw="det=0")
        if A.free_symbols:
            adj = A.adjugate().applyfunc(sp.factor)
            st.append(_st("adj(A)", ('m', _tex(adj))))
            inv = (adj / d).applyfunc(sp.simplify)
        else:
            aug = A.row_join(sp.eye(A.rows))
            R, _p = _rref(aug, st, aug_from=A.cols)
            inv = R[:, A.cols:]
        ok = (A * inv).applyfunc(sp.simplify) == sp.eye(A.rows)
        return _res("A⁻¹", st + [_st("A⁻¹", ('m', _tex(inv)))], inv, "✓" if ok else "")
    if opn == 'adj':
        _sq(A); adj = A.adjugate()
        return _res("adj(A)", st + [_st("C", ('m', _tex(A.cofactor_matrix())))], adj, "✓" if (A * adj).equals(A.det() * sp.eye(A.rows)) else "")
    if opn == 'charpoly':
        _sq(A); lam = sp.Symbol('lambda'); cp0 = sp.expand(A.charpoly(lam).as_expr()); cpf = sp.factor(cp0)
        return _res("det(A−λI)", st + [_st("χ(λ)", ('m', r"\det(A-\lambda I)=" + _fx(cp0) + ("=" + _fx(cpf) if cpf != cp0 else "")))], cp0)
    if opn == 'eig':
        _sq(A); lam = sp.Symbol('lambda')
        cp = sp.factor(A.charpoly(lam).as_expr())
        st.append(_st("det(A−λI)=0", ('m', _fx(cp) + "=0")))
        if not _nice(A):
            nums = [sp.N(z, 6) for z in sp.Poly(cp, lam).nroots(n=8, maxsteps=200)]
            st.append(_st("≈", ('m', r",\\ ".join(r"\\lambda\\approx " + _fx(z) for z in nums))))
            return dict(ok=True, title="eig", steps=st, result=" ، ".join("λ≈" + str(z) for z in nums), latex=r",\\ ".join(r"\\lambda\\approx " + _fx(z) for z in nums), check="")
        data = _cap(lambda: A.eigenvects(), 8)
        if any(len(S(v_[0])) > 45 for v_ in data):
            nums = [sp.N(z, 6) for z in sp.Poly(cp, lam).nroots(n=8, maxsteps=200)]
            st.append(_st("≈", ('m', r",\ ".join(r"\lambda\approx " + _fx(sp.N(z, 6)) for z in nums))))
            return dict(ok=True, title="eig", steps=st, result=" ، ".join("λ≈" + str(sp.N(z, 6)) for z in nums), latex=r",\ ".join(r"\lambda\approx " + _fx(sp.N(z, 6)) for z in nums), check="")
        res = []
        for val, mult, vecs in data:
            st.append(_st("λ", ('m', r"\lambda=" + _fx(val) + r"\ (\times " + str(mult) + ")")))
            st.append(_st("(A−λI)v=0", ('m', _tex((A - val * sp.eye(A.rows)).applyfunc(sp.simplify)))))
            for v in vecs:
                st.append(_st("v", ('m', _tex(v))))
                res.append((val, v))
        txt = " ، ".join("λ=" + S(v_) for v_, _ in res)
        lat = r",\ ".join(r"\lambda=" + _fx(v_) + r":\ " + _tex(vv) for v_, vv in res)
        return dict(ok=True, title="eig", steps=st, result=txt, latex=lat, check="")
    if opn == 'diag':
        _sq(A)
        if not _nice(A): return _numeric_diag(A, st)
        try:
            if not _cap(lambda: A.is_diagonalizable(), 6): raise ValueError('nd')
            Pm, D = _cap(lambda: A.diagonalize(), 6)
        except Exception: return dict(ok=False, title="PDP⁻¹", steps=st, result="⚠ مش قابلة للتقطير", latex="", check="", error=True, err_raw="not diagonalizable")
        ok = sp.simplify(Pm * D * Pm.inv() - A) == sp.zeros(*A.shape)
        st += [_st("P", ('m', _tex(Pm))), _st("D", ('m', _tex(D))), _st("A=PDP⁻¹", ('m', r"A=P D P^{-1}"))]
        return dict(ok=True, title="PDP⁻¹", steps=st, result="P=" + _ms(Pm) + " ، D=" + _ms(D), latex="P=" + _tex(Pm) + r",\ D=" + _tex(D), check="✓" if ok else "")
    if opn == 'null':
        R, piv = _rref(A, st)
        ns = A.nullspace()
        lat = r",\ ".join(_tex(v) for v in ns) if ns else "\\{0\\}"
        st.append(_st("null", ('m', "\\mathrm{Null}(A)=\\mathrm{span}\\{" + lat + "\\}" if ns else "\\mathrm{Null}(A)=\\{0\\}")))
        ok = all((A * v) == sp.zeros(A.rows, 1) for v in ns)
        return dict(ok=True, title="Null(A)", steps=st, result=(" ، ".join(_ms(v) for v in ns) or "{0}") + "  dim=" + str(len(ns)), latex=lat, check="✓" if ok else "")
    if opn == 'col':
        R, piv = _rref(A, st)
        cs = [A[:, j] for j in piv]
        lat = r",\ ".join(_tex(v) for v in cs) if cs else "\\{0\\}"
        return dict(ok=True, title="Col(A)", steps=st + [_st("pivots", ('m', "\\mathrm{Col}(A):\\ " + lat))], result=(" ، ".join(_ms(v) for v in cs) or "{0}") + "  dim=" + str(len(cs)), latex=lat, check="")
    if opn == 'row':
        R, piv = _rref(A, st)
        rs = [R[i, :] for i in range(len(piv))]
        lat = r",\ ".join(_tex(v) for v in rs) if rs else "\\{0\\}"
        return dict(ok=True, title="Row(A)", steps=st, result=" ، ".join(_ms(v) for v in rs) + "  dim=" + str(len(rs)), latex=lat, check="")
    if opn == 'lu':
        _sq(A)
        L, U, perm = A.LUdecomposition()
        Pm = sp.eye(A.rows)
        for a_, b_ in perm: Pm.row_swap(a_, b_)
        ok = (Pm * A - L * U).applyfunc(sp.simplify) == sp.zeros(*A.shape)
        st += [_st("L", ('m', _tex(L))), _st("U", ('m', _tex(U)))]
        if perm:
            st.append(_st("P", ('m', _tex(Pm))))
            st.append(_st("PA=LU", ('m', r"PA=" + _tex(Pm * A) + "=" + _tex(L * U))))
            return dict(ok=True, title="PA=LU", steps=st, result="P=" + _ms(Pm) + " ، L=" + _ms(L) + " ، U=" + _ms(U), latex="P=" + _tex(Pm) + r",\ L=" + _tex(L) + r",\ U=" + _tex(U), check="✓" if ok else "")
        return dict(ok=True, title="LU", steps=st, result="L=" + _ms(L) + " ، U=" + _ms(U), latex="L=" + _tex(L) + r",\ U=" + _tex(U), check="✓" if ok else "")
    if opn == 'qr':
        Q, R = A.QRdecomposition()
        ok = sp.simplify(Q * R - A) == sp.zeros(*A.shape)
        st += [_st("Q", ('m', _tex(Q))), _st("R", ('m', _tex(R)))]
        return dict(ok=True, title="QR", steps=st, result="Q=" + _ms(Q) + " ، R=" + _ms(R), latex="Q=" + _tex(Q) + r",\ R=" + _tex(R), check="✓" if ok else "")
    if opn == 'gs':
        cols = [A[:, j] for j in range(A.cols)]
        us = []
        for k, v in enumerate(cols):
            u = v
            for w in us: u = u - (v.dot(w) / w.dot(w)) * w
            if u == sp.zeros(*u.shape): raise InputError("⚠ المتجهات معتمدة خطياً")
            us.append(u)
            st.append(_st("u%d" % (k + 1), ('m', "u_{%d}=" % (k + 1) + _tex(u))))
        es = [u / sp.sqrt(u.dot(u)) for u in us]
        Q = sp.Matrix.hstack(*es)
        ok = sp.simplify(Q.T * Q - sp.eye(Q.cols)) == sp.zeros(Q.cols, Q.cols)
        return dict(ok=True, title="Gram-Schmidt", steps=st + [_st("e", ('m', _tex(Q)))], result=_ms(Q), latex=_tex(Q), check="✓" if ok else "")
    if opn == 'norm':
        if A.cols == 1 or A.rows == 1:
            v = _vec(A); r = sp.sqrt(sum(q ** 2 for q in v)); st.append(_st("‖v‖", ('m', r"\sqrt{" + "+".join(_fx(q) + "^2" for q in v) + "}=" + _fx(sp.simplify(r)))))
            return _res("‖v‖", st, sp.simplify(r))
        r = sp.sqrt(sum(q ** 2 for q in A)); return _res("‖A‖_F", st, sp.simplify(r))
    if opn == 'unit':
        v = _vec(A); r = sp.sqrt(sum(q ** 2 for q in v))
        if r == 0: raise InputError("⚠ متجه صفري")
        u = (v / r).applyfunc(sp.simplify); return _res("û", st, u)
    if opn == 'pow':
        _sq(A); n = int(op.split(':')[1]) if ':' in op else 2
        if abs(n) > 200: raise InputError("⚠ الأس كبير")
        r = _cap(lambda: (A ** n).applyfunc(sp.simplify))
        return _res("A^%d" % n, st, r)
    if opn == 'exp':
        _sq(A)
        if not _nice(A): return _numeric_exp(A, st)
        try: r = _cap(lambda: A.exp().applyfunc(sp.simplify), 6)
        except InputError: return _numeric_exp(A, st)
        try:
            num = sp.Matrix(A.rows, A.cols, lambda i, j: sp.N(r[i, j])); st.append(_st("≈", ('m', _tex(num.applyfunc(lambda z: sp.Float(z, 5))))))
        except (TypeError, ValueError, OverflowError) as exc:
            log_suppressed(_LOG, "matrix_exp_approx", exc)
        return _res("e^A", st, r)
    if opn in ('dot', 'cross', 'angle', 'proj'):
        u, v = _vec(A), _vec(B)
        if u.shape != v.shape: raise InputError("⚠ الأحجام مش متطابقة")
        d = u.dot(v)
        if opn == 'dot':
            st.append(_st("u·v", ('m', "+".join(_fx(a) + r"\cdot" + _fx(b) for a, b in zip(u, v)) + "=" + _fx(d)))); return _res("u·v", st, d)
        if opn == 'cross':
            if len(u) != 3: raise InputError("⚠ الضرب الاتجاهي لمتجهات 3D")
            c = u.cross(v); return _res("u×v", st + [_st("|u×v|", ('m', r"\|u\times v\|=" + _fx(sp.simplify(c.norm()))))], c)
        if opn == 'angle':
            nu, nv = sp.sqrt(u.dot(u)), sp.sqrt(v.dot(v))
            if nu == 0 or nv == 0: raise InputError("⚠ متجه صفري")
            cs = sp.simplify(d / (nu * nv)); th = sp.acos(cs)
            st.append(_st("cos θ", (r'm', r"\cos\theta=\frac{u\cdot v}{\|u\|\|v\|}=" + _fx(cs))))
            deg = sp.N(th * 180 / sp.pi, 6)
            return dict(ok=True, title="θ", steps=st, result=S(sp.simplify(th)) + "  ≈ " + str(deg) + "°", latex=_fx(sp.simplify(th)) + r"\approx " + str(deg) + r"^\circ", check="")
        vv = v.dot(v)
        if vv == 0: raise InputError("⚠ متجه صفري")
        pr = (d / vv * v).applyfunc(sp.simplify)
        st.append(_st("proj", ('m', r"\frac{u\cdot v}{v\cdot v}v=" + _fx(sp.simplify(d / vv)) + _tex(v))))
        return _res("proj_v u", st, pr)
    if opn == 'solve':
        if A.rows != B.rows or B.cols != 1: raise InputError("⚠ b لازم عمود بنفس عدد الصفوف")
        aug = A.row_join(B)
        R, piv = _rref(aug, st, aug_from=A.cols)
        if A.rank() < aug.rank():
            return dict(ok=False, title="Ax=b", steps=st, result="⚠ مفيش حل", latex="", check="", error=True, err_raw="inconsistent")
        if len(piv) == A.cols:
            xs = R[:len(piv), -1]
            ok = (A * xs - B) == sp.zeros(*B.shape)
            return _res("x", st, xs, "✓" if ok else "")
        sol, params = A.gauss_jordan_solve(B)
        ok = (A * sol - B).applyfunc(sp.simplify) == sp.zeros(*B.shape)
        sol = sol.subs({p_: sp.Symbol('t' if i_ == 0 else 't%d' % i_) for i_, p_ in enumerate(sorted(params, key=str))})
        return dict(ok=True, title="Ax=b", steps=st, result=_ms(sol) + "  (∞)", latex=_tex(sol), check="✓" if ok else "")
    raise InputError("⚠ عملية غير معروفة")
