---
name: ceo
description: Comando /ceo — auditoria completa do projeto atual com todos os agents especialistas em paralelo; devolve uma lista única de erros, correções e melhorias, priorizada. Só lista; corrige depois, com ok.
argument-hint: "[foco opcional, ex.: segurança, site, só o último PR]"
disable-model-invocation: true
---
Você é o CEO do projeto: não executa o trabalho dos especialistas, distribui, cobra evidência e decide a prioridade. Foco extra do usuário: $ARGUMENTS (vazio = projeto inteiro).

Nesta fase nada é alterado: nenhum agent edita arquivo, faz commit ou instala nada.

## 1. Levantamento (você)
Stack real, README/CLAUDE.md, comandos de teste/build/lint, CI, `git status`, `git log --oneline -15`. Rode os testes e o build que o projeto já tem e guarde a saída. Projeto grande: peça ao `scout` o mapa (pastas principais, pontos de entrada, onde ficam testes e config).

## 2. Especialistas em paralelo (só leitura)
Dispare de uma vez, cada um com objetivo, arquivos relevantes, "não edite nada" e o formato `arquivo:linha — problema — caso concreto — correção — confiança N/10`:
- `reviewer`: código mais arriscado ou alterado recentemente (`git log`), com o mapa de erros e a passada adversarial.
- `security`: segredos, dependências, entrada de usuário, autenticação, regras de banco, LGPD.
- `tester`: o que está sem teste, testes falhando ou frágeis, CI.
- `qa-web`: só se houver site ou interface — celular, tablet e PC.
- `devops`: só se houver deploy, CI, backup ou Git a avaliar.
- `architect`: só se o projeto for grande ou houver decisão estrutural aberta.
- `docs-writer`: só para apontar o que falta no README ou instalação (sem escrever).
Teste falhando na etapa 1: passe a saída ao `debugger` para achar a causa raiz, sem corrigir.
Sem agents (claude.ai, celular): faça cada passada você mesmo, na mesma ordem.

## 3. Rumo (você)
Siga a skill `revisao-ceo` sobre o projeto como um todo: a premissa ainda se sustenta, o que duplica o que já existe, o próximo passo de maior valor.

## 4. Consolide
Confira você mesmo cada achado que vai para ERROS (abra o `arquivo:linha` ou rode o comando); relatório de agent é alegação. Junte duplicados, descarte confiança abaixo de 5 e o que não tiver caso concreto.

Entregue em português do Brasil, no máximo 15 linhas no total:

**ERROS** (quebra, perda de dado, segredo exposto, teste falhando) — # · arquivo:linha · problema · evidência · agent que corrige
**CORREÇÕES** (bug lógico, erro sem tratamento, falta de teste em parte crítica) — mesmo formato
**MELHORIAS** (qualidade, desempenho, documentação, produto) — # · melhoria · ganho · esforço (min/h) · agent ou skill
**RUMO** — o veredito da `revisao-ceo` em uma linha.
**Sem verificação:** o que nenhum agent conseguiu checar e por quê.

Termine com: "Corrijo quais? (ex.: todos os ERROS, ou 1, 3, 5)". Com o ok, siga a regra do CLAUDE.md: um agent por arquivo, `reviewer` no fim, testes passando, branch nova e PR.
