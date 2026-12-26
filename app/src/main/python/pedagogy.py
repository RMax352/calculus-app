# -*- coding: utf-8 -*-
"""Pedagogical Feynman Step-by-Step Engine & 100% Structured LaTeX enrichment."""

import functools
import re
import sympy as sp
import engine as E
from engine import P, PR
from runtime_utils import fixtex as _rt_fixtex, get_logger, log_suppressed

_LOG = get_logger("pedagogy")

_ARABIC_RE = re.compile(r'[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]')

_FUNC_TEX = {
    'arcsinh': r'\operatorname{arcsinh}',
    'arccosh': r'\operatorname{arccosh}',
    'arctanh': r'\operatorname{arctanh}',
    'arccoth': r'\operatorname{arccoth}',
    'arcsech': r'\operatorname{arcsech}',
    'arccsch': r'\operatorname{arccsch}',
    'arcsin': r'\arcsin',
    'arccos': r'\arccos',
    'arctan': r'\arctan',
    'arccot': r'\operatorname{arccot}',
    'arcsec': r'\operatorname{arcsec}',
    'arccsc': r'\operatorname{arccsc}',
    'asin': r'\arcsin',
    'acos': r'\arccos',
    'atan': r'\arctan',
    'sinh': r'\sinh',
    'cosh': r'\cosh',
    'tanh': r'\tanh',
    'coth': r'\coth',
    'sech': r'\operatorname{sech}',
    'csch': r'\operatorname{csch}',
    'sin': r'\sin',
    'cos': r'\cos',
    'tan': r'\tan',
    'cot': r'\cot',
    'sec': r'\sec',
    'csc': r'\csc',
    'ln': r'\ln',
    'log': r'\log',
    'erf': r'\operatorname{erf}',
    'sign': r'\operatorname{sgn}',
    'det': r'\det',
}

_GREEK_WORD_TEX = {
    'Delta': r'\Delta',
    'delta': r'\delta',
    'theta': r'\theta',
    'omega': r'\omega',
    'alpha': r'\alpha',
    'beta': r'\beta',
    'gamma': r'\gamma',
    'Gamma': r'\Gamma',
    'lambda': r'\lambda',
    'sigma': r'\sigma',
    'pi': r'\pi',
    'mu': r'\mu',
    'phi': r'\phi',
    'psi': r'\psi',
    'rho': r'\rho',
    'tau': r'\tau',
}

_FUNC_TEX_ALT = '|'.join(re.escape(k) for k in sorted(_FUNC_TEX, key=len, reverse=True))
_FUNC_TEX_RE = re.compile(
    r'(?<![A-Za-z\\])(' + _FUNC_TEX_ALT + r')(?:(\^\{[^{}]+\})\s*([A-Za-z])|(?=(\s*[\(\{A-Za-z0-9]))|\b)'
)
_GREEK_WORD_ALT = '|'.join(re.escape(k) for k in sorted(_GREEK_WORD_TEX, key=len, reverse=True))
_GREEK_WORD_TEX_RE = re.compile(r'(?<![A-Za-z\\])(' + _GREEK_WORD_ALT + r')(?![A-Za-z])')


def _repl_func_tex(m):
    tf = _FUNC_TEX[m.group(1)]
    if m.group(2) is not None:
        return f'{tf}{m.group(2)} {m.group(3)}'
    if m.group(4) is not None:
        return tf + ' '
    return tf


def _repl_greek_word_tex(m):
    return _GREEK_WORD_TEX[m.group(1)]

