# Passada de aparência (/ceo)

Adaptado de **unslop**, de Damir Sokolovsky (@heydamir), github.com/heydamir/unslop, licença CC BY 4.0 — mantenha este crédito em qualquer cópia. Resumido e traduzido; o original tem mais detalhes e valores exatos.

Interface feita às pressas por IA falha sempre do mesmo jeito: tudo brilha, cada rótulo tem emoji, o espaçamento é aleatório e o texto grita. O objetivo não é "deixar bonito" no gosto do momento, e sim uma tela que só este produto poderia ter.

## Como rodar
1. **Veja a tela de verdade.** Print pelo `qa-web` (celular, tablet e PC) ou pelo `ferramentas/simulador-dispositivos/`; app Android, print do emulador do CI quando houver. Julgue o que a pessoa vê, não só o código.
2. **Audite** pelos sinais abaixo: uma linha por sinal, com `arquivo:linha` ou a tela onde aparece.
3. **Classifique:** muito problema (cor, tipo, ícone e texto juntos) → redesenho com direção; pouco → polimento só do que a auditoria achou, mantendo a marca; nada → diga isso e sugira no máximo 3 ajustes com valores exatos. Nunca mude uma tela boa só para parecer diferente.
4. **Direção, antes de qualquer edição** (só no redesenho): Produto (o que faz, para quem) · Caráter (2–3 palavras concretas; "limpo", "moderno", "premium" não valem) · Mundo (material ou lugar a que o produto pertence) · Momento (o único ponto rico em cor e detalhe) · Assinatura (um detalhe só deste produto). Marca real (logo, cor, fonte) fica e guia a direção.

## Sinais → correção
**Cor e superfície**
- Degradê roxo→azul ou violeta→rosa em fundo, card ou botão → uma superfície neutra; destaque só onde tem significado
- Texto em degradê, brilho colorido (`glow`, `drop-shadow`), manchas desfocadas atrás do conteúdo → remover
- Borda neon → linha fina com 6–10% de opacidade
- Muitos tons quase iguais para texto → 3 papéis (principal, secundário, apagado) de uma rampa neutra
- Tudo destacado → um acento, usado 1–2 vezes por tela, com contraste de 4,5:1 quando leva texto
- Cor de status (verde, vermelho) só com significado, em tom contido

**Tipografia**
- Título peso 800–900 → 400–500; hierarquia por tamanho e cor, não por peso
- RÓTULO EM CAIXA ALTA ESPAÇADA → frase normal ("Pago este mês")
- Muitos tamanhos e pesos → poucos tamanhos, pesos 400 e 500 (600 raro)
- Números em formatos misturados (`R$ 48.210` ao lado de `R$ 124.860,40`) → um formato, `font-variant-numeric: tabular-nums`
- Espaçamento negativo em texto pequeno, itálico para ênfase → remover

**Ícones**
- Emoji como ícone, enfeite de rótulo ou status (🏠 🚀 💰 🔥 ✨) → um conjunto de ícones de linha (o que o projeto já usa) ou nada
- Ícones de vários tamanhos e cores → um tamanho (16–18 px), um traço, cor do texto; mesma largura de caixa em todas as linhas

**Espaçamento**
- Valores soltos (`margin: 13px`, `mt-[7px]`) → múltiplos de 4 px
- Linhas da mesma lista com alturas ou espaços diferentes → uma altura, um espaço
- Grupo mais perto do vizinho que dos próprios itens → espaço menor dentro do grupo, maior entre grupos

**Texto da interface**
- Saudação no título ("Bem-vindo de volta! 👋") → nome da página ou do período
- Ponto de exclamação, "!!", palavras de propaganda (revolucionário, incrível, mágico) → frase simples do que a coisa faz
- Variação sem referência ("+12%!!") → "+12% vs. mês passado"
- Placeholder prolixo ("Pesquise qualquer coisa...") → "Pesquisar"
- Ponto final em botão e rótulo → sem ponto
- Dado falso ("R$ 123.456", "[X]") e prova social sem fonte ("10.000+ clientes") → dado plausível; perguntar se é real, senão remover

**Componentes e layout**
- Tudo em pílula, crachás `PRO`/`Novo ✨` por toda parte → raio por tamanho (controle 8–10, card 12–16; raio interno = externo − espaçamento); crachá só se necessário, discreto
- Cards iguais lado a lado, cada um com o mesmo gráfico → um gráfico principal e números compactos
- Gráfico arco-íris → 1–2 séries, grade apagada, um destaque
- Herói tudo centralizado e empilhado, 3+ botões → divisão assimétrica ou texto sobre a visão do produto; 1 ação principal e no máximo 1 secundária
- Faixa vazia na primeira tela → compor a primeira tela inteira
- Celular: tudo empilha na ordem de leitura; toque com pelo menos 44–48 px

**Movimento**
- Pulsar ou brilhar em coisa que não é ao vivo, `transition: all`, `hover: scale` em card, molas que quicam → estático ou um só ease-out curto
- Animar `width`, `height`, `top`, `left` → `transform` e `opacity`
- Sem respeito a `prefers-reduced-motion` → respeitar

**Android nativo** (Compose ou Views): componentes do Material 3 em vez de imitações feitas à mão; cores do tema (`MaterialTheme.colorScheme`) em vez de hex soltos; tamanhos em `dp`/`sp` da escala; modo escuro testado.

## Teste final
Troque o nome do produto pelo de outro: a tela ainda serviria? Se sim, a direção está fraca.

## No relatório do /ceo
Cada sinal vira linha em MELHORIAS (ou CORREÇÕES, se fere contraste ou toque mínimo): tela ou `arquivo:linha` · sinal · correção · esforço. Implementação, depois do ok, com as skills `frontend-design` e `accessibility`.
