---
name: revisao-ceo
description: Use antes de construir um plano, recurso ou projeto, ou quando perguntarem "vale a pena fazer?", "o que priorizar?", "estou pensando pequeno?". Revisão de dono do negócio — premissa, o que já existe, onde chegar em 12 meses e o tamanho certo do escopo — antes de virar código. Só revisa; não implementa.
---
# Revisão CEO: vale fazer, e do tamanho certo?

Revise; não altere código. Ideia adaptada do `/plan-ceo-review` do garrytan/gstack (MIT), enxuta.

## 1. Premissa
- Qual a dor real, quem a sente e o resultado esperado (número, se houver).
- O plano ataca a dor ou só um sintoma? Quanto custa não fazer nada?
- Premissa sem evidência no código, nos dados ou na fala do usuário: marque [verificar].

## 2. O que já existe
Para cada parte do plano, aponte o código, ferramenta ou serviço que já resolve (com `arquivo:linha`; localize com Grep/Glob ou o `scout`). Reescrever o que existe exige dizer por que ajustar é pior.

## 3. Hoje → este plano → 12 meses
```
HOJE: <estado>  -->  ESTE PLANO: <o que muda>  -->  IDEAL EM 12 MESES: <alvo>
```
Diga se o plano anda na direção do ideal ou cria algo a desfazer depois.

## 4. Tamanho do escopo
Recomende um modo, com o fato do plano que o justifica:
- **Expandir:** produto novo, e 2x de esforço rende 10x de valor.
- **Expandir seletivo:** recurso novo; ofereça cada acréscimo com ganho, esforço e risco, um por um.
- **Manter:** correção ou ajuste; aprofunde erros, casos de borda e testes.
- **Reduzir:** mais de ~15 arquivos ou prazo curto; proponha o núcleo mínimo que entrega a dor.

Nenhum acréscimo ou corte entra sem o ok do usuário; o que ficar de fora vai para "Fora do escopo".

## 5. Riscos que não podem passar
- Mapa de erros: para cada falha provável — o que dispara, quem trata, o que o usuário vê, qual teste cobre. Falha silenciosa é achado.
- Caminhos vazio, nulo, lento e repetido (clique duplo, voltar, reenvio).
- Dado pessoal, dinheiro, schema ou apagar sem volta: o próximo passo é a skill `spec`.

## Entregue
- **Veredito:** fazer / fazer menor / fazer maior / não fazer — em uma linha, com o motivo.
- **Modo recomendado** e os acréscimos ou cortes propostos, cada um esperando ok.
- **Riscos** (no máximo 5, do maior para o menor) e **Fora do escopo**.
- **Próximo passo:** o agent ou skill que executa (`architect`, `spec`, `developer`, `critica-plano` para o pre-mortem).

Responda em português do Brasil.