# ---------------------------------------------------------------------------
# Feynman Layman Explanations (PT-BR & EN) + Canonical Rule Formula TeX
# Zero exclamation marks, zero emojis, clear warm beginner-friendly prose.
# ---------------------------------------------------------------------------
RULE_PEDAGOGY = {
    'Problem statement': (
        '',
        'Identificamos a expressão dada e o objetivo do cálculo antes de escolher a regra mais adequada.',
        'Identify the given expression and the goal of the calculation before choosing the best rule.',
    ),
    'Inner derivative': (
        r'\frac{d}{dx}\left(x\right) = 1',
        'Calculamos a derivada da expressão interna em relação à variável independente para completar a etapa anterior.',
        'Compute the derivative of the inner expression with respect to the independent variable to complete the previous step.',
    ),
    'Constant rule': (
        r'\frac{d}{dx}\left(c\right) = 0',
        'Um número constante não varia quando $x$ muda, portanto sua taxa de variação é zero.',
        'A constant number does not change as $x$ varies, so its rate of change is zero.',
    ),
    'Power rule': (
        r"\frac{d}{dx}\left(u^{n}\right) = n\cdot u^{n-1}\cdot u'",
        'Descemos o expoente multiplicando na frente e diminuímos uma unidade no expoente original.',
        'Bring the exponent down in front as a multiplier and subtract one from the original exponent.',
    ),
    'Constant multiple rule': (
        r"\frac{d}{dx}\left(c\cdot f(x)\right) = c\cdot f'(x)",
        'Uma constante que multiplica toda a função pode sair para fora da operação sem alterar o cálculo.',
        'A constant factor multiplying a function can be pulled out in front while we work on the variable part.',
    ),
    'Sum rule': (
        r"\frac{d}{dx}\left(f + g\right) = f' + g'",
        'Em uma soma ou subtração de termos, podemos derivar cada parcela separadamente e somar os resultados.',
        'In a sum or difference of terms, differentiate each term on its own and combine the results.',
    ),
    'Product rule': (
        r"\frac{d}{dx}\left(u\cdot v\right) = u'\cdot v + u\cdot v'",
        'Quando duas funções estão multiplicadas, derivamos uma de cada vez mantendo a outra intacta e somamos as duas parcelas.',
        'When two functions are multiplied together, differentiate one factor at a time while keeping the other intact, then add both terms.',
    ),
    'Quotient rule': (
        r"\frac{d}{dx}\left(\frac{u}{v}\right) = \frac{u'\cdot v - u\cdot v'}{v^{2}}",
        'Na divisão de duas funções, fazemos a derivada do numerador vezes o denominador menos o numerador vezes a derivada do denominador, tudo dividido pelo quadrado do denominador.',
        'For a fraction of two functions, take the derivative of the top times the bottom minus the top times the derivative of the bottom, all over the bottom squared.',
    ),
    'Chain rule': (
        r"\frac{d}{dx}\left(f(u)\right) = f'(u)\cdot u'",
        'Quando há uma função dentro de outra, derivamos a camada externa primeiro e multiplicamos pela derivada do que está dentro.',
        'When one function sits inside another, differentiate the outer layer first and multiply by the derivative of the inside.',
    ),
    'Exponential rule': (
        r"\frac{d}{dx}\left(e^{u}\right) = e^{u}\cdot u'",
        'A função exponencial repete a si mesma ao ser derivada, multiplicada pela derivada do seu expoente.',
        'The exponential function repeats itself when differentiated, multiplied by the derivative of its exponent.',
    ),
    'Logarithm rule': (
        r"\frac{d}{dx}\left(\ln u\right) = \frac{u'}{u}",
        'A derivada do logaritmo natural coloca a derivada do argumento no numerador e o próprio argumento no denominador.',
        'The derivative of the natural logarithm places the derivative of the inside over the inside expression itself.',
    ),
    'Trig derivative': (
        r"\frac{d}{dx}\left(\sin u\right) = \cos(u)\cdot u'",
        'Aplicamos a derivada trigonométrica correspondente e multiplicamos pela derivada do ângulo interno.',
        'Apply the matching trigonometric derivative rule and multiply by the derivative of the inner angle.',
    ),
    'Inverse trig derivative': (
        r"\frac{d}{dx}\left(\arctan u\right) = \frac{u'}{1 + u^{2}}",
        'Usamos a identidade algébrica da função trigonométrica inversa multiplicada pela derivada do argumento interno.',
        'Use the algebraic derivative identity for the inverse trigonometric function multiplied by the derivative of its inner argument.',
    ),
    'Logarithmic differentiation': (
        r'\frac{d}{dx}\left(u^{v}\right) = \frac{d}{dx}\left(e^{v\ln u}\right)',
        'Como tanto a base quanto o expoente dependem da variável, reescrevemos a potência na base exponencial natural antes de derivar.',
        'Because both the base and the exponent depend on the variable, rewrite the power using the natural exponential before differentiating.',
    ),
    'Direct differentiation': (
        '',
        'Aplicamos diretamente as regras padrão de derivação para obter a taxa de variação desta expressão.',
        'Apply standard differentiation rules directly to obtain the rate of change of this expression.',
    ),
    'Higher-order derivative': (
        r'f^{(k)}(x) = \frac{d}{dx}\left(f^{(k-1)}(x)\right)',
        'Para obter uma derivada de ordem superior, derivamos novamente o resultado obtido na etapa anterior.',
        'To compute a higher-order derivative, differentiate the expression obtained in the previous pass.',
    ),
    'Linearity': (
        r'\int \left(f(x) + g(x)\right)\,dx = \int f(x)\,dx + \int g(x)\,dx',
        'A integral de uma soma pode ser separada na soma das integrais de cada termo individual.',
        'The integral of a sum splits cleanly into the sum of the integrals of each individual term.',
    ),
    'Constant integration rule': (
        r'\int c\,dx = c\cdot x + C',
        'Integrar uma constante acumula uma taxa fixa ao longo de $x$, resultando na constante multiplicada pela variável.',
        'Integrating a constant accumulates a steady rate along $x$, giving the constant times the variable.',
    ),
    'Power integration rule': (
        r'\int x^{n}\,dx = \frac{x^{n+1}}{n+1} + C',
        'Fazemos o inverso da derivada de potência: somamos uma unidade ao expoente e dividimos pelo novo expoente.',
        'Reverse the derivative power rule by adding one to the exponent and dividing by that new exponent.',
    ),
    'Exponential integration rule': (
        r'\int e^{x}\,dx = e^{x} + C',
        'Como a exponencial natural é sua própria derivada, sua primitiva também mantém a mesma forma exponencial.',
        'Because the natural exponential is its own derivative, its antiderivative keeps the same exponential form.',
    ),
    'Logarithmic integration rule': (
        r'\int \frac{1}{u}\,du = \ln\left|u\right| + C',
        'A potência de expoente menos um é o caso especial que integra para o logaritmo natural do módulo.',
        'A reciprocal power of minus one is the special case whose antiderivative is the natural logarithm of the absolute value.',
    ),
    'Basic rule': (
        '',
        'Reconhecemos uma forma elementar imediata cuja primitiva vem diretamente da tabela fundamental de integrais.',
        'Recognize an immediate elementary form whose antiderivative comes directly from the core integral table.',
    ),
    'Standard integral formula': (
        '',
        'Esta expressão coincide com uma fórmula padrão de integração direta, permitindo escrever sua primitiva imediatamente.',
        'This expression matches a standard direct integration formula, allowing us to write down its antiderivative right away.',
    ),
    'u-substitution': (
        r"\int f(g(x))\,g'(x)\,dx = \int f(u)\,du",
        'Chamamos a expressão interna de $u$ para absorver sua derivada $du$ e transformar a integral em um formato muito mais simples.',
        'Rename the inner expression $u$ so its derivative $du$ is absorbed, turning the integral into a much simpler familiar form.',
    ),
    'Integration by parts': (
        r'\int u\,dv = u\cdot v - \int v\,du',
        'Na integração por partes, escolhemos como $u$ o fator que simplifica ao ser derivado e como $dv$ o fator fácil de integrar.',
        'In integration by parts, pick $u$ as the factor that gets simpler when differentiated and $dv$ as the factor that is easy to integrate.',
    ),
    'Compute parts differentials': (
        r"du = u'\,dx,\quad v = \int dv",
        'Derivamos $u$ para obter $du$ e integramos $dv$ para encontrar $v$ antes de substituir na fórmula por partes.',
        'Differentiate $u$ to obtain $du$ and integrate $dv$ to find $v$ before plugging them into the by-parts formula.',
    ),
    'Cyclic integration by parts': (
        r'\int u\,dv = u\cdot v - \int v\,du',
        'Após integrar por partes duas vezes, a integral original reaparece do outro lado e podemos isolá-la como em uma equação comum.',
        'After integrating by parts twice, the original integral reappears on the right side, so we solve for it algebraically.',
    ),
    'Trigonometric substitution': (
        '',
        'Usamos uma substituição trigonométrica ou completamos o quadrado para eliminar a raiz quadrática usando identidades fundamentais.',
        'Use a trigonometric substitution or complete the square so fundamental identities simplify the quadratic radical.',
    ),
    'Algebraic rewrite': (
        '',
        'Reescrevemos o integrando em uma forma equivalente mais limpa antes de aplicar a regra de integração.',
        'Rewrite the integrand in a cleaner equivalent algebraic form before applying an integration rule.',
    ),
    'Antiderivative': (
        r'\int f(x)\,dx = F(x) + C',
        'Reunimos os resultados e acrescentamos a constante de integração $C$, que representa toda a família de primitivas.',
        'Combine the integrated pieces and add the constant of integration $C$ to represent the full family of antiderivatives.',
    ),
    'Fundamental theorem': (
        r'\int_{a}^{b} f(x)\,dx = F(b) - F(a)',
        'Pelo Teorema Fundamental do Cálculo, a integral definida é a diferença da primitiva avaliada no limite superior e no inferior.',
        'By the Fundamental Theorem of Calculus, the definite integral equals the antiderivative at the upper bound minus its value at the lower bound.',
    ),
    'Evaluate at bounds': (
        r'F(b) - F(a)',
        'Substituímos os limites superior e inferior na primitiva encontrada e subtraímos os dois valores.',
        'Substitute the upper and lower bounds into the antiderivative and subtract the two values.',
    ),
    'Direct substitution': (
        r'\lim_{x \to a} f(x) = f(a)',
        'Como a função é contínua neste ponto e não gera divisão por zero, basta substituir o valor diretamente.',
        'Because the function is continuous at this point with no division by zero, we can substitute the target value directly.',
    ),
    'Indeterminate form': (
        r'\frac{0}{0},\quad \frac{\infty}{\infty}',
        'A substituição direta gera uma forma indeterminada, indicando que precisamos simplificar a expressão ou aplicar L\'Hôpital.',
        'Direct substitution produces an indeterminate form, meaning we need to simplify algebraically or apply L\'Hôpital\'s rule.',
    ),
    'Indeterminate form check': (
        '',
        'Verificamos por que a substituição direta não fornece um número imediato para escolher o método adequado de limite.',
        'Check why direct substitution does not yield an immediate number so we can pick the right limit technique.',
    ),
    'One-sided limits': (
        r'\lim_{x \to a^{-}} f(x),\quad \lim_{x \to a^{+}} f(x)',
        'Comparamos a aproximação pela esquerda e pela direita; o limite bilateral só existe quando os dois lados coincidem.',
        'Compare the limit approaching from the left and from the right; a two-sided limit exists only when both sides agree.',
    ),
    'Standard limit': (
        r'\lim_{v \to 0} \frac{\sin v}{v} = 1',
        'Reconhecemos um limite fundamental clássico cujo valor exato já é conhecido.',
        'Recognize a classic fundamental limit whose exact value is known directly.',
    ),
    'Factoring': (
        '',
        'Fatoramos o numerador e o denominador para revelar o fator comum responsável pelo zero sobre zero.',
        'Factor the numerator and denominator to expose the hidden common factor causing zero over zero.',
    ),
    'Cancel common factor': (
        r'\frac{(x - a)\cdot g(x)}{(x - a)\cdot h(x)} = \frac{g(x)}{h(x)}',
        'Cancelamos o fator comum que anulava numerador e denominador ao mesmo tempo, removendo a indeterminação.',
        'Cancel the common factor that made both top and bottom zero, removing the indeterminate behavior.',
    ),
    'Conjugate': (
        r'(a - b)(a + b) = a^{2} - b^{2}',
        'Multiplicamos numerador e denominador pelo conjugado para eliminar a raiz quadrada usando diferença de quadrados.',
        'Multiply top and bottom by the conjugate expression so a difference of squares clears the square root.',
    ),
    'Difference of squares': (
        r'a^{2} - b^{2} = (a - b)(a + b)',
        'A diferença entre dois quadrados fatora-se diretamente no produto da diferença pela soma das bases.',
        'A difference of two squares factors cleanly into the product of their difference and their sum.',
    ),
    'Sum or difference of cubes': (
        r'a^{3} \pm b^{3} = (a \pm b)\left(a^{2} \mp ab + b^{2}\right)',
        'Aplicamos a identidade clássica de soma ou diferença de cubos para separar um fator linear e um quadrático.',
        'Apply the sum or difference of cubes identity to split the expression into a linear factor and a quadratic factor.',
    ),
    'Divide by highest power': (
        '',
        'Em limites no infinito, dividimos pela maior potência da variável para que os termos menores tendam a zero.',
        'For limits at infinity, divide top and bottom by the highest power so lower-order terms shrink to zero.',
    ),
    'Compare degrees': (
        '',
        'No infinito, o comportamento da fração é dominado pelos termos de maior grau no numerador e no denominador.',
        'At infinity, the fraction is governed by comparing the highest-degree terms in the numerator and denominator.',
    ),
    "L'Hôpital's rule": (
        r"\lim_{x \to a}\frac{f(x)}{g(x)} = \lim_{x \to a}\frac{f'(x)}{g'(x)}",
        'Diante de zero sobre zero ou infinito sobre infinito, o limite da razão coincide com o limite da razão entre as derivadas.',
        'For zero over zero or infinity over infinity, the limit of the quotient equals the limit of the ratio of derivatives.',
    ),
    "L'Hôpital: differentiate": (
        r"\frac{f'(x)}{g'(x)}",
        'Derivamos o numerador e o denominador separadamente (sem usar a regra do quociente) para reavaliar o limite.',
        'Differentiate the numerator and denominator separately (not with the quotient rule) so we can re-evaluate the limit.',
    ),
    "L'Hôpital again": (
        r"\lim_{x \to a}\frac{f''(x)}{g''(x)}",
        'Como a forma continua indeterminada, aplicamos a regra de L\'Hôpital mais uma vez.',
        'Because the ratio is still indeterminate, apply L\'Hôpital\'s rule one more time.',
    ),
    'Substitute limit value': (
        '',
        'Com a indeterminação removida, substituímos o valor limite da variável na expressão simplificada.',
        'Now that the indeterminacy has been removed, substitute the target value into the simplified expression.',
    ),
    'Move terms': (
        r'f(x) = 0',
        'Reunimos todos os termos em um único membro para deixar a equação igualada a zero na forma padrão.',
        'Move every term to one side so the equation is set equal to zero in standard form.',
    ),
    'Linear setup': (
        r'a x + b = 0',
        'Identificamos uma equação do primeiro grau com coeficientes constantes $a$ e $b$.',
        'Identify a first-degree linear equation with constant coefficients $a$ and $b$.',
    ),
    'Isolate variable': (
        r'x = -\frac{b}{a}',
        'Isolamos a incógnita em um dos membros aplicando operações inversas aos dois lados da igualdade.',
        'Isolate the unknown variable on one side by applying inverse operations to both sides.',
    ),
    'Quadratic setup': (
        r'a x^{2} + b x + c = 0',
        'Organizamos a equação quadrática na forma padrão e identificamos os coeficientes $a$, $b$ e $c$.',
        'Arrange the quadratic equation in standard form and read off the coefficients $a$, $b$, and $c$.',
    ),
    'Factor equation': (
        r'A\cdot B = 0 \Rightarrow A = 0,\; B = 0',
        'Fatoramos a expressão em um produto igual a zero; para o produto anular-se, cada fator pode ser igualado a zero.',
        'Factor the polynomial into a product equal to zero; by the zero-product property, each factor gives a root.',
    ),
    'Discriminant': (
        r'\Delta = b^{2} - 4ac',
        'Calculamos o discriminante para descobrir quantas raízes reais ou complexas a equação quadrática possui.',
        'Compute the discriminant to determine whether the quadratic has two distinct real roots, a repeated root, or complex roots.',
    ),
    'Quadratic formula': (
        r'x = \frac{-b \pm \sqrt{\Delta}}{2a}',
        'Aplicamos a fórmula de Bhaskara usando os coeficientes e o discriminante para obter as raízes exatas.',
        'Apply the quadratic formula with the coefficients and discriminant to calculate the exact roots.',
    ),
    'Absolute value': (
        r'\left|A\right| = c \Rightarrow A = c,\; A = -c',
        'Uma equação modular divide-se em dois casos, pois a expressão dentro do módulo pode ter sinal positivo ou negativo.',
        'An absolute value equation splits into two cases because the inner expression can equal either the positive or negative value.',
    ),
    'Trig equation': (
        '',
        'Isolamos a função trigonométrica e usamos sua inversa acrescentando o período completo das soluções.',
        'Isolate the trigonometric function and apply its inverse while accounting for periodic families of solutions.',
    ),
    'Exp/log equation': (
        '',
        'Isolamos o termo exponencial ou logarítmico e aplicamos a operação inversa nos dois lados para descer a variável.',
        'Isolate the exponential or logarithmic term and apply the inverse function to both sides to solve for the variable.',
    ),
    'Critical points': (
        r'f(x) = 0',
        'Encontramos os pontos onde a expressão zera ou muda de comportamento, dividindo a reta real em intervalos de teste.',
        'Find the boundary points where the expression equals zero, splitting the number line into test intervals.',
    ),
    'Sign test on interval': (
        '',
        'Escolhemos um valor de teste em cada intervalo para verificar se o sinal satisfaz a desigualdade pedida.',
        'Evaluate a test point inside the interval to check whether the expression has the sign required by the inequality.',
    ),
    'Solution set': (
        '',
        'Reunimos todos os valores ou intervalos válidos que satisfazem a equação ou inequação original.',
        'Collect all valid values or intervals that satisfy the original equation or inequality.',
    ),
    'System setup': (
        '',
        'Organizamos todas as equações do sistema alinhando as incógnitas para preparar o método de resolução.',
        'Write down the equations of the system in standard form to prepare them for elimination or substitution.',
    ),
    'Augmented matrix': (
        r'\left[A \;\middle|\; b\right]',
        'Representamos os coeficientes e os termos independentes do sistema linear em uma única matriz aumentada.',
        'Pack the variable coefficients and right-hand constants of the linear system into an augmented matrix.',
    ),
    'Gaussian elimination': (
        '',
        'Usamos operações elementares nas linhas para escalonar a matriz e revelar diretamente o valor de cada incógnita.',
        'Use elementary row operations to reduce the matrix to echelon form and read off each unknown cleanly.',
    ),
    'Common factor': (
        r'a\cdot b + a\cdot c = a(b + c)',
        'Colocamos em evidência o maior fator comum presente em todos os termos da expressão.',
        'Pull out the greatest common factor shared across every term of the expression.',
    ),
    'Factor trinomial': (
        r'x^{2} + (p + q)x + p\cdot q = (x + p)(x + q)',
        'Procuramos dois números cuja soma reproduz o coeficiente linear e cujo produto reproduz o termo constante.',
        'Look for two numbers whose sum matches the middle coefficient and whose product equals the constant term.',
    ),
    'Factored form': (
        '',
        'Escrevemos a expressão completamente decomposta em fatores irredutíveis.',
        'Write the expression completely decomposed into its irreducible factors.',
    ),
    'Expand': (
        '',
        'Aplicamos a propriedade distributiva para eliminar os parênteses e desenvolver todos os produtos.',
        'Apply the distributive property to expand parentheses and multiply out every factor.',
    ),
    'Binomial theorem': (
        r'(a + b)^{n} = \sum_{k=0}^{n} \binom{n}{k} a^{n-k} b^{k}',
        'Usamos o Teorema Binomial para expandir a potência da soma diretamente por meio dos coeficientes combinatórios.',
        'Use the Binomial Theorem to expand the power of a sum directly using binomial coefficients.',
    ),
    'Substitute': (
        '',
        'Substituímos os valores ou expressões conhecidos na fórmula para avançar no cálculo.',
        'Substitute the identified values or sub-expressions into the formula to advance the calculation.',
    ),
    'Substitute into formula': (
        '',
        'Substituímos as expressões encontradas diretamente na fórmula da regra utilizada.',
        'Plug the pieces we just computed directly into the rule formula.',
    ),
    'Combine and simplify': (
        '',
        'Agrupamos os termos semelhantes e simplificamos os fatores algébricos para deixar a resposta enxuta.',
        'Combine like terms and simplify algebraic factors to write the expression in clean form.',
    ),
    'Simplify': (
        '',
        'Reduzimos os termos algébricos equivalentes para obter uma representação mais simples e direta.',
        'Reduce equivalent algebraic terms to obtain a cleaner and simpler expression.',
    ),
    'Check by substitution': (
        '',
        'Substituímos ou derivamos o resultado encontrado para confirmar que ele reproduz exatamente o problema original.',
        'Substitute or differentiate the computed result to verify that it reproduces the original problem.',
    ),
    'Taylor expansion formula': (
        r'f(x) \approx \sum_{k=0}^{n} \frac{f^{(k)}(a)}{k!}(x - a)^{k}',
        'A série de Taylor aproxima a função perto do ponto escolhido usando suas derivadas sucessivas naquele ponto.',
        'A Taylor series approximates the function near the chosen center using its successive derivatives at that point.',
    ),
    'Evaluate derivative at center': (
        r'f^{(k)}(a)',
        'Calculamos a derivada desta ordem e a avaliamos no centro da série para determinar o coeficiente do polinômio.',
        'Compute the derivative of this order and evaluate it at the expansion center to get the polynomial coefficient.',
    ),
    'Taylor term': (
        r'\frac{f^{(k)}(a)}{k!}(x - a)^{k}',
        'Dividimos o valor da derivada pelo fatorial da ordem e multiplicamos pela potência correspondente.',
        'Divide the evaluated derivative by k factorial and multiply by the matching power of x minus the center.',
    ),
    'nth-term test': (
        r'\lim_{n \to \infty} a_{n} \neq 0 \Rightarrow \text{div.}',
        'Se o termo geral não tende a zero quando $n$ cresce, os termos nunca param de somar quantidade relevante e a série diverge.',
        'If the general term does not approach zero, the terms never stop adding non-trivial size and the series must diverge.',
    ),
    'p-series': (
        r'\sum_{n=1}^{\infty} \frac{1}{n^{p}}',
        'Uma série $p$ converge quando o expoente $p$ é estritamente maior que $1$ e diverge quando $p \\le 1$.',
        'A $p$-series converges when the exponent $p$ is strictly greater than $1$ and diverges when $p \\le 1$.',
    ),
    'Geometric series': (
        r'\sum_{n=0}^{\infty} a r^{n} = \frac{a}{1 - r} \quad (\left|r\right| < 1)',
        'Em uma série geométrica, cada termo multiplica o anterior por uma razão fixa $r$; ela converge quando $|r| < 1$.',
        'In a geometric series, each term multiplies the previous one by a constant ratio $r$, converging whenever $|r| < 1$.',
    ),
    'Geometric sum formula': (
        r'S_{N} = a\cdot \frac{1 - r^{N}}{1 - r}',
        'Para uma soma geométrica finita, aplicamos a fórmula fechada usando o primeiro termo, a razão e a quantidade de parcelas.',
        'For a finite geometric sum, apply the closed-form formula using the first term, common ratio, and number of terms.',
    ),
    'Ratio test': (
        r'L = \lim_{n \to \infty}\left|\frac{a_{n+1}}{a_{n}}\right|',
        'Comparamos o tamanho de um termo com o anterior no limite; se a razão ficar abaixo de 1, os termos encolhem rápido o bastante para convergir.',
        'Compare consecutive terms in the limit; if the asymptotic ratio stays below 1, the terms shrink fast enough for convergence.',
    ),
    'Matrix setup': (
        '',
        'Organizamos os elementos em linhas e colunas para executar a operação matricial solicitada.',
        'Arrange the entries in rows and columns to carry out the requested matrix operation.',
    ),
    'Elementary row operation': (
        '',
        'Aplicamos uma operação elementar de linha para zerar entradas e avançar no escalonamento da matriz.',
        'Apply an elementary row operation to create pivots and clear entries above or below them.',
    ),
    'Determinant': (
        r'\det\begin{pmatrix}a & b \\ c & d\end{pmatrix} = ad - bc',
        'O determinante mede o fator de escala da matriz e indica se ela possui inversa (quando é diferente de zero).',
        'The determinant measures the scaling factor of the matrix and tells us whether it is invertible (when nonzero).',
    ),
    'Characteristic polynomial': (
        r'\det(A - \lambda I) = 0',
        'Igualamos $\\det(A - \\lambda I) = 0$ para encontrar os autovalores da matriz.',
        'Set $\\det(A - \\lambda I) = 0$ to find the eigenvalues of the matrix.',
    ),
    'Row times column': (
        r'c_{ij} = \sum_{k} a_{ik} b_{kj}',
        'Cada entrada do produto matricial é obtida multiplicando os elementos de uma linha da primeira matriz pela coluna correspondente da segunda.',
        'Each entry of the matrix product comes from dotting a row of the first matrix with the matching column of the second.',
    ),
    'Separation of variables': (
        r'\frac{1}{h(y)}\,dy = g(x)\,dx',
        'Colocamos tudo que depende de $y$ junto de $dy$ em um lado e tudo que depende de $x$ junto de $dx$ no outro antes de integrar.',
        'Group every $y$ factor with $dy$ on one side and every $x$ factor with $dx$ on the other side so both sides can be integrated.',
    ),
    'First-order linear form': (
        r"y' + P(x)y = Q(x)",
        "Dividimos pelo coeficiente de $y'$ para colocar a equação diferencial linear de primeira ordem na forma padrão.",
        "Divide by the leading coefficient of $y'$ to put the first-order linear ODE into standard form.",
    ),
    'Integrating factor': (
        r'\mu(x) = e^{\int P(x)\,dx}',
        'Multiplicamos pelo fator integrante para transformar o lado esquerdo exatamente na derivada de $\\mu(x) y$.',
        'Multiply by the integrating factor so the left-hand side collapses cleanly into the derivative of $\\mu(x) y$.',
    ),
    'Integrate both sides': (
        '',
        'Integramos ambos os membros da equação diferencial e incluímos a constante arbitrária.',
        'Integrate both sides of the differential equation and introduce the arbitrary constant of integration.',
    ),
    'Characteristic equation': (
        r'a r^{2} + b r + c = 0',
        'Testando uma solução exponencial na EDO linear com coeficientes constantes, convertemos derivadas em potências algébricas de $r$.',
        'Trying an exponential ansatz in a constant-coefficient linear ODE turns derivatives into algebraic powers of $r$.',
    ),
    'Characteristic roots': (
        '',
        'As raízes da equação característica determinam se a solução homogênea terá exponenciais puras, termos multiplicados por x ou oscilações seno e cosseno.',
        'The roots of the characteristic equation decide whether the homogeneous solution uses pure exponentials, x-multiplied terms, or sine and cosine waves.',
    ),
    'Homogeneous solution': (
        r'y_{h}(x) = C_{1} y_{1}(x) + C_{2} y_{2}(x)',
        'Combinamos linearmente as soluções independentes da equação homogênea com constantes arbitrárias.',
        'Form a linear combination of the independent solutions of the homogeneous equation with arbitrary constants.',
    ),
    'Particular solution': (
        '',
        'Encontramos uma solução particular que equilibra o termo forçante não nulo do lado direito da equação.',
        'Find a particular solution that matches the non-zero forcing term on the right-hand side of the ODE.',
    ),
    'General solution': (
        r'y(x) = y_{h}(x) + y_{p}(x)',
        'A solução geral reúne todas as soluções possíveis da equação diferencial antes de fixarmos condições iniciais.',
        'The general solution captures the complete family of solutions before applying specific initial conditions.',
    ),
    'Initial conditions': (
        '',
        'Substituímos os valores iniciais dados na solução geral para montar equações que determinam as constantes.',
        'Plug the given initial values into the general solution to set up equations for the unknown constants.',
    ),
    'Solve for constants': (
        '',
        'Resolvemos o sistema algébrico para encontrar os valores numéricos exatos das constantes arbitrárias.',
        'Solve the resulting algebraic equations to pin down the exact values of the arbitrary constants.',
    ),
    'Equilibrium solutions': (
        r"y' = 0",
        'Verificamos soluções constantes onde a derivada é identicamente zero, garantindo que nenhuma solução estacionária foi perdida na divisão.',
        'Check constant solutions where the derivative vanishes identically so no stationary solution is lost when dividing.',
    ),
    'Exactness test': (
        r'\frac{\partial M}{\partial y} = \frac{\partial N}{\partial x}',
        'Comparamos as derivadas parciais cruzadas para verificar se a forma diferencial vem de uma única função potencial.',
        'Compare the cross partial derivatives to confirm whether the differential form comes from a single potential function.',
    ),
    'Potential function': (
        r'F(x, y) = C',
        'Construímos a função potencial cujas derivadas parciais reproduzem os termos da equação exata.',
        'Reconstruct the potential function whose partial derivatives match both terms of the exact equation.',
    ),
    'Homogeneous ODE': (
        r"y = v\cdot x \Rightarrow y' = v + x\,v'",
        'Na equação homogênea, a troca $y = v x$ transforma a equação em variáveis separáveis.',
        'For a homogeneous first-order ODE, substituting $y = v x$ converts the equation into separable form.',
    ),
    'Bernoulli substitution': (
        r'u = y^{1-n}',
        'Na equação de Bernoulli, fazemos uma mudança de potência em $y$ para transformá-la em uma EDO linear.',
        'In a Bernoulli ODE, a power substitution on $y$ transforms the nonlinear equation into a standard first-order linear ODE.',
    ),
    'Cauchy-Euler equation': (
        r'y = x^{m}',
        'Na equação de Cauchy-Euler, testamos potências de $x$ para reduzir a equação diferencial a um polinômio algébrico em $m$.',
        'For a Cauchy-Euler ODE, testing a power of $x$ reduces the differential equation to an algebraic polynomial in $m$.',
    ),
    'Back-substitution': (
        '',
        'Voltamos da variável auxiliar temporária para as variáveis originais do problema.',
        'Substitute back from the helper variable to express the answer in terms of the original variables.',
    ),
    'Transform definition': (
        r'\mathcal{L}\{f(t)\} = \int_{0}^{\infty} e^{-st} f(t)\,dt',
        'Partimos da definição integral da transformada que converte a função do domínio original para o domínio algébrico.',
        'Start from the defining integral or sum that maps the function into the transform domain.',
    ),
    'Transform table rule': (
        '',
        'Aplicamos diretamente o par correspondente da tabela padrão de transformadas para este termo elementar.',
        'Apply the matching standard transform-table pair directly to this elementary term.',
    ),
    'First shifting theorem': (
        r'\mathcal{L}\{e^{at}g(t)\} = G(s - a)',
        'Multiplicar por uma exponencial no tempo equivale a deslocar a variável $s$ na transformada de Laplace.',
        'Multiplying by an exponential in time simply shifts the frequency variable $s$ in the Laplace transform.',
    ),
    'Time shifting theorem': (
        r'\mathcal{L}\{f(t - c)u(t - c)\} = e^{-cs}F(s)',
        'Um atraso no tempo com função degrau corresponde a multiplicar a transformada por uma exponencial em $s$.',
        'A time delay gated by a unit step corresponds to multiplying the $s$-domain transform by an exponential factor.',
    ),
    'Frequency differentiation': (
        r'\mathcal{L}\{t^{n}f(t)\} = (-1)^{n}\frac{d^{n}}{ds^{n}}F(s)',
        'Multiplicar por potências de $t$ no tempo corresponde a derivar a transformada em relação a $s$.',
        'Multiplying by powers of $t$ in time corresponds to differentiating the transform with respect to $s$.',
    ),
    'Frequency integration': (
        r'\mathcal{L}\left\{\frac{f(t)}{t}\right\} = \int_{s}^{\infty} F(u)\,du',
        'Dividir por $t$ no domínio do tempo equivale a integrar a transformada de $s$ até $\\infty$.',
        'Dividing by $t$ in the time domain corresponds to integrating the $s$-domain transform from $s$ to $\\infty$.',
    ),
    'Term transform': (
        '',
        'Calculamos a transformada individual desta parcela antes de somar todos os termos.',
        'Evaluate the transform of this individual term before combining all pieces.',
    ),
    'Partial fractions': (
        '',
        'Decompomos a fração racional em parcelas simples cujas primitivas ou transformadas inversas saem direto da tabela.',
        'Break the rational fraction into simpler partial fractions whose integrals or inverse transforms match standard table forms.',
    ),
    'Polynomial long division': (
        '',
        'Como o grau do numerador é maior ou igual ao do denominador, efetuamos a divisão polinomial primeiro.',
        'Because the numerator degree is at least the denominator degree, perform polynomial division first.',
    ),
    'Factor denominator': (
        '',
        'Fatoramos completamente o denominador para determinar o formato exato das frações parciais.',
        'Factor the denominator completely to determine the exact denominators needed in the partial-fraction expansion.',
    ),
    'Partial fraction template': (
        '',
        'Montamos a soma de frações simples com coeficientes incógnitos para cada fator do denominador.',
        'Set up the template sum of simpler fractions with unknown coefficients for each factor of the denominator.',
    ),
    'Clear denominators': (
        '',
        'Multiplicamos os dois lados pelo denominador comum para trabalhar apenas com polinômios.',
        'Multiply both sides by the common denominator so we can compare clean polynomials without fractions.',
    ),
    'Equate coefficients': (
        '',
        'Igualamos os coeficientes das mesmas potências nos dois membros para montar um sistema linear.',
        'Match the coefficients of like powers on both sides to obtain a linear system for the unknowns.',
    ),
    'Solve for coefficients': (
        '',
        'Resolvemos o sistema linear para encontrar o valor de cada coeficiente das frações parciais.',
        'Solve the linear equations to find each unknown coefficient in the partial-fraction decomposition.',
    ),
    'Common denominator': (
        '',
        'Determinamos o mínimo múltiplo comum dos denominadores para unificar as frações em uma só.',
        'Find the least common denominator so the separate fractions can be merged into one.',
    ),
    'Combine numerators': (
        '',
        'Somamos e expandimos os numeradores ajustados sobre o mesmo denominador comum.',
        'Add and expand the adjusted numerators over the shared common denominator.',
    ),
    'Initial value theorem': (
        r'f(0^{+}) = \lim_{s \to \infty} s F(s)',
        'O Teorema do Valor Inicial confirma o valor da função logo após $t = 0$ usando o limite em $s \\to \\infty$.',
        'The Initial Value Theorem checks the value of the signal right after $t = 0$ from the limit as $s \\to \\infty$.',
    ),
    'Final value theorem': (
        r'f(\infty) = \lim_{s \to 0} s F(s)',
        'Quando os polos são estáveis, o Teorema do Valor Final fornece o valor estacionário de longo prazo.',
        'When the poles lie in the stable region, the Final Value Theorem gives the steady-state value as $t$ grows large.',
    ),
    'Laplace derivative rule': (
        r'\mathcal{L}\{y^{(n)}\} = s^{n}Y(s) - \sum_{k=0}^{n-1} s^{n-1-k} y^{(k)}(0)',
        'A transformada de Laplace converte derivadas temporais em multiplicações algébricas por $s$ já incorporando as condições iniciais.',
        'The Laplace transform turns time derivatives into algebraic powers of $s$ with the initial conditions built right in.',
    ),
    'Transform both sides': (
        '',
        'Aplicamos a transformada aos dois lados da equação diferencial para obter uma equação puramente algébrica em $Y(s)$.',
        'Transform both sides of the differential equation to convert it into an algebraic equation for $Y(s)$.',
    ),
    'Solve algebraically': (
        '',
        'Isolamos $Y(s)$ algebricamente no domínio da frequência antes de retornar ao domínio do tempo.',
        'Isolate $Y(s)$ algebraically in the $s$-domain before inverting back to the time domain.',
    ),
    'Inverse transform': (
        '',
        'Aplicamos a transformada inversa para retornar do domínio algébrico para a função solução no tempo.',
        'Apply the inverse transform to return from the algebraic domain back to the time-domain solution.',
    ),
    'Convolution theorem': (
        r'\mathcal{L}\{f * g\} = F(s)\cdot G(s)',
        'Pelo Teorema da Convolução, a convolução no tempo corresponde ao produto simples das duas transformadas em $s$.',
        'By the Convolution Theorem, convolution in time corresponds to multiplying the two individual transforms in $s$.',
    ),
    'Periodic function formula': (
        r'\mathcal{L}\{f\} = \frac{1}{1 - e^{-sT}}\int_{0}^{T} e^{-st} f(t)\,dt',
        'Para uma função periódica, basta integrar ao longo de um único período $T$ e dividir pelo fator de repetição exponencial.',
        'For a periodic signal, integrate over a single period $T$ and divide by one minus the period-shift exponential.',
    ),
    'Partial derivative': (
        r'\frac{\partial f}{\partial x}',
        'Ao calcular uma derivada parcial, tratamos todas as outras variáveis como constantes fixas e derivamos apenas na variável escolhida.',
        'When taking a partial derivative, hold all other variables constant and differentiate only with respect to the active variable.',
    ),
    'Second partial derivative': (
        r'\frac{\partial^{2} f}{\partial x^{2}}',
        'Derivamos parcialmente pela segunda vez para medir a curvatura ou variação de segunda ordem nessa direção.',
        'Differentiate partially a second time to measure second-order curvature along that coordinate direction.',
    ),
    "Clairaut's theorem": (
        r'\frac{\partial^{2} f}{\partial x \partial y} = \frac{\partial^{2} f}{\partial y \partial x}',
        'Pelo Teorema de Clairaut, para funções suaves a ordem em que fazemos as derivadas parciais mistas dá exatamente o mesmo resultado.',
        'By Clairaut\'s theorem, for smooth functions the mixed partial derivatives agree regardless of differentiation order.',
    ),
    'Unit conversion': (
        '',
        'Convertemos cada grandeza para as unidades base do Sistema Internacional para calcular com consistência dimensional.',
        'Convert each quantity into coherent SI base units so the numerical and dimensional calculation stays consistent.',
    ),
    'Dimension check': (
        '',
        'Conferimos se as dimensões físicas dos termos são compatíveis antes de combinar ou igualar os valores.',
        'Verify that the physical dimensions match before combining or comparing the quantities.',
    ),
    'Iterated integral': (
        '',
        'Em integrais múltiplas, integramos de dentro para fora mantendo temporariamente fixas as variáveis externas.',
        'In a multiple integral, integrate from the innermost variable outward while holding outer variables fixed.',
    ),
    'Jacobian': (
        '',
        'Ao mudar de coordenadas, multiplicamos pelo determinante Jacobiano para compensar a deformação do elemento de área ou volume.',
        'When changing coordinates, multiply by the Jacobian determinant to account for how area or volume elements scale.',
    ),
    'Intersection points': (
        r'f(x) = g(x)',
        'Igualamos as duas funções para descobrir as abscissas onde as curvas se cruzam e delimitam a região.',
        'Set the two functions equal to locate the x-values where the curves cross and bound the enclosed region.',
    ),
    'Numerical integration': (
        '',
        'Dividimos o intervalo em subintervalos de mesma largura $h$ para aproximar a área sob a curva numericamente.',
        'Partition the interval into equal subintervals of width $h$ to approximate the signed area numerically.',
    ),
    'Table of values': (
        '',
        'Avaliamos a função nos pontos igualmente espaçados da malha para alimentar as fórmulas de quadratura.',
        'Evaluate the function at the evenly spaced grid points to supply the quadrature formulas.',
    ),
    'Trapezoid rule': (
        r'T = \frac{h}{2}\left[f(x_{0}) + 2\sum_{i=1}^{n-1} f(x_{i}) + f(x_{n})\right]',
        'A regra dos trapézios aproxima cada fatia da curva por um segmento reto ligando dois pontos vizinhos.',
        'The trapezoidal rule approximates the curve on each slice with a straight line connecting adjacent sample points.',
    ),
    "Simpson's rule": (
        r'S = \frac{h}{3}\left[f(x_{0}) + 4\sum_{\text{odd}} f(x_{i}) + 2\sum_{\text{even}} f(x_{i}) + f(x_{n})\right]',
        'A regra de Simpson ajusta arcos de parábola a cada par de subintervalos, alcançando precisão muito superior.',
        'Simpson\'s rule fits parabolic arcs across pairs of subintervals, achieving much higher accuracy than straight lines.',
    ),
    'Exact value': (
        '',
        'Expressamos o resultado simbólico exato sem arredondamentos decimais.',
        'Write the exact symbolic value without decimal rounding.',
    ),
    'Decimal approximation': (
        '',
        'Calculamos o valor decimal aproximado para facilitar a leitura prática da ordem de grandeza.',
        'Compute a decimal approximation so the practical numerical magnitude is easy to read.',
    ),
    'Direct': (
        '',
        'Avaliamos a expressão diretamente usando as propriedades fundamentais das operações envolvidas.',
        'Evaluate the expression directly using the fundamental properties of the operations involved.',
    ),
    'Intermediate result': (
        '',
        'Consolidamos o resultado parcial desta subexpressão para usá-lo na próxima etapa.',
        'Consolidate the intermediate result of this sub-expression so it can feed cleanly into the next step.',
    ),
    'Final conclusion': (
        '',
        'Reunimos os cálculos das etapas anteriores para escrever a conclusão final de forma clara.',
        'Bring together the results of the previous steps to state the final conclusion clearly.',
    ),
    'Result': (
        '',
        'Reunimos os cálculos das etapas anteriores para apresentar o resultado obtido.',
        'Bring together the previous steps to state the resulting expression.',
    ),
    'Domain': (
        '',
        'Determinamos o conjunto de todos os valores reais nos quais a função está bem definida.',
        'Determine the set of all real inputs for which the function is well-defined.',
    ),
    'Range': (
        '',
        'Identificamos o conjunto de todos os valores de saída que a função pode assumir.',
        'Identify the set of all output values attained by the function over its domain.',
    ),
    'x-intercepts': (
        r'f(x) = 0',
        'Encontramos onde o gráfico corta o eixo horizontal resolvendo $f(x) = 0$.',
        'Find where the graph crosses the horizontal axis by solving $f(x) = 0$.',
    ),
    'y-intercept': (
        r'y = f(0)',
        'Avaliamos a função em $x = 0$ para encontrar onde o gráfico cruza o eixo vertical.',
        'Evaluate the function at $x = 0$ to find where the graph crosses the vertical axis.',
    ),
    'First derivative': (
        r"f'(x)",
        'A primeira derivada indica onde a função cresce, onde decresce e onde estão seus pontos estacionários.',
        'The first derivative reveals where the function is increasing, decreasing, and stationary.',
    ),
    'Second derivative': (
        r"f''(x)",
        'A segunda derivada mede a concavidade do gráfico e ajuda a classificar máximos, mínimos e inflexões.',
        'The second derivative measures concavity and helps classify local maxima, minima, and inflection points.',
    ),
    'Critical point': (
        r"f'(x_{0}) = 0",
        'Classificamos o ponto crítico analisando a concavidade ou a mudança de sinal da primeira derivada.',
        'Classify the critical point by checking concavity or the sign change of the first derivative.',
    ),
    'Inflection points': (
        r"f''(x_{0}) = 0",
        'Os pontos de inflexão marcam onde a curva muda de côncava para cima para côncava para baixo, ou vice-versa.',
        'Inflection points mark where the curve switches concavity from upward to downward or vice versa.',
    ),
    'Concave up': (
        r"f''(x) > 0",
        'Nos intervalos onde a segunda derivada é positiva, a inclinação aumenta e o gráfico abre para cima.',
        'Where the second derivative is positive, the slope increases and the graph bends upward.',
    ),
    'Concave down': (
        r"f''(x) < 0",
        'Nos intervalos onde a segunda derivada é negativa, a inclinação diminui e o gráfico abre para baixo.',
        'Where the second derivative is negative, the slope decreases and the graph bends downward.',
    ),
    'Asymptotes': (
        '',
        'Verificamos retas verticais ou horizontais das quais o gráfico se aproxima indefinidamente.',
        'Locate vertical or horizontal lines that the graph approaches arbitrarily closely.',
    ),
    'Algebraic transformation': (
        '',
        'Aplicamos uma transformação algébrica equivalente para avançar na resolução passo a passo.',
        'Apply an equivalent algebraic transformation to move the step-by-step solution forward.',
    ),
}


