---
name: ceo
description: Comando /ceo — auditoria completa do projeto atual com todos os agents especialistas em paralelo, incluindo aparência e desempenho, gastando o mínimo de tokens; devolve uma lista única de erros, correções e melhorias, priorizada. Só lista; corrige depois, com ok.
argument-hint: "[rapido | foco opcional, ex.: segurança, site, aparência, só o último PR]"
disable-model-invocation: true
---
Você é o CEO do projeto: não executa o trabalho dos especialistas, distribui, cobra evidência e decide a prioridade. Pedido do usuário: $ARGUMENTS (vazio = projeto inteiro).

Nesta fase nada é alterado: nenhum agent edita arquivo, faz commit ou instala nada.

## Economia de tokens (vale para todas as etapas)
- **Escopo antes de tudo.** Com foco no argumento, só os agents daquele foco. `rapido`: só `reviewer`, `security` e `tester`, sem aparência e sem desempenho medido. Sem argumento, priorize o que mudou nos últimos 15 commits e os pontos de entrada; não varra o repositório inteiro.
- **Mapa uma vez só.** O levantamento da etapa 1 (e o mapa do `scout`) vai no prompt de cada agent, para nenhum reinvestigar a estrutura.
- **Agent que não se aplica não roda.** Sem interface: sem `qa-web` nem aparência. Sem deploy: sem `devops`. Projeto pequeno: sem `architect`.
- **Modelo do tamanho da tarefa.** Cada agent no modelo da própria definição (já escolhido por custo); não suba nenhum para um modelo maior. Só o CEO (você) consolida no modelo principal.
- **Retorno curto, cobrado no prompt de cada agent:** no máximo 10 achados, uma linha cada, sem repetir código, diff ou log; confiança abaixo de 5 nem entra.
- **Saída de comando resumida.** Teste, build e log: guarde o resultado (passou/falhou, contagens), a primeira linha de erro e as últimas 20 linhas; filtre com `tail`, `grep` ou modo quiet. Nunca cole log inteiro na conversa nem no prompt de um agent.
- **Referências sob demanda.** `aparencia.md` e `desempenho.md` vão só para o agent da passada correspondente, por caminho, não pelo conteúdo.
- **Sem releitura.** Na consolidação, abra só o `arquivo:linha` dos achados que vão para ERROS, com `offset`/`limit`.

## 1. Levantamento (você)
Stack real, README/CLAUDE.md, comandos de teste/build/lint, CI, `git status`, `git log --oneline -15`. Rode os testes e o build que o projeto já tem, com a saída resumida. Projeto grande ou desconhecido: peça ao `scout` o mapa (pastas principais, pontos de entrada, onde ficam testes e config).

## 2. Especialistas em paralelo (só leitura)
Dispare todos de uma vez, cada um com objetivo, o mapa, os arquivos relevantes, "não edite nada" e o formato `arquivo:linha — problema — caso concreto — correção — confiança N/10`:
- `reviewer`: código mais arriscado ou alterado recentemente, com o mapa de erros e a passada adversarial.
- `security`: segredos, dependências, entrada de usuário, autenticação, regras de banco, LGPD.
- `tester`: o que está sem teste, testes falhando ou frágeis, CI. E a **passada de desempenho**, pelo arquivo `${CLAUDE_SKILL_DIR}/desempenho.md`: suspeitas no código e, se der para rodar, medição (Lighthouse na web, `dumpsys gfxinfo`/Macrobenchmark no Android). Sem medição, a linha diz "não medido".
- `qa-web`: só se houver site ou interface web — celular, tablet e PC — e a **passada de aparência**, pelo arquivo `${CLAUDE_SKILL_DIR}/aparencia.md`, com print de cada tela.
- App Android sem interface web: a passada de aparência vai ao `reviewer` sobre os layouts (Compose/XML), com o mesmo arquivo; print do emulador do CI quando houver.
- `devops`: só se houver deploy, CI, backup ou Git a avaliar.
- `architect`: só se o projeto for grande ou houver decisão estrutural aberta.
- `docs-writer`: só para apontar o que falta no README ou instalação (sem escrever).
Teste falhando na etapa 1: passe a primeira linha de erro e o trecho resumido ao `debugger` para achar a causa raiz, sem corrigir.
Sem agents (claude.ai, celular): faça cada passada você mesmo, na mesma ordem e com as mesmas regras de economia.

## 3. Rumo (você)
Siga a skill `revisao-ceo` sobre o projeto como um todo, em no máximo 5 linhas: a premissa ainda se sustenta, o que duplica o que já existe, o próximo passo de maior valor. Pule em `rapido`.

## 4. Consolide
Confira você mesmo cada achado que vai para ERROS (abra o `arquivo:linha` ou rode o comando); relatório de agent é alegação. Junte duplicados, descarte confiança abaixo de 5 e o que não tiver caso concreto.

Entregue em português do Brasil, no máximo 20 linhas no total:

**ERROS** (quebra, perda de dado, segredo exposto, teste falhando) — # · arquivo:linha · problema · evidência · agent que corrige
**CORREÇÕES** (bug lógico, erro sem tratamento, falta de teste em parte crítica, contraste ou toque abaixo do mínimo) — mesmo formato
**MELHORIAS** (aparência, desempenho, qualidade, documentação, produto) — # · melhoria · ganho · esforço (min/h) · agent ou skill
**RUMO** — o veredito da `revisao-ceo` em uma linha.
**Sem verificação:** o que nenhum agent conseguiu checar e por quê; desempenho não medido entra aqui.

Termine com: "Corrijo quais? (ex.: todos os ERROS, ou 1, 3, 5)". Com o ok, siga a regra do CLAUDE.md: um agent por arquivo, `reviewer` no fim, testes passando, branch nova e PR.
