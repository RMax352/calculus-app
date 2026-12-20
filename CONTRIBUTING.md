# Contribuindo com `d/dx M3E` (Fork Experimental)

Contribuições, relatos de bug e melhorias são bem-vindos. Para manter o projeto consistente, observe estas diretrizes:

## 1. Relatos de Bug
Abra uma issue contendo:
- A expressão exata digitada no teclado ou ferramenta utilizada.
- O resultado esperado e o resultado obtido.
- A versão do app (`Configurações` ou tag da Release) e, se possível, uma captura de tela.

## 2. Regras Arquiteturais Obrigatórias
- **Zero permissão de rede:** nunca adicionar `android.permission.INTERNET` ou dependências que exijam acesso online.
- **Zero `WebView`:** toda UI deve permanecer nativa em Kotlin + Jetpack Compose Material 3 Expressive, com fórmulas renderizadas por `JLaTeXMath-Android`.
- **Compatibilidade Python 3.10:** todo código em `app/src/main/python/` roda no Chaquopy com Python `3.10`. Valide sempre com `ast.parse(..., feature_version=(3, 10))`.
- **Corrigir a classe do problema:** ao corrigir um erro no motor simbólico ou pedagógico, adicione casos de regressão em `tests/` cobrindo a família inteira da entrada.
- **Licença limpa:** não copie código ou assets de aplicativos sob licenças incompatíveis com MIT (ex.: GPL).

## 3. Verificações Antes de um Pull Request
```bash
# 1. Testes Rust
cd rust && cargo test --release

# 2. Validação sintática Python 3.10 + suítes SymPy
cd ../app/src/main/python
python3 -c "import ast, glob; [ast.parse(open(f).read(), f, feature_version=(3,10)) for f in glob.glob('*.py')]"
PYTHONPATH=. python3 ../../../../tests/pedagogy_suite.py
PYTHONPATH=. python3 ../../../../tests/valid_suite.py
PYTHONPATH=. python3 ../../../../tests/step_suite.py
PYTHONPATH=. python3 ../../../../tests/ode_suite.py
PYTHONPATH=. python3 ../../../../tests/laplace_suite.py

# 3. Testes unitários Kotlin JVM
cd ../../../..
./gradlew testDebugUnitTest
```