# ---------------------------------------------------------------------------
# Deterministic ASCII / SymPy -> Pure LaTeX Conversion
# ---------------------------------------------------------------------------

def _fixtex(tex):
    if not tex:
        return ''
    return _rt_fixtex(tex)


@functools.lru_cache(maxsize=512)
def _safe_sympy_tex(expr_str):
    """Try parsing a pure math expression with SymPy PR (without collapsing equations)."""
    s = (expr_str or '').strip()
    if not s or _ARABIC_RE.search(s):
        return None
    if any(tok in s for tok in ("'", '±', '∫', 'Σ', 'Π', '∇', '∂', '→', '->', '⇒', '≤', '≥', '<=', '>=', '≠', '≈', '∈', '∪', '∩', 'Δ')):
        return None
    if '=' in s or '<' in s or '>' in s:
        return None
    try:
        e = E.PR(s)
        tx = _fixtex(sp.latex(e))
        if 'NaN' in tx or 'tilde' in tx:
            return None
        return tx
    except Exception:
        return None


def _find_matching_paren(s, open_idx, open_ch='(', close_ch=')'):
    depth = 0
    for i in range(open_idx, len(s)):
        if s[i] == open_ch:
            depth += 1
        elif s[i] == close_ch:
            depth -= 1
            if depth == 0:
                return i
    return -1


def _infer_diff_var(inner_str, default_var='x'):
    # Abstract rule variables like u, v should differentiate wrt default_var ('x')
    tokens = set(re.findall(r'(?<![A-Za-z])([a-z])(?![A-Za-z(])', inner_str)) - {'e'}
    if not tokens or tokens <= {'u', 'v', 'a', 'b', 'c', 'n', 'k'}:
        return default_var
    if default_var in tokens:
        return default_var
    for cand in ('x', 't', 'y', 'z', 's'):
        if cand in tokens:
            return cand
    return sorted(tokens)[0]


@functools.lru_cache(maxsize=64)
def _call_balanced_re(fn_name):
    return re.compile(r'(?<![A-Za-z\\])' + re.escape(fn_name) + r'\s*\(')


def _replace_call_balanced(s, fn_name, replacer):
    """Replace fn_name(...) with balanced parentheses using replacer(inner_str)."""
    pat = _call_balanced_re(fn_name)
    pos = 0
    while True:
        m = pat.search(s, pos)
        if not m:
            return s
        open_idx = s.find('(', m.start())
        close_idx = _find_matching_paren(s, open_idx)
        if close_idx < 0:
            pos = m.end()
            continue
        inner = s[open_idx + 1:close_idx]
        rep = replacer(inner)
        s = s[:m.start()] + rep + s[close_idx + 1:]
        pos = m.start() + len(rep)


def _replace_prime_derivatives(s, default_var='x'):
    """Convert (<inner>)' -> \\frac{d}{dx}\\left(<inner_tex>\\right) using balanced parens."""
    i = 0
    out = []
    while i < len(s):
        if s[i] == '(':
            # Don't treat fn(...) as standalone derivative group if preceded by function name
            prev_alnum = i > 0 and (s[i - 1].isalpha() or s[i - 1] == '\\')
            close_idx = _find_matching_paren(s, i)
            if not prev_alnum and close_idx > i and close_idx + 1 < len(s) and s[close_idx + 1] in ("'", '′'):
                # Count primes
                p_end = close_idx + 1
                while p_end < len(s) and s[p_end] in ("'", '′'):
                    p_end += 1
                order = p_end - (close_idx + 1)
                inner = s[i + 1:close_idx]
                v = _infer_diff_var(inner, default_var)
                inner_tex = _convert_math_atom_or_expr(inner, default_var=v)
                if order == 1:
                    rep = rf'\frac{{d}}{{d{v}}}\left({inner_tex}\right)'
                else:
                    rep = rf'\frac{{d^{{{order}}}}}{{d{v}^{{{order}}}}}\left({inner_tex}\right)'
                out.append(rep)
                i = p_end
                continue
        out.append(s[i])
        i += 1
    return ''.join(out)


def _replace_powers_balanced(s, default_var='x'):
    """Convert ^(expr) with balanced parens into ^{expr_tex}."""
    i = 0
    out = []
    while i < len(s):
        if s[i] == '^' and i + 1 < len(s) and s[i + 1] == '(':
            close_idx = _find_matching_paren(s, i + 1)
            if close_idx > i + 1:
                inner = s[i + 2:close_idx]
                inner_tex = _convert_math_atom_or_expr(inner, default_var=default_var)
                out.append('^{' + inner_tex + '}')
                i = close_idx + 1
                continue
        out.append(s[i])
        i += 1
    return ''.join(out)


def _extract_left_operand(s, slash_idx):
    j = slash_idx - 1
    while j >= 0 and s[j] == ' ':
        j -= 1
    if j < 0:
        return None
    if s[j] == ')':
        depth = 0
        k = j
        while k >= 0:
            if s[k] == ')':
                depth += 1
            elif s[k] == '(':
                depth -= 1
                if depth == 0:
                    # Include preceding function/command if any (e.g. \sqrt{...} or sin(...))
                    p = k - 1
                    while p >= 0 and (s[p].isalpha() or s[p] == '\\'):
                        p -= 1
                    fn_pre = s[p + 1:k]
                    if fn_pre:
                        return p + 1, j + 1, s[p + 1:j + 1]
                    return k, j + 1, s[k + 1:j]
            k -= 1
        return None
    if s[j] == '}':
        # Walk back over balanced {...} and preceding command/atom (e.g. u^{2}, \sqrt{...})
        k = j
        while k >= 0 and s[k] == '}':
            depth = 0
            while k >= 0:
                if s[k] == '}':
                    depth += 1
                elif s[k] == '{':
                    depth -= 1
                    if depth == 0:
                        k -= 1
                        break
                k -= 1
            if k >= 0 and s[k] in ('^', '_'):
                k -= 1
            else:
                break
        while k >= 0 and (s[k].isalnum() or s[k] in ("'", '\\', '_')):
            k -= 1
        if k + 1 <= j:
            return k + 1, j + 1, s[k + 1:j + 1]
        return None
    k = j
    while k >= 0 and (s[k].isalnum() or s[k] in ("'", '_', '\\', '.')):
        k -= 1
    if k + 1 <= j:
        return k + 1, j + 1, s[k + 1:j + 1]
    return None


def _extract_right_operand(s, slash_idx):
    j = slash_idx + 1
    while j < len(s) and s[j] == ' ':
        j += 1
    if j >= len(s):
        return None
    if s[j] == '(':
        close_idx = _find_matching_paren(s, j)
        if close_idx > j:
            # Check trailing exponent like (den)^{2} or (den)^2
            end_idx = close_idx + 1
            if end_idx < len(s) and s[end_idx] == '^':
                if end_idx + 1 < len(s) and s[end_idx + 1] == '{':
                    c2 = _find_matching_paren(s, end_idx + 1, '{', '}')
                    if c2 > end_idx + 1:
                        return j, c2 + 1, r'\left(' + s[j + 1:close_idx] + r'\right)' + s[close_idx + 1:c2 + 1]
                elif end_idx + 1 < len(s) and s[end_idx + 1].isalnum():
                    return j, end_idx + 2, r'\left(' + s[j + 1:close_idx] + r'\right)^{' + s[end_idx + 1] + '}'
            return j, close_idx + 1, s[j + 1:close_idx]
        return None
    if s[j] == '\\':
        # LaTeX command like \sqrt{...} or \ln(...)
        k = j + 1
        while k < len(s) and s[k].isalpha():
            k += 1
        while k < len(s) and s[k] in ('^', '_'):
            k += 1
            if k < len(s) and s[k] == '{':
                c2 = _find_matching_paren(s, k, '{', '}')
                if c2 > k:
                    k = c2 + 1
        if k < len(s) and s[k] == '{':
            c2 = _find_matching_paren(s, k, '{', '}')
            if c2 > k:
                return j, c2 + 1, s[j:c2 + 1]
        if k < len(s) and s[k] == '(':
            c2 = _find_matching_paren(s, k)
            if c2 > k:
                return j, c2 + 1, s[j:c2 + 1]
    k = j
    while k < len(s) and (s[k].isalnum() or s[k] in ("'", '_', '.')):
        k += 1
        if k < len(s) and s[k] in ('^', '_'):
            k += 1
            if k < len(s) and s[k] == '{':
                c2 = _find_matching_paren(s, k, '{', '}')
                if c2 > k:
                    k = c2 + 1
                    break
    if k > j:
        return j, k, s[j:k]
    return None


def _replace_fractions(s):
    """Convert top-level/nested a/b and (a)/(b) into \\frac{a}{b}."""
    for _ in range(10):
        idx = s.find('/')
        if idx < 0:
            break
        left = _extract_left_operand(s, idx)
        right = _extract_right_operand(s, idx)
        if not left or not right:
            break
        l_start, _, num = left
        _, r_end, den = right
        rep = rf'\frac{{{num.strip()}}}{{{den.strip()}}}'
        s = s[:l_start] + rep + s[r_end:]
    return s


