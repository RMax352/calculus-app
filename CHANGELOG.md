## v2.5.1-compose-m3e (Fork Experimental)
Adição do template visual de **logaritmo em base personalizada** (`log_□`) e atalho **`log₂`** no teclado científico e de Ferramentas/Gráficos:
- **Nó `MathNode.LogBase` e token `MathKeyToken.LogBase` (`MathNode.kt`, `ExprBuffer.kt`, `0966d76`)**: template com dois campos navegáveis (`base` e `argumento`), renderização `\log_{b}\left(x\right)` em LaTeX, navegação vertical entre base e argumento (`moveUp`/`moveDown`), serialização `log(arg,base)` compatível com Rust (`Op::LogBase`) e SymPy (`engine.py`), além de *round-trip* de *parse* para `log(arg,base)`.
- **Notação de subscrito e TalkBack (`ExprBuffer.kt`, `MathSpeechFormatter.kt`, `AppStrings.kt`, `0966d76`)**: `log2(x)` e `log10(x)` passam a renderizar como `\log_{2}\left(x\right)` e `\log_{10}\left(x\right)`; suporte bilíngue (`pt-BR`/`en`) no TalkBack tanto via AST quanto via `LatexSpeechParser` (`logaritmo na base 2 de 8` / `log base 2 of 8`).
- **Teclado e Guia de Teclas (`MathKeypad.kt`, `GuideCatalog.kt`, `0966d76`)**: variantes de toque longo `log_□` (`\log_{\square}`) e `log₂` (`\log_{2}`) adicionadas à tecla `log` em `CalcDrawerTab.TRIG` e `GraphDrawerTab.TRIG_CONST`; verbete `trig_log` atualizado com exemplo executável `log(8, 2)`.
- **Testes e validação**: novos testes em `ExprBufferTest.kt`, `MathKeypadTest.kt`, `MathSpeechFormatterTest.kt`, `GuideCatalogTest.kt` e `AppStringsAndKeypadTokensTest.kt` (`52644c3`), CI `52040598188` verde em `6/6` jobs (`335` testes JVM Kotlin, `68/68` Rust, `23/23` suítes Python 3.10 fast-tier, Lint, Baseline Profile, política offline e build R8). APK `calculus-m3e-v2.5.1-arm64.apk` compilado via Colab CLI em `18m 9s` (`21,542,433` B / `20.54 MB`, `versionCode 351`, `libcalc_core.so` `704,768` B, `baseline.prof` `6,379` B, `baseline.profm` `609` B, SHA-256 `7b981f69caa49f7c9173f6592c314db0d4142c198bbbebe3d463522e22db365f`, zero permissões `INTERNET`/`WebView`). Instalado no `SM-A556E` (Android 17, `PID=29963`) com zero erros do app no `logcat`.

## v2.5.0-compose-m3e (Fork Experimental)
Adição do **Guia de Teclas** interativo dentro do app e refinamento visual da tecla de linha para EDOs:
- **Tela `Guia de Teclas` (`GuideScreen.kt`, `GuideCatalog.kt`, `CalculusApp.kt`, `AppStrings.kt`, `3180ae3`, `a12da0d`)**: nova rota `guide` no menu lateral (`ModalDrawerSheet`) cobrindo todas as teclas de **Álgebra**, **Trig** (`INV`/`HYP`), **Cálculo** e **Controles** em `pt-BR` e `en`, com variantes por toque longo (`y/z/t/θ`, `x³/eˣ/10ˣ`, `∛`, `d/dt`, `d/dy`, `∫ₐᵇ`), busca via `SearchNormalizer`, exemplos renderizados em `LatexView` e botão **Testar na calculadora** usando `CalculatorHandoffPayload`.
- **Rótulo visual da tecla de linha (`MathKeypad.kt`, `ToolsScreen.kt`, `3180ae3`)**: substituição de `f'` por `\square'` (mantendo o token `OpKind.PRIME` / `'`), deixando explícito que a tecla insere apenas o apóstrofo/linha após a variável em EDOs.
- **Testes e validação**: novos testes em `GuideCatalogTest.kt` e `UiTestTagsTest.kt` (cobertura de todas as teclas do teclado, ausência de árabe/apóstrofo escapado, validação de todos os exemplos no `HandoffSanitizer` e busca sem acento), CI `52033471133` (`a12da0d`) verde em `6/6` jobs (`332` testes JVM Kotlin). APK `calculus-m3e-v2.5.0-arm64.apk` compilado via Colab CLI (`21,541,549` B / `20.54 MB`, `versionCode 350`, `libcalc_core.so` `704,768` B, `baseline.prof` `6,380` B, `baseline.profm` `603` B, SHA-256 `eff0f01050eb59358a4794eb5ffc21dc7fee23aaa1ea5177d6e17621e5bae945`, zero permissões `INTERNET`/`WebView`). Instalado e verificado visualmente no `SM-A556E` (Android 17, `PID=15658`) com zero erros do app no `logcat`.

## v2.4.1-compose-m3e (Fork Experimental)
Correção visual na barra segmentada do teclado e inclusão da tecla de fração no teclado de Ferramentas e Gráficos:
- **Encaixe concêntrico das abas do teclado (`MathKeypad.kt`, `MathKeypadTest.kt`, `#ee10e85`)**: recuo de `3.dp` nas bordas externas e `1.dp` interno (`2.dp` entre abas) com raio concêntrico de `15.dp` dentro da cápsula `18.dp` em `SegmentedLayerTabs`, mantendo a área clicável de `48.dp`, `selectable(role = Role.Tab)` e `testTag` preservados (`Álgebra`/`Trig`/`Cálculo` e `Funções`/`Trig & Const`).
- **Tecla de fração `a/b` em Ferramentas e Gráficos (`MathKeypad.kt`, `MathKeypadTest.kt`, `#d3cd5ee`)**: adição de `a/b` (`MathKeyToken.Fraction`, `\frac{a}{b}`) à aba `Funções`, mantendo `(` com `)` como variante de toque longo além da tecla inteligente `()` abaixo.
- **Testes e validação**: atualização de `BuildConfig.VERSION_NAME` em `AppStringsAndKeypadTokensTest.kt` (`a25ff44`), CI `52026579760` (`d3cd5ee`) verde em `6/6` jobs. APK `calculus-m3e-v2.4.1-arm64.apk` compilado via Colab CLI (`21,526,181` B / `20.53 MB`, `versionCode 341`, `libcalc_core.so` `704,768` B, `baseline.prof` `6,053` B, `baseline.profm` `615` B, SHA-256 `689875374cb77b96feb536f67b08ef36e8b1d4fcc7edc33c08012d50ad679629`, zero permissões `INTERNET`/`WebView`). Instalado e verificado visualmente no `SM-A556E` (Android 17, `PID=5847`) com zero erros do app no `logcat`.

## v2.4.0-compose-m3e (Fork Experimental)
Consolidação dos PRs `#56`–`#87` (32 merges desde a `v2.3.0-compose-m3e`), com foco em desempenho de inicialização, transporte binário Rust/JNI, layout adaptativo, acessibilidade e modo Prática:
- **Modo Prática e Pedagogia (`#84`, `#63`, `#75`, `#80`)**: erros de *parse* estruturados, dicas no estilo Feynman, revelação de resposta e envio direto para o passo a passo no modo Prática; preservação de campos bilíngues em seções, rolagem em cartões de resumo, respeito a `bodyLarge` em `MixedLatexText`, compartilhamento do contexto SymPy entre `finalize` e passes de passos, e carregamento preguiçoso (`lazy`) de `pedagogy.py`.
- **Inicialização, Estado e Arquitetura (`#79`, `#82`, `#81`, `#78`, `#86`, `#66`)**: escopo `lazy` de `GraphViewModel` e `ToolsViewModel` por destino, layout adaptativo derivado de `LocalConfiguration` com corpo da gaveta diferido, separação de estado de renderização/parâmetros em `GraphUiState`, unificação de busca/gate de *handoff*/tema, helpers compartilhados de sintaxe de expressão e consolidação de helpers LaTeX em `ExprBuffer` com testes de catálogo.
- **Gráficos e Motor Rust/JNI (`#77`, `#73`, `#69`, `#58`, `#74`, `#68`)**: transporte binário empacotado em `ByteArray` via JNI para frames 2D/3D/controle, contrato unificado de invalidação de *trace* e curva ativa, projeção 3D Z-up com legenda Z e resumos TalkBack, cache de expressões 3D/controle com Phase LOD e reuso de `Canvas`, validação estrita de coeficientes de Bode, pílulas de limite `48dp`, layout adaptativo de dois painéis no gráfico, *pad* inline de limites de parâmetro e pausa durante *scrub*.
- **Calculadora, Teclado, Ferramentas e Exportação (`#76`, `#71`, `#70`, `#61`, `#62`, `#60`, `#59`, `#67`)**: guarda de resolução, token atômico de potência e *viewport* ciente do cursor; controles LaTeX acessíveis, estado de erro em matrizes e barra adaptativa do teclado; layout adaptativo de dois painéis na calculadora, gaveta rolável e barra superior compacta; teclas `ALGEBRA` nativas e *prewarm* de LaTeX ocioso; grade do Hub de Ferramentas migrada para `LazyVerticalGrid` com `BoxWithConstraints`; largura limitada no histórico; alinhamento do PDF em `SolutionExporter` com `StepsBottomSheet`; e *trie* / *fast paths* ASCII no `Translator`.
- **Concorrência, Estabilidade e CI (`#87`, `#85`, `#64`, `#65`, `#72`, `#83`, `#57`, `#56`, `03f6f73`)**: cancelamento por token e *pools* limitados de *workers* Python, *runner* unificado com `FORCEVAR`/`_LASTH` em *thread-local storage*, alinhamento de precisão em `_branch_real`/`_fam_ok` com `ode_famok_unit` na CI, *tags* estáveis de teste Compose e guarda de *drift* de Baseline Profile, manifestos SymPy unificados em `tests/run_ci_suites.py`, auditoria PEP 701 via `tokenize` para Python 3.10 e ações de workflow atualizadas para Node 24 com permissões `read`.
- **Testes e validação**: CI `52013826447` (`03f6f73`) verde em `6/6` jobs (`68/68` testes Rust, `23/23` suítes Python 3.10 fast-tier, testes JVM Kotlin + Lint + Baseline Profile, auditoria offline e APK release). APK `calculus-m3e-v2.4.0-arm64.apk` compilado via Colab CLI com `20.53 MB` (`21,527,161` B), `versionCode 340`, `libcalc_core.so` (`704,768` B), `baseline.prof` (`6,419` B), `baseline.profm` (`611` B), SHA-256 `cd3f3542218f1a519e5ed2a880c031dc4541103fa93f865b24fe3d02b1226509` e zero permissões `INTERNET`/`WebView` via `aapt2`. Validado em dispositivo físico (`SM-A556E`, Android 17, `arm64-v8a`): zero erros do app no `logcat` sob R8 e *cold start* médio de `563 ms` (`713 ms`, `514 ms`, `463 ms` em `am start -W`).

