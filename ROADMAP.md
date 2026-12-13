# Roadmap (Fork Experimental `d/dx M3E`)

Planos de evolução deste fork experimental, sem garantias de prazo.

## Concluído no Fork (`v2.0.0` a `v2.1.0-compose-m3e`)
- Reescrita completa em **Kotlin + Jetpack Compose Material 3 Expressive** (`#003320`, Light, Dark, True OLED, Dynamic Color), eliminando `WebView`.
- Motor numérico e gráfico nativo em **Rust (`libcalc_core.so` via JNI)** com suporte a `eval_scalar`, curvas 2D adaptativas, polar, paramétrica, implícito (`F(x,y) = 0` via Marching Squares), 3D e Controle (Bode, Nyquist, RK4).
- Motor pedagógico passo a passo (`pedagogy.py`) com modos `Didático` e `Resumido`, renderização offline via `JLaTeXMath-Android` e exportação offline de PDF.
- Teclado M3E de 3 abas (`Álgebra | Trig | Cálculo`) sem rolagem horizontal, cursores `<` `>` e popups de toque longo.
- Hub de Engenharia categorizado com 15 ferramentas verificadas e busca instantânea.
- Tabela de valores e exportação PNG nos gráficos.
- Redução de tamanho com R8 (`29.7 MB` -> `17.77 MB`).

## Próximos Passos
- **Trava de proporção `1:1` no `GraphCanvas`**: derivar `yMin`/`yMax` a partir de `xMin`/`xMax` e da razão de aspecto do canvas para que circunferências e figuras implícitas não fiquem elípticas em telas verticais.
- **Otimização de *cold start* (`< 450 ms`)**: gerar Baseline Profiles do Jetpack Compose e adiar a inicialização do runtime Chaquopy (`Python.start`) até o primeiro cálculo simbólico ou frame ocioso.
- **Sliders interativos de parâmetros nos gráficos**: animar constantes como `a`, `b`, `k` em tempo real aproveitando o motor Rust.
- **Toque em pontos críticos no gráfico**: destacar raízes, extremos e interseções diretamente sobre a curva.

## Futuro
- Suporte a múltiplas ABIs pré-compiladas (`armeabi-v7a`, `x86_64`) via GitHub Actions Release workflow.
- Expansão de idiomas da camada pedagógica além de `pt-BR` e `en`.
- Entrada por câmera/OCR offline caso exista modelo leve sob licença permissiva.

## Projetos de Referência (apenas inspiração de ideias, zero cópia de código)
- [`Abohamada24/calculus-app`](https://github.com/Abohamada24/calculus-app) (MIT): base do motor simbólico SymPy e origem deste fork.
- `sadellie/unitto`, `zeevy/android-calculator`, `FossifyOrg/Calculator`: referências visuais de ergonomia em Material 3 para Android (nenhum código ou asset copiado).