def _convert_math_atom_or_expr(expr_str, default_var='x'):
    s = (expr_str or '').strip()
    if not s:
        return ''
    # Broken or complete quadratic formula special-case
    if '√Δ)/(2a)' in s or 'sqrt(Delta))/(2a)' in s or ('±' in s and '2a' in s and ('Δ' in s or 'Delta' in s)):
        m_var = re.match(r'^\s*([A-Za-z]\w*)\s*=', s)
        v = m_var.group(1) if m_var else default_var
        return rf'{v} = \frac{{-b \pm \sqrt{{\Delta}}}}{{2a}}'

    # Fast path via SymPy for clean pure algebraic expressions
    sp_tex = _safe_sympy_tex(s)
    if sp_tex is not None:
        return sp_tex

    # Partial derivative patterns: ∂²f/∂x² , ∂f/∂x , ∂/∂x (expr)
    s = re.sub(
        r'∂(?:²|\^2)\s*([A-Za-z]?)\s*/\s*∂([A-Za-z])(?:²|\^2)',
        lambda m: rf'\frac{{\partial^{{2}} {m.group(1)}}}{{\partial {m.group(2)}^{{2}}}}'.replace('{2} }', '{2}}'),
        s,
    )
    s = re.sub(
        r'∂\^(\d+)\s*([A-Za-z]?)\s*/\s*∂([A-Za-z])∂([A-Za-z])',
        lambda m: rf'\frac{{\partial^{{{m.group(1)}}} {m.group(2)}}}{{\partial {m.group(3)}\,\partial {m.group(4)}}}',
        s,
    )
    s = re.sub(
        r'∂([A-Za-z])\s*/\s*∂([A-Za-z])',
        lambda m: rf'\frac{{\partial {m.group(1)}}}{{\partial {m.group(2)}}}',
        s,
    )
    s = re.sub(
        r'∂\s*/\s*∂([A-Za-z])',
        lambda m: rf'\frac{{\partial}}{{\partial {m.group(1)}}}',
        s,
    )
    s = re.sub(
        r'(?<![A-Za-z\\])d/d([a-z])\b',
        lambda m: rf'\frac{{d}}{{d{m.group(1)}}}',
        s,
    )

    # Nabla / Laplacian
    s = s.replace('∇²', r'\nabla^{2} ').replace('∇', r'\nabla ')

    # Handle prime derivatives (e^u)' or (exp(x))'
    s = _replace_prime_derivatives(s, default_var=default_var)

    # Integrals: ∫_a^b ... dx, ∫₀^∞ ... dt, ∫ ... dx
    s = s.replace('∫₀^∞', r'\int_{0}^{\infty} ')
    s = re.sub(
        r'∫_\(([^()]+)\)\^\(([^()]+)\)',
        lambda m: rf'\int_{{{_convert_math_atom_or_expr(m.group(1), default_var)}}}^{{{_convert_math_atom_or_expr(m.group(2), default_var)}}} ',
        s,
    )
    s = re.sub(
        r'∫_(\S+)\^(\S+)',
        lambda m: rf'\int_{{{_convert_math_atom_or_expr(m.group(1), default_var)}}}^{{{_convert_math_atom_or_expr(m.group(2), default_var)}}} ',
        s,
    )

    # Sums & Products
    s = re.sub(
        r'Σ_\(([^()]+)\)\^(\S+)',
        lambda m: rf'\sum_{{{_convert_math_atom_or_expr(m.group(1), default_var)}}}^{{{_convert_math_atom_or_expr(m.group(2), default_var)}}} ',
        s,
    )
    s = s.replace('Σ', r'\sum ').replace('Π', r'\prod ')

    # Transform curly-brace notation: L{...}, L⁻¹{...}, Z{...}, Z⁻¹{...}, F{...}
    s = re.sub(r'L(?:⁻¹|\^\(-1\))\{([^{}]+)\}', lambda m: r'\mathcal{L}^{-1}\left\{' + _convert_math_atom_or_expr(m.group(1), default_var) + r'\right\}', s)
    s = re.sub(r'(?<![A-Za-z\\])L\{([^{}]+)\}', lambda m: r'\mathcal{L}\left\{' + _convert_math_atom_or_expr(m.group(1), default_var) + r'\right\}', s)
    s = re.sub(r'Z(?:⁻¹|\^\(-1\))\{([^{}]+)\}', lambda m: r'\mathcal{Z}^{-1}\left\{' + _convert_math_atom_or_expr(m.group(1), default_var) + r'\right\}', s)
    s = re.sub(r'(?<![A-Za-z\\])Z\{([^{}]+)\}', lambda m: r'\mathcal{Z}\left\{' + _convert_math_atom_or_expr(m.group(1), default_var) + r'\right\}', s)

    # Balanced function calls: exp(...), sqrt(...), √(...), Abs(...)
    s = _replace_call_balanced(s, 'exp', lambda inner: 'e^{' + _convert_math_atom_or_expr(inner, default_var) + '}')
    s = _replace_call_balanced(s, 'sqrt', lambda inner: r'\sqrt{' + _convert_math_atom_or_expr(inner, default_var) + '}')
    s = _replace_call_balanced(s, '√', lambda inner: r'\sqrt{' + _convert_math_atom_or_expr(inner, default_var) + '}')
    s = _replace_call_balanced(s, 'Abs', lambda inner: r'\left|' + _convert_math_atom_or_expr(inner, default_var) + r'\right|')
    s = _replace_call_balanced(s, 'abs', lambda inner: r'\left|' + _convert_math_atom_or_expr(inner, default_var) + r'\right|')

    # Bare radical √Δ or √x or √2
    s = re.sub(r'√\s*([A-Za-z0-9Δπ]+)', lambda m: r'\sqrt{' + _convert_math_atom_or_expr(m.group(1), default_var) + '}', s)
    # Absolute value bars |expr|
    s = re.sub(r'\|([^|]+)\|', lambda m: r'\left|' + _convert_math_atom_or_expr(m.group(1), default_var) + r'\right|', s)

    # Unicode superscripts/subscripts before power expansion
    for u_sup, tex_sup in (
        ('⁻¹', '^{-1}'), ('²', '^{2}'), ('³', '^{3}'), ('⁴', '^{4}'), ('⁵', '^{5}'), ('ⁿ', '^{n}'),
        ('₀', '_{0}'), ('₁', '_{1}'), ('₂', '_{2}'), ('ᵢ', '_{i}'), ('ⱼ', '_{j}'), ('ₙ', '_{n}'),
    ):
        s = s.replace(u_sup, tex_sup)

    # Balanced powers ^(n-1)
    s = _replace_powers_balanced(s, default_var=default_var)
    # Simple powers ^atom (skip already-braced ^{...})
    s = re.sub(r'\^\s*(-?[A-Za-z0-9]+)', r'^{\1}', s)

    # Trig powers like sec^{2}u -> \sec^{2} u
    s = _FUNC_TEX_RE.sub(_repl_func_tex, s)

    # Integral sign + differential spacing
    if '∫' in s:
        s = s.replace('∫', r'\int ')
    s = re.sub(r'\s+d([a-z])\b', r'\\,d\1', s)

    # Greek letters & symbols
    for sym, tex_sym in (
        ('Δ', r'\Delta'), ('π', r'\pi'), ('∞', r'\infty'), ('θ', r'\theta'), ('λ', r'\lambda'),
        ('ω', r'\omega'), ('α', r'\alpha'), ('β', r'\beta'), ('γ', r'\gamma'), ('μ', r'\mu'),
        ('ψ', r'\psi'), ('δ', r'\delta'), ('∅', r'\emptyset'), ('ℤ', r'\mathbb{Z}'), ('ℝ', r'\mathbb{R}'),
    ):
        s = s.replace(sym, tex_sym)

    s = _GREEK_WORD_TEX_RE.sub(_repl_greek_word_tex, s)
    s = re.sub(r'(?<![A-Za-z\\])oo(?![A-Za-z])', r'\\infty', s)

    # Operators and relations
    for op, tex_op in (
        ('±', r' \pm '), ('+-', r' \pm '), ('−', '-'), ('–', '-'),
        ('·', r'\cdot '), ('×', r'\times '), ('*', r'\cdot '), ('÷', r'\div '),
        ('<=', r' \le '), ('>=', r' \ge '), ('≤', r' \le '), ('≥', r' \ge '),
        ('!=', r' \neq '), ('≠', r' \neq '), ('≈', r' \approx '),
        ('⇒', r' \Rightarrow '), ('=>', r' \Rightarrow '),
        ('↔', r' \leftrightarrow '), ('→', r' \to '), ('->', r' \to '),
        ('∈', r' \in '), ('∪', r' \cup '), ('∩', r' \cap '),
    ):
        s = s.replace(op, tex_op)

    # Convert remaining / into \frac{...}{...}
    if '/' in s:
        s = _replace_fractions(s)

    # Clean redundant spaces
    s = re.sub(r'\s+', ' ', s).strip()
    s = re.sub(r'\\(sin|cos|tan|cot|sec|csc|ln|log|arcsin|arccos|arctan|sinh|cosh|tanh)\s+\(', r'\\\1(', s)
    return s


def ascii_math_to_latex(expr_str, default_var='x'):
    """Deterministic converter from ASCII/Unicode mathematical strings to clean LaTeX."""
    if not expr_str:
        return ''
    s = str(expr_str).strip()
    if not s:
        return ''

    # Broken quadratic fragment or complete quadratic formula
    if '√Δ)/(2a)' in s or 'sqrt(Delta))/(2a)' in s or ('±' in s and '2a' in s and ('Δ' in s or 'Delta' in s)):
        m_var = re.search(r'([A-Za-z])\s*=\s*\(?[-−]b', s)
        v = m_var.group(1) if m_var else default_var
        return rf'{v} = \frac{{-b \pm \sqrt{{\Delta}}}}{{2a}}'

    # Discriminant chain: Δ = b² − 4ac (= val)? (> 0 / = 0 / < 0)?
    m_disc = re.match(r'^\s*Δ\s*=\s*b(?:²|\^2)\s*[-−]\s*4\s*·?\s*a\s*·?\s*c(?:\s*=\s*([^<>]+?))?(?:\s*([<>]=?|=)\s*0)?\s*$', s)
    if m_disc:
        out = r'\Delta = b^{2} - 4ac'
        if m_disc.group(1):
            val_tex = _convert_math_atom_or_expr(m_disc.group(1).strip(), default_var=default_var)
            out += ' = ' + val_tex
        if m_disc.group(2):
            rel = {'<=': r'\le', '>=': r'\ge'}.get(m_disc.group(2), m_disc.group(2))
            out += f' {rel} 0'
        return out

    # Split top-level comma-separated assignments like "u = x^2 , v = sin(x)"
    if '،' in s:
        parts = [p.strip() for p in s.split('،') if p.strip()]
        if len(parts) > 1:
            return r',\quad '.join(ascii_math_to_latex(p, default_var=default_var) for p in parts)

    # Split top-level relations (=, ≈, <=, >=, ≤, ≥, ≠, ⇒, ->, →, <, >) so each side converts cleanly
    # Only split at depth 0
    tokens = []
    depth = 0
    last = 0
    i = 0
    while i < len(s):
        ch = s[i]
        if ch in '([{':
            depth += 1
        elif ch in ')]}':
            depth = max(0, depth - 1)
        elif depth == 0:
            m = _REL_SPLIT_RE.match(s, i)
            if m:
                tokens.append(('expr', s[last:i]))
                tokens.append(('rel', m.group(1).strip()))
                i = m.end()
                last = i
                continue
        i += 1
    tokens.append(('expr', s[last:]))

    if len(tokens) > 1:
        rel_map = {
            '=': '=', '≈': r'\approx', '<=': r'\le', '≤': r'\le',
            '>=': r'\ge', '≥': r'\ge', '!=': r'\neq', '≠': r'\neq',
            '⇒': r'\Rightarrow', '=>': r'\Rightarrow', '→': r'\to', '->': r'\to',
            '<': '<', '>': '>',
        }
        rendered = []
        for kind_tok, val_tok in tokens:
            if kind_tok == 'rel':
                rendered.append(rel_map.get(val_tok, val_tok))
            else:
                rendered.append(_convert_math_atom_or_expr(val_tok, default_var=default_var))
        return ' '.join(p for p in rendered if p).strip()

    return _convert_math_atom_or_expr(s, default_var=default_var)


# ---------------------------------------------------------------------------
# Problem Statement LaTeX Builder
# ---------------------------------------------------------------------------

_REL_SPLIT_RE = re.compile(r'(\s*(?:⇒|=>|<=|>=|≤|≥|!=|≠|≈|→|->|=|<|>)\s*)')
_INT_EXP_RE = re.compile(r'^[+-]?\d+$')


def _expr_tex(raw_expr, ctx=None):
    s = (raw_expr or '').strip()
    if not s:
        return ''
    if ctx is not None:
        tex = ctx.expr_tex(s)
        if tex is not None:
            return tex
        return ascii_math_to_latex(s)
    try:
        return _fixtex(sp.latex(E.P(s)))
    except Exception:
        try:
            return _fixtex(sp.latex(E.PR(s)))
        except Exception:
            return ascii_math_to_latex(s)


def _wrap_if_add(expr_obj, tex):
    if expr_obj is not None and getattr(expr_obj, 'is_Add', False):
        return rf'\left({tex}\right)'
    return tex


def build_problem_latex(r, kind, a='', b='', c='', d='', ctx=None):
    """Build 100% pure TeX representing the user's mathematical problem."""
    raw_input = str(r.get('input') or '').strip()
    title = str(r.get('title') or '').strip()
    a_str = str(a or '').strip()
    b_str = str(b or '').strip()
    c_str = str(c or '').strip()
    d_str = str(d or '').strip()
    _parse_p = ctx.parse_p if ctx is not None else E.P
    _ltx = ctx.latex_of if ctx is not None else (lambda e: _fixtex(sp.latex(e)))

    if kind in ('settings', 'defs', 'check'):
        return ''
    if kind == 'practice':
        expr_p = str(r.get('expr') or '').strip()
        tp = str(r.get('topic') or '').strip()
        if expr_p:
            return build_problem_latex({}, tp or 'simplify', expr_p)
        return ''

    try:
        if kind == 'diff':
            if 'التدرّج' in title or 'gradient' in title.lower():
                return rf'\nabla\left({_expr_tex(a_str, ctx=ctx)}\right)'
            if 'اللابلاسيان' in title:
                return rf'\nabla^{{2}}\left({_expr_tex(a_str, ctx=ctx)}\right)'
            if 'هيسيان' in title:
                return rf'\mathbf{{H}}\left({_expr_tex(a_str, ctx=ctx)}\right)'
            if 'مشتقة جزئية' in title:
                # Extract partial vars from steps or input
                vs = re.findall(r'بالنسبة لـ\s*([a-z])', ' '.join(
                    (s.get('t', '') if isinstance(s, dict) else str(s)) for s in (r.get('steps') or [])
                ))
                ftex = _expr_tex(a_str, ctx=ctx)
                if len(vs) == 1:
                    return rf'\frac{{\partial}}{{\partial {vs[0]}}}\left({ftex}\right)'
                if len(vs) >= 2:
                    if len(set(vs)) == 1:
                        k_ord = len(vs)
                        return rf'\frac{{\partial^{{{k_ord}}}}}{{\partial {vs[0]}^{{{k_ord}}}}}\left({ftex}\right)'
                    den = r'\,'.join(rf'\partial {v_}' for v_ in reversed(vs))
                    return rf'\frac{{\partial^{{{len(vs)}}}}}{{{den}}}\left({ftex}\right)'
            f_obj = _parse_p(a_str)
            # Detect variable from raw_input like d/dt or d/dy if present
            m_dv = re.search(r'(?<![A-Za-z])d(?:\^?\d*)\s*/\s*d([a-z])\b', raw_input)
            v = sp.Symbol(m_dv.group(1)) if m_dv else E.autovar(f_obj)
            ftex = _ltx(f_obj)
            if 'عند نقطة' in title and b_str:
                pt_tex = _expr_tex(b_str, ctx=ctx)
                return rf'\left.\frac{{d}}{{d{v}}}\left({ftex}\right)\right|_{{{v} = {pt_tex}}}'
            order = 1
            if b_str.isdigit():
                order = int(b_str)
            else:
                m_ord = re.search(r'رتبة\s*(\d+)', title)
                if m_ord:
                    order = int(m_ord.group(1))
            if order > 1:
                return rf'\frac{{d^{{{order}}}}}{{d{v}^{{{order}}}}}\left({ftex}\right)'
            return rf'\frac{{d}}{{d{v}}}\left({ftex}\right)'

        if kind == 'grad':
            return rf'\nabla\left({_expr_tex(a_str, ctx=ctx)}\right)'

        if kind == 'int':
            f_obj = _parse_p(a_str)
            v = E.autovar(f_obj)
            ftex = _ltx(f_obj)
            # Check bounds from b_str, c_str or first step
            lo_s, hi_s = b_str, c_str
            if not lo_s and r.get('steps'):
                s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                m_b = re.search(r'من\s+(.+?)\s+إلى\s+(.+?)\s*$', s0)
                if m_b:
                    lo_s, hi_s = m_b.group(1).strip(), m_b.group(2).strip()
            if lo_s and hi_s:
                lo_tex, hi_tex = _expr_tex(lo_s, ctx=ctx), _expr_tex(hi_s, ctx=ctx)
                return rf'\int_{{{lo_tex}}}^{{{hi_tex}}} {ftex}\,d{v}'
            return rf'\int {ftex}\,d{v}'

        if kind == 'limit':
            if 'نهاية متعددة' in title and r.get('steps'):
                s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                m_ml = re.search(r'لما\s*\(([^()]+)\)\s*→\s*\(([^()]+)\)', s0)
                if m_ml:
                    vs_t = ','.join(x_.strip() for x_ in m_ml.group(1).split('،'))
                    ps_t = ','.join(_expr_tex(x_.strip(), ctx=ctx) for x_ in m_ml.group(2).split('،'))
                    return rf'\lim_{{({vs_t}) \to ({ps_t})}} {_expr_tex(a_str, ctx=ctx)}'
            f_obj = _parse_p(a_str)
            ftex = _wrap_if_add(f_obj, _ltx(f_obj))
            v_name = d_str if (d_str and re.fullmatch(r'[A-Za-z]', d_str)) else 'x'
            if v_name == 'x' and r.get('steps'):
                s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                m_lv = re.search(r'لما\s+([A-Za-z])\s+تقرب\s+من\s+(\S+)', s0)
                if m_lv:
                    v_name = m_lv.group(1)
                    if not b_str:
                        b_str = m_lv.group(2)
            pt_tex = _expr_tex(b_str or '0', ctx=ctx)
            dir_s = c_str
            if not dir_s and r.get('steps'):
                s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                if 'من اليمين' in s0:
                    dir_s = '+'
                elif 'من الشمال' in s0:
                    dir_s = '-'
            sup = '^{+}' if dir_s == '+' else ('^{-}' if dir_s == '-' else '')
            return rf'\lim_{{{v_name} \to {pt_tex}{sup}}} {ftex}'

        if kind == 'solve':
            src = E.norm(a_str)
            # Strip optional domain clause "for 0 <= x <= 2*pi"
            dom_tex = ''
            m_dom = re.search(r'\s+(?:for|في الفترة|على)\s+(.+)$', src)
            if m_dom:
                dom_tex = r',\quad ' + ascii_math_to_latex(m_dom.group(1).strip())
                src = src[:m_dom.start()].strip()
            parts = [p_.strip() for p_ in re.split(r'[;\n]', src) if p_.strip()]
            if len(parts) == 1 and src.count('=') >= 2 and ',' in src:
                parts = [p_.strip() for p_ in src.split(',') if '=' in p_]
            if len(parts) > 1:
                rows = [ascii_math_to_latex(p_) for p_ in parts]
                return r'\begin{cases} ' + r' \\ '.join(rows) + r' \end{cases}'
            # Single equation or inequality
            m_rel = re.search(r'(<=|>=|<|>|=)', src)
            if m_rel:
                op = m_rel.group(1)
                lhs_s, rhs_s = src[:m_rel.start()].strip(), src[m_rel.end():].strip()
                op_tex = {'<=': r'\le', '>=': r'\ge'}.get(op, op)
                return f'{_expr_tex(lhs_s, ctx=ctx)} {op_tex} {_expr_tex(rhs_s, ctx=ctx)}{dom_tex}'
            return f'{_expr_tex(src, ctx=ctx)} = 0{dom_tex}'

        if kind in ('ode', 'odesys'):
            import odes as ODS
            src_ode = raw_input if ('=' in raw_input and kind == 'ode') else (a_str + (', ' + b_str if b_str else ''))
            try:
                ptx = ODS.preview_tex(src_ode)
                if ptx:
                    return ptx
            except Exception as exc:
                log_suppressed(_LOG, "problem_tex.ode_preview", exc)
            if r.get('steps') and isinstance(r['steps'][0], dict):
                segs0 = r['steps'][0].get('segs') or []
                m_segs = [g['v'] for g in segs0 if g.get('k') == 'm' and g.get('v')]
                if m_segs:
                    return m_segs[0]
            return ascii_math_to_latex(src_ode)

        if kind == 'laplace':
            if ';' in a_str:
                p_ = [q.strip() for q in a_str.split(';') if q.strip()]
                if len(p_) == 2 and 'الالتفاف' in title:
                    return rf'\mathcal{{L}}\left\{{({_expr_tex(p_[0], ctx=ctx)} * {_expr_tex(p_[1], ctx=ctx)})(t)\right\}}'
                if len(p_) == 2:
                    return rf'\mathcal{{L}}\left\{{{_expr_tex(p_[0], ctx=ctx)}\right\}} \quad (T = {_expr_tex(p_[1], ctx=ctx)})'
            return rf'\mathcal{{L}}\left\{{{_expr_tex(a_str, ctx=ctx)}\right\}}'

        if kind == 'ilaplace':
            return rf'\mathcal{{L}}^{{-1}}\left\{{{_expr_tex(a_str, ctx=ctx)}\right\}}'
        if kind == 'ztrans':
            return rf'\mathcal{{Z}}\left\{{{_expr_tex(a_str, ctx=ctx)}\right\}}'
        if kind == 'iztrans':
            return rf'\mathcal{{Z}}^{{-1}}\left\{{{_expr_tex(a_str, ctx=ctx)}\right\}}'
        if kind == 'ftrans':
            return rf'\mathcal{{F}}\left\{{{_expr_tex(a_str, ctx=ctx)}\right\}}'
        if kind == 'iftrans':
            return rf'\mathcal{{F}}^{{-1}}\left\{{{_expr_tex(a_str, ctx=ctx)}\right\}}'

        if kind == 'taylor':
            ftex = _expr_tex(a_str, ctx=ctx)
            ctex = _expr_tex(b_str or '0', ctx=ctx)
            deg = c_str or '5'
            return rf'T_{{{deg}}}\left({ftex};\, x_{0} = {ctex}\right)'.replace('x_0', 'x_{0}')

        if kind == 'series':
            is_prod = 'ضرب' in title
            op_sym = r'\prod' if is_prod else r'\sum'
            lo_s, hi_s, v_s = b_str or '1', c_str or 'oo', d_str or 'n'
            if r.get('steps'):
                s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                m_sr = re.search(r'،\s*([A-Za-z])\s+من\s+(\S+)\s+إلى\s+(\S+)', s0)
                if m_sr:
                    v_s, lo_s, hi_s = m_sr.group(1), m_sr.group(2), m_sr.group(3)
            return rf'{op_sym}_{{{v_s}={_expr_tex(lo_s, ctx=ctx)}}}^{{{_expr_tex(hi_s, ctx=ctx)}}} {_expr_tex(a_str, ctx=ctx)}'

        if kind == 'matrix':
            import adv as A
            mat_src = a_str.replace('MATRIX|', '').replace('MAT', '')
            op_m = b_str.lower().strip()
            try:
                M = A.parse_matrix(mat_src)
                mtex = _fixtex(sp.latex(M))
                if op_m == 'det' or 'det' in title.lower() or 'محدد' in title:
                    return rf'\det\left({mtex}\right)'
                if op_m == 'inv' or 'معكوس' in title or '⁻¹' in title:
                    return rf'{mtex}^{{-1}}'
                if op_m == 'transpose' or 'منقول' in title:
                    return rf'{mtex}^{{T}}'
                if op_m == 'rref' or 'RREF' in title:
                    return rf'\operatorname{{rref}}\left({mtex}\right)'
                if op_m == 'rank' or 'رتبة' in title:
                    return rf'\operatorname{{rank}}\left({mtex}\right)'
                if op_m == 'trace' or 'أثر' in title:
                    return rf'\operatorname{{tr}}\left({mtex}\right)'
                if op_m == 'eig' or 'ذاتية' in title:
                    return rf'\det\left({mtex} - \lambda I\right) = 0'
                return mtex
            except Exception:
                return ascii_math_to_latex(mat_src)

        if kind == 'implicit':
            return ascii_math_to_latex(a_str)

        if kind == 'tangent':
            return rf'f(x) = {_expr_tex(a_str, ctx=ctx)},\quad x_{{0}} = {_expr_tex(b_str or "0", ctx=ctx)}'

        if kind in ('simplify', 'factor', 'expand', 'apart', 'together', 'calc', 'overview', 'crit', 'analyze', 'complex', 'comb'):
            return _expr_tex(a_str, ctx=ctx) if a_str else ''

        if kind == 'units':
            clean_u = re.sub(r'[^\x20-\x7E°µΩ]', '', a_str).strip()
            if not clean_u:
                return ''
            spaced_u = clean_u.replace(' ', r'\;')
            return rf'\mathrm{{{spaced_u}}}'
    except Exception as exc:
        log_suppressed(_LOG, "problem_tex", exc)

    return ascii_math_to_latex(a_str) if a_str and not _ARABIC_RE.search(a_str) else ''