## v2.3.0-compose-m3e (Fork Experimental)
Atualização de tipografia matemática integral, correção de estabilidade no Hub de Ferramentas, auditoria pedagógica e consolidação dos PRs `#1`–`#54`:
- **Notação LaTeX em toda a interface (`LatexView.kt`, `MathKeypad.kt`, `MathKeypadDock.kt`, `InlineNumericPad.kt`, `ToolsCatalog.kt`, `ToolsScreen.kt`, `CalculatorScreen.kt`, `GraphScreen.kt`, `SettingsScreen.kt`)**: botões simbólicos, dicas (*micro-hints*), popups de toque longo, chips e presets, rótulos de campos, células não numéricas de matriz, unidades, prefixos/pílulas de domínio do gráfico, histórico inline e prévia trigonométrica em Configurações passam a usar `JLaTeXMath-Android` (dígitos `0`–`9` e rótulos de controle permanecem em tipografia nativa `tnum`).
- **Correção de crash `SubcomposeLayout` (`LatexView.kt`)**: `MixedInlineParagraph` trocou `BoxWithConstraints` por `Box` + `Modifier.onSizeChanged`, corrigindo o `IllegalStateException` ao medir intrínsecos dentro de `Row(Modifier.height(IntrinsicSize.Max))` no Hub de Ferramentas.
- **Auditoria do Passo a Passo (`pedagogy.py`, `SolutionExportHelpers.kt`, `StepsBottomSheet.kt`)**: eliminação de apóstrofos escapados literais (`\'`) em strings *raw* de `RULE_PEDAGOGY` e construtores dinâmicos, marcação `$...$` em expressões soltas nas explicações didáticas e supressão de títulos ASCII redundantes acima de `problemLatex`.
- **Consolidação desde a `v2.1.0` (PRs `#1`–`#54`)**: módulo Baseline Profile (`assets/dexopt/baseline.prof`), trava de proporção `1:1` e *hit-testing* 2D, projeção implícita com refinamento Newton em Rust, parser `ExprBuffer` unificado, *handoffs* tipados Kotlin, `ViewModels` elevados, rasterização assíncrona no `LatexView`, otimizações no VM Rust/JNI, correção de 5 suítes noturnas do SymPy e endurecimento de CI/auditoria offline.
- **Testes e validação**: `225/225` testes unitários JVM Kotlin (incluindo `LatexViewTest`, `MathKeypadTest` e `SolutionExporterTest`), `pedagogy_suite.py` (`0` falhas), `why_suite.py` (`135` casos, `bad 0`), `steps_clarity_suite.py` (verde), `why_typeset_suite.py` (`74` textos, `0` falhas), APK release `arm64-v8a` com `20.44 MB`, zero permissões `INTERNET`/`WebView` via `aapt2` e verificação visual em dispositivo Android físico (`cold start` `1385 ms`).

## v2.1.0-compose-m3e (Fork Experimental)
Evolução focada em didática passo a passo, ergonomia do teclado, organização de ferramentas e redução de tamanho do APK:
- **Motor Pedagógico Feynman (`app/src/main/python/pedagogy.py`)**: integrado ao `finalize(...)` do `api.py`, gera `problemLatex`, `verificationLatex`, `formulaLatex`, `substitutionLatex`, `stepLatex`, `laymanPt`/`En` e títulos semânticos de regra, eliminando ASCII cru (`(e^u)'`, `(exp(x))'`), rótulos vagos (`"Passo"`, `"✓"`) e vazamento de árabe em `pt-BR`/`en`.
- **Teclado M3E de 3 Abas sem Rolagem Horizontal (`MathKeypad.kt`)**: gaveta científica fixa `2×5` (`Álgebra | Trig | Cálculo`), botões de cursor `<` `>`, recolhimento rápido e popups de toque longo (`x`, `xʸ`, `√`, `d/dx`, `∫`).
- **Passo a Passo Duplo (`StepsBottomSheet.kt`)**: alternância entre modo `Didático` (padrão) e `Resumido`, renderização nativa via `JLaTeXMath-Android`, banner de verificação em LaTeX e exportação offline para PDF (`SolutionExporter.kt` + `FileProvider`).
- **Hub de Engenharia Categorizado (`ToolsScreen.kt`, `ToolsCatalog.kt`)**: busca instantânea e 4 categorias em grade de 2 colunas com 15 ferramentas verificadas (`80/80` payloads `ok=true`).
- **Gráficos Implícitos e Exportação PNG (`GraphScreen.kt`, `graph2d.rs`)**: suporte a `F(x,y) = 0` via Marching Squares em Rust com presets (`Círculo`, `Hipérbole`, `Lemniscata`), tabela de valores em `ModalBottomSheet` e exportação PNG.
- **Atalhos de 1 Toque e Otimização R8**: botões diretos para Gráficos e Ferramentas na barra superior da calculadora; ativação de `minifyEnabled true` + `shrinkResources true` + `proguard-rules.pro` reduzindo o APK ARM64 de `29.7 MB` para `17.77 MB` (`-40.2%`).
- **Compatibilidade Python 3.10**: validação estrita com `ast.parse(..., feature_version=(3, 10))` para o runtime Chaquopy.

## v2.0.0-compose-m3e (Fork Experimental)
Reescrita arquitetural completa sobre o fork limpo de `Abohamada24/calculus-app` (`v0.42.0-beta.1`):
- **Interface 100% Nativa**: abandono definitivo de `WebView`, `KaTeX` e `MathLive`; reconstrução completa em **Kotlin + Jetpack Compose Material 3 Expressive** (semente `#003320`, Light, Dark, True OLED e Dynamic Color).
- **Motor Numérico e Gráfico em Rust (`rust/calc-core` -> `libcalc_core.so`)**: avaliador escalar (`DEG`/`RAD`/`GRAD`, `!`, `%`, formatos normal/sci/eng), plotagem 2D adaptativa com descontinuidades, polar, paramétrica, 3D e Controle (Bode, Nyquist, Plano de Fase RK4) via JNI.
- **Entrada Tipada (`ExprBuffer` / `MathNode`)**: geração determinística de `toLatex()`, `toRustExpr()` e `toSympyCmd()`.
- **100% Offline**: remoção total de telemetria, atualizador remoto e permissão `android.permission.INTERNET`.

---

<!-- Histórico original do projeto base Abohamada24/calculus-app abaixo -->

