# Arquitetura Técnica: `d/dx M3E` (Fork Experimental)

Este documento descreve a arquitetura da versão `2.1.0-compose-m3e` de [`RMax352/calculus-app`](https://github.com/RMax352/calculus-app), construída como fork experimental de [`Abohamada24/calculus-app`](https://github.com/Abohamada24/calculus-app).

---

## 1. Contexto e Decisão Arquitetural (Por que o WebView foi Abandonado)

A primeira iteração experimental deste fork (preservada apenas como referência histórica local na branch `m3e-rust`) tentou modernizar a interface mantendo o modelo de `WebView` + `Vite` + `KaTeX` + `MathLive`. Testes em dispositivo Android físico expuseram falhas estruturais graves:
- Bloqueio de CORS em módulos ES carregados via `file://` no `Android WebView` (tela preta na abertura).
- Duplicação de *event listeners* no teclado virtual ao alternar abas.
- Conversão corrompida de tokens do MathLive (`\cdot` interpretado como `cot()` no parser simbólico).
- Gestos de pinça (*pinch-to-zoom*) conflitantes com o scroll do WebView.
- Vazamento de strings em árabe vindas de caminhos secundários do motor original.

Por isso, a partir da versão `2.0.0-compose-m3e`, o aplicativo foi reconstruído como **app Android 100% nativo** em **Kotlin + Jetpack Compose Material 3 Expressive**, mantendo zero instâncias de `WebView` e zero permissão `android.permission.INTERNET`.

---

## 2. Visão Geral em 3 Camadas

```mermaid
flowchart LR
    subgraph Android["Camada Nativa Android (Kotlin + Compose M3E)"]
        A1["CalculatorScreen / MathKeypad"]
        A2["ExprBuffer (MathNode)"]
        A3["StepsBottomSheet + LatexView (JLaTeXMath)"]
        A4["GraphScreen / GraphCanvas"]
        A5["ToolsScreen (15 ferramentas)"]
        A6["SolutionExporter (PDF / PNG)"]
    end

    subgraph Rust["Motor Numérico e Gráfico (rust/calc-core -> libcalc_core.so)"]
        R1["scalar.rs (eval_scalar)"]
        R2["graph2d.rs (explicit, polar, param, Marching Squares)"]
        R3["graph3d.rs + control.rs (Bode, Nyquist, RK4)"]
        R4["jni_bridge.rs"]
    end

    subgraph Python["Motor Simbólico e Pedagógico (Chaquopy Python 3.10 + SymPy 1.12)"]
        P1["api.py (roteamento + finalize)"]
        P2["engine.py / odes.py / la.py / ctrl.py / units.py"]
        P3["pedagogy.py (regras Feynman + LaTeX puro)"]
    end

    A1 --> A2
    A2 --> R4
    A2 --> P1
    R4 --> R1 & R2 & R3
    P1 --> P2 & P3
    P3 --> A3
    R2 --> A4
    A3 --> A6
    A4 --> A6
```

### 2.1 Camada Nativa Kotlin + Jetpack Compose M3E (`app/src/main/java/com/ahmed/calculus/`)
- **`core/expr/ExprBuffer.kt` e `MathNode.kt`**: Buffer estruturado tipado. Em vez de manipular strings frágeis, toda entrada digitada no teclado gera deterministicamente:
  - `toLatex()` para exibição tipográfica via `JLaTeXMath-Android`.
  - `toRustExpr()` para avaliação numérica instantânea no `calc-core`.
  - `toSympyCmd()` para resolução simbólica e passo a passo no `SympyBridge`.
- **`ui/components/LatexView.kt`**: Renderização offline de LaTeX via `ru.noties:jlatexmath-android` com inicialização assíncrona (`JLatexMathInitializer.isReady`) fora da thread principal e cache LRU de bitmaps.
- **`ui/components/MathKeypad.kt`**: Teclado próprio sem rolagem horizontal, com gaveta científica fixa `2×5` em 3 abas (`Álgebra | Trig | Cálculo`), navegação de cursor (`<` `>`) e popups de toque longo (`x` -> `y, z, t, θ`; `xʸ` -> `x³, eˣ, 10ˣ`; `√` -> `∛`; `d/dx` -> `d/dt, d/dy`; `∫` -> `∫ₐᵇ`).
- **`ui/components/StepsBottomSheet.kt`**: Modo duplo (`Didático` padrão e `Resumido`), cabeçalho LaTeX do problema, banner de verificação matemática e exportação offline de PDF via `core/export/SolutionExporter.kt` (`android.graphics.pdf.PdfDocument` + `FileProvider`).
- **`core/i18n/Translator.kt`**: Tradução `pt-BR`/`en` preservando campos `*Latex` intactos via `sanitizeLatex` (sem corromper comandos TeX por substituição de n-gramas) e garantindo ausência total de caracteres árabes (`[\u0600-\u06FF]`).
- **`ui/theme/`**: Material 3 Expressive (`material3:1.4.0-alpha18`) com semente `#003320`, modos Light, Dark, True OLED (`#000000`) e suporte a Dynamic Color (Android 12+).

### 2.2 Motor Numérico e Gráfico em Rust (`rust/calc-core/`)
Compilado como `cdylib` (`libcalc_core.so`) para `arm64-v8a` via `cargo-ndk` e exposto ao Kotlin por `RustCore.kt` / `jni_bridge.rs`:
- **`scalar.rs`**: Avaliador escalar de baixa latência com modos `DEG`/`RAD`/`GRAD`, fatorial (`!`), porcentagem (`%`), constantes `pi`/`e`, formatos normal/científico/engenharia e precisão configurável de 2 a 15 dígitos.
- **`graph2d.rs`**: Amostragem adaptativa de curvas explícitas com detecção de assíntotas/descontinuidades, curvas polares, paramétricas e contornos implícitos `F(x, y) = 0` via **Marching Squares**.
- **`graph3d.rs` e `control.rs`**: Malhas 3D, diagramas de Bode, Nyquist e plano de fase com integrador RK4.

### 2.3 Motor Simbólico e Pedagógico (`app/src/main/python/`)
Executa dentro do aplicativo via **Chaquopy** embarcando **Python 3.10**, `sympy==1.12` e `mpmath==1.3.0`:
- **`api.py` e módulos do motor (`engine.py`, `odes.py`, `la.py`, `adv.py`, `ctrl.py`, `units.py`, etc.)**: Núcleo simbólico herdado e evoluído a partir do `d/dx` original.
- **`pedagogy.py`**: Camada pedagógica acoplada ao `finalize(...)` do `api.py`. Enriquece cada passo com:
  - `problemLatex`, `verificationLatex`, `verificationPt` / `verificationEn`
  - `formulaLatex`, `substitutionLatex`, `stepLatex`
  - `laymanPt` / `laymanEn` e títulos semânticos de regra (substituindo strings ASCII cruas e rótulos genéricos como `"Passo"` ou `"✓"`).

---

## 3. Restrições Críticas de Build e Empacotamento

1. **Compatibilidade estrita com Python 3.10 (Chaquopy):** Mesmo que o ambiente local use Python 3.11+, todo arquivo em `app/src/main/python/` precisa passar em `ast.parse(..., feature_version=(3, 10))` (por exemplo, barras invertidas `\` dentro de expressões `{...}` de f-strings causam `SyntaxError` em tempo de execução no Android).
2. **R8 / ProGuard (`app/proguard-rules.pro`):** `minifyEnabled true` e `shrinkResources true` reduzem o APK de `29.7 MB` para `17.77 MB` (`-40.2%`), eliminando ícones não utilizados do `material-icons-extended` enquanto preservam explicitamente as assinaturas JNI de `RustCore` e as classes do `Chaquopy`.
3. **Política Offline Estrita:** `AndroidManifest.xml` não declara `android.permission.INTERNET` nem `ACCESS_NETWORK_STATE`. Qualquer PR ou build deve manter `aapt2 dump permissions` sem permissões de rede.

---

## 4. Estrutura de Diretórios

```text
calculus-app/
├── app/
│   ├── build.gradle                  # Compose BOM, M3E, Chaquopy 3.10, R8
│   ├── proguard-rules.pro            # Regras de preservação JNI + Chaquopy + JLaTeXMath
│   └── src/
│       ├── main/
│       │   ├── assets/i18n_pt_en.json
│       │   ├── java/com/ahmed/calculus/
│       │   │   ├── core/             # expr, export, history, i18n, rust, settings, sympy
│       │   │   └── ui/               # components, screens (calculator, graph, tools, library, settings), theme
│       │   ├── python/               # api.py, engine.py, pedagogy.py, odes.py, ...
│       │   └── res/xml/file_paths.xml
│       └── test/java/com/ahmed/calculus/  # 31 testes unitários JVM
├── rust/
│   ├── Cargo.toml
│   └── calc-core/src/                # parser, vm, scalar, graph2d, graph3d, control, jni_bridge
├── tests/                            # Suítes Python (pedagogy, valid, step, ode, laplace, ...)
├── docs/
│   ├── ARCHITECTURE.md
│   └── screenshots/                  # Capturas reais do dispositivo v2.1.0
└── .github/workflows/ci.yml          # CI (Rust + Python 3.10 AST + suítes SymPy)
```