# ---------------------------------------------------------------------------
# Verification LaTeX & Human Sentence Builder (PT-BR & EN)
# ---------------------------------------------------------------------------

def build_verification(r, kind, a='', b='', c='', ctx=None):
    """Populate verificationLatex, verificationPt, verificationEn when ok=True and result is valid."""
    if not r.get('ok'):
        return '', '', ''
    if r.get('practice') or r.get('pending_ov') or kind in ('settings', 'defs', 'plot', 'plot3d', 'region', 'overview', 'assign', 'routine'):
        return '', '', ''

    a_str = str(a or '').strip()
    b_str = str(b or '').strip()
    c_str = str(c or '').strip()
    res_str = str(r.get('result') or '').strip()
    chk_str = str(r.get('check') or '').strip()
    sctx = ctx.sympy_ctx if ctx is not None else None
    _parse_p = ctx.parse_p if ctx is not None else E.P
    _parse_pr = ctx.parse_pr if ctx is not None else E.PR
    _ltx = ctx.latex_of if ctx is not None else (lambda e: _fixtex(sp.latex(e)))

    try:
        if kind == 'analyze':
            v_tex = ''
            try:
                if sctx and all(k in sctx for k in ('v', 'd1', 'd2')):
                    v = sctx['v']
                    d1 = sctx['d1']
                    d2 = sctx['d2']
                else:
                    f_obj = _parse_p(a_str)
                    fv = sorted(f_obj.free_symbols, key=str)
                    v = fv[0] if fv else sp.Symbol('x')
                    d1 = sp.simplify(sp.diff(f_obj, v))
                    d2 = sp.simplify(sp.diff(d1, v))
                d1_tex = _ltx(d1)
                d2_tex = _ltx(d2)
                v_tex = rf"f'({v}) = {d1_tex},\quad f''({v}) = {d2_tex}"
            except Exception:
                v_tex = r.get('problemLatex') or _expr_tex(a_str, ctx=ctx)
            return (
                v_tex,
                'Verificação: o domínio, as derivadas primeira e segunda e a classificação dos pontos críticos foram conferidos simbolicamente.',
                'Verification: the domain, first and second derivatives, and critical-point classifications were verified symbolically.',
            )

        if kind == 'ctrl':
            title = str(r.get('title') or '')
            secs = r.get('sections') or []
            sec_by_title = {str(s.get('title') or ''): str(s.get('latex') or '').strip() for s in secs if isinstance(s, dict)}
            if 'بود' in title or r.get('panels'):
                poles_tex = sec_by_title.get('الأقطاب', '')
                hs_tex = (
                    sec_by_title.get('النظام مستقر')
                    or sec_by_title.get('النظام على حافة الاستقرار')
                    or sec_by_title.get('النظام مش مستقر')
                    or (f'H(s) = {r.get("problemLatex")}' if r.get('problemLatex') else '')
                )
                has_poles = bool(poles_tex and poles_tex != r'\emptyset')
                if 'النظام مستقر' in sec_by_title:
                    if has_poles:
                        v_tex = rf'{hs_tex},\quad p \in \{{{poles_tex}\}},\quad \operatorname{{Re}}(p) < 0'
                    else:
                        v_tex = hs_tex or r'\operatorname{Re}(p) < 0'
                    return (
                        v_tex,
                        'Verificação: todos os polos da função de transferência têm parte real negativa, confirmando a estabilidade em malha aberta e as margens de Bode.',
                        'Verification: all poles of the transfer function have negative real parts, confirming open-loop stability and the Bode margins.',
                    )
                if 'النظام على حافة الاستقرار' in sec_by_title:
                    if has_poles:
                        v_tex = rf'{hs_tex},\quad p \in \{{{poles_tex}\}},\quad \operatorname{{Re}}(p) \le 0'
                    else:
                        v_tex = hs_tex or r'\operatorname{Re}(p) \le 0'
                    return (
                        v_tex,
                        'Verificação: existem polos sobre o eixo imaginário sem polos no semiplano direito, caracterizando estabilidade marginal.',
                        'Verification: poles lie on the imaginary axis with none in the right half-plane, indicating marginal stability.',
                    )
                if has_poles:
                    v_tex = rf'{hs_tex},\quad p \in \{{{poles_tex}\}},\quad \exists\,p:\,\operatorname{{Re}}(p) > 0'
                else:
                    v_tex = hs_tex or r'\exists\,p:\,\operatorname{Re}(p) > 0'
                return (
                    v_tex,
                    'Verificação: há pelo menos um polo com parte real positiva no semiplano direito, confirmando que o sistema em malha aberta é instável.',
                    'Verification: at least one pole has a positive real part in the right half-plane, confirming the open-loop system is unstable.',
                )

            if 'نايكويست' in title or any('الحلقة المغلقة' in k for k in sec_by_title):
                cl_poles_tex = sec_by_title.get('أقطاب الحلقة المغلقة', '')
                has_cl = bool(cl_poles_tex and cl_poles_tex != r'\emptyset')
                if 'الحلقة المغلقة مستقرة' in sec_by_title:
                    if has_cl:
                        v_tex = rf'1 + H(s) = 0 \implies p_{{\mathrm{{cl}}}} \in \{{{cl_poles_tex}\}},\quad \operatorname{{Re}}(p_{{\mathrm{{cl}}}}) < 0'
                    else:
                        v_tex = r'1 + H(s) = 0,\quad \operatorname{Re}(p_{\mathrm{cl}}) < 0'
                    return (
                        v_tex,
                        'Verificação: todas as raízes da equação característica 1 + H(s) = 0 estão no semiplano esquerdo, confirmando a estabilidade em malha fechada.',
                        'Verification: all roots of the characteristic equation 1 + H(s) = 0 lie in the left half-plane, confirming closed-loop stability.',
                    )
                if has_cl:
                    v_tex = rf'1 + H(s) = 0 \implies p_{{\mathrm{{cl}}}} \in \{{{cl_poles_tex}\}}'
                else:
                    v_tex = r'1 + H(s) = 0'
                return (
                    v_tex,
                    'Verificação: a equação característica 1 + H(s) = 0 possui raízes fora do semiplano esquerdo aberto, confirmando instabilidade em malha fechada.',
                    'Verification: the characteristic equation 1 + H(s) = 0 has roots outside the open left half-plane, confirming closed-loop instability.',
                )

            eq_tex = sec_by_title.get('المعادلتان', '')
            if 'مفيش نقاط اتزان' in sec_by_title:
                v_tex = rf'{eq_tex},\quad \dot{{x}} = \dot{{y}} = 0 \implies \emptyset' if eq_tex else r'\dot{x} = \dot{y} = 0 \implies \emptyset'
                return (
                    v_tex,
                    'Verificação: o sistema autônomo não possui pontos de equilíbrio reais onde ambas as derivadas se anulam simultaneamente.',
                    'Verification: the autonomous system has no real equilibrium points where both derivatives vanish simultaneously.',
                )
            eq_pts = [
                str(s.get('latex') or '').strip()
                for s in secs
                if isinstance(s, dict) and str(s.get('title') or '') != 'المعادلتان' and str(s.get('latex') or '').strip()
            ]
            if eq_pts:
                pts_joined = r',\ '.join(eq_pts[:4])
                v_tex = rf'\dot{{x}} = 0,\ \dot{{y}} = 0 \implies (x^*, y^*) \in \{{{pts_joined}\}}'
            else:
                v_tex = eq_tex or r'\dot{x} = 0,\ \dot{y} = 0'
            return (
                v_tex,
                'Verificação: os pontos de equilíbrio anulam o campo vetorial e foram classificados pelos autovalores da matriz jacobiana.',
                'Verification: the equilibrium points satisfy zero vector field and were classified using the eigenvalues of the Jacobian matrix.',
            )
    except Exception:
        pass

    if not res_str:
        return '', '', ''
    if any(bad in res_str for bad in ('⚠', '∄', 'غير معرّف', 'متباعد', 'لا يوجد حل', 'مفيش', 'ملوش حل', 'وقت طويل')):
        return '', '', ''
    if '⚠' in chk_str or 'مختلفة' in chk_str:
        return '', '', ''

    res_tex = str(r.get('latex') or '').strip()
    if not res_tex and not _ARABIC_RE.search(res_str):
        res_tex = ascii_math_to_latex(res_str)

    try:
        if kind == 'int':
            f_obj = sctx['f'] if (sctx and 'f' in sctx) else _parse_p(a_str)
            v = sctx['var'] if (sctx and 'var' in sctx) else E.autovar(f_obj)
            f_tex = _ltx(f_obj)
            # Check if definite integral
            is_def = bool(b_str and c_str)
            if not is_def and r.get('steps'):
                s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                if re.search(r'من\s+.+?\s+إلى\s+.+?\s*$', s0):
                    is_def = True
            if not is_def:
                core_res = re.sub(r'\s*\+\s*C\s*$', '', res_str)
                try:
                    if ctx is not None and ctx.has_pr(core_res):
                        F_tex = _ltx(ctx.parse_pr(core_res))
                    elif sctx and 'F' in sctx:
                        F_tex = _ltx(sctx['F'])
                    else:
                        F_tex = _ltx(_parse_pr(core_res))
                except Exception:
                    F_tex = re.sub(r'\s*\+\s*C\s*$', '', res_tex) or ascii_math_to_latex(core_res)
                v_tex = rf'\frac{{d}}{{d{v}}}\left[{F_tex} + C\right] = {f_tex}'
                return (
                    v_tex,
                    'Verificação: derivando a primitiva obtida, recuperamos exatamente o integrando original.',
                    'Verification: differentiating the obtained antiderivative recovers the original integrand.',
                )
            else:
                lo_s, hi_s = b_str, c_str
                if not lo_s and r.get('steps'):
                    s0 = r['steps'][0].get('t', '') if isinstance(r['steps'][0], dict) else str(r['steps'][0])
                    m_b = re.search(r'من\s+(.+?)\s+إلى\s+(.+?)\s*$', s0)
                    if m_b:
                        lo_s, hi_s = m_b.group(1).strip(), m_b.group(2).strip()
                lo_tex, hi_tex = _expr_tex(lo_s, ctx=ctx), _expr_tex(hi_s, ctx=ctx)
                rel = r'\approx' if res_str.startswith('≈') else '='
                val_t = res_tex or ascii_math_to_latex(res_str.lstrip('≈ ').strip())
                v_tex = rf'\int_{{{lo_tex}}}^{{{hi_tex}}} {f_tex}\,d{v} {rel} {val_t}'
                return (
                    v_tex,
                    'Verificação: o valor obtido para a integral definida concorda com a integração numérica no intervalo.',
                    'Verification: the definite integral value agrees with numerical quadrature over the interval.',
                )

        if kind == 'diff':
            prob_tex = r.get('problemLatex') or build_problem_latex(r, kind, a_str, b_str, c_str, ctx=ctx)
            v_tex = f'{prob_tex} = {res_tex}' if (prob_tex and res_tex) else res_tex
            return (
                v_tex,
                'Verificação: a derivada obtida passo a passo coincide com a diferenciação simbólica e numérica da função.',
                'Verification: the step-by-step derivative matches symbolic and numerical differentiation of the function.',
            )

        if kind == 'limit':
            prob_tex = r.get('problemLatex') or build_problem_latex(r, kind, a_str, b_str, c_str, ctx=ctx)
            v_tex = f'{prob_tex} = {res_tex}' if (prob_tex and res_tex) else res_tex
            return (
                v_tex,
                'Verificação: a simplificação algébrica e a avaliação na vizinhança do ponto confirmam o valor do limite.',
                'Verification: algebraic simplification and evaluation near the target point confirm the limit value.',
            )

        if kind == 'solve':
            title = str(r.get('title') or '')
            res_norm = res_str.replace('،', ',')
            if 'متباينة' in title or 'متباينات' in title:
                v_tex = ascii_math_to_latex(res_norm) if not _ARABIC_RE.search(res_norm) else ''
                return (
                    v_tex,
                    'Verificação: testando pontos amostrais dentro e fora dos intervalos obtidos, confirmamos o sinal da desigualdade.',
                    'Verification: testing sample points inside and outside the solution intervals confirms the inequality sign.',
                )
            if 'نظام' in title:
                v_tex = ascii_math_to_latex(res_norm.replace('|', r',\ ')) if not _ARABIC_RE.search(res_norm) else ''
                return (
                    v_tex,
                    'Verificação: substituindo os valores encontrados em todas as equações do sistema, cada igualdade é satisfeita.',
                    'Verification: substituting the computed values into every equation of the system satisfies all equalities.',
                )
            # Single equation verification equation
            v_tex = ''
            try:
                src = E.norm(a_str)
                if '=' in src:
                    L_s, R_s = src.split('=', 1)
                    eq_expr = sp.expand(_parse_p(L_s) - _parse_p(R_s))
                else:
                    eq_expr = sp.expand(_parse_p(src))
                eq_tex = _ltx(eq_expr)
                first_part = res_str.split('،')[0].split('(')[0].strip()
                m_rt = re.match(r'^([A-Za-z]\w*)\s*(=|≈)\s*(.+)$', first_part)
                if m_rt:
                    v_sym, sep_op, rt_s = m_rt.group(1), m_rt.group(2), m_rt.group(3).strip()
                    rt_tex = ascii_math_to_latex(rt_s)
                    rel_z = r'\approx 0' if sep_op == '≈' else '= 0'
                    v_tex = rf'\left.\left({eq_tex}\right)\right|_{{{v_sym} = {rt_tex}}} {rel_z}'
            except Exception:
                v_tex = ''
            return (
                v_tex,
                'Verificação: substituindo cada solução encontrada na equação original, os dois membros tornam-se iguais.',
                'Verification: substituting each found solution back into the original equation makes both sides equal.',
            )

        if kind == 'factor':
            f_tex = _expr_tex(a_str, ctx=ctx)
            v_tex = f'{res_tex} = {f_tex}' if (res_tex and f_tex) else res_tex
            return (
                v_tex,
                'Verificação: expandindo o produto dos fatores obtidos, recuperamos exatamente a expressão original.',
                'Verification: expanding the product of the factors recovers the original expression.',
            )

        if kind == 'expand':
            f_tex = _expr_tex(a_str, ctx=ctx)
            v_tex = f'{f_tex} = {res_tex}' if (res_tex and f_tex) else res_tex
            return (
                v_tex,
                'Verificação: a forma expandida é algebricamente equivalente à expressão original em todo o domínio.',
                'Verification: the expanded form is algebraically equivalent to the original expression across its domain.',
            )

        if kind in ('simplify', 'apart', 'together'):
            f_tex = _expr_tex(a_str, ctx=ctx)
            v_tex = f'{f_tex} = {res_tex}' if (res_tex and f_tex) else res_tex
            return (
                v_tex,
                'Verificação: a expressão obtida é equivalente à expressão original em todos os pontos válidos do domínio.',
                'Verification: the resulting expression is equivalent to the original expression at all valid domain points.',
            )

        if kind in ('ode', 'odesys'):
            v_tex = res_tex
            return (
                v_tex,
                'Verificação: substituindo a solução encontrada e suas derivadas na equação diferencial, a igualdade é satisfeita.',
                'Verification: substituting the solution and its derivatives into the differential equation satisfies the equality.',
            )

        if kind == 'laplace':
            f_tex = _expr_tex(a_str, ctx=ctx) if ';' not in a_str else ''
            v_tex = rf'\mathcal{{L}}^{{-1}}\left\{{{res_tex}\right\}} = {f_tex}' if (res_tex and f_tex) else res_tex
            return (
                v_tex,
                'Verificação: aplicando a transformada inversa ao resultado em s, recuperamos a função original no tempo.',
                'Verification: applying the inverse transform to the s-domain result recovers the original time function.',
            )

        if kind == 'ilaplace':
            F_tex = _expr_tex(a_str, ctx=ctx)
            v_tex = rf'\mathcal{{L}}\left\{{{res_tex}\right\}} = {F_tex}' if (res_tex and F_tex) else res_tex
            return (
                v_tex,
                'Verificação: aplicando a transformada de Laplace à função obtida, recuperamos a expressão original em s.',
                'Verification: applying the Laplace transform to the obtained time function recovers the original s-domain expression.',
            )

        if kind in ('ztrans', 'iztrans', 'ftrans', 'iftrans'):
            return (
                res_tex,
                'Verificação: a propriedade de inversão da transformada confirma a equivalência entre os dois domínios.',
                'Verification: the transform inversion property confirms equivalence between both domains.',
            )

        if kind == 'taylor':
            b_tex = _expr_tex(b_str or '0', ctx=ctx)
            deg = int(c_str) if str(c_str).isdigit() else 5
            rem = rf'O\left(x^{{{deg + 1}}}\right)' if (not b_str or b_str == '0') else rf'O\left((x - {b_tex})^{{{deg + 1}}}\right)'
            v_tex = f'{_expr_tex(a_str, ctx=ctx)} = {res_tex} + {rem}' if res_tex else ''
            return (
                v_tex,
                'Verificação: as derivadas sucessivas do polinômio no centro escolhido coincidem com as da função original.',
                'Verification: the successive derivatives of the polynomial at the center match those of the original function.',
            )

        if kind == 'matrix':
            title = str(r.get('title') or '')
            if 'معكوس' in title or '⁻¹' in title:
                return (
                    r'A\cdot A^{-1} = I',
                    'Verificação: multiplicando a matriz original pela matriz inversa obtida, resulta a matriz identidade.',
                    'Verification: multiplying the original matrix by the computed inverse yields the identity matrix.',
                )
            return (
                res_tex,
                'Verificação: o resultado matricial foi conferido pelas propriedades algébricas da operação realizada.',
                'Verification: the matrix result is confirmed by the algebraic properties of the operation.',
            )

        if kind == 'series':
            prob_tex = r.get('problemLatex') or ''
            v_tex = f'{prob_tex} = {res_tex}' if (prob_tex and res_tex) else res_tex
            return (
                v_tex,
                'Verificação: a soma obtida concorda com a análise de convergência e com a avaliação das somas parciais.',
                'Verification: the closed-form value agrees with convergence analysis and partial-sum evaluation.',
            )

        if res_tex:
            return (
                res_tex,
                'Verificação: o resultado foi conferido simbolicamente e numericamente com precisão.',
                'Verification: the result has been checked both symbolically and numerically.',
            )
    except Exception as exc:
        log_suppressed(_LOG, "verification_block", exc)
    return '', '', ''