## v0.42.0-beta.1
New feature (ranked list #1): numerical integration with steps.
- "integral 0 to 1 x^2 dx n=4" (also "from a to b of f(x) dx with n = 4", "trapezoid", "simpson", "numerical", and the Arabic form) now shows the whole exam answer: h, a table of values, the trapezoid sum with the numbers substituted, the Simpson sum with the numbers substituted, and the exact value with both errors when a closed form exists.
- Simpson needs an even number of subintervals: an odd n is stated and Simpson uses n+1, while the trapezoid keeps the n you asked for.
- Functions with no closed form (for example sqrt(tan(x^2))) now get a numeric answer with the same steps instead of a failure.
- n is clamped to 1..100; n = 0 or a missing n means 4.
- Definite integrals without an n behave exactly as before.
- Parser: the "from a to b of ..." form is now accepted with or without the leading "from".
Tests: campaign +14 cases (integral-numeric class), all green.

## v0.41.2-beta.1
Weekly failure review (Dec 3-9) from the opt-in error log. Fixed by class:
- New (tangent radicals, general class): integral of sqrt(tan(x)), 1/sqrt(tan(x)), tan(x)^(1/3), sqrt(tan(2x)), sqrt(cot(x)) and sqrt(tan(x))/(1+tan(x)) all failed with "could not solve it". They now solve by substituting t = tan(a·x+b) and then v = t^(1/q), which turns them into a rational integral in v; every answer is checked by differentiating it back. Ones with no elementary form (sqrt(tan(x^2))) are refused with an explicit "no antiderivative" verdict instead of a generic failure.
- New (Beta function): beta(p,q) and Beta(p,q) now work next to Gamma. beta(2,3)=1/12, beta(1/2,1/3)=sqrt(pi)·gamma(1/3)/gamma(5/6) ≈ 4.2065463, and beta(p,q) symbolically gives the Gamma form. It no longer says "beta is not a known function".
- Fix (repeated identical failure): an input that fails no longer re-runs the whole attempt. The failure is remembered for 10 minutes for that input, so pressing = again returns the same message immediately instead of spending the solve budget again.
- Fix (empty output box): a smart input can no longer end with an empty result box; unsupported or invalid input always gets a short message.
- Fix (integral time budget): the indefinite-integral stages now share one 18 s budget instead of 6 + 8 + 12 s each, so a hard integral returns the timeout message inside the cap.
- Tests: campaign +15 cases (6 tangent-radical cases with derivative checks, 7 Beta cases, 1 honest-refusal case, 1 rational-function case from the sheet) and a new tests/failcache_suite.py (8 checks). One stale rep_suite expectation was updated: it asserted that sqrt(tan(x)) must fail; it now asserts that it solves and that sqrt(tan(x^2)) refuses, so it is stricter, not looser.

## v0.41.1
Official release. Replaces v0.41.0 as the latest version. Same code as v0.41.1-beta.1, shipped under the clean version number.
Bug-hunt round after v0.41.0. Probed random derivatives (60), definite integrals (50), indefinite integrals (44), limits (60), equations (37) and natural phrasings against sympy/mpmath. Derivatives and limits had no wrong answers. Fixed these classes:
- Fix (divergent definite integrals, general class): when the antiderivative is not elementary and the integrand blows up at a limit (1/ln(x) from 1 to 2, 1/(1-x) from 0 to 1, abs(x)/ln(x) + x^6 from 1 to 2), the app showed an unevaluated Integral, a bogus number like 256, or "0.e+2". It now says the integral diverges, after a numeric check that the area grows without bound at that endpoint. 1/sqrt(x) and ln(x) from 0 to 1 still converge (2 and -1).
- Fix (equations with no real solution, general class): abs(x)=-1, sqrt(x)=-1, 2^x=0, e^(-x)=0, 1/x=0 and abs(x-1)+abs(x+1)=1 said "calculation failed" or listed fake roots like x = -70.18 (2^x=0). They now say there is no solution, checked with solveset over the reals.
- Fix (indefinite integral with |x| or sign, general class): integral of abs(x), abs(x-1), x*abs(x), abs(x^2-1), sign(x), abs(x)*exp(x) all failed. They now answer with a piecewise antiderivative checked by differentiating at 10 points on both sides (abs(sin(x)) is refused because the piecewise form would be wrong after 2pi).
- Fix (derivative of ln|x|): d/dx ln(abs(x)) showed Piecewise((0, Eq(x, 0)), (1/x, True)); it now shows 1/x.
- Fix (natural phrasing, general class): "derivative of x^x at x=2" read "at" as the letters a and t and answered garbage. "derivative of F at x=a", "d/dx F at a", "slope of F at x=a" now give the derivative value (and say when it is not defined there, like sqrt(x) at 0). Also "maclaurin cos(x) order 4", "taylor sin(x) order 5", "taylor of F at a order n".
- i18n: 7 new step phrases translated in all 7 languages; i18n_suite now checks them.
- Tests: campaign +33 cases (integral-definite +5, equation +8, diffnat 9, integral-abs 7, natlang +4). No existing expectation loosened.

## v0.41.0
- New (Chinese, issue #1): the app now has a Simplified Chinese (中文) language, chosen in Settings > Language. All 1565 UI and step phrases, all 63 rule titles and all 37 "why" explanations are translated. Chinese joins translated pieces without spaces and uses Chinese punctuation, while untranslated pieces keep their spacing so nothing runs together. The translations are AI-made and not reviewed by a native speaker, so corrections are welcome.
- Fix (Chinese step wording): a few phrases that were fragments in the source (limit points, "term N", "value at x = a", the substitution sentence) were reworded so the finished sentence reads naturally.
- Tests: new tests/i18n_suite.py (every language has the same keys as English, math in $..$ is identical, rules/why complete, Chinese is real Chinese, picker lists zh, no Arabic leaks, Chinese spacing). steps_clarity_suite now checks zh too. No existing expectation loosened.
- This is the first stable release since v0.40.0 and includes all of beta.1 to beta.5.

## v0.40.1-beta.5
- Fix (words between numbers, general class): "10 choose 3" and "5 factorial" now work (also inside bigger expressions like "(3 factorial) + 1" and "5 factorial + 2"). It is one rewrite of "<number> choose <number>" and "<number> factorial" before parsing, so "x factorial" and words inside other words are untouched. The big-factorial cap still applies.
- Fix (natural phrasing, general class): "sum 1/n^2 from 1 to oo", "sum n^2 from n=1 to 5", "prod k from 1 to 5", "taylor e^x at 0 order 5" (also "degree"/"terms", and without an order it uses 5 like the Taylor button) and "integral from 0 to pi sin(x)^2 dx" (bounds before the integrand) are rewritten to the forms the app already solves. Before, the first two said "unknown word: from", and "taylor e^x at 0" silently answered 0 because "at" was read as a*t.
- Fix (series with a parameter): sum(x^n, n, 0, oo) said "no elementary antiderivative" (wrong message for a sum). It now answers 1/(1-x) with the condition |x| < 1. A sum with no closed form now says so for sums instead of the integral message.
- Tests: campaign natlang 0 -> 8 new cases, comb +3, factorial +3, series +2. No existing expectation loosened. Full battery green (campaign 292/292, ui 72/72, input_ode 124/124, scan 32/0, gen 61/0, equiv 192/0, words 352/0, upd 34/0, fuzz 43/0, paste/valid/rep/dxocr_sync green).

## v0.40.1-beta.4
- Fix (limits that oscillate, general class): limit sin(1/x) as x->0, limit cos(x) as x->oo and limit sin(x) as x->oo showed the raw text AccumBounds(-1, 1). They now say the limit does not exist because the function keeps oscillating between -1 and 1.
- Fix (nCr / nPr, general class): nCr(10,3) and nPr(5,2) were rejected as unknown functions, and C(5,2)+1, 2*P(5,2), nCr(5,2)+1 failed inside bigger expressions. nCr, nPr, C and P with two arguments now work alone and inside expressions (C(5,2)+1 = 11, 2*P(5,2) = 40). The big-number guards still apply.
- Tests: campaign limit 9 -> 12, new category comb (7 cases). No existing expectation loosened.

## v0.40.1-beta.3
- Fix (big factorials, general class): 2000! and larger showed a blank "تعذّر الحساب" because Python caps int-to-text at 4300 digits (2000! has 5736). The cap is raised to 30000 digits, so 2000! and 3000! now print in full (about 2s and 5s here). Beyond 3300! (9000 digits, slow on a phone) the typed forms n!, factorial(n), fact(n), gamma(n) say "الرقم كبير جداً للمضروب" in a few ms instead of spinning for 15-25s and timing out (5000! took 15s here and would time out on the phone).
- Live typing latency probed (progressive prefixes of 9 numeric inputs, preview path, Ans-heavy live): worst 331ms (1000^1000), no change needed.
- Tests: campaign hang-guards 13 -> 17, factorial 6 -> 8. No existing expectation loosened.

## v0.40.1-beta.2
- Fix (Ans, general class): after a matrix result, Ans*2 silently answered 2*A*n*s (wrong, shown as ok) and Ans + MAT[[..]] said "Ans مش مفهومة", because matrix results were never stored in Ans. Matrix results are now kept in Ans: Ans*2, Ans+MAT[[..]], Ans^2, Ans^-1, det(Ans), inv Ans all work.
- Fix (Ans with nothing stored): Ans in a fresh session turned into the letters A, n, s. It now says "مفيش Ans لسه، احسب حاجة الأول".
- Fix (Ans after a repeated input): re-running an input that was already in the result cache did not update Ans (Ans kept the previous answer). Cache hits now update Ans exactly like fresh runs.
- Tests: campaign adds category ans (11 cases). No existing expectation loosened.

## v0.40.1-beta.1
- Weekly feedback round (Dec 2-3 tester sends), fixed as general classes:
- Fix (matrix eval, general class): typing or pasting MAT[[..]] in the main input said "MAT مش مفهومة" - the smart route re-prefixed MAT onto text that already had it (MATMAT[[..]]). Bare MAT[[1,2],[3,4]] now evaluates to the matrix, MAT+MAT / MAT*MAT / 2*MAT compute, MATRIX|[[..]] works, and the matrix screen defaults to eval when no operation is picked instead of "عملية غير معروفة".
- Fix (Gamma): Gamma(5) and Gamma(n) were rejected as "مش دالة معروفة" even though the parser already mapped them to the gamma function - the raw-text word check ran before the mapping. Gamma(5) = 24, Gamma(1/2) = sqrt(pi), Gamma(n) stays symbolic.
- Fix (Laplace, general class): laplace tan(t) and t*tan(t) hung until the timeout and showed nothing. Two root causes: sympy's transform call had no time cap inside the Laplace path (now capped with budget inheritance like the rest of the engine), and the f=g/t helper recursed forever multiplying by t (now guarded: only when t is truly in the denominator, depth-capped). Functions with no Laplace transform now get a clear "مفيش تحويل لابلاس للدالة دي" with the reason (divergent integral, e.g. tan's poles at pi/2 + k*pi) in under a second, instead of a blank box.
- Fix (typed integrals): "the integral of x^2 from 0 to 1" died on the word "the" (leading "the" is now stripped before keyword detection), and "integral of x^2 from x=0 to x=1" failed computing because bounds kept their "x=" prefix (bounds now accept variable assignments).
- Fix (piecewise, general class): \begin{cases} input showed "□ خانة فاضية". LaTeX cases blocks now parse into Piecewise: f(x) = \begin{cases} x^2 & x>0 \\ -x & x<=0 \end{cases} defines f and f(2) = 4; a row without a condition (or "otherwise") is the default branch.
- Fix (integral of a saved function call): integral L(t^2) dt said "Could not solve" - a defined function whose body is a definite integral substitutes into an unevaluated Integral inside the integrand, which the engine could not handle. Inner definite integrals from user calls are now evaluated first (same path as the overview, with the positive-parameter assumption), so integral L(t^2) dt = 2t/s^3 + C and integral x*L(1) dx = x^2/(2s) + C.
- Fix (AI path, network/503): the online AI helper now retries twice with backoff (1.2s, 3.5s) on network errors and 5xx before giving up, and on final failure tries the same problem on the local offline engine (e.g. matrix inverse) and shows that answer with a note instead of only an error.
- Tests: campaign grows with matrix 1 -> 6, laplace 4 -> 6, new gamma 3/3, new piecewise 2/2, integral-definite 16 -> 18, call-def 37 -> 39. No existing expectation loosened.

## v0.40.0
- Stable release. Rolls up beta.1-beta.10: the Numeric math keypad on every screen outside the main calculator; user-defined functions done right (Greek names, save-without-evaluate, tap-to-call, calls evaluate with Arabic steps and stated convergence conditions, nested calls, persistence across restarts); parametric improper integrals with per-case conditions (Laplace/Gamma family, e.g. integral_0^inf t*e^(-s*t) dt = 1/s^2 with s > 0 stated); the integration variable always follows the d__ in the input; plot steps use the curve's own variable; reserved-name guard (C/c/P/p vs nCr/nPr); hang guards restored for huge trig powers; and two generations of orphaned-compute-thread fixes so a timed-out calculation can never slow the rest of the session. Every change above shipped with its own tests; full battery green on this build (campaign 27 categories, ui 72/72, reader and fuzz suites, upd 34/0).

## v0.40.0-beta.10
- Fix (orphan compute threads, root cause, general class): after a timed-out heavy calculation (e.g. pressing Calculate on integral sin(x)^50 dx), the whole app could stay ~2.5x slower for the rest of the session. Root cause: nested time caps were not budgeted - the engine's outer 12s cap wrapped an inner 14s one, so when the outer fired, the inner worker thread was orphaned and kept spinning on the GIL (one spinning Python thread halves every other thread's speed). Two fixes: (1) nested caps now inherit the parent's remaining budget, so an inner cap never outlives its outer; (2) the timeout kill is no longer fire-and-forget - it injects the deadline and waits (bounded, 3 x 0.3s) for the thread to actually die, re-injecting when a bare except inside sympy swallows the first injection. Verified: the poison reproduction now ends with zero leftover threads and full-speed follow-up computations; e^(s*t) on [0,inf) correctly says متباعد right after a killed sin(x)^50 run.
- Fix (latent crash path): a timed-out multi-integral could raise SystemExit out of the engine (the kill used SystemExit, which the caller's except Exception cannot catch). Kills now uniformly use the engine's _Deadline and surface as TimeoutError('slow'), which callers already handle.
- Tests: full battery re-run green, unchanged expectations - campaign all 27 categories (hang-guards 13/13, live 5/5, integral-indefinite 18/18, integral-param 10/10, integral-definite 16/16, limit 9/9, plot 11/11, call-def 37/37, transform-theorems 19/19, and the rest), ui 72/72, paste/valid/rep 0 fails, gen 61, equiv 192, scan 32, words 352, input_ode 124, dxocr sync, upd 34, fuzz 43 fast + big-noise. No app-visible behavior changed except the removal of the slowdown and the crash path.

## v0.40.0-beta.9
- Guard (reserved names, general class): defining a user function or routine named C, c, P or p silently collided with the nCr/nPr notation - C(3,4) kept computing the binomial coefficient (0) instead of calling the user function, with no hint anything was wrong. Defining one of these names now fails with a clear message: "⚠ الاسم C محجوز (nCr)" (and nPr for P/p). Lowercase included because the notation parser is case-insensitive (c(3,4) was also binomial). Prefixed names like P3 are unaffected, and nCr/nPr still work (C(10,3) = 120).
- Fix (orphaned compute threads, general class): when live typing timed out mid-computation, the killed worker thread could leave its own grandchild threads (the engine's internal per-stage caps) running as zombies - invisible to the app, still burning CPU and slowing every later calculation on the phone. The engine now keeps a registry of every compute thread it spawns (_CAPPED) with a _kill_compute() that injects the deadline exception into all of them; the app calls it (precompute_clean) on the first non-live keystroke path and from cancel_all, so a new calculation never competes with an orphaned one.
- Guard restored (hang guards): sin(x)^100000 and d/dx sin(x)^100000 are rejected again with the "الأس كبير جداً" message instead of being allowed through. A trig-specific exception (limit 1000000, added in v0.29) had silently disabled the power guard for trig bases since Nov 30; huge trig powers are exactly the family that hangs integration on the phone. The limit is 1000 for all bases again; nothing legitimate needs sin(x)^1000+.
- Tests: campaign call-def grows 31 -> 37 cases (4 reserved-name rejections, nCr intact after rejection, routine-name rejection); hang-guards back to 13/13 with the guard restored.
- Test harness disclosure (tests/campaign.py only, no app code): the runner no longer pre-runs self-driving live cases through the uncapped main-thread path (new SKIP: prefix) - the phone never runs live queries that way, and doing so left sticky interpreter state after a mid-computation kill that slowed later cases ~2.5x and made 'divergent stays divergent' fail (4.2s, "≈ Integral(...)" instead of "متباعد" at 2.0s). run() now calls api.precompute_clean() first (mimics the phone's next-keystroke kill) and the err_raw append was restored after a diagnostic edit had orphaned it. A CASE=name filter was added for single-case runs. Full battery re-run green: campaign all 27 categories, ui 72/72, paste/valid/rep 0 fails, gen 61, equiv 192, scan 32, words 352, input_ode 124, dxocr sync, upd 34, fuzz 43 fast + big-noise.

## v0.40.0-beta.8
- Fix (plot steps, general class): plotting an expression whose variable is not x - for example `plot t^2-3t`, or plotting a user-defined function defined in t like `G(t)=t^2-3t` - re-parsed the input for the roots/y-intercept steps WITHOUT the variable normalization the curve itself gets. The root check solved in the wrong variable (found nothing) and the intercept check substituted x=0 into a t-expression, got a non-finite answer, and printed a false step "الدالة غير معرّفة عند x = 0" for a perfectly fine parabola. Now the extras use the same single-symbol-to-x normalization as the curve: `plot t^2-3t` and `plot G(t)` show roots 0, 3 and f(0) = 0. A real gap still shows correctly: `plot 1/t` still says undefined at x = 0.
- Docs: ROADMAP.md was stale - it listed shipped features (sub-steps v0.20, number facts v0.24, Bode/Nyquist/phase portraits v0.25, user-defined functions v0.40) as future plans, and listed the derivative of sin(|x|) as a known gap even though it works (cos(|x|)·sign(x)). Updated to match reality.
- Tests: campaign plot grows 7 -> 11 cases (t-variable roots+intercept, x regression, real-gap pin, user-def t plot end to end). Engine change is 2 lines in plot extras; curve points untouched.

## v0.40.0-beta.7
- Ahmed's beta.6 finding (L(t + e^(2t) - 5) showed the substituted integral but never evaluated it): calls and typed integrals with linear combinations (sums, differences, constants) and exponentials e^(a*t) in the argument now evaluate, and the steps state the DERIVED convergence condition per case, not a blanket s>0. His example: L(t + e^(2t) - 5) = 1/s^2 + 1/(s-2) - 5/s with "s > 2" stated; L(e^(3t)) = 1/(s-3) with "s > 3"; L(t*e^(a*t)) = 1/(s-a)^2 with "s > a"; L(cos(2t)) = s/(s^2+4); L(5) = 5/s; L(t^3-2t+1) = 6/s^4 - 2/s^2 + 1/s.
- How (general class, engine _cond_ladder): on [0,inf) integrals with symbolic parameters, split the integrand into additive terms, fold each term's exponential factors into one decay-rate expression (like s-2 from e^((2-s)t)), integrate each term against a fresh positive symbol, then substitute back. A term whose condition would need a parameter to be negative (like e^(s*t), needing s<0) is rejected, so truly divergent cases still say متباعد. The whole ladder has a 9-second budget so pathological inputs cannot hang the phone.
- Clear failure instead of silence (Ahmed's ask): if a call's substituted integral cannot be evaluated, the app now says so plainly - "مقدرتش أحسب التكامل الناتج" with steps showing the substituted integral and the reason - instead of showing the raw integral with no explanation.
- Tests: campaign call-def grows 20 -> 31 cases (linear-combo value+condition, e^(3t) value+condition, symbolic t*e^(a*t) value+condition, cos(2t), constant, cubic, no blanket-s>0 phrasing, clear-failure pin; plus a typed-integral s>2 case in integral-param, now 10/10). Neighbors re-run: integral-definite 16/16, undefined 4/4, plot 7/7. UI suite 68 -> 72 checks with the end-to-end combo flow (type L(t+e^(2t)-5), get the value, condition in steps, no Integral dump). One disclosure: fuzz gate unchanged (43 fast + big-noise alone, both ALL GREEN; the big case always runs ~90s, which exceeded the 110s wall when combined - no regression).

## v0.40.0-beta.6
- Ahmed's beta.5 finding, fixed as a general class: calling a saved user function now substitutes the call argument correctly AND evaluates the result, for any function name, any number of arguments, and any argument expression. His example: with L(t) = integral_0^inf t*e^(-s*t) dt saved, L(t^2) = 2/s^3, L(t) = 1/s^2, L(1) = 1/s, L(sin(t)) = 1/(s^2+1) - each with the positive-parameter assumption stated in the steps, and no raw Piecewise/arg(s) dump anywhere. beta.5 returned the raw unevaluated integral (with the parameter not even substituted when the function's own variable was the integral's d__ variable).
- Substitution rule (general, no special-casing of any name): when the function's formal parameter is the bound variable of an integral/sum/limit in its body, the factors that contain ONLY the parameter are replaced wholesale by the call argument; kernel factors carrying other symbols (like e^(-s*t)) and the limits are untouched. Distinct-parameter and multi-argument bodies use plain substitution as before.
- Steps on user-function calls (Ahmed's ask): the result of calling a saved function now shows its steps in Arabic, starting with the substitution line (the call shown as the substituted integral), followed by the integration steps.
- Definitions now accept more body forms, all tested: diff(x^3,x) and "derivative of" (D(x) = diff(x^3,x) -> D(2) = 12), typed sums/products in the Sigma/Pi pipe and paren forms (S(n) = sum k from 1 to n -> S(10) = 55; factorial body), and limits in both "lim u->0" and limit(f,u,0) forms (sin(u)/u -> 1).
- Nested calls between user functions work (N(t) = L(t) + 1, then N(t^2) = 1 + 2/s^3), and definitions still persist across restarts.
- Tests: campaign gains a 20-case call-def category pinning arbitrary names (Latin and Greek), 1-3 arguments, integral/sum/limit/derivative bodies, nested calls, restart replay, shadow-restore, no-dump, and steps-showing-substitution (20/20). Neighboring categories re-run: integral-param 9/9, integral-definite 16/16, undefined 4/4, plot 7/7.
- Tests: the UI suite grows 61 -> 68 checks with the end-to-end flow pinned in the real page: seeded definitions L and lap survive a simulated restart, typing L(t^2) in the math box computes 2/s^3 with the substitution step shown, and no definition body is dumped into the input. One pre-existing row was re-pinned (never loosened): after the engine now evaluates these calls, the "replayed" check for Gamma(x) asserts the user-definition step marker (استدعاء) instead of the old raw-integral text - a stronger signal that the saved definition, not the built-in, answered. This build scores 68/68.

## v0.40.0-beta.5
- Ahmed's pick-to-call ask: in the definitions screen (دوالي), tapping a saved function now inserts ONLY its name with empty parentheses into the main input - Gamma( ) with the cursor blinking between them, in normal math mode with the Casio pad - so a value typed right away computes the call (Gamma(2) = 1). The whole stored definition is no longer dumped into the input on a pick. The ✎ button still loads the full text for editing and 🗑 still deletes.
- The dialog hint now says in words that tapping the name calls the function, answering "استدعي الدالة منين".
- Greek function names insert correctly in any spelling the definition was saved with (Gamma, Γ, Delta, Δ, ...), not as separated letters.
- Ahmed's integral finding (same example family): improper integrals with symbolic parameters now evaluate instead of coming back unevaluated or mislabeled - integral_0^inf e^(-s*t) dt = 1/s, integral_0^inf t*e^(-s*t) dt = 1/s^2, integral_0^inf e^(-t) t^(alpha-1) dt = Gamma(alpha). The engine retries with the parameters assumed positive (the convergence condition) and states that assumption in the steps. Truly divergent cases still say so (1/x on [0,1], e^(s*t) on [0,inf)).
- The integration variable always comes from the d__ in the input (dt, dx, du); every other letter is treated as a parameter, for single and improper integrals alike. This fixes beta.4's visible mix-up where the fallback answer integrated over x instead of t. Verdict on his question: the x-mix-up was triggered by beta.4's engine changes making an old hardcoded-x fallback reachable (0.39.0 kept t but answered 'divergent'); the failure to evaluate 1/s at all is a pre-existing gap that 0.39.0 also had - the correct value is new in this build.
- Tests: campaign gains 9 integral-param cases pinning the three mandated integrals over dt/dx/du, the no-mix-up rule, the stated assumption, divergent-stays-divergent, and numeric results unchanged (9/9). Neighboring categories re-run on the touched engine: integral-definite 16/16, undefined 4/4, plot 7/7.
- Tests: the suite grows 52 -> 61 checks with the mandated pick flow pinned end to end: open the definitions screen, tap the saved Gamma row, dialog closes, math mode stays, input shows exactly Gamma(□) with the placeholder selected (no "integral"/"=" dump), typing 2 gives Gamma(2), and solving returns 1. This build scores 61/61; beta.4's dialog had no tap-to-call action at all (only edit/dump and delete), so the new rows fail there at 'pick-row' (no .udtx element).

## v0.40.0-beta.4
- Fix Ahmed's two beta.3 findings on the same example (Γ(α) = ∫_0^∞ e^(-t) t^(α-1) dt): (1) ✓ tried to SOLVE the definition instead of only saving it, and it was never saved at all; (2) after saving there was no obvious way back to the definitions screen.
- Root cause 1: the input converter dropped everything before an ∫ sign, so "Γ(α) = ∫..." reached the engine as a bare integral and got evaluated. Now a definition left side (name(args) =) is preserved, Greek letters included, so it is detected and stored as a definition, never evaluated on save.
- Definitions accept Greek names and variables (Γ(α), Δ(u), ...), typed in the math box or pasted as unicode characters.
- A definition whose right side is an integral in words ("integral of ... from ... to ...") is stored as an unevaluated integral, so Γ(α) = ∫_0^∞ e^(-t) t^(α-1) dt defines fine; calling it with a number computes the value: Γ(2) = 1, Γ(5) = 24 (evaluated with a 6-second cap so hard integrals cannot hang; the numeric value is always computed).
- Root cause 2 (not saved at all): the live preview had already computed the definition, so ✓ took the cached result and skipped the save path. The cached path now saves too.
- Way back: after a definition saves, the definitions screen (دوالي) reopens showing the new entry, and it is still reachable any time from the keypad MENU. Definitions persist across restarts (stored list replayed into the engine on start) - tested by wiping the engine and replaying.
- A user definition named Γ/gamma now shadows the built-in gamma function only while it exists; deleting it restores the built-in (Γ(3) = 2).
- Tests: the UI runner (tools/uirun.py) now serves real engine answers (/run endpoint, like tests/ui/srv.py) so flows can be tested end to end. The suite grows 37 -> 52 checks with the mandated flow: type Γ(α) = ∫... in the editor, ✓ saves without evaluating (no ≈ anywhere), the definitions screen reopens with Γ listed and closes, Γ(2) computes 1 from the main input, and after a simulated restart (engine wiped, replay from storage) Γ(2) still computes 1. This build scores 52/52; 0.39.0 has no action bar and fails at 'bar-exists' (and the old engine answered the same definition with "Gamma مش دالة معروفة" or evaluated it).

## v0.40.0-beta.3
- Fix Ahmed's blocker on beta.2: on screens using the math keypad there was no way to save or to close the keypad. The old QWERTY pads had a ✓ (save/done) and ✕ (close); the math keypad has neither, so on the Functions screen a definition could be typed but not saved, and the keypad could not be dismissed.
- New: a small action bar above the math keypad whenever it is open: ✓ does the screen's own save/run action (define the function in Functions/text edit, run Plot on the Plot screen, accept the text in the scan edit box) and closes the keypad; ⌄ just closes the keypad. Tapping anywhere outside the keypad also closes it. The Android back button already closed it.
- Tests: the UI suite grows to 37 checks with real end-to-end flows: type a function definition and save it via ✓ (solve called once, keypad closes), run Plot via ✓ from the plot field, close via ⌄ without running, dismiss by tapping outside, accept scan text via ✓. The 0.39.0 build scores 14/37; this build scores 37/37.

## v0.40.0-beta.2
- Keypad, corrected per Ahmed: the Numeric math keypad (the one with the 123 / symbols / abc / greek tabs) is now the single keypad on every screen outside the main calculator: Functions definitions, Plot (function, from/to, shade, 3D range), text-edit mode, and the scan-text edit box. The main calculator's own keypad is unchanged in the normal input, differential equations and transforms. The two QWERTY pads are removed.
- Numeric fields on the Plot screen and the scan-text edit box are now math boxes, so the same keypad types into them; their stored text is unchanged (round-trip tested, including -3,3,-3,3 and routine definitions).
- Scan: the keypad opens above the scan window (not behind it), and the scan window shrinks above the keypad so the edit box stays visible, including when the keypad was already open on another screen.
- Cursor: the red blinking cursor stays visible in the math boxes on those screens (from beta.1).
- Free-text inputs that are not math (library search, units) now use the phone's system keyboard.
- Tests: the UI suite (tools/uirun.py + ui_suite, 28 checks) now covers keypad identity on every screen, tab rendering (all four tabs), z-order vs the scan window, text round-trips, and the main field staying on its own keypad. The 0.39.0 build scores 14/28 on it (keypad behind the scan window, no cursor, wrong keypad in text edit); this build scores 28/28. Supersedes beta.1, which had replaced the Numeric keypad with a QWERTY pad (wrong direction).

## v0.40.0-beta.1
- Keypad: every input on the other screens (Functions, Plot, Practice, Multi-integral, tools) now uses the same letters-and-symbols keypad as the main screen under RAD CPLX, instead of the separate math keyboard. It types into the math boxes (letters, digits, symbols, backspace, arrows, done).
- Cursor: the blinking text cursor is now visible in the math boxes on those screens (red, same as the main screen), and the selection colour matches.
- Scan: the keypad now opens above the scan window instead of behind it, and the scan window shrinks above the keypad so the text box you are editing stays visible.
- The main calculator keypad and its input are unchanged.
- Tests: new headless-Chrome UI runner (tools/uirun.py) and ui_suite (17 checks). The shipped 0.39.0 page scores 1/17 on it (no keypad on math boxes, keypad behind the scan window); this build scores 17/17.

## v0.39.0-dev
- Scan accuracy: the reader no longer mistakes a short run of letters that carries a power for an English word. Books often print a term like e-to-the-y next to its differential as one tight cluster; before, the reader judged the cluster a word and silently dropped the whole term, so half the equation vanished. Now any cluster that contains a superscript is kept as math, while real words (like the instruction word before a problem) are still filtered out.
- Tests: scan_supword_suite (16 KaTeX-rendered expressions at 2 sizes, floors 16/16 and 16/16; the old reader scored 15/16 at size 30 on the same set). Real-book crops on the same files: exact reads went from 55/61 to 56/61, similarity 98.1% to 98.5%; the older crop set is unchanged at 14/17, and its word-filter guard case (an instruction word followed by math) still reads correctly. Real-crop floors raised to the new measured values (56/98.4 and 14/98.3). Reader battery otherwise unchanged: scan, scan2d_class, fnpow_class (1624), dydx, expe, expfrac, fnpow, app, newkeys, numprefix, browser suites all green.

## v0.38.0-dev
- Scan accuracy: the reader now understands a power written as a small stacked fraction, the way books print a half or a third power on a bracket or a letter. Before, the little fraction bar was read as a minus sign and the exponent came out wrong; now the power reads as the fraction the book shows. Short expressions whose exponent fraction sat on its own line band are now read together with their base.
- Tests: scan_expfrac_suite (16 KaTeX-rendered expressions at 2 sizes, floors 16/16 and 12/16; the size-30 misses are small-digit glyph confusion in the tiny denominator, a separate class). Real-book crops on the same files: exact reads went from 54/61 to 55/61, similarity 97.5% to 98.1%; the older crop set is unchanged at 14/17. Real-crop floors raised to the new measured values (55 and 98.0). Reader battery otherwise unchanged: scan2d_class, fnpow_class (1624), fuzz, dydx, expe, fnpow, app, newkeys, numprefix, browser suites all green.

## v0.37.0-dev
- Clearer Arabic steps (his pick from the improvement list): multivariable-limit paths now show the actual point (along y = x + 1) instead of leftover letters (along y - b = (x - a)); the 2x2 determinant shows the rule in words and the substitution instead of bare fragments; transform steps use full labels; the two matrices in a two-matrix operation are named first and second instead of single letters.
- Translations for the new step strings added in all six languages (English default; es/fr/de/pt/tr AI-translated like the rest).
- Tests: steps_clarity_suite (pins the new wording: path labels carry the point, determinant rule + substitution + named result, no transform fragments, named operands, new i18n keys in every language). la_suite 40/0, limvar_suite 42, laplace_suite 122/0, laplace_class 184/0, trans_class 28/0, ode suites, valid/share/paste/gen/analyze all green.

## v0.36.0-dev
- Scan accuracy: the reader now understands powers written on a function name, the way books print them (a squared secant, a cubed cosine). Before, the power stayed glued to the name and the problem came out wrong; now the power is placed on the whole function, matching the book.
- Same class covered for hyperbolic and inverse names, which the reader previously cut in half when they carried a power.
- Tests: fnpow_class unit table (1624 generated cases over every function name, power, argument shape and follower, plus the guard cases that must stay untouched) and scan_fnpow_suite (16 KaTeX-rendered expressions at 2 sizes, floors 16/16 and 13/16). Real-book crops on the same files: exact reads went from 51/61 to 54/61 (the three trig-power crops), similarity 96.4% to 97.5%; the older crop set is unchanged at 14/17. Real-crop floors raised to the new measured values (54 and 97.5).

## v0.35.0-dev
- Feedback log: the app records every solve, scan and AI call on the device. From the Reports tile in the menu you can turn on sending (off by default): only failed operations and scans you corrected by hand are sent to the developer, with the problem text and the failure reason, plus plain counts. No photos, no account, no device id, no personal data. Sent entries are never re-sent, the log can be cleared from the same dialog, and no internet or any error stays silent.
- Reports tile shows the sending state and how many entries are waiting, with send-now, on/off and clear-log buttons. Sending is a single POST to a Google Form; nothing else leaves the device.
- Tests: fb_suite (buffer cap and truncation, opt-in gating, failures-only payload with counts, drop-on-success and keep-on-error, offline silence, payload size cap, no-cors POST to the form only, hook presence in engine/scan/AI paths, no image data in the log).

## v0.34.0-dev
- Update check: on app start the app asks GitHub whether a newer release exists (one plain request to the public releases API, no account and no user data). If there is one, a dialog shows what is new with a direct APK download button and a link to the Releases page. No internet or any error: it stays silent and offline use is unaffected. A version you dismiss is not shown again; the check can be switched off from the Update tile in the menu, which also has a check-now button.
- Tests: upd_suite (mock releases responses: newer, same, older, malformed, no internet; dismiss and off-switch behavior; version compare; APK asset pick).

## v0.33.0-dev
- AI everywhere it was asked for: the calculator has an AI solve button and an AI transforms button next to the camera (transforms state the variable change, e.g. t becomes s); when the app cannot solve, the result card offers trying AI with the same problem; the scan panel has an AI button next to the offline scan (your choice: offline reader stays the default); plot, multiple-integral and matrix screens each have an AI button. All of these use the same opt-in AI mode and your own key; offline mode is unchanged.
- AI panel: a test-key button (sends a tiny request and reports), a get-key button that opens the provider's key page in the browser, and the provider's model list shown as tappable chips.
- Tests: ai_suite extended (provider key-page URLs, transform prompt with variable mapping, public ask API routing, test-key flow, panel buttons, scan/failure hooks, openUrl bridge).

## v0.32.0-dev
- AI mode (opt-in): a new AI tile in the menu sends the current problem to an AI provider and shows a step-by-step answer in the same math display. Offline mode is unchanged and stays the default; AI mode only runs when opened.
- AI providers: Gemini is the default (free key from Google AI Studio, no billing); OpenRouter free models, DeepSeek, OpenAI and Claude are also listed. Each person enters their own key in the AI panel; the key is stored only on the device, never in the app or the repo. The panel explains where to get a free key.
- AI photo scan: the AI panel can pick a gallery photo and have the AI read the problem from it.
- The app now asks for the INTERNET permission, used only by AI mode. Still no camera permission.
- Tests: ai_suite (request shapes for all five providers, answer parsing, key storage, no-key-in-code check, 52 cases).

## v0.31.6-dev
- Limits: the variable letter now drives the limit. lim h->0 (2(x+h)^2-(2x^2))/h used to answer 2h (it computed x->0); now 4x. Fixes every difference quotient and standard limit written in h, t, n, u, ... including one-sided, with the steps and the live preview showing the right variable.
- Solver: separable ODEs whose isolation of y gives several short real branches show the branches explicitly again (y=(1±sqrt(..))/2), while never-real or long branch sets still get the verified implicit relation (repairs a 0.31.5 regression caught by diffform_suite).
- Tests: limvar_suite (non-x limit variables, 42 cases).

## v0.31.5-dev
- Solver: when isolating y from a separable ODE is slow or branchy (cubic in y, trig log forms), show the verified implicit relation quickly instead of a long explicit formula (y'=(x^2+1)/(y^2+1): 16 s -> 0.3 s), with constant solutions included and the green check.
- Solver: separable fast path retries separation after factoring (fixes no-check-mark case y'=-((e^y+1)^2e^-y)/((e^x+1)^3e^-x), 7.7 s no mark -> 3.8 s with mark).
- Solver: family sampling status tries interior constants (a family real only for C in a narrow window, e.g. (-1,0), keeps its green mark).
- Solver: textbook constant naming exp(C1)*A -> C1*A on the fast path; capped the isolate-y solve in the separable steps.

# Changelog

All notable changes, newest first. Each version has its own [GitHub release](https://github.com/Abohamada24/calculus-app/releases) with the APK and source zip. Starts at v0.8.

## v0.31.4-dev
- Scan: a problem number in front of the equation (13. / (13) / 5) / A. / Q7.) and a stray leading comma are dropped by the reader (reader 0.0.4).
- Solver: separable equations where both factors depend on a variable, e.g. (e^y+1)^2 e^-y dx + (e^x+1)^3 e^-x dy = 0, take a direct path: about 3 s instead of 7 s here, so they finish inside the phone's time limit.
- Tests: numprefix_suite, ode_sepfast_suite.

## v0.31.3-dev
- Scan: the reader now reads the percent sign, the semicolon and the infinity sign (the keypad had them, the reader did not). Reader 0.0.3; existing prototypes unchanged, floors on all reader suites unchanged.
- Tests: newkeys_suite (held-out fonts, tuned set), inventory_drift (every keypad character is readable or listed), fuzz_suite (blank/noise/huge/corrupt images, no exceptions).

## v0.31.2-dev
- Input: pasting or scanning an ODE written with dy/dx in brackets, e.g. x((dy)/(dx))=4y, now shows y' in the input (the d's were being cancelled, giving y=4y). Primes (y'', y''') no longer get rejected by the preview.
- Input: ((dy)/(dx))^2 keeps its square on the whole derivative (it was solved as a first-order linear equation, a wrong answer). y'(x) is read as y'. y'(x+1) is read as a product.
- Tests: input_ode_suite (124 generated forms, same preview and same answer as the y' form), tests/ui/paste_ode_input.js and paste_ode_solve.js.

## v0.31.1-dev
- Fix: the reader threw in the phone WebView (a leftover debug hook used a node-only global), so scans came back empty. New test runs the shipped reader with no node globals.

## v0.31-dev

### Reader accuracy, dx/dy brackets, reader now built from dxocr

- **Reader**: fixes for punctuation, words next to primes (Solve y'''), primed letters, e to a fraction or root, minus before a fraction exponent, dy/dx = fraction rows, and a minus after a raised term (x^2-y). Same files, before to after: real crops 46 to 51 of 61 and 3 to 14 of 17, dy/dx set 0 to 32 of 32, e-exponent set 8 to 15 of 16 (44 px). These are development sets, not unseen photos.
- **dx/dy**: a bracket that wraps a numerator together with its dx ahead of /dy is read correctly, and an initial condition written for the other letter is mapped.
- **Reader library**: the four reader files are now produced from the separate dxocr folder by a sync step, and a test fails if they differ.

## v0.29

### Derivative notation, bracketed integrands, steps that fit, scan zoom

- **dx/dt notation**: ((dx)/(dt)), (dx/dt), d/dt(x) and the partial-derivative symbol are all read as the derivative, however they are typed. Linear systems like (dx/dt)=2x-y, (dy/dt)=x solve at once. Class test: 208 notation variants of 5 systems and 3 single equations, all equal to the canonical answer.
- **Bracketed integrands**: "integral of (...)" with the integrand in brackets was rejected ("of is not a known function"). That broke 1/(1+tan^6000 x) from 0 to pi/2 typed on the keypad. Fixed. The value pi/4 is returned for every n tested (1 to 9999, 77 cases). tan^6 x and tan^(6)x without brackets after tan now parse. An indefinite integral with a huge power now answers at once that it has no simple form, instead of waiting 12 seconds.
- **Steps fit the screen**: math lines shrink to the width of the phone, text wraps, and the app no longer follows the phone's font-size setting for its layout.
- **Scan crop**: pinch with two fingers to zoom, drag with two fingers to move, plus and minus buttons. The selection box stays in image coordinates.

## v0.28

### Real steps, trick integrals, trig panel, safer scan

- **Step-by-step**: every indefinite integral now ends with a check by differentiating. Cyclic parts (e^x sin x), roots of quadratics, trig and hyperbolic rules show real lines instead of "restate, then answer". New "show how" button on a step opens small typeset sub-steps: u, du, v for parts; du for substitution; F(b) and F(a) for limits; the derivative check.
- **Trick integrals** with Arabic steps: 1/(1+tan^n x) on 0..pi/2 (also n = 6000, no overflow), 1/(1+tan x), King property (a+b-x), odd and even functions, x*h(x) reflection, (a sin + b cos)/(c sin + d cos), ln(sin x) and ln(cos x) on 0..pi/2, absolute values split at sign changes. 1/(1+tan x) gives x/2 + (1/2)ln|sin x + cos x| + C.
- **Keypad**: the TeX key is now "fn" (TeX copy moved to its shift). It opens a panel with sin, cos, tan, cot, sec, csc, their inverses, sinh, cosh, tanh, coth, sech, csch, inverse hyperbolics, ln, log, exp, abs, floor, sqrt. One extra tap each. The engine accepts all of them.
- **Input fixes**: the "/" key inside an integral, root, power or function now builds a real fraction. The integral key puts the cursor in the integrand (it used to land in the lower limit, which caused the stray "1" and empty limit boxes).
- **Scan**: explicit "Start scan" button, no auto-scan, work is chunked and a new drag cancels the old scan. Each scan also tries a second binarization threshold and keeps the better read. Computer Modern at small size: LM Roman 8/30 to 17/30, LM Roman 12 9 to 21, LM math italic 9 to 18 exact. Other fonts same or better. Layout corpus 841/849 (was 842).
- **Not solved / not verified**: the real phone photo still reads at about 71-74% (glyphs fused into one blob). Scan speed was measured in headless Chrome only (about 150 ms, max UI gap 16 ms), not on a phone. Integrals with no closed form still give a numeric value or a message. frac_suite: x sin x/(1+x^2) is non-elementary and fails to solve (same as v0.27).
- Offline as always: no INTERNET or CAMERA permission.

## v0.27

### Scan: stacked fractions, roots and exponents (2D layout)
- The scanner now reads two-dimensional printed math, not only single lines: stacked and nested fractions, square roots and n-th roots with an index, superscripts and exponents, function names (sin, cos, ln, arcsin, ...). Insert lands in the input as typeset math, e.g. a photo of a stacked fraction becomes ((15-2)/(7))/(x^(n+1)).
- Measured on 842 generated prints across 6 layout classes at 4 sizes: 842/842 exact. A clean re-render of a large stacked-fraction derivative problem: exact. A real phone photo of the same problem: about 72-74% of characters correct (touching bold glyphs in photos are still hard; not claimed solved).
- New fonts: the prototype bank now covers 18 math/italic faces plus bold families. Held-out rendered fonts: sans clean 100%, serif 98.9, monospace 100, math-italic 98.3; photographed renders 89-98 depending on face. Script/handwriting-style faces are not supported (under 15%).
- Crop before reading: drag on the image to read only that region, "Full image" resets. Multi-row images are split into bands with a per-band selector. The panel shows a typeset preview of the corrected text before insertion.
- Fixed: the scan label no longer leaks raw placeholder text; fused glyphs on fraction bars and fragmented italic digits (a small-size italic 5 splits in two) are recovered; wide radicals are no longer rejected.
- Tests: tests/scan2d_class.js (842 cases), tools/eval2d.js, tools/gen_layout.py, tools/gen_scanwords.py (function-name prototypes), tests/ui/gscan2d.js. All engine suites unchanged and green (ctrl 376, numfacts 1404, step 1023, laplace 122, trans 28, others).

## v0.26

### New: scan an expression from an image (printed text)
- New camera button in the input row. Pick a photo or screenshot, or take one. Recognition runs fully offline in plain JavaScript (about 285 KB bank of glyph prototypes built from open fonts). No new permissions, no network.
- The panel shows the image, the raw recognized text, and an editable corrected text. Insert puts it into the input as typeset math.
- Linear single-line printed expressions only (no stacked fractions or exponents yet). Measured on held-out rendered fonts: clean 99/100, small 98, noisy 94, rotated 98, large 99. Not measured on real photos yet.

### New: long-press selection
- Long-press any element in the input to select it. Drag to extend. A bar offers copy, copy LaTeX, cut, paste and select all.

### Paste
- Pasting plain text such as `x^2+3x` is converted to typeset math before insertion (8 cases tested).

## v0.25

### New: Bode, Nyquist and phase portraits
- `bode 10/(s*(s+1)*(s+10))` (also `بود ...`): two stacked plots, magnitude in dB and phase in degrees against log10 of the frequency. Shows poles, zeros, phase margin, gain margin and stability.
- `nyquist 1/(s+1)^2` (also `نايكويست ...`): Nyquist curve for ω > 0 (solid) and ω < 0 (dashed) with the -1 point marked, equal axis scale, closed-loop poles and closed-loop stability.
- `phase portrait x'=y; y'=-x` (also `phase x'=...; y'=...` and `مستوى الطور`): trajectories with direction arrows, equilibrium points and their type (saddle, centre, stable or unstable node or spiral). Equal axis scale.
- Transfer functions may be written as `H(s)=...`; the denominator degree must be at least the numerator degree (up to 10). Repeated roots work.
- Plots with equal axis scale now keep circles round. New strings in all 6 languages, short Arabic error labels.
- Tests: tests/ctrl_suite.py (376 generated cases: stability, magnitude/phase against direct evaluation, Nyquist mirror symmetry, closed-loop stability, textbook margins, linear phase portraits classified against eigenvalues with tangent checks, nonlinear equilibria, hard cases, error labels), tests/ui/gcs.js (UI plus 27 strings x 6 languages). Existing engine answers unchanged.

## v0.24

### New: number facts
- Type `factor 360`, `prime factors of 360`, `حلل 360`, `is 97 prime`, `97 prime?`, `divisors of 12` or `قواسم 12` (numbers up to 10^15). Result is the factorization (for example 2³·3²·5), primality verdict, or the divisor list.
- A lone integer (2 to 15 digits) now also shows prime factors or "prime", the number of divisors and the sum of divisors.
- Steps are short and typeset (`360 ÷ 2 = 180` ...). New strings are in all 6 languages.
- Tests: tests/numfacts_suite.py (1404 parse/result cases plus 1023 step-arithmetic checks), tests/ui/gnf.js (UI plus 17 strings x 6 languages). Engine answers for existing operations unchanged.

## v0.23

### Fix: keypad input corruption (two classes)
- Typing `)`, `+`, `×` or `=` while the cursor sits in an empty box (for example after pressing `√` with nothing typed) no longer puts the symbol inside the box. It now leaves the box first. Before: `(63√)×2` became `(63√{)×2}`.
- The fixed-power keys (`x²`, `x³`, `x⁻¹`) now leave the exponent after inserting it, so the next digit is no longer swallowed into the power. Before: `x²` then `9` gave `x^29`; now `x²·9`.
- Tests: tests/ui/gexit.js, 105 generated key sequences (30 power-key cases x3 bases, 12 empty-box cases, 3 plain-typing controls and more). Engine unchanged.

## v0.22

### README
- The green download button now opens the latest Releases page (not a direct APK download). The install guide says to tap `calculus-arm64.apk` under Assets.
- App unchanged from v0.21 (version bump only).

## v0.21

### README: one-tap download
- The README now starts with a green download button that goes straight to the latest APK, plus a 4-step install guide in English and Arabic for people who do not know GitHub.
- The APK asset now has a fixed name, `calculus-arm64.apk`, so the button always points to the newest release.
- App unchanged from v0.20 (version bump only).

## v0.20

### New: expandable sub-steps
- Step-by-step solutions now show the main steps first. A step that has detail (integration by parts, substitution, rewriting, partial fractions) gets a "Details (n)" button that opens its sub-steps, numbered 4.1, 4.2, 4.2.1 and so on.
- PDF export always includes all sub-steps.
- Tests: tests/ui/gsub.js (9 checks, including 12 generated problems). Engine unchanged from v0.19.

## v0.19

### Fix: typesetting leaks
- Variables dialog: letters and Greek symbols are now typeset math, not plain text.
- Checked matrix cells and multi-integral spacing (dz dy dx): already typeset correctly.
- Tests: tests/ui/gvars.js (4). Engine unchanged.

## v0.18

### New: interactive graph + full transform reference tables
- Graph: two-finger pinch to zoom, and a "Critical points" button that marks every local max (red) and min (green) with its coordinates.
- Graph sliders: plot an expression with one free parameter (e.g. `plot a*sin(x)`) and a slider appears under the graph; moving it redraws the curve live.
- Library tab: complete reference tables for Laplace, Fourier and Z transforms (common pairs and all property rules: linearity, shifting, scaling, differentiation, integration, convolution, initial/final value, Parseval, periodic functions). Translated into all 7 languages.
- Tests: tests/ui/gext.js (7), tests/ui/gslider.js (7), library leak check in 6 languages clean. Engine unchanged from v0.17.

## v0.17

### Fixes: transform reliability classes (Laplace, inverse Laplace, Fourier, Z)
- Inverse Laplace wrongly returned "تعذّر الحساب" for correct answers when a pole had real part above the fixed numeric check point (e.g. 5/(s-9)^2 = 5·t·e^(9t)). Verification now picks a point right of all poles (ROC) using exact symbolic root finding. 184 generated regression cases.
- Inverse Z crashed (IndexError) on negative poles like z/(z+2) because z was assumed positive; alternating sequences now work. 
- Inverse Fourier returned 2π times the correct value, and Fourier/inverse Fourier lost the |·| in Lorentzian pairs (1/(a²+t²) ↔ π/a·e^(−a|ω|)); parity is now checked numerically. 69 generated Fourier/Z cases.
- New permanent suites: tests/laplace_class.py (184 cases), tests/trans_class.py (69 cases).

## v0.16

### New: guided mode for beginners (P0.1 of the usability audit)
- A 🎓 button in the top bar opens "عاوز تعمل ايه؟": six friendly cards - اشتقاق، تكامل، نهاية، حل معادلة، رسم، تايلور - each with a one-line plain explanation, a ready example that fills the input, and simple fields where needed (limit point, integral bounds, Taylor point and order). The card composes the right command and runs it, so you don't need to know the syntax. Fully translated into all 7 languages.
- Engine unchanged byte-for-byte from v0.15 (hash-verified); its full green battery carries. New regression: tests/ui/guided.js (15 checks: composed command strings, overlay cards, example-fill flow, real engine result, Arabic and Spanish rendering, no TeX leaks). Re-run this round: guided 15/15, keypad press 0 failures, i18n steps_class ALL GREEN.

## v0.15

### Fixed (two language classes)
- **Steps fell back to English in 5 languages**: the step-by-step explanations were fully translated only in Arabic and English; Spanish, French, German, Portuguese and Turkish had about a quarter of the sentence fragments, so most steps came out in English. All 1344 fragments are now translated in every language. Measured on a 776-string corpus of real app results: identical-to-English rate dropped from ~75% to under 2% (the rest are cognates like "Taylor"), zero Arabic leaks in any language. Regression suite: tests/i18n/steps_class.js.
- **The "why" popup was English-only in 5 languages**: the 37 rule explanations ("?" button) now have Spanish, French, German, Portuguese and Turkish translations, picked per app language with English as fallback.

### Fixed
- README install section named the APK `d-dx-<version>-arm64-v8a.apk`; releases actually ship `calculus-<version>-arm64.apk`.

### Tests
- Engine unchanged byte-for-byte from v0.14 (hash-verified); its full green battery carries. Re-run this round: step suite 0 fails, why 0, why-typeset 0, valid 0, differential forms 252/0, keypad press 0 failures, language leak 0 on 3072 real strings in all 6 languages, new steps_class suite green.
- Not verified on a real device (headless Chrome only).

## v0.14

### Fixed (two bug classes)
- **Very long functions were too slow**: a derivative of a product/quotient of many factors (nested roots, composite logs, inverse trig) ran a full internal simplification that could take over 40 seconds and hit the time limit. Heavy results now skip that step and keep the already-compact raw form, still checked numerically at every node and symbolically at the end. The reported case went from 43 s to 5 s and the answer got shorter. Generated test: 400 cases, all pass, each checked against a reference CAS at complex points.
- **Numeric roots shown without typesetting**: equations solved by numeric fallback (most cubic/quartic and higher, e.g. x^7-x-1=0) showed their roots as plain text, because only exact "x = ..." results were typeset. Approximate "x ≈ ..." roots now get the same typeset rows. Generated test: 61 cases, all pass.

### Improved
- **More TeX aliases accepted** in pasted/typed input: \leqslant, \geqslant, \neq, \not=, \ast, {1\over 2} and limits toward +\infty now read exactly like their standard forms. 68/68 variant cases pass.

### Tests
- All Python suites pass: gen 61/0, poly_roots 120/0, laplace 122/0, nested integrals 140/0, practice 144/0, vars 480/0, linear algebra 40/0, why 135/0, campaign all categories, audit clean. UI: keypad press 162/0, language leak clean.
- One honest limitation stands: integrals with no closed form (e.g. x*sin(x)/(1+x^2)) say so instead of guessing.
- Not verified on a real device (headless Chrome only).

## v0.13.1

### Fixed (three bug classes)
- **TeX spacing merged tokens**: `\int x\cos x\,dx` was read as `cos(x dx)` and solved wrongly, because `\,`, `\;`, `\!` and `\ ` were deleted instead of separating. Generated test: 1080 cases, 900 wrong before, 0 now. Keypad input was not affected.
- **Plain-text math in step explanations** (the `?` button): now typeset. A suite checks all 74 texts.
- **Step labels of 2 letters** (`so:` in English) were not recognised, so `exp(x)` showed as text. Fixed.

### Tests
- valid, step, share (95), paste and why suites pass. Language leak 20/20, keypad press 0 failures, PDF export cases 11/11, step prefix cases 10/10. Engine answers unchanged.
- Not verified on a real device (headless Chrome only).

## v0.13

### New
- **Export PDF** button under the steps: a typeset page with the input, every step and the answer. Uses the Android print dialog (Save as PDF), offline.
- **Trace** button on graphs: tap or drag to read x and y of every curve at that point.

### Fixed
- Arabic text left in other languages: undo and redo labels, and "بالخطوات" in the Share button. The leak test now passes 20/20.

### Tests
- 11 solved problems exported with typeset output and no raw LaTeX or buttons (11/11). Keypad press test 0 failures. valid, step, share (95), why and paste suites pass.
- Not verified: the Android print dialog and the trace on a real touch screen (headless Chrome only).

## v0.12.2

### Fixed
- **Cubic and quartic equations**: roots with very long exact forms (Cardano radicals), for example `x^3-2x-5=0`, are now shown as numbers (`x ≈ 2.0946`, plus the complex pair). Short exact roots (`x=2`, `x=-1/2 ± √3 i/2`) stay exact.
- **Complex roots** were dropped on the numeric fallback path. They are now listed too.

### Tests
- New `tests/poly_roots_suite.py`: 120 random cubic and quartic equations. Every shown root satisfies the equation and every distinct root is listed. 120/120.
- Other Python suites, `tests/var_suite.py` (480), 612 converter cases and the headless keypad UI 54/54 are green.

**Honest notes**
- Headless Chrome only. Not verified in the real Android WebView.
- Found with a second opinion from z.ai (checked against the app first: its other claims, such as missing equation solving, were wrong).
- Still to do: translated new labels for es/fr/de/pt/tr, input-corruption classes (`,63sqrt(...)`, `xxx9`) not reproduced.
- Only the arm64 APK and the source zip are attached. Debug-signed. No INTERNET permission.


## v0.12.1

### New
- **Variables**: type `a=5` and press =, then use `a` in later inputs: `2a`, `a*2+1`, `sin(a)`, `a+b`, `b=a^2+1`. Letters a to w and A to W can be stored. x, y, z, t stay free for calculus. Known words (sin, pi, ...) are never replaced.
- **Undo / redo**: two buttons next to history on the calculator, one step per edit.
- **Multi-integral page**: the function, variables and limits are typeset math-fields.

### Tests
- New `tests/var_suite.py`: 480 generated cases (random letters, values like 5, -3, 1/2, pi, sqrt(2), 16 expression shapes), each compared with a direct sympy evaluation. 0 fails.
- All other Python suites, 612 converter cases and headless keypad UI 54/54 are green.

**Honest notes**
- Headless Chrome only. Not verified in the real Android WebView.
- Matrix cells (numbers) and the Variables dialog letters stay plain on purpose.
- Still to do: translated new labels for es/fr/de/pt/tr, competitor gap check, input-corruption classes (`,63sqrt(...)`, `xxx9`) still not reproduced.
- Only the arm64 APK and the source zip are attached. Debug-signed. No INTERNET permission.


## v0.12

### New / changed
- **Typeset everywhere**: Plot (labels and inputs), Tools fields, Units (live preview and chips), and the Analysis page (results, steps, summary). Words stay text, math is typeset, offline.
- **Analysis steps**: proper titles (Domain, Range, x-intercepts, y-intercept, derivatives, critical points, inflection points, concavity, asymptotes). The wrong "Intersection points 3." labels are gone.
- **Nested integrals**: the integral template now converts to the engine at any depth (2, 3, ...) and with any limit, including nested braces like `x(1+x)^2`. Before, 3-level integrals and such limits gave "Could not compute".
- **Non-elementary inner integrals**: if the symbolic route is slow or not elementary, the app shows a numerical value marked with an approximation sign.

### Tests
- New `tests/nested_int_suite.py`: 140 generated 2- and 3-level cases (all orderings of x, y, z, limits that depend on outer variables, polynomial/trig/exp integrands), each checked against an independent numeric integration. 140/140.
- Math-field round trip: 19/19 expressions parse the same after typing into the field.
- 612 function-class converter cases, all other Python suites, and the headless keypad UI 54/54 are green.

**Honest notes**
- Headless Chrome only. Not verified in the real Android WebView.
- Not in this release: variable assignment (`a=5`), an undo button, math-fields on the Multi/Variables/Sum/Product/Limit pages and matrix cells, translated new labels for es/fr/de/pt/tr. These are planned next.
- Only the arm64 APK and the source zip are attached. Debug-signed. No INTERNET permission.


## v0.11.1

### Fixed
- **Keyboard on math fields**: tapping the practice answer box or an equivalence-checker input now opens the built-in math keyboard (digits, x, powers, fractions, roots, trig, Greek). Before, no keyboard opened on the phone.
- **Differential-form ODEs**: `dx(2t-3) - dt(3x-2) = 0` was read as algebra with variables `dx` and `dt` and gave a wrong answer. It is now solved as an ODE. Also works for `(..)dx`, `dx/dt = ..`, `dx/dy = ..`, `dz/dy = ..`, `x dx + t dt = 0`, with any of x, y, z, t.

### Tests
- New `tests/diffform_suite.py`: 252 generated cases (6 variable pairs, 5 equation types, up to 5 placements). Each answer is substituted back into the ODE and checked numerically. 252/252.
- Other Python suites unchanged and green. Headless keypad UI 54/54.

**Honest notes**
- Headless Chrome only. The keyboard fix is not verified in the real Android WebView.
- Still to come in v0.12: typeset audit of the Plot, Tools, Units and other pages, and the analysis page text fixes.
- Only the arm64 APK and the source zip are attached. Debug-signed. No INTERNET permission.


## v0.11

### New
- **Typeset math everywhere**: expressions now show as real math (fractions, powers, roots, integrals, limits, matrices, units), not plain text. This covers the quick-example chips, practice question, the calculator text line, plain results, history and the library. Offline: bundled KaTeX and a new converter (`ptex.js`). No INTERNET.
- **Practice answer box and equivalence-checker inputs are math fields**: you type and see real math as you go.
- Fixed: practice tabs overflowing (now wrap), and the level dropdown showing "mean" (now "Medium").
- Fixed: lists after a comma (like `x^2*y, 63sqrt(x)`) now typeset as math.

### Tests
- New `tests/ptex_test.js` and a check over 994 expressions taken from all test suites (65 library formulas included): no raw `^` or `*` left in typeset output. About 960 are real math and all render. The rest are keypad key sequences or code fragments, which fall back to plain text.
- Python suites unchanged and green (valid, la 40/40, paste, ode_form, ineq 12/12, pf 18/18, rep, analyze 42/42, share 95/95, practice 144, step, why). Headless keypad UI 54/54. The engine answers are unchanged.

**Honest notes**
- Tested headless here only, not on a real phone. Typing in the new math fields with the phone keyboard is not verified.
- Units input and library search stay plain text boxes (they take words and units); the preview under them is typeset.
- The `xxx9` and `,63sqrt(...)` input lines are still not reproduced. The second looks like keys pressed in sequence.
- Only the arm64 APK and the source zip are attached. Debug-signed. No INTERNET permission.


## v0.10

### New
- **"Why this step"**: a small `?` button next to each step title that has a known rule (power, product, quotient, chain, sum, by parts, u-substitution, L'Hopital, factoring, quadratic formula, separation of variables, and more, 38 rules). Tap it to see one line on why the rule is used. Arabic and English; other languages show the English line for now.

### Tests
- Python suites: valid, paste, ode_form, ineq, pf, gen 61/61 (48 multi-root), analyze 42/42, share 95/95, rep, la 40/40. The engine answers are unchanged.
- New generated "why" suite: 135 generated inputs (derivatives with product/quotient/chain, integrals, quadratics, limits), 871 steps, 370 got a reason (all steps with a named rule), 0 empty or missing text. Unnamed generic steps (Result, Step, Simplify) have no reason by design.
- Headless UI: keypad suite 54/54, plus two checks that the real UI shows the product-rule and power-rule reasons.

**Honest notes**
- Tested headless here only, not on a real phone.
- The `xxx9` input line from a phone is still not reproduced.
- Only the arm64 APK and the source zip are attached to this release. Other architectures only if time allows.
- Debug-signed. No INTERNET permission.


## v0.9

### New
- **Share solution with steps**: a new button under the steps shares the input, every step and the result as plain text (share sheet on Android, copy on desktop).
- Bug-report text now says version 0.9.

### Tests
- Python suites: valid, la, paste, ode_form, ineq 12/12, pf 18/18, ode 25/25, hang, laplace, rep, analyze 42/42, gen 61/61 (48 multi-root), practice, plus the new share suite.
- New generated share-with-steps suite: 95 generated cases (derivatives, integrals, quadratics, limits, Laplace, analysis), every step has a title and clean plain text, 0 fails.
- New generated keypad-insertion suite for the `xxx9` class seen on a phone: 36 random cubics typed key by key (coefficient, x, square or power key, sign, x, equals, number). The input line came out right in all 36 (e.g. `9x^(3)+9x=8`), 0 fails. That input bug is still not reproduced, so it is not fixed.
- Headless UI keypad suite 54/54, plus the share button check.

**Honest notes**
- Tested headless here only, not on a real phone.
- Only the share button and version changed in the app since v0.8; the engine is the same as v0.8.
- Translations of the new button are Arabic only (English/others use the Arabic label for now).
- Desktop zips (Linux, Windows, macOS) come from the Desktop builds workflow; Windows and macOS are unsigned and untested on a real machine.
- Debug-signed. No INTERNET permission.


## v0.8

### New
- **Practice generator** with 3 difficulty levels (easy, medium, hard) for derivatives, integrals, limits and equations. Every answer is computed and checked by the engine, not stored.
- **Function analysis**: domain, range, intercepts, extrema, inflection points, concavity and asymptotes (type `analyze x^3-3x`, or use the Tools menu).

**Fixes**
- `integral x^(2) e^(x) dx` was read as a definite integral from x to 2. Limits now only count when both are numbers, pi or oo.
- Equations with several roots (for example `9x^3-9x=9`) now show one typeset root per line with a decimal value for each, including complex roots. Before, it was one long text line cut off at the screen edge.
- A stray "3" shown above a step (a lone number in a sentence turned into a math block).
- Step titles looked like "Move terms (1" because right-to-left text flipped the number and bracket. The number and title are now isolated.
- Integration by parts: "du = 1dx" now reads "du = dx", and the substitution step is typeset.
- Very long expressions go to plain text instead of risking a stuck renderer (limit 6000 characters, macro expansion capped).

### Tests
- Campaign 212/212, plus 11 other Python suites, 54 headless UI keypad cases and 2 new ones.
- New generated tests: 61 equation/step cases (48 multi-root, every root substituted back numerically), 144 practice cases (each correct answer accepted, a wrong one rejected), 42 function-analysis cases (extrema and range checked numerically).

**Honest notes**
- Tested headless here only, not on a real phone.
- The `xxx9` input line seen on a phone at 2:55 was not reproduced with the keypad. It is not fixed.
- Translations of the new labels are English in es/fr/de/pt/tr (no native review).
- Debug-signed. No INTERNET permission.

### Desktop (new)
Desktop zips for Linux, Windows and macOS are attached (built by GitHub Actions from this repo). Unzip and run `dx-calculus`; it opens the app in your browser, offline, on 127.0.0.1 only. Linux was tested. Windows and macOS builds compile and start in CI but are unsigned and not tested on a real machine, so the OS may warn on first run.
