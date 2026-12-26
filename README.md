<p align="center">
  <strong>Português (pt-BR)</strong> | <a href="README.en.md">English</a>
</p>

<h1 align="center">d/dx M3E (Fork Experimental)</h1>

<p align="center">
  <strong>Calculadora científica, simbólica e gráfica 100% offline para Android</strong><br>
  Jetpack Compose Material 3 Expressive + Rust (JNI) + SymPy (Chaquopy) + JLaTeXMath nativo
</p>

<p align="center">
  <a href="https://github.com/RMax352/calculus-app/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/RMax352/calculus-app?include_prereleases&color=003320"></a>
  <a href="LICENSE"><img alt="Licença MIT" src="https://img.shields.io/badge/license-MIT-blue"></a>
  <img alt="Plataforma Android ARM64" src="https://img.shields.io/badge/Android-ARM64%20(API%2024%2B)-3ddc84">
  <img alt="Sem permissão de Internet" src="https://img.shields.io/badge/INTERNET%20permission-none-success">
  <img alt="Stack" src="https://img.shields.io/badge/Kotlin%20Compose%20%7C%20Rust%20%7C%20SymPy-003320">
</p>

> [!IMPORTANT]
> **Projeto Experimental e Atribuição:** Este repositório é um **projeto experimental pessoal** de Ruan Max Santos Góis, desenvolvido como fork e reescrita arquitetural baseada no projeto original [**d/dx** (`Abohamada24/calculus-app`)](https://github.com/Abohamada24/calculus-app), distribuído sob licença MIT. O núcleo simbólico em Python/SymPy deriva do trabalho excelente do projeto original; toda a interface de usuário, o motor numérico e gráfico em Rust, a camada pedagógica passo a passo (`pedagogy.py`), a renderização LaTeX nativa e a organização em Jetpack Compose Material 3 Expressive foram construídos do zero neste fork.

<p align="center">
  <a href="https://github.com/RMax352/calculus-app/releases/latest">
    <img alt="Baixar APK (ARM64)" src="https://img.shields.io/badge/BAIXAR%20APK-Android%20ARM64%20(20.53%20MB)-003320?style=for-the-badge" height="48">
  </a>
</p>

<p align="center">
  <sub>Versão atual: <code>v2.4.0-compose-m3e</code> (<code>versionCode 340</code>). Sem anúncios, sem telemetria e sem permissão <code>android.permission.INTERNET</code> no manifesto.</sub>
</p>

---

## Capturas Reais (Dispositivo Android Físico)

Todas as imagens abaixo são capturas diretas da versão `2.3.0-compose-m3e` executando em um smartphone Android ARM64 real (não são mockups nem renderizações de navegador).

<p align="center">
  <img src="docs/screenshots/v23_calc_keypad.png" width="210" alt="Calculadora científica e teclado M3E de 3 abas em LaTeX nativo">
  <img src="docs/screenshots/v23_steps_didactic.png" width="210" alt="Passo a passo didático estilo Feynman em LaTeX nativo">
  <img src="docs/screenshots/v23_tools_hub.png" width="210" alt="Hub categorizado com 15 ferramentas de engenharia">
  <img src="docs/screenshots/v23_graph_implicit.png" width="210" alt="Gráfico implícito F(x,y)=0 em Rust via Marching Squares com trava 1:1">
</p>

1. **Calculadora e Teclado M3E:** Abertura direta em calculadora científica com teclado próprio sem rolagem horizontal, gaveta fixa `2×5` em 3 abas (`Álgebra | Trig | Cálculo`), botões simbólicos e dicas (*micro-hints*) renderizados em LaTeX nativo, cursores `<` `>`, variantes por toque longo e atalhos de 1 toque para Gráficos e Ferramentas.
2. **Passo a Passo Didático (Modo Feynman):** Alternância entre modo `Didático` e `Resumido`, cabeçalho com o problema em LaTeX puro, fórmula da regra, substituição explícita, explicação em linguagem clara (`pt-BR` e `en`), verificação da resposta e exportação offline para PDF.
3. **Hub de Engenharia (15 Ferramentas):** Busca instantânea e 4 categorias em grade de 2 colunas com notação matemática em LaTeX cobrindo Cálculo, Álgebra Linear/Vetores, Mecânica/Engenharia e EDOs/Transformadas/Estatística.
4. **Gráficos em Rust:** Modos explícito, polar, paramétrico e implícito (`F(x,y) = 0` via Marching Squares em `libcalc_core.so`), trava de proporção `1:1`, presets e equações em LaTeX, zoom por pinça, rastreio (*trace*), tabela de valores e exportação em PNG.

---

## O que Mudou em Relação ao `d/dx` Original

| Camada | `d/dx` Original (`Abohamada24/calculus-app`) | Fork Experimental (`RMax352/calculus-app` v2.4.0) |
| :--- | :--- | :--- |
| **Interface (UI)** | WebView único (`index.html` + JS) | 100% nativo em **Kotlin + Jetpack Compose Material 3 Expressive** (semente `#003320`, Light, Dark, True OLED e Dynamic Color) |
| **Renderização LaTeX** | KaTeX + MathLive em WebView | **JLaTeXMath-Android** nativo offline com inicialização assíncrona e cache LRU de bitmaps |
| **Entrada Matemática** | Campo MathLive/WebView | **`ExprBuffer` tipado** (`MathNode`) gerando de forma determinística `toLatex()`, `toRustExpr()` e `toSympyCmd()`, com teclado M3E de 3 abas e toque longo |
| **Cálculo Numérico e Gráficos** | JavaScript / Python | **Rust nativo (`libcalc_core.so` via JNI)**: avaliador escalar (`DEG/RAD/GRAD`, `!`, `%`), plotagem 2D adaptativa com detecção de descontinuidades, polar, paramétrica, **Marching Squares implícito**, 3D e Controle (Bode, Nyquist, Plano de Fase RK4) |
| **Passo a Passo** | Saída compacta focada em síntese | Nova camada **`pedagogy.py`** integrada ao `api.py`: gera `problemLatex`, `formulaLatex`, `substitutionLatex`, `verificationLatex` e explicação didática (`Didático` / `Resumido`) sem vazamento de árabe em `pt-BR`/`en` |
| **Organização de Ferramentas** | Abas separadas | **Hub de Engenharia** categorizado com busca instantânea e 15 ferramentas verificadas |
| **Tamanho e Privacidade** | APK ~30 MB, sem `INTERNET` | **20.53 MB** com R8 (`minifyEnabled` + `shrinkResources`) + Baseline Profile, **0** permissões `INTERNET`, **0** instâncias de `WebView` |

---

## Arquitetura Técnica

A arquitetura completa e o histórico das decisões técnicas (incluindo por que a tentativa inicial com WebView/Vite/MathLive foi descartada) estão detalhados em [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

```mermaid
flowchart TD
    UI["Kotlin + Jetpack Compose M3E\nSeed #003320 | Light / Dark / True OLED | Dynamic Color"]
    EXPR["ExprBuffer Tipado (MathNode)\nGera LaTeX, expressão Rust e comando SymPy"]
    LATEX["JLaTeXMath-Android\nRenderização offline + cache LRU"]
    RUST["Rust JNI (libcalc_core.so)\neval_scalar | eval2d / Marching Squares | trace2d | eval3d | Bode/Nyquist/RK4"]
    PY["Chaquopy Python 3.10 + SymPy 1.12\napi.py + engine.py + odes.py + pedagogy.py"]
    EXPORT["Exportação Offline\nPdfDocument (PDF) + PNG via FileProvider"]

    UI --> EXPR
    UI --> LATEX
    UI --> EXPORT
    EXPR --> RUST
    EXPR --> PY
    PY --> LATEX
```

---

## Catálogo das 15 Ferramentas de Engenharia

Todas as 15 ferramentas (80 payloads de teste) foram validadas contra o motor Python `api.run(...)` com resposta `ok=true`:

- **Cálculo e Análise:** Análise de Funções (domínio, extremos, inflexão, assíntotas), Séries de Taylor e Fourier, Reta Tangente e Área entre Curvas, Integrais Múltiplas.
- **Vetores e Álgebra Linear:** Cálculo Vetorial (gradiente, divergente, rotacional), Vetores 3D (produto escalar, vetorial, projeção), Matrizes (determinante, inversa, autovalores, RREF).
- **Mecânica e Engenharia:** Vigas (reações, esforço cortante e momento fletor), Estática de Forças, Cinemática.
- **Equações Diferenciais, Controle e Utilidades:** EDOs e Transformadas (Laplace, Fourier, Z), Números Complexos e Fasores, Estatística Descritiva, Conversor de Unidades, Gerador de Exercícios Práticos.

---

## Instalação no Android (APK Pronto)

1. Acesse a [página de Releases](https://github.com/RMax352/calculus-app/releases/latest) e baixe `calculus-m3e-v2.4.0-arm64.apk` (`20.53 MB`).
2. *(Opcional)* Verifique a integridade comparando com `SHA256SUMS.txt`:
   ```text
   cd3f3542218f1a519e5ed2a880c031dc4541103fa93f865b24fe3d02b1226509  calculus-m3e-v2.4.0-arm64.apk
   ```
3. Abra o arquivo no gerenciador de arquivos do Android, permita a instalação de fontes desconhecidas se solicitado e instale.

> [!NOTE]
> Assim como no projeto original `d/dx`, o APK publicado na Release é assinado com uma **chave de debug** (*debug key*), não sendo uma build da Play Store. O aplicativo não possui `android.permission.INTERNET` e opera 100% offline.

---

## Compilação a Partir do Código-Fonte

### Pré-requisitos
- JDK 17
- Android SDK (`compileSdk 35`, `targetSdk 34`, `minSdk 24`) e Android NDK (para compilar o núcleo Rust)
- Rust toolchain + alvo `aarch64-linux-android` + [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk)
- Gradle 8.7+ (o Chaquopy baixa automaticamente `sympy==1.12` e `mpmath==1.3.0` durante o build)

### Passo a Passo
```bash
# 1. Compilar a biblioteca nativa Rust (libcalc_core.so) para ARM64
cd rust/calc-core
cargo ndk -t arm64-v8a -o ../../app/src/main/jniLibs build --release --features android

# 2. Voltar à raiz e compilar o APK Release (com R8 ativado)
cd ../..
gradle assembleRelease -Pabis=arm64-v8a
```

O APK gerado fica em `app/build/outputs/apk/release/app-release.apk`.

### Executando os Testes
```bash
# Testes unitários do núcleo Rust (68 testes)
cd rust && cargo test --release

# Validação sintática estrita para Python 3.10 (versão embutida no Chaquopy)
cd ../app/src/main/python
python3 -c "import ast, glob; [ast.parse(open(f).read(), f, feature_version=(3,10)) for f in glob.glob('*.py')]; print('AST 3.10 OK')"

# Suítes Python (requer sympy==1.12 e mpmath==1.3.0 instalados)
PYTHONPATH=. python3 ../../../../tests/pedagogy_suite.py
PYTHONPATH=. python3 ../../../../tests/valid_suite.py
PYTHONPATH=. python3 ../../../../tests/step_suite.py
PYTHONPATH=. python3 ../../../../tests/ode_suite.py
PYTHONPATH=. python3 ../../../../tests/laplace_suite.py

# Testes unitários JVM Kotlin (329 testes)
cd ../../../..
./gradlew :app:testDebugUnitTest
```

---

## Cobertura de Testes e Limitações Conhecidas (Relato Honesto)

### O que está verificado
- **Rust (`calc-core`):** `68/68` testes passando (`cargo test --release`, CI `52013826447`).
- **Kotlin JVM:** suíte `:app:testDebugUnitTest` + `:app:lintDebug` + compilação de `:baselineprofile` verdes na CI `52013826447` (`329` métodos `@Test`).
- **Python / SymPy (AST 3.10):** `23/23` suítes de *fast-tier* aprovadas na CI `52013826447` (`0` falhas, `0` timeouts).
- **Auditoria no APK e em dispositivo real (`v2.4.0-compose-m3e`):** compilação `arm64-v8a` via Colab CLI com `aapt2 dump permissions` confirmando 0 permissões `INTERNET`/`ACCESS_NETWORK_STATE`/`CHANGE_NETWORK_STATE`/`ACCESS_WIFI_STATE`, `0` referências a `WebView`, `libcalc_core.so` (`704,768` B) e `assets/dexopt/baseline.prof` (`6,419` B) / `baseline.profm` (`611` B) presentes. Instalado e validado em `SM-A556E` (Android 17, `PID=10069`) com `0` erros do app no `logcat` sob R8 e verificação visual de Calculadora, Gráfico 2D (`sin(x)`), Hub de Ferramentas e Configurações.

### Limitações conhecidas na v2.4.0
- **Tempo de inicialização a frio (*cold start*):** As 3 medições reais da `v2.4.0-compose-m3e` via `am start -W` em `SM-A556E` (Android 17) registraram `713 ms`, `514 ms` e `463 ms` (média de `563 ms`, redução de `-53 ms` / `-8.6%` frente aos `616 ms` médios da `v2.3.0` e `-249 ms` frente aos `812 ms` da `v2.1.0`), ainda acima da meta interna de `< 450 ms`.
- **ABI publicada:** Apenas `arm64-v8a` está disponível pré-compilado na Release; outras arquiteturas exigem build local.
- **Idiomas na interface Compose:** A interface nativa e a camada pedagógica cobrem `pt-BR` e `en` (os demais idiomas do `d/dx` original ainda não foram portados para o app Compose).

---

## Componentes de Terceiros e Licença

- **Projeto base:** [`Abohamada24/calculus-app`](https://github.com/Abohamada24/calculus-app) (Licença MIT)
- **Bibliotecas principais:** SymPy (BSD-3-Clause), mpmath (BSD), Chaquopy (MIT), JLaTeXMath-Android (GPL-2.0 with Classpath Exception / Apache-2.0 wrapper), Jetpack Compose / Material 3 (Apache-2.0), serde / num-complex / jni-rs (MIT/Apache-2.0).

Distribuído sob a licença **MIT**. Consulte [`LICENSE`](LICENSE) para os termos completos e créditos de autoria.