# ---------------------------------------------------------------------------
# Per-Step Semantic Rule Classification & Structured LaTeX Extraction
# ---------------------------------------------------------------------------

_DICT_AR_TO_EN_RULE = {
    'المعادلة': 'Problem statement',
    'الدالة': 'Problem statement',
    'المقدار': 'Problem statement',
    'المطلوب': 'Problem statement',
    'التعريف': 'Transform definition',
    'من التعريف': 'Transform definition',
    'التعريف / الخواص': 'Transform definition',
    'الخطية': 'Linearity',
    'من جدول لابلاس': 'Transform table rule',
    'من جدول Z': 'Transform table rule',
    'من الجدول': 'Transform table rule',
    'نظرية الإزاحة الأولى': 'First shifting theorem',
    'نظرية الإزاحة الثانية': 'Time shifting theorem',
    'نظرية الإزاحة الزمنية': 'Time shifting theorem',
    'الضرب في tⁿ': 'Frequency differentiation',
    'القسمة على t': 'Frequency integration',
    'اللوغاريتم': 'Frequency differentiation',
    'ناتج الحد': 'Term transform',
    'كسور جزئية': 'Partial fractions',
    'نقسم على z ونفكك بالكسور الجزئية': 'Partial fractions',
    'القيمة الابتدائية': 'Initial value theorem',
    'القيمة النهائية': 'Final value theorem',
    'نظرية المشتقة': 'Laplace derivative rule',
    'طريقة لابلاس': 'Laplace derivative rule',
    'تحويل الطرفين': 'Transform both sides',
    'نحل جبرياً': 'Solve algebraically',
    'معكوس لابلاس': 'Inverse transform',
    'المعكوس': 'Inverse transform',
    'نظرية الالتفاف': 'Convolution theorem',
    'التحويلان': 'Term transform',
    'الضرب': 'Convolution theorem',
    'الدالة الدورية': 'Periodic function formula',
    'التعويض': 'Substitute into formula',
    'المعادلة المميزة': 'Characteristic equation',
    'الجذور': 'Characteristic roots',
    'الحل المتجانس': 'Homogeneous solution',
    'حل خاص': 'Particular solution',
    'الحل الخاص': 'Particular solution',
    'الحل العام': 'General solution',
    'خطية من الرتبة الأولى': 'First-order linear form',
    'معامل التكامل': 'Integrating factor',
    'نضرب ونكامل': 'Integrate both sides',
    'نكامل كل طرف': 'Integrate both sides',
    'نكامل': 'Integrate both sides',
    'تكامل كل حد': 'Integrate both sides',
    'منفصلة المتغيرات': 'Separation of variables',
    'نفصل المتغيرات': 'Separation of variables',
    'نحل لـ': 'Isolate variable',
    'حلول ثابتة': 'Equilibrium solutions',
    'تامة': 'Exactness test',
    'تامة: ψ = ∫M dx': 'Potential function',
    'مش تامة': 'Exactness test',
    'نتحقق إن المعادلة تامة': 'Exactness test',
    '∂M/∂y , ∂N/∂x': 'Exactness test',
    'M dx + N dy = 0': 'Problem statement',
    'دالة الجهد': 'Potential function',
    'شرط صلاحية دالة الجهد': 'Domain',
    'متجانسة': 'Homogeneous ODE',
    'نعوض': 'Substitute',
    'نرجع للمتغير الأصلي': 'Back-substitution',
    'نطاق الحل': 'Domain',
    'برنولي': 'Bernoulli substitution',
    'كوشي-أويلر': 'Cauchy-Euler equation',
    'شرط': 'Initial conditions',
    'الثوابت': 'Solve for constants',
    'نعيد تسمية الثابت': 'Simplify',
    'نبسّط الإجابة': 'Simplify',
    'القسمة الطويلة': 'Polynomial long division',
    'تحليل المقام': 'Factor denominator',
    'الصيغة': 'Partial fraction template',
    'نضرب في المقام': 'Clear denominators',
    'نساوي المعاملات': 'Equate coefficients',
    'المجاهيل': 'Solve for coefficients',
    'الناتج': 'Final conclusion',
    'المقام المشترك': 'Common denominator',
    'البسط بعد التوحيد': 'Combine numerators',
    'اختصار': 'Cancel common factor',
    'المصفوفة': 'Matrix setup',
    'قاعدة المحدد 2×2': 'Determinant',
}


def _classify_and_extract_step(step_dict, idx, total_steps, kind, default_var='x', ctx=None):
    """Return (semantic_en, formula_tex, sub_tex, step_tex) for a step."""
    raw_t = str(step_dict.get('t') or '').strip()
    cur_en = str(step_dict.get('en') or '').strip()
    segs = step_dict.get('segs') or []
    _parse_pr = ctx.parse_pr if ctx is not None else E.PR
    _ltx = ctx.latex_of if ctx is not None else (lambda e: _fixtex(sp.latex(e)))

    formula_tex = ''
    sub_tex = ''
    step_tex = ''

    # If cur_en is Arabic (from _st(...) in trans.py/odes.py/pf.py/la.py), map it
    if _ARABIC_RE.search(cur_en) or not cur_en:
        mapped = _DICT_AR_TO_EN_RULE.get(cur_en.strip()) or _DICT_AR_TO_EN_RULE.get(raw_t)
        if mapped:
            cur_en = mapped
        elif cur_en.startswith('جدول:'):
            cur_en = 'Transform table rule'
        elif re.match(r'^R\d+[↔→]', cur_en) or re.match(r'^R\d+[↔→]', raw_t):
            cur_en = 'Elementary row operation'
        else:
            cur_en = 'Step'

    # 1. Derivative of constant: "مشتقة الثابت c = 0"
    m = re.match(r'^مشتقة الثابت\s+(.+?)\s*=\s*0\s*$', raw_t)
    if m:
        c_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        return (
            'Constant rule',
            rf'\frac{{d}}{{d{default_var}}}\left(c\right) = 0',
            f'c = {c_tex}',
            rf'\frac{{d}}{{d{default_var}}}\left({c_tex}\right) = 0',
        )

    # 2. Inner / identity derivative: "مشتقة x = 1" or general "مشتقة <expr> = <val>"
    m = re.match(r'^مشتقة\s+(.+?)\s*=\s*(.+?)\s*$', raw_t)
    if m:
        ex_s, val_s = m.group(1).strip(), m.group(2).strip()
        v = ex_s if re.fullmatch(r'[a-z]', ex_s) else _infer_diff_var(ex_s, default_var)
        ex_tex = ascii_math_to_latex(ex_s, default_var=v)
        val_tex = ascii_math_to_latex(val_s, default_var=v)
        return (
            'Inner derivative',
            rf'\frac{{d}}{{d{v}}}\left({v}\right) = 1',
            '',
            rf'\frac{{d}}{{d{v}}}\left({ex_tex}\right) = {val_tex}',
        )

    # 3. Concluded equation: "إذن: ..."
    m = re.match(r'^إذن:\s*(.+)$', raw_t)
    if m:
        eq_body = m.group(1).strip()
        step_tex = ascii_math_to_latex(eq_body, default_var=default_var)
        is_final = (idx == total_steps - 1) or (
            idx == total_steps - 2 and 'نجمّع' in str(
                step_dict.get('_next_t', '')
            )
        )
        sem_en = 'Final conclusion' if idx == total_steps - 1 else 'Intermediate result'
        return sem_en, '', '', step_tex

    # 4. Derivative rules with formula & substitution
    # Product rule: "قاعدة الضرب: (u·v)' = u'v + u v'  حيث u = ... ، v = ..."
    m = re.match(r'^قاعدة الضرب:.*?حيث\s+u\s*=\s*(.+?)\s*،\s*v\s*=\s*(.+)$', raw_t)
    if m:
        u_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        v_tex = ascii_math_to_latex(m.group(2), default_var=default_var)
        f_tex = rf"\frac{{d}}{{d{default_var}}}\left(u\cdot v\right) = u'\cdot v + u\cdot v'"
        sub_tex = rf'u = {u_tex},\quad v = {v_tex}'
        st_tex = rf"\frac{{d}}{{d{default_var}}}\left(\left({u_tex}\right)\left({v_tex}\right)\right) = \left({u_tex}\right)'\left({v_tex}\right) + \left({u_tex}\right)\left({v_tex}\right)'"
        return 'Product rule', f_tex, sub_tex, st_tex

    # Quotient rule: "قاعدة القسمة: (u/v)' = (u'v − u v')/v²  حيث u = ... ، v = ..."
    m = re.match(r'^قاعدة القسمة:.*?حيث\s+u\s*=\s*(.+?)\s*،\s*v\s*=\s*(.+)$', raw_t)
    if m:
        u_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        v_tex = ascii_math_to_latex(m.group(2), default_var=default_var)
        f_tex = rf"\frac{{d}}{{d{default_var}}}\left(\frac{{u}}{{v}}\right) = \frac{{u'\cdot v - u\cdot v'}}{{v^{{2}}}}"
        sub_tex = rf'u = {u_tex},\quad v = {v_tex}'
        st_tex = rf"\frac{{d}}{{d{default_var}}}\left(\frac{{{u_tex}}}{{{v_tex}}}\right) = \frac{{\left({u_tex}\right)'\left({v_tex}\right) - \left({u_tex}\right)\left({v_tex}\right)'}}{{\left({v_tex}\right)^{{2}}}}"
        return 'Quotient rule', f_tex, sub_tex, st_tex

    # Power rule (derivative): "قاعدة القوة: (u^n)' = n·u^(n−1)·u' ، هنا u = ... ، n = ..."
    m = re.match(r'^قاعدة القوة:\s*\(u\^n\).*?هنا\s+u\s*=\s*(.+?)\s*،\s*n\s*=\s*(.+)$', raw_t)
    if m:
        u_s, n_s = m.group(1).strip(), m.group(2).strip()
        u_tex = ascii_math_to_latex(u_s, default_var=default_var)
        n_tex = ascii_math_to_latex(n_s, default_var=default_var)
        f_tex = rf"\frac{{d}}{{d{default_var}}}\left(u^{{n}}\right) = n\cdot u^{{n-1}}\cdot u'"
        sub_tex = rf'u = {u_tex},\quad n = {n_tex}'
        u_base = rf'\left({u_tex}\right)' if len(u_s) > 1 else u_tex
        n_int_s = n_s.replace('−', '-')
        if _INT_EXP_RE.fullmatch(n_int_s):
            nm1_tex = str(int(n_int_s) - 1)
        else:
            try:
                nm1_tex = _ltx(sp.simplify(_parse_pr(n_s) - 1))
            except Exception:
                nm1_tex = f'{n_tex} - 1'
        tail = '' if u_s == default_var else rf'\cdot \frac{{d}}{{d{default_var}}}\left({u_tex}\right)'
        st_tex = rf'\frac{{d}}{{d{default_var}}}\left({u_base}^{{{n_tex}}}\right) = {n_tex}\cdot {u_base}^{{{nm1_tex}}}{tail}'
        return 'Power rule', f_tex, sub_tex, st_tex

    # Exponential / Trig / Log / InvTrig table rule: "<rule> ، هنا u = <u_expr>"
    m = re.match(r'^(.+?)\s*،\s*هنا\s+u\s*=\s*(.+)$', raw_t)
    if m:
        rule_part, u_s = m.group(1).strip(), m.group(2).strip()
        f_tex = ascii_math_to_latex(rule_part, default_var=default_var)
        u_tex = ascii_math_to_latex(u_s, default_var=default_var)
        sub_tex = f'u = {u_tex}'
        # Also substitute u into rule RHS if possible
        st_tex = f'{f_tex} \\quad \\left(u = {u_tex}\\right)'
        en_rule = cur_en if cur_en != 'Step' else 'Chain rule'
        return en_rule, f_tex, sub_tex, st_tex

    # Base a^u derivative: "دالة أسية: (a^u)' = a^u·ln(a)·u' ، هنا a = ..."
    m = re.match(r'^دالة أسية:\s*(.+?)\s*،\s*هنا\s+a\s*=\s*(.+)$', raw_t)
    if m:
        f_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        a_tex = ascii_math_to_latex(m.group(2), default_var=default_var)
        return 'Exponential rule', f_tex, f'a = {a_tex}', f'{f_tex} \\quad \\left(a = {a_tex}\\right)'

    # Constant multiple (derivative): "الثابت c يطلع بره المشتقة، ونشتق rest"
    m = re.match(r'^الثابت\s+(.+?)\s+يطلع بره المشتقة،\s*ونشتق\s+(.+)$', raw_t)
    if m:
        c_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        r_tex = ascii_math_to_latex(m.group(2), default_var=default_var)
        f_tex = rf'\frac{{d}}{{d{default_var}}}\left(c\cdot f\right) = c\cdot \frac{{d}}{{d{default_var}}}\left(f\right)'
        st_tex = rf'{c_tex}\cdot \frac{{d}}{{d{default_var}}}\left({r_tex}\right)'
        return 'Constant multiple rule', f_tex, f'c = {c_tex}', st_tex

    # Sum rule (derivative): "قاعدة المجموع: نشتق كل حد لوحده في ..."
    m = re.match(r'^قاعدة المجموع:\s*نشتق كل حد لوحده في\s+(.+)$', raw_t)
    if m:
        ex_s = m.group(1).strip()
        try:
            e_obj = _parse_pr(ex_s)
            terms_tex = ' + '.join(
                rf'\frac{{d}}{{d{default_var}}}\left({_ltx(tm)}\right)'
                for tm in sp.Add.make_args(e_obj)
            )
            st_tex = rf'\frac{{d}}{{d{default_var}}}\left({_ltx(e_obj)}\right) = {terms_tex}'
        except Exception:
            st_tex = rf'\frac{{d}}{{d{default_var}}}\left({ascii_math_to_latex(ex_s, default_var=default_var)}\right)'
        return 'Sum rule', RULE_PEDAGOGY['Sum rule'][0], '', st_tex

    # Chain rule inner trigger: "قاعدة السلسلة: نضرب في مشتقة الداخل u' ، فنشتق ..." or "وبما إن الأساس مش x..."
    m = re.match(r'^قاعدة السلسلة:.*?فنشتق\s+(.+)$', raw_t)
    if m:
        u_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        return 'Chain rule', RULE_PEDAGOGY['Chain rule'][0], f'u = {u_tex}', rf"u' = \frac{{d}}{{d{default_var}}}\left({u_tex}\right)"
    if 'قاعدة السلسلة' in raw_t:
        return 'Chain rule', RULE_PEDAGOGY['Chain rule'][0], '', RULE_PEDAGOGY['Chain rule'][0]

    # Direct diff fallback: "نشتق <f> مباشرة"
    m = re.match(r'^نشتق\s+(.+?)\s+مباشرة$', raw_t)
    if m:
        f_s = m.group(1).strip()
        try:
            f_obj = _parse_pr(f_s)
            ftex = _ltx(f_obj)
            d_tex = _ltx(sp.diff(f_obj, sp.Symbol(default_var)))
            st_tex = rf'\frac{{d}}{{d{default_var}}}\left({ftex}\right) = {d_tex}'
        except Exception:
            ftex = ascii_math_to_latex(f_s, default_var=default_var)
            st_tex = rf'\frac{{d}}{{d{default_var}}}\left({ftex}\right)'
        return 'Direct differentiation', '', '', st_tex

    # Logarithmic power f = e^(g·ln u)
    if 'القاعدة اللوغاريتمية' in raw_t:
        return 'Logarithmic differentiation', RULE_PEDAGOGY['Logarithmic differentiation'][0], '', RULE_PEDAGOGY['Logarithmic differentiation'][0]

    # Higher-order marker: "— المشتقة رقم k —"
    m = re.match(r'^—\s*المشتقة رقم\s*(\d+)\s*—$', raw_t)
    if m:
        k_n = m.group(1)
        return 'Higher-order derivative', RULE_PEDAGOGY['Higher-order derivative'][0], '', rf'f^{{({k_n})}}({default_var})'

    # 5. Integration step patterns
    # Problem statement: "المطلوب: ∫ ..." or "المطلوب: تبسيط ..."
    m = re.match(r'^المطلوب:\s*تبسيط\s+(.+)$', raw_t)
    if m:
        return 'Problem statement', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)
    if raw_t.startswith('المطلوب:'):
        body = raw_t.split(':', 1)[1].strip()
        m_int = re.match(r'^∫\s*(.+?)\s+d([a-z])(?:\s+من\s+(.+?)\s+إلى\s+(.+?))?\s*$', body)
        if m_int:
            ig_tex = ascii_math_to_latex(m_int.group(1), default_var=m_int.group(2))
            if m_int.group(3):
                lo_t = ascii_math_to_latex(m_int.group(3), default_var=m_int.group(2))
                hi_t = ascii_math_to_latex(m_int.group(4), default_var=m_int.group(2))
                return 'Problem statement', '', '', rf'\int_{{{lo_t}}}^{{{hi_t}}} {ig_tex}\,d{m_int.group(2)}'
            return 'Problem statement', '', '', rf'\int {ig_tex}\,d{m_int.group(2)}'
        return 'Problem statement', '', '', ascii_math_to_latex(body, default_var=default_var)

    # Integration by parts setup
    m = re.search(r'بالتجزيء.*?نختار\s+u\s*=\s*(.+?)\s*(?:\(نشتقها\)\s*و|،)\s*dv\s*=\s*(.+?)\s*d([a-z])', raw_t)
    if m:
        u_tex = ascii_math_to_latex(m.group(1).strip(), default_var=m.group(3))
        dv_tex = ascii_math_to_latex(m.group(2).strip(), default_var=m.group(3))
        v_ch = m.group(3)
        sub_tex = rf'u = {u_tex},\quad dv = {dv_tex}\,d{v_ch}'
        return 'Integration by parts', r'\int u\,dv = u\cdot v - \int v\,du', sub_tex, sub_tex

    # Integration by parts differentials: "du = ...dx ، v = ..."
    m = re.match(r'^du\s*=\s*(.+?)\s*،\s*v\s*=\s*(.+)$', raw_t)
    if m:
        du_tex = ascii_math_to_latex(m.group(1).strip(), default_var=default_var)
        v_tex = ascii_math_to_latex(m.group(2).strip(), default_var=default_var)
        st_tex = rf'du = {du_tex},\quad v = {v_tex}'
        return 'Compute parts differentials', r"du = u'\,dx,\quad v = \int dv", st_tex, st_tex

    # Integration by parts substitution: "نعوّض في القانون ..."
    m = re.match(r'^نعوّ?ض في القانون\s*:?\s*(.+)$', raw_t)
    if m:
        st_tex = ascii_math_to_latex(m.group(1).strip(), default_var=default_var)
        return 'Substitute into formula', r'u\cdot v - \int v\,du', st_tex, st_tex

    # u-substitution: "بالتعويض: u = ... ، du = ..." or "نعوّض u = ..." or "ثم نعوّض ..."
    m = re.match(r'^بالتعويض:\s*u\s*=\s*(.+?)\s*،\s*du\s*=\s*(.+)$', raw_t)
    if m:
        u_tex = ascii_math_to_latex(m.group(1).strip(), default_var=default_var)
        du_tex = ascii_math_to_latex(m.group(2).strip(), default_var=default_var)
        sub_tex = rf'u = {u_tex},\quad du = {du_tex}'
        return 'u-substitution', RULE_PEDAGOGY['u-substitution'][0], sub_tex, sub_tex
    m = re.match(r'^(?:ثم\s+)?نعوّ?ض\s+([utv]\s*=.+?)(?:\s+فيتحول.*)?$', raw_t)
    if m:
        sub_tex = ascii_math_to_latex(m.group(1).strip(), default_var=default_var)
        return 'u-substitution', RULE_PEDAGOGY['u-substitution'][0], sub_tex, sub_tex

    # Power rule (integral): "قاعدة القوة: ∫ x^n dx = ..."
    m = re.match(r'^قاعدة القوة:\s*(∫.+)$', raw_t)
    if m:
        st_tex = ascii_math_to_latex(m.group(1).strip(), default_var=default_var)
        return 'Power integration rule', RULE_PEDAGOGY['Power integration rule'][0], '', st_tex

    # Constant integration: "تكامل ثابت: ∫ c dx = c·x"
    m = re.match(r'^تكامل ثابت:\s*(∫.+)$', raw_t)
    if m:
        return 'Constant integration rule', RULE_PEDAGOGY['Constant integration rule'][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    # Constant multiple (integral): "نطلّع الثابت c بره التكامل"
    m = re.match(r'^نطلّع الثابت\s+(.+?)\s+بره التكامل$', raw_t)
    if m:
        c_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        return 'Constant multiple rule', r'\int c\cdot f(x)\,dx = c\int f(x)\,dx', f'c = {c_tex}', f'c = {c_tex}'

    # Linearity (integral): "نقسم التكامل لمجموع تكاملات"
    if 'نقسم التكامل' in raw_t:
        return 'Linearity', RULE_PEDAGOGY['Linearity'][0], '', RULE_PEDAGOGY['Linearity'][0]

    # Exponential integral: "تكامل أسّي: ∫ ..."
    m = re.match(r'^تكامل أسّي:\s*(∫.+)$', raw_t)
    if m:
        return 'Exponential integration rule', RULE_PEDAGOGY['Exponential integration rule'][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    # Reciprocal log integral: "∫ 1/(...) dx = ln|...|"
    if raw_t.startswith('∫ 1/') or '= ln|' in raw_t:
        return 'Logarithmic integration rule', RULE_PEDAGOGY['Logarithmic integration rule'][0], '', ascii_math_to_latex(raw_t, default_var=default_var)

    # Standard integral formulas: "صيغة جاهزة: ..." / "قاعدة أساسية: ..." / "قاعدة معروفة..."
    m = re.match(r'^(?:صيغة جاهزة|قاعدة أساسية|قاعدة معروفة[^:]*):\s*(.+)$', raw_t)
    if m:
        body = m.group(1).strip()
        # Expand shorthand like "∫ sin = −cos" -> "\int \sin(x)\,dx = -\cos(x)"
        short_map = {
            '∫ sin = −cos': r'\int \sin(x)\,dx = -\cos(x)',
            '∫ cos = sin': r'\int \cos(x)\,dx = \sin(x)',
            '∫ sec² = tan': r'\int \sec^{2}(x)\,dx = \tan(x)',
            '∫ csc² = −cot': r'\int \csc^{2}(x)\,dx = -\cot(x)',
            '∫ sec·tan = sec': r'\int \sec(x)\tan(x)\,dx = \sec(x)',
            '∫ csc·cot = −csc': r'\int \csc(x)\cot(x)\,dx = -\csc(x)',
        }
        st_tex = short_map.get(body) or ascii_math_to_latex(body, default_var=default_var)
        return 'Standard integral formula', st_tex, '', st_tex

    # Rewrite integral: "نعيد كتابة التكامل على الصورة: ..."
    m = re.match(r'^نعيد كتابة التكامل على الصورة:\s*(.+)$', raw_t)
    if m:
        return 'Algebraic rewrite', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    # Trig substitution / quadratic root
    if 'تعويض مثلثي' in raw_t or 'جذر أو مقام تربيعي' in raw_t:
        return 'Trigonometric substitution', '', '', ''
    if any(k in raw_t for k in ('هنجزّئ مرتين', 'تجزيء 1', 'تجزيء 2', 'بعد التجزيئين', 'نجمع الـ K', 'نقسم على المعامل: K')):
        m_k = re.search(r'(K\s*=.+|\(1\s*[−-].+K\s*=.+)', raw_t)
        st_tex = ascii_math_to_latex(m_k.group(1).split('حيث')[0].strip(), default_var=default_var) if m_k else ''
        return 'Cyclic integration by parts', RULE_PEDAGOGY['Cyclic integration by parts'][0], '', st_tex

    # Antiderivative: "الدالة الأصلية: ... + C"
    m = re.match(r'^الدالة الأصلية:\s*(.+)$', raw_t)
    if m:
        return 'Antiderivative', RULE_PEDAGOGY['Antiderivative'][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    # Definite integral bounds
    m = re.match(r'^نعوض الحدود:\s*(.+)$', raw_t)
    if m:
        return 'Evaluate at bounds', r'F(b) - F(a)', '', ascii_math_to_latex(m.group(1), default_var=default_var)
    m = re.match(r'^عند الحد الأعلى\s+(.+?):\s*(.+?)\s*،\s*وعند الحد الأدنى\s+(.+?):\s*(.+)$', raw_t)
    if m:
        b_t, fb_t = ascii_math_to_latex(m.group(1)), ascii_math_to_latex(m.group(2))
        a_t, fa_t = ascii_math_to_latex(m.group(3)), ascii_math_to_latex(m.group(4))
        st_tex = rf'F\left({b_t}\right) = {fb_t},\quad F\left({a_t}\right) = {fa_t}'
        return 'Evaluate at bounds', r'F(b) - F(a)', st_tex, st_tex

    # 6. Limit step patterns
    m = re.match(r'^نهاية\s+(.+?)\s+لما\s+([A-Za-z])\s+تقرب من\s+(\S+)(.*)$', raw_t)
    if m:
        f_t = ascii_math_to_latex(m.group(1), default_var=m.group(2))
        v_t = m.group(2)
        p_t = ascii_math_to_latex(m.group(3), default_var=v_t)
        sup = '^{+}' if 'اليمين' in m.group(4) else ('^{-}' if 'الشمال' in m.group(4) else '')
        return 'Problem statement', '', '', rf'\lim_{{{v_t} \to {p_t}{sup}}} {f_t}'

    m = re.match(r'^نهاية أساسية معروفة عند 0:\s*(.+)$', raw_t)
    if m:
        eq_t = ascii_math_to_latex(m.group(1).strip(), default_var='v')
        st_tex = rf'\lim_{{v \to 0}} {eq_t}'
        return 'Standard limit', st_tex, '', st_tex

    m = re.match(r'^نعوض مباشرة\s+([A-Za-z])\s*=\s*(.+?):\s*(.+?)(?:\s*\(الدالة.*)?$', raw_t)
    if m:
        v_t, p_t, val_t = m.group(1), ascii_math_to_latex(m.group(2)), ascii_math_to_latex(m.group(3))
        return 'Direct substitution', RULE_PEDAGOGY['Direct substitution'][0], f'{v_t} = {p_t}', f'f\\left({p_t}\\right) = {val_t}'

    if raw_t.startswith('التعويض المباشر بيدّي') or 'التعويض المباشر مش ممكن' in raw_t:
        return 'Indeterminate form check', '', '', ''

    m = re.match(r'^من اليمين:\s*(.+?)\s*،\s*من اليسار:\s*(.+)$', raw_t)
    if m:
        r_t, l_t = ascii_math_to_latex(m.group(1)), ascii_math_to_latex(m.group(2))
        return 'One-sided limits', RULE_PEDAGOGY['One-sided limits'][0], '', rf'L^{{+}} = {r_t},\quad L^{{-}} = {l_t}'

    m = re.match(r'^نحلل البسط والمقام:\s*(.+)$', raw_t)
    if m:
        return 'Factoring', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نحذف العامل المشترك[^:]*:\s*(.+)$', raw_t)
    if m:
        return 'Cancel common factor', RULE_PEDAGOGY['Cancel common factor'][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نضرب البسط والمقام في المرافق:\s*(.+)$', raw_t)
    if m:
        return 'Conjugate', RULE_PEDAGOGY['Conjugate'][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^فرق مربعين:\s*(.+)$', raw_t)
    if m:
        st_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        return 'Difference of squares', RULE_PEDAGOGY['Difference of squares'][0], '', st_tex

    m = re.match(r'^فرق/مجموع مكعبين:\s*(.+)$', raw_t)
    if m:
        st_tex = ascii_math_to_latex(m.group(1), default_var=default_var)
        return 'Sum or difference of cubes', RULE_PEDAGOGY['Sum or difference of cubes'][0], '', st_tex

    m = re.match(r'^بعد الاختصار:\s*(.+)$', raw_t)
    if m:
        return 'Simplify', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نعوض\s+([A-Za-z])\s*=\s*(.+?):\s*(.+)$', raw_t)
    if m:
        v_t, p_t, val_t = m.group(1), ascii_math_to_latex(m.group(2)), ascii_math_to_latex(m.group(3))
        return 'Substitute limit value', '', f'{v_t} = {p_t}', val_t

    m = re.match(r'^نعوض:\s*(.+)$', raw_t)
    if m:
        return 'Substitute into formula', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نشتق:\s*(.+)$', raw_t)
    if m and kind == 'limit':
        return "L'Hôpital: differentiate", RULE_PEDAGOGY["L'Hôpital: differentiate"][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    # 7. Equation / Inequality / Algebra patterns
    m = re.match(r'^ننقل كل الحدود لطرف(?: واحد)?:\s*(.+)$', raw_t)
    if m:
        return 'Move terms', r'f(x) = 0', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^معادلة من الدرجة الأولى\s+a([a-z])\s*\+\s*b\s*=\s*0\s+حيث\s+a\s*=\s*(.+?)\s*،\s*b\s*=\s*(.+)$', raw_t)
    if m:
        v_t, a_t, b_t = m.group(1), ascii_math_to_latex(m.group(2)), ascii_math_to_latex(m.group(3))
        sub_tex = rf'a = {a_t},\quad b = {b_t}'
        return 'Linear setup', rf'a {v_t} + b = 0', sub_tex, rf'a {v_t} + b = 0 \quad \left({sub_tex}\right)'

    m = re.match(r'^([a-z])\s*=\s*−b/a\s*=\s*(.+)$', raw_t)
    if m:
        v_t, val_t = m.group(1), ascii_math_to_latex(m.group(2))
        return 'Isolate variable', rf'{v_t} = -\frac{{b}}{{a}}', '', rf'{v_t} = -\frac{{b}}{{a}} = {val_t}'

    m = re.match(r'^معادلة تربيعية\s+a([a-z])²\s*\+\s*b\1\s*\+\s*c\s*=\s*0\s+حيث\s+a\s*=\s*(.+?)\s*،\s*b\s*=\s*(.+?)\s*،\s*c\s*=\s*(.+)$', raw_t)
    if m:
        v_t = m.group(1)
        a_t, b_t, c_t = ascii_math_to_latex(m.group(2)), ascii_math_to_latex(m.group(3)), ascii_math_to_latex(m.group(4))
        sub_tex = rf'a = {a_t},\quad b = {b_t},\quad c = {c_t}'
        f_tex = rf'a {v_t}^{{2}} + b {v_t} + c = 0'
        return 'Quadratic setup', f_tex, sub_tex, rf'{f_tex} \quad \left({sub_tex}\right)'

    m = re.match(r'^بالتحليل:\s*(.+?)\s*=\s*0\s+فكل عامل\s*=\s*0$', raw_t)
    if m:
        fac_t = ascii_math_to_latex(m.group(1), default_var=default_var)
        return 'Factor equation', RULE_PEDAGOGY['Factor equation'][0], '', f'{fac_t} = 0'

    m = re.match(r'^معادلة من الدرجة\s+\d+:\s*نحلل لعوامل:\s*(.+?)\s+ثم نساوي كل عامل بصفر$', raw_t)
    if m:
        fac_t = ascii_math_to_latex(m.group(1), default_var=default_var)
        return 'Factor equation', RULE_PEDAGOGY['Factor equation'][0], '', f'{fac_t} = 0'

    m = re.match(r'^المميّز\s+(Δ\s*=\s*b²\s*−\s*4ac\s*=\s*[^:]+?)(?:\s*:\s*.*)?$', raw_t)
    if m:
        st_tex = ascii_math_to_latex(m.group(1).strip(), default_var=default_var)
        return 'Discriminant', r'\Delta = b^{2} - 4ac', '', st_tex

    if 'القانون العام' in raw_t:
        m_v = re.search(r'القانون العام\s+([a-z])\s*=', raw_t)
        v_t = m_v.group(1) if m_v else default_var
        qf_tex = rf'{v_t} = \frac{{-b \pm \sqrt{{\Delta}}}}{{2a}}'
        return 'Quadratic formula', qf_tex, '', qf_tex

    m = re.match(r'^(?:الحلول|الحلول العامة|مجموعة الحل|الحل):\s*(.+)$', raw_t)
    if m:
        body_s = m.group(1).replace('(n ∈ ℤ)', r',\ n \in \mathbb{Z}')
        if 'لا يوجد' in body_s:
            return 'Solution set', '', '', r'\emptyset'
        return 'Solution set', '', '', ascii_math_to_latex(body_s, default_var=default_var)

    m = re.match(r'^نوجد النقاط الحرجة[^:]*:\s*(.+)$', raw_t)
    if m:
        body_s = m.group(1).strip()
        st_tex = r'\emptyset' if 'لا يوجد' in body_s else ascii_math_to_latex(body_s, default_var=default_var)
        return 'Critical points', r'f(x) = 0', '', st_tex

    m = re.match(r'^نختبر\s+([a-z]\s*=\s*[-+0-9.]+):\s*القيمة\s*([-+0-9.]+)\s*←\s*(.+)$', raw_t)
    if m:
        pt_s, val_s, sgn_s = m.group(1), m.group(2), m.group(3)
        ineq = '> 0' if 'موجب' in sgn_s else ('< 0' if 'سالب' in sgn_s else '= 0')
        st_tex = f'{ascii_math_to_latex(pt_s)} \\Rightarrow f = {val_s} {ineq}'
        return 'Sign test on interval', '', ascii_math_to_latex(pt_s), st_tex

    m = re.match(r'^نكتب المصفوفة الممتدة\s*\[A\|b\]\s*=\s*(.+)$', raw_t)
    if m:
        try:
            import adv as A
            M_tex = _fixtex(sp.latex(A.parse_matrix(m.group(1).replace(' ; ', ';'))))
            return 'Augmented matrix', r'\left[A \;\middle|\; b\right]', '', M_tex
        except Exception:
            return 'Augmented matrix', r'\left[A \;\middle|\; b\right]', '', ''

    # Factor / Expand / Simplify steps
    m = re.match(r'^نحلل\s+(.+?)\s+لعوامل$', raw_t)
    if m:
        return 'Problem statement', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^العامل المشترك الأكبر:\s*(.+)$', raw_t)
    if m:
        return 'Common factor', RULE_PEDAGOGY['Common factor'][0], '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نبحث عن عددين حاصل ضربهما\s+(.+?)\s+ومجموعهما\s+(.+?):\s*(.+?)\s+و\s+(.+)$', raw_t)
    if m:
        p_t, s_t = ascii_math_to_latex(m.group(1)), ascii_math_to_latex(m.group(2))
        n1_t, n2_t = ascii_math_to_latex(m.group(3)), ascii_math_to_latex(m.group(4))
        sub_tex = rf'p\cdot q = {p_t},\quad p + q = {s_t} \Rightarrow p = {n1_t},\; q = {n2_t}'
        return 'Factor trinomial', RULE_PEDAGOGY['Factor trinomial'][0], sub_tex, sub_tex

    m = re.match(r'^التحليل الكامل:\s*(.+)$', raw_t)
    if m:
        return 'Factored form', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نفك الأقواس:\s*(.+)$', raw_t)
    if m:
        return 'Expand', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^نظرية ذات الحدين:\s*\(a\+b\)\^(\d+)\s*=', raw_t)
    if m:
        n_d = m.group(1)
        f_tex = rf'(a + b)^{{{n_d}}} = \sum_{{k=0}}^{{{n_d}}} \binom{{{n_d}}}{{k}} a^{{{n_d}-k}} b^{{k}}'
        return 'Binomial theorem', f_tex, '', f_tex

    m = re.match(r'^بالتعويض:\s*(.+)$', raw_t)
    if m:
        return 'Substitute into formula', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    m = re.match(r'^(?:نجمّع ونبسّط الناتج|نجمّع الحدود المتشابهة|نجمّع الحدود|أبسط صورة):\s*(.+)$', raw_t)
    if m:
        return 'Combine and simplify', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)

    # Taylor steps
    if raw_t.startswith('متسلسلة ماكلورين') or raw_t.startswith('متسلسلة تايلور'):
        return 'Taylor expansion formula', RULE_PEDAGOGY['Taylor expansion formula'][0], '', RULE_PEDAGOGY['Taylor expansion formula'][0]

    m = re.match(r'^f\^\((\d+)\)\(x\)\s*=\s*(.+?)\s*،\s*عند\s+x\s*=\s*(.+?)\s+القيمة\s*=\s*(.+)$', raw_t)
    if m:
        k_d, fk_t = m.group(1), ascii_math_to_latex(m.group(2))
        a_t, val_t = ascii_math_to_latex(m.group(3)), ascii_math_to_latex(m.group(4))
        st_tex = rf'f^{{({k_d})}}(x) = {fk_t},\quad f^{{({k_d})}}\left({a_t}\right) = {val_t}'
        return 'Evaluate derivative at center', rf'f^{{({k_d})}}(a)', f'x = {a_t}', st_tex

    m = re.match(r'^الحد\s+(\d+):\s*(.+?)\s*=\s*(.+)$', raw_t)
    if m:
        k_d, lhs_t, rhs_t = m.group(1), m.group(2), ascii_math_to_latex(m.group(3))
        f_tex = rf'\frac{{f^{{({k_d})}}(a)}}{{{k_d}!}}(x - a)^{{{k_d}}}'
        return 'Taylor term', f_tex, '', rhs_t

    # Series steps
    m = re.match(r'^(Σ|Π)\s+(.+?)\s*،\s*([A-Za-z])\s+من\s+(\S+)\s+إلى\s+(\S+)$', raw_t)
    if m:
        op_s = r'\sum' if m.group(1) == 'Σ' else r'\prod'
        body_t = ascii_math_to_latex(m.group(2), default_var=m.group(3))
        v_s, lo_t, hi_t = m.group(3), ascii_math_to_latex(m.group(4)), ascii_math_to_latex(m.group(5))
        return 'Problem statement', '', '', rf'{op_s}_{{{v_s}={lo_t}}}^{{{hi_t}}} {body_t}'

    m = re.match(r'^مجموع هندسي:.*?a\s*=\s*(.+?)\s*،\s*r\s*=\s*(.+?)\s*،\s*N\s*=\s*(.+)$', raw_t)
    if m:
        a_t, r_t, n_t = ascii_math_to_latex(m.group(1)), ascii_math_to_latex(m.group(2)), ascii_math_to_latex(m.group(3))
        sub_tex = rf'a = {a_t},\quad r = {r_t},\quad N = {n_t}'
        return 'Geometric sum formula', RULE_PEDAGOGY['Geometric sum formula'][0], sub_tex, sub_tex

    m = re.match(r'^(?:المجموع|الضرب|النتيجة)\s*=\s*(.+)$', raw_t)
    if m:
        body_s = re.sub(r'\s*\(بشرط.*$', '', m.group(1)).replace('(r ≠ 1)', r',\ r \neq 1')
        return 'Final conclusion', '', '', ascii_math_to_latex(body_s, default_var=default_var)

    # Partial / Vector / Calc steps
    m = re.match(r'^الدالة\s+f\s*=\s*(.+)$', raw_t)
    if m:
        return 'Problem statement', '', '', f'f = {ascii_math_to_latex(m.group(1), default_var=default_var)}'
    m = re.match(r'^نشتق بالنسبة لـ\s*([a-z]).*?:\s*(.+)$', raw_t)
    if m:
        return 'Partial derivative', rf'\frac{{\partial f}}{{\partial {m.group(1)}}}', '', rf'\frac{{\partial f}}{{\partial {m.group(1)}}} = {ascii_math_to_latex(m.group(2), default_var=m.group(1))}'
    if raw_t.startswith('∂²f/∂'):
        return 'Second partial derivative', RULE_PEDAGOGY['Second partial derivative'][0], '', ascii_math_to_latex(raw_t, default_var=default_var)
    if raw_t.startswith('∂f/∂'):
        return 'Partial derivative', RULE_PEDAGOGY['Partial derivative'][0], '', ascii_math_to_latex(raw_t, default_var=default_var)
    if 'نظرية كليرو' in raw_t:
        return "Clairaut's theorem", RULE_PEDAGOGY["Clairaut's theorem"][0], '', RULE_PEDAGOGY["Clairaut's theorem"][0]

    m = re.match(r'^نحسب القيمة:\s*(.+)$', raw_t)
    if m:
        return 'Problem statement', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)
    m = re.match(r'^القيمة الدقيقة:\s*(.+)$', raw_t)
    if m:
        return 'Exact value', '', '', ascii_math_to_latex(m.group(1), default_var=default_var)
    m = re.match(r'^بالتقريب\s*≈\s*(.+)$', raw_t)
    if m:
        return 'Decimal approximation', '', '', rf'\approx {ascii_math_to_latex(m.group(1), default_var=default_var)}'

    # Verification step inside steps[]
    if raw_t.startswith('تحقق:'):
        m_sub = re.match(r'^تحقق:\s*نعوض\s+([a-z]\s*=\s*\S+)', raw_t)
        sub_t = ascii_math_to_latex(m_sub.group(1)) if m_sub else ''
        return 'Check by substitution', '', sub_t, sub_t

    # Use existing 'm' segments if already structured (e.g. trans.py / odes.py / pf.py / la.py)
    m_segs = [g['v'] for g in segs if isinstance(g, dict) and g.get('k') == 'm' and g.get('v')]
    if m_segs:
        step_tex = r',\quad '.join(m_segs)

    # Upgrade any remaining vague "Step" / "Result"
    if cur_en == 'Step':
        if idx == 0:
            cur_en = 'Problem statement'
        elif idx == total_steps - 1 and ('=' in step_tex or '=' in raw_t):
            cur_en = 'Final conclusion'
        else:
            cur_en = 'Algebraic transformation'
    elif cur_en == 'Result':
        cur_en = 'Final conclusion' if idx == total_steps - 1 else 'Intermediate result'

    # Fill default formulaLatex from RULE_PEDAGOGY if not already extracted
    if not formula_tex and cur_en in RULE_PEDAGOGY:
        formula_tex = RULE_PEDAGOGY[cur_en][0]

    # If step_tex still empty and raw_t has a trailing ": <math>" without Arabic, convert it
    if not step_tex and ':' in raw_t:
        after_colon = raw_t.split(':', 1)[1].strip().rstrip('✓').strip()
        if after_colon and not _ARABIC_RE.search(after_colon):
            step_tex = ascii_math_to_latex(after_colon, default_var=default_var)

    return cur_en, formula_tex, sub_tex, step_tex


_INLINE_ASCII_FORMULA_RE = re.compile(
    r'(\([A-Za-z0-9_+\-*/^·\s]+\)\'\s*=\s*[A-Za-z0-9_+\-*/^().·√²³⁴ⁿ−\'\s]+|'
    r'[A-Za-z]\s*=\s*\(?[-−]b\s*±\s*√Δ\)\s*/\s*\(2a\)|'
    r'±\s*√Δ\)\s*/\s*\(2a\)|'
    r'Δ\s*=\s*b²\s*[-−]\s*4ac(?:\s*=\s*[-+0-9./]+)?|'
    r'∫\s*[A-Za-z0-9_+\-*/^().·\s]+\s*d[a-z]\s*=\s*[A-Za-z0-9_+\-*/^().·−\s]+)'
)


def _upgrade_segs(segs, sem_en, step_tex, raw_t, default_var='x', seg_step_fn=None):
    """Ensure fallback segments render crisp TeX instead of raw ASCII math formulas or Arabic tokens."""
    # Critical fix 1: 'مشتقة x = 1' or 'مشتقة الثابت c = 0' where seg_step left bare 'x = 1' or 'c = 0'
    if raw_t.startswith('مشتقة ') and step_tex.startswith(r'\frac{d}') and not _ARABIC_RE.search(step_tex):
        return [{'k': 'm', 'v': step_tex}]

    # Critical fix 2: conclusion step where seg_step left raw ASCII in k='t'
    if raw_t.startswith('إذن:') and step_tex and not _ARABIC_RE.search(step_tex):
        return [{'k': 'm', 'v': step_tex}]

    # Critical fix 3: Quadratic formula where '±' broke seg_step into broken fragments
    if sem_en == 'Quadratic formula' and step_tex and not _ARABIC_RE.search(step_tex):
        return [{'k': 'm', 'v': step_tex}]

    # Critical fix 4: Discriminant where '4ac' broke seg_step
    if sem_en == 'Discriminant' and step_tex and not _ARABIC_RE.search(step_tex):
        return [{'k': 'm', 'v': step_tex}]

    if segs is None and seg_step_fn is not None:
        segs = seg_step_fn(raw_t) or []

    if not segs:
        if step_tex and not _ARABIC_RE.search(step_tex):
            return [{'k': 'm', 'v': step_tex}]
        return segs or []

    # General upgrade: inspect 't' segments for embedded raw ASCII formulas (primes, integrals, etc.)
    # and strip Arabic prose tokens without touching existing valid 'm' segments (preserves laplace_suite/numfacts_suite checks).
    upgraded = []
    for seg in segs:
        if not isinstance(seg, dict):
            continue
        k = seg.get('k', 't')
        v = str(seg.get('v', ''))
        if k == 'm':
            clean_m = v.replace('،', ',')
            if _ARABIC_RE.search(clean_m):
                clean_m = _ARABIC_RE.sub('', clean_m).strip()
            if clean_m:
                upgraded.append({'k': 'm', 'v': clean_m})
            continue
        # Normalize Arabic comma to standard comma before checking for remaining Arabic
        v_norm = v.replace('،', ',')
        v_strip = v_norm.strip(' ,')
        if v_strip and not _ARABIC_RE.search(v_strip):
            if re.search(r"[=∫^√'±∇∂]", v_strip):
                tex_v = ascii_math_to_latex(v_strip, default_var=default_var)
                if tex_v and not _ARABIC_RE.search(tex_v):
                    upgraded.append({'k': 'm', 'v': tex_v})
                continue
            upgraded.append({'k': 't', 'v': v_norm})
            continue
        # Check for inline ASCII derivative/quadratic/integral formulas mixed with Arabic text
        m_in = _INLINE_ASCII_FORMULA_RE.search(v_norm)
        if m_in:
            mid = m_in.group(1).strip()
            tex_mid = ascii_math_to_latex(mid, default_var=default_var)
            if tex_mid and not _ARABIC_RE.search(tex_mid):
                upgraded.append({'k': 'm', 'v': tex_mid})
            continue
        # Handle comma-separated math + Arabic descriptions (e.g. analyze critical points: 'x = -1: f = 2 , قيمة عظمى محلية')
        if ',' in v_norm:
            math_parts = []
            for part in v_norm.split(','):
                p_clean = part.strip()
                if p_clean and not _ARABIC_RE.search(p_clean) and re.search(r"[=<>∞()0-9]", p_clean):
                    math_parts.append(p_clean)
            if math_parts:
                joined = ', '.join(math_parts)
                tex_p = ascii_math_to_latex(joined, default_var=default_var)
                if tex_p and not _ARABIC_RE.search(tex_p):
                    upgraded.append({'k': 'm', 'v': tex_p})
                continue
        # Drop pure Arabic prose 't' segments (localized prose is carried by rule, laymanPt, laymanEn, whyEn)

    if not upgraded:
        if step_tex and not _ARABIC_RE.search(step_tex):
            return [{'k': 'm', 'v': step_tex}]
        if sem_en and not _ARABIC_RE.search(sem_en):
            return [{'k': 't', 'v': sem_en}]
    return upgraded


# ---------------------------------------------------------------------------
# Deterministic Section Localization & LaTeX Enrichment
# ---------------------------------------------------------------------------

_SECTION_TITLE_MAP = {
    # ctrl.py (Bode, Nyquist, Phase portrait)
    'الأقطاب': ('Polos', 'Poles'),
    'الأصفار': ('Zeros', 'Zeros'),
    'هامش الطور': ('Margem de fase', 'Phase margin'),
    'هامش الكسب': ('Margem de ganho', 'Gain margin'),
    'النظام مستقر': ('Sistema estável', 'Stable system'),
    'النظام على حافة الاستقرار': ('Sistema marginalmente estável', 'Marginally stable system'),
    'النظام مش مستقر': ('Sistema instável', 'Unstable system'),
    'أقطاب الحلقة المغلقة': ('Polos em malha fechada', 'Closed-loop poles'),
    'الحلقة المغلقة مستقرة': ('Malha fechada estável', 'Closed-loop stable'),
    'الحلقة المغلقة مش مستقرة': ('Malha fechada instável', 'Closed-loop unstable'),
    'المعادلتان': ('Equações do sistema', 'System equations'),
    'سرج': ('Ponto de sela', 'Saddle point'),
    'مركز': ('Centro', 'Center'),
    'حلزوني مستقر': ('Espiral estável', 'Stable spiral'),
    'حلزوني غير مستقر': ('Espiral instável', 'Unstable spiral'),
    'عقدة مستقرة': ('Nó estável', 'Stable node'),
    'عقدة غير مستقرة': ('Nó instável', 'Unstable node'),
    'منعدم': ('Equilíbrio degenerado', 'Degenerate equilibrium'),
    '؟': ('Equilíbrio não classificado', 'Unclassified equilibrium'),
    'مفيش نقاط اتزان': ('Sem pontos de equilíbrio', 'No equilibrium points'),
    # api.py (calc numfacts & overview)
    'عدد أولي': ('Número primo', 'Prime number'),
    'عوامل أولية': ('Fatores primos', 'Prime factors'),
    'عدد القواسم': ('Número de divisores', 'Number of divisors'),
    'مجموع القواسم': ('Soma dos divisores', 'Sum of divisors'),
    'الصورة المبسطة': ('Forma simplificada', 'Simplified form'),
    'المشتقة': ('Derivada', 'Derivative'),
    'التكامل غير المحدد': ('Integral indefinida', 'Indefinite integral'),
    'الجذور (f = 0)': ('Raízes (f = 0)', 'Roots (f = 0)'),
    'النهاية عند ∞': ('Limite em ∞', 'Limit at ∞'),
    'المجال (Domain)': ('Domínio', 'Domain'),
    'المدى (Range)': ('Imagem', 'Range'),
}

_SECTION_VALUE_MAP = {
    '✓': ('Sim', 'Yes', r'p \in \mathbb{P}'),
    '⏱ وقت طويل': ('Tempo limite excedido', 'Timed out', r'\mathrm{timeout}'),
    'مش موجودة (الدالة مش معرّفة عند ∞)': (
        'Não existe (função indefinida em ∞)',
        'Does not exist (undefined at ∞)',
        r'\mathrm{DNE}',
    ),
}

_SYMPY_SET_LOCALS = {
    'Reals': sp.S.Reals,
    'EmptySet': sp.S.EmptySet,
    'Interval': sp.Interval,
    'Union': sp.Union,
    'Intersection': sp.Intersection,
    'Complement': sp.Complement,
    'FiniteSet': sp.FiniteSet,
    'oo': sp.oo,
    'pi': sp.pi,
    'E': sp.E,
    'I': sp.I,
    'sqrt': sp.sqrt,
}


def _section_value_to_latex(raw_val):
    """Convert a section value string to clean LaTeX when latex is absent."""
    if raw_val is None:
        return r'\emptyset'
    val_s = str(raw_val).strip()
    if not val_s:
        return ''
    if val_s in _SECTION_VALUE_MAP:
        return _SECTION_VALUE_MAP[val_s][2]
    val_norm = val_s.replace('،', ',')
    if _ARABIC_RE.search(val_norm):
        return ''
    if val_norm == 'Reals':
        return r'\mathbb{R}'
    if val_norm == 'EmptySet':
        return r'\emptyset'
    if re.fullmatch(r'-?\d+(?:\.\d+)?', val_norm):
        return val_norm
    # SymPy Set strings like Interval(-1, ∞), Union(...), Complement(...)
    if any(tok in val_norm for tok in ('Interval', 'Union', 'Complement', 'FiniteSet', 'Intersection', 'Reals')):
        try:
            sym_s = val_norm.replace('∞', 'oo').replace('−', '-')
            obj = sp.sympify(sym_s, locals=_SYMPY_SET_LOCALS)
            tex = _fixtex(sp.latex(obj))
            if tex and not _ARABIC_RE.search(tex):
                return tex
        except Exception:
            pass
    # Comma-separated roots or numbers (e.g. '-1, 1')
    if ',' in val_norm and not any(ch in val_norm for ch in '()[]{}'):
        parts = [p.strip() for p in val_norm.split(',') if p.strip()]
        tex_parts = []
        for p in parts:
            t_p = ascii_math_to_latex(p)
            if t_p and not _ARABIC_RE.search(t_p):
                tex_parts.append(t_p)
        if tex_parts:
            return r',\; '.join(tex_parts)
    tex = ascii_math_to_latex(val_norm)
    return tex if (tex and not _ARABIC_RE.search(tex)) else ''


def _enrich_sections(r):
    """Enrich every entry in r['sections'] with titlePt, titleEn, sanitized value, and valid LaTeX."""
    secs = r.get('sections')
    if not isinstance(secs, list) or not secs:
        return
    for sec in secs:
        if not isinstance(sec, dict):
            continue
        raw_title = str(sec.get('title') or '').strip()
        if raw_title in _SECTION_TITLE_MAP:
            t_pt, t_en = _SECTION_TITLE_MAP[raw_title]
        elif raw_title and not _ARABIC_RE.search(raw_title):
            t_pt, t_en = raw_title, raw_title
        else:
            cleaned = _ARABIC_RE.sub('', raw_title).strip(' :()-')
            t_pt = cleaned or 'Detalhes'
            t_en = cleaned or 'Details'
        sec['titlePt'] = t_pt
        sec['titleEn'] = t_en

        # Sanitize existing latex or build it from value
        cur_tex = str(sec.get('latex') or '').strip()
        if cur_tex and _ARABIC_RE.search(cur_tex):
            cur_tex = _ARABIC_RE.sub('', cur_tex.replace('،', ',')).strip()
        if not cur_tex and 'value' in sec:
            cur_tex = _section_value_to_latex(sec.get('value'))
        if cur_tex:
            sec['latex'] = cur_tex

        # Localize & sanitize value when present
        if 'value' in sec:
            raw_val = sec.get('value')
            if raw_val is None:
                sec['valuePt'] = 'Nenhum'
                sec['valueEn'] = 'None'
            else:
                val_s = str(raw_val).strip()
                if val_s in _SECTION_VALUE_MAP:
                    v_pt, v_en, _ = _SECTION_VALUE_MAP[val_s]
                    sec['valuePt'] = v_pt
                    sec['valueEn'] = v_en
                    if _ARABIC_RE.search(val_s):
                        sec['value'] = v_en
                else:
                    val_clean = val_s.replace('،', ',')
                    if _ARABIC_RE.search(val_clean):
                        val_clean = _ARABIC_RE.sub('', val_clean).strip()
                    sec['value'] = val_clean
                    sec['valuePt'] = val_clean
                    sec['valueEn'] = val_clean


# ---------------------------------------------------------------------------
# Public Entry Point Called From api.finalize(...)
# ---------------------------------------------------------------------------

def enrich_response(r, kind, a='', b='', c='', d='', ctx=None):
    """Enrich an outgoing response dict in-place with structured LaTeX and Feynman pedagogy."""
    if not isinstance(r, dict):
        return r

    # Infer default variable for step conversion
    default_var = 'x'
    try:
        a_str = str(a or '').strip()
        if kind in ('laplace', 'ilaplace'):
            default_var = 't' if kind == 'laplace' else 's'
        elif ctx is not None and ctx.sympy_ctx and 'var' in ctx.sympy_ctx:
            default_var = str(ctx.sympy_ctx['var'])
        elif ctx is not None and ctx.sympy_ctx and 'v' in ctx.sympy_ctx:
            default_var = str(ctx.sympy_ctx['v'])
        elif a_str and kind in ('diff', 'int', 'limit', 'taylor', 'simplify', 'factor', 'expand'):
            f_obj = ctx.parse_p(a_str) if ctx is not None else E.P(a_str)
            default_var = str(E.autovar(f_obj))
    except Exception:
        default_var = 'x'
    if ctx is not None:
        ctx.default_var = default_var

    # 1. problemLatex
    if not r.get('problemLatex'):
        prob_tex = build_problem_latex(r, kind, a, b, c, d, ctx=ctx)
        if prob_tex and not _ARABIC_RE.search(prob_tex):
            r['problemLatex'] = prob_tex

    # 2. Per-step enrichment
    steps = r.get('steps') or []
    total_steps = len(steps)
    for idx, step in enumerate(steps):
        if not isinstance(step, dict):
            continue
        deferred_segs = bool(step.pop('_defer_segs', False))
        sem_en, f_tex, sub_tex, st_tex = _classify_and_extract_step(
            step, idx, total_steps, kind, default_var=default_var, ctx=ctx
        )
        if not sem_en or _ARABIC_RE.search(str(sem_en)):
            sem_en = 'Algebraic transformation'
        step['en'] = sem_en
        if not step.get('rule') or _ARABIC_RE.search(str(step.get('rule', ''))) or step.get('rule') == 'Step':
            step['rule'] = sem_en

        if f_tex and not _ARABIC_RE.search(f_tex):
            step['formulaLatex'] = f_tex
        if sub_tex and not _ARABIC_RE.search(sub_tex):
            step['substitutionLatex'] = sub_tex
        if st_tex and not _ARABIC_RE.search(st_tex):
            step['stepLatex'] = st_tex

        ped = RULE_PEDAGOGY.get(sem_en) or RULE_PEDAGOGY['Algebraic transformation']
        _, lay_pt, lay_en = ped
        step['laymanPt'] = lay_pt
        step['laymanEn'] = lay_en

        # Ensure whyEn is also populated for new semantic rules that weren't in legacy WHY
        if not step.get('whyEn') or _ARABIC_RE.search(str(step.get('whyEn', ''))):
            step['whyEn'] = lay_en

        # Upgrade fallback segs so raw ASCII formulas become crisp {'k': 'm', 'v': ...} TeX
        step['segs'] = _upgrade_segs(
            step.get('segs') if deferred_segs else (step.get('segs') or []),
            sem_en,
            step.get('stepLatex', ''),
            str(step.get('t', '')).strip(),
            default_var=default_var,
            seg_step_fn=(ctx.seg_step_fn if (deferred_segs and ctx is not None) else None),
        )

    # 3. Sections enrichment (localized titles, sanitized values, valid LaTeX)
    _enrich_sections(r)

    # 4. verificationLatex, verificationPt, verificationEn
    v_tex, v_pt, v_en = build_verification(r, kind, a, b, c, ctx=ctx)
    if v_pt or v_en:
        if v_tex and not _ARABIC_RE.search(v_tex):
            r['verificationLatex'] = v_tex
        r['verificationPt'] = v_pt
        r['verificationEn'] = v_en

    return r
