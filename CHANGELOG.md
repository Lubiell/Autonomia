# Changelog

O que mudou no Autonomia, por data. Para atualizar uma instalação, rode o instalador de novo (`install.sh` ou `install.ps1`). O motivo de cada adoção ou recusa está em `.claude/skills/discover-resources/decisoes.md`.

## 2026-12-30
- `AGENTS.md` novo: diz ao Codex, do ChatGPT, o que cobrar na revisão dos PRs deste repositório (proteção de comandos, consentimento no WhatsApp e dado pessoal em repositório público).
- `CLAUDE.md`: antes do push, rodar localmente os mesmos lints e testes do CI do projeto. O PR #82 quebrou o CI por um aviso do `shellcheck` que dava para pegar antes.
- Revisão automática mensal (`docs/revisao-automatica.md`): tarefa agendada que revisa até 3 repositórios ativos por mês com o `/ceo` rápido, corrige os erros confirmados por teste e abre PR para o dono fazer o merge.

## 2026-12-17
Descadastro e consentimento no `disparo-whatsapp` (spec em `docs/specs/2026-12-17-descadastro-disparo.md`):
- `descadastro.csv` é lido em todas as colunas (antes, só a 1ª: com cabeçalho `nome,telefone`, ninguém era bloqueado). Linha com números e sem telefone válido para o `--enviar`.
- `--enviar` sem o `descadastro.csv` para; a flag nova `--sem-descadastro` libera, para a 1ª campanha. **Quem rodava sem o arquivo** precisa criá-lo vazio ou usar a flag.
- Consentimento com recusa ou pendência em qualquer posição não recebe mais: `sem consentimento`, `ainda não`, `recusado`, `negou`, `revogado`, `depois cancelou`, `descadastrado`, `pendente`, `em análise` e campo só com traço. `não` digitado no Mac/iPhone (til separado da letra) também conta.
- Conexão que cai no meio do envio vira `incerto` (não reenvia) em vez de `erro`, e resposta HTTP cortada não derruba mais o script com traceback.

Endurecimento do `guard.sh` e do `settings.json` (achados da revisão de segurança, com os casos novos em `tests/guard.test.sh`):
- `guard.sh` bloqueia também:
  - `git push` que apaga no remoto (`--delete`, `-d`, `origin :main`, `--mirror`, `--prune`);
  - download executado por outro caminho (`| /bin/bash`, `| env bash`, `| tee f | sh`, `| python3`, `base64 -d | sh`);
  - escrita na configuração depois de `cd .claude`, inclusive aos poucos (`cd .claude && cd hooks`) ou já dentro da pasta desde o comando anterior;
  - `git config core.hooksPath /dev/null`;
  - `git clone -c`/`--upload-pack`, também colado ou abreviado (`-ccore.x=y`, `--conf`);
  - `gh release delete`, `gh api -X DELETE` e `terraform destroy`;
  - `mkfs` e `dd of=/dev/…`;
  - keystore (`.jks`) no commit.
  - Um `cd` que não dá para seguir passa a examinar a pasta atual, em vez de pular o exame de segredos.
- Menos falso positivo:
  - mensagem de commit em heredoc (`git commit -F - <<'EOF'`, `-m "$(cat <<'EOF' …)"`) que cita `rm -rf` ou `curl | sh` não é bloqueada;
  - nos agents somente leitura, `git tag -l 'v1.*'`, `git branch --list 'x*'` e `command -v` passam.
- `settings.json`: pergunta também em `git -C dir push`; nega a leitura de `~/.git-credentials`, `~/.config/gh/hosts.yml`, `~/.npmrc`, `~/.claude/.credentials.json`, `*.jks` e `*.keystore`.
- `snip.sh` não reescreve teste com flag que grava arquivo (`--junitxml`, `--cov-report`, `-c`…).
- `verify-stop.sh` interrompe a verificação em 280 s, para registrar a falha antes de o hook ser morto.

Revisão do projeto inteiro (5 revisões em paralelo: scripts/CI, app Android, Python/JS, skills/agents e segurança). Correções:
- Central V6: contato salvo com artigo ("Meu Pai", "Minha Mãe") passa a ser achado por voz; o mesmo nome com dois números (celular e trabalho) não fica mais "ambíguo" para sempre; sessão de instalação que falha é descartada; telas "Teste dos botões" e do assistente respeitam a barra de status no Android 15+; dois toques em "Começar" não rodam dois testes; bateria com escala 0 não divide por zero.
- `disparo.py`: o rodapé "Responda SAIR" não some mais quando o texto tem a palavra "sair" (ex.: "a promoção vai sair hoje") ou o contato se chama Sair; `campanha.json` salvo com BOM (Bloco de Notas) funciona; JSON inválido ou ausente e CSV com campo a mais dão mensagem clara em vez de traceback; separador do CSV decidido pelo cabeçalho; `--intervalo nan-nan`/`inf` e `--limite-dia 0` são recusados.
- `backup-drive.sh`: falha ao gerar ou enviar um repositório conta como falha e segue para os próximos (antes o `set -e` encerrava o backup de todos); nome de arquivo com `&` não estraga o `.sha256`.
- Simulador de aparelhos: imagem quebrada não é contada duas vezes; link no meio de uma frase não gera aviso de botão pequeno (WCAG 2.2); aviso quando a página não pôde ser medida; teste cobre `--rede=4g`.
- `webapp-testing/with_server.py`: servidor com muito log não trava mais (pipe nunca lido), encerra também os processos filhos (`npm run dev`) e desiste na hora se o servidor morre; exemplos gravam na pasta temporária em vez de `/mnt/user-data`.
- Caminhos e links: `idea-refine` aponta para o script certo; `claude-md-improver` e `revise-claude-md` usam `CLAUDE.local.md`; links mortos em `accessibility` e `performance`; contagens do README (44 skills, 40 atalhos).
- Skills redundantes removidas: `ponytail-help`, `ponytail-gain`, `ponytail-audit`, `interview-me` e `using-agent-skills` (motivo em `decisoes.md`). O instalador não apaga skill antiga: quem já instalou remove essas 5 pastas de `~/.claude/skills/` à mão.
- CI: o instalador também roda no bash 3.2 do macOS; a conferência do `.bat` compara com as contagens do repositório e exige os hooks no `settings.json`.

## 2026-12-16
- Regra nova no `CLAUDE.md`: todo programa ou app criado ganha repositório próprio no GitHub, na conta do Autonomia, e o backup no Drive é conferido depois do primeiro push; repositório privado sem `BACKUP_GH_TOKEN` recebe backup manual e aviso.

## 2026-12-11
- Ferramenta `ferramentas/central-moto-v6/`: app Android (Kotlin, Jetpack Compose) que usa o celular como central do intercomunicador de capacete V6 Plus Riders. Versão 0.1: painel escuro, controle de música, chamadas pelo nome com confirmação, anúncio de quem liga, Modo viagem e assistente de voz em pt-BR acionado pelo botão do capacete (HFP `AT+BVRA` → `ACTION_VOICE_COMMAND`). Análise técnica em `docs/ANALISE.md`. Workflow `central-moto-v6.yml`: testes, lint, APK e teste de fumaça em emuladores Android 6, 12 e 16. App para Android 6.0 ou mais novo. Ainda não testado no capacete real.

## 2026-12-02
- Hook `snip.sh`: com o [snip](https://github.com/edouard-claude/snip) v0.27.0 (MIT) instalado, a saída de comandos de leitura e de teste chega resumida ao Claude, com erro e código de saída intactos. Só passam comandos de uma lista de leitura/teste: o snip libera sozinho os comandos que conhece (inclusive `git push` e `curl`, que o `settings.json` manda perguntar) e troca o `git diff` por um resumo sem conteúdo. Sem o snip, o hook não faz nada; `AUTONOMIA_SNIP=off` desliga. Teste `tests/snip.test.sh` no CI. O instalador avisa se o snip falta.
- Skill `revisao-ceo`: revisão de dono do negócio antes de construir — premissa, o que já existe, rumo de 12 meses e modo de escopo (expandir, seletivo, manter, reduzir), sem mudar escopo sem ok. `melhorar-projeto` a chama em pedidos de rumo e prioridade. Ideia do `/plan-ceo-review` do garrytan/gstack (MIT), enxuta; o gstack em si não foi instalado (binários próprios, telemetria e filosofia de escopo máximo, contrária à regra de menor alteração).
- `/ceo` com passada de aparência (`ceo/aparencia.md`, adaptado do unslop, CC BY 4.0) e de desempenho (`ceo/desempenho.md`, adaptado do unslop-anything, MIT), e regras de economia de tokens: escopo pelo argumento (`/ceo rapido`, `/ceo segurança`…), mapa do projeto passado a todos os agents, só os agents que se aplicam, cada agent no modelo da própria definição, até 10 achados por agent e saída de comando resumida.
- Comando `/ceo`: auditoria do projeto atual com todos os agents em paralelo (reviewer, security, tester e, quando cabem, qa-web, devops, architect, docs-writer, debugger) mais a `revisao-ceo`; só lista ERROS, CORREÇÕES, MELHORIAS e RUMO, e corrige depois com ok.
- `reviewer`: mapa de erros (gatilho, quem trata, o que o usuário vê, teste), passada adversarial em diff grande ou sensível com indicação do `security`, releitura de cada `arquivo:linha` antes de reportar e confiança de 1 a 10 por achado (abaixo de 5 descarta; BLOQUEIA só com 7+). Ideias do `/review` do gstack.

## 2026-11-26
- Regra no `CLAUDE.md`: app ou site criado ou alterado é testado como o usuário usa sempre que der, sem esperar pedido (web pelo `qa-web` em celular, tablet e PC; APK no emulador do CI, quando houver). `qa-web` usa o simulador de aparelhos e testa 6 aparelhos em vez de 2 larguras.

## 2026-11-25
- Ferramenta `ferramentas/simulador-dispositivos/`: abre um site ou app web como celular Android, iPhone, celular pequeno, tablet, notebook e monitor de PC (Playwright 1.63.0, Chromium), com GPS, rede 3G/offline, modo escuro e tela deitada simulados. Gera print e relatório por aparelho e aponta erro de JavaScript, arquivo que não carregou, rolagem lateral, falta de viewport e botão pequeno. Teste `tests/simulador.test.js` no CI.

## 2026-11-10
- Backup no Drive: reenvia quando muda qualquer branch ou tag, não só a principal (pushes em outras branches ficavam fora do backup); marca salva em `<repo>-refs.txt`. Agendamento a cada 15 minutos em vez de 1 hora. Sem `BACKUP_GH_TOKEN`, o job avisa que os privados ficaram de fora. Teste novo `tests/backup-drive.test.sh` no CI.

## 2026-11-09
- Playwright MCP no `.mcp.json` (versão `0.0.83` fixada): o Claude abre e usa páginas web num navegador real ao trabalhar no repositório. Em outro projeto, copie o `.mcp.json` junto com `.claude/`. `browser-use` segue recusado.

## 2026-10-21
- `skills.test.sh` reprova skills ou agents com descrições parecidas demais, que disputam o mesmo gatilho, e skill com corpo vazio. Também confere que todo hook do `settings.json` existe e usa evento válido.
- `guard.sh` bloqueia também `git stash clear`, `git branch -D` e `git checkout .`/`git restore .` (sem `--staged`), que descartam trabalho sem volta.
- Hook Stop `verify-stop.sh`: antes de encerrar, o Claude roda os testes do projeto (`.claude/verify-cmd`, `npm test` ou `pytest`) se o código mudou desde a última verificação que passou. Falhou, ele continua para corrigir. Nunca bloqueia duas vezes seguidas, e `off` em `.claude/verify-cmd` desliga. Ideia do prove_it.
- Ideias do `ayghri/i-have-adhd` sem instalar: no `CLAUDE.md`, dizer em que passo a tarefa está e o próximo a cada resposta, e estimar tempo em unidade concreta; no `debugger`, três tentativas sem sucesso param a edição e apontam a suposição que pode estar errada.
- Agent `tester`: desconfiar de teste que passa sem provar nada, e quebrar a regra de propósito para ver o teste falhar.
- Ideias do Ponytail 5 enxertadas sem instalar: `reviewer` só aponta achado com caso concreto, procura todos os chamadores e julga escala pela carga esperada; `developer` lista tudo que a mudança alcança antes de editar e marca atalho com `atalho: <limite>, <quando trocar>`.
- `devops`: configurado, alcançável, funcionando e autorizado conferidos como fatos separados (ideia do Ruflo). O Ruflo em si foi recusado: framework de swarm que substituiria os agents.

## 2026-10-20
- Rotina semanal: quando o `CLAUDE.md` do próprio repositório define a política de merge, vale a dele no lugar da regra geral de tarefa de risco. Regra de projeto fica no projeto, não no Autonomia.

## 2026-11-03
- Ferramenta `ferramentas/disparo-whatsapp/`: script em Python (só biblioteca padrão) que envia foto e texto via OpenWA para contatos que autorizaram, um por vez, com intervalo, limite diário, parada após 3 falhas, registro para retomar e descadastro. Sem `--enviar`, só simula. Spec em `docs/specs/2026-11-03-disparo-whatsapp.md`.
- `OpenWA` (gateway de WhatsApp) registrado como opcional em `ferramentas-externas.md`, com uso, limites e cuidados (ban, LGPD, servidor 24h). Nada instalado; código não auditado.

## 2026-10-30
- Avaliado o carrossel de 42 skills de design (@matheustilli): nada instalado; as áreas já têm skill no Autonomia ou na conta.
- Avaliado o carrossel de 42 ferramentas em 5 departamentos (@matheustilli): nada instalado; 15 já tinham decisão, 5 são cobertas por skills daqui, 6 são conectores da conta e os outros 16 ficam recusados com motivo em `decisoes.md`.

## 2026-10-27
- `melhorar-projeto`: dispara em "avalie, procure erros e melhorias" (no teste de 23/10 o Claude avaliou sozinho, sem a skill); roda os testes do projeto e, em avaliação completa, chama `security` e `qa-web` em paralelo.

## 2026-10-26
- Rotina semanal: Claude Code 2.1.304–2.1.310 revisado. No Windows, a 2.1.310 passou a barrar comandos quando o Git Bash falta (antes o hook de segurança falhava calado); README avisa para instalar o Git for Windows. Skills copiadas sem mudança na origem.

## 2026-10-23
- Avaliados 5 MCPs (Perplexity, Playwright, Firecrawl, Glyph, Chrome) e mais 6 skills de @gut1n (GSD, scroll-world e outras): nada instalado; Playwright e Chrome DevTools já estão no README como opcionais.
- Skill `apis-gratuitas`: APIs públicas sem chave e testadas (CEP, CNPJ, feriados, câmbio, Selic, FIPE, produto por código de barras), de `public-apis/public-apis`.
- Skill `organizar-arquivos` (pasta bagunçada: plano antes, nada apagado, desfazer) e seção de briefing na `pecas-graficas`, ideias do carrossel de @gut1n.
- Carrossel de 6 repositórios (@devemdobro): `awesome-claude-code` e `everything-claude-code` já tinham decisão; 161 subagents e `claude-code-templates` recusados em massa (custo de contexto e `npx` sem auditoria); os dois guias ficam como material de estudo.
- `instalar-autonomia.bat`: instala ou atualiza no Windows com dois cliques (baixa o main do GitHub e roda o `install.ps1`). Novo job do CI roda o `.bat` num Windows e confere a instalação.
- Carrosséis de plugins (@clubedasskills e outro): Playwright, Agent Skills, Graphify, Ponytail, Context7 e Strix já tinham decisão; `21st.dev MCP` registrado como opcional (exige chave; componentes React).

## 2026-10-22
- Autonomia como cérebro geral, para todas as áreas: agents `marketer`, `business-advisor` e `writer`, para o orquestrador delegar trabalho grande fora da programação; skills `financas-pessoais`, `estudo`, `escrita` e `saude-rotina`.
- Instalados, a pedido, os pacotes Ponytail (6 skills) e `addyosmani/agent-skills` (25 skills), todos só por comando, para não disputar pedido com as skills existentes nem gastar contexto (lista no README, seção Atalhos). Ponytail sem os hooks.
- Plugins oficiais `claude-md-management` (`/claude-md-improver`, `/revise-claude-md`) e `receipts` (`/receipts`), acionados pelo roteador `engenharia` ou sozinhos. Varredura de skills e plugins novos registrada em `decisoes.md`.
- Graphify (global, com hooks) e OmniRoute (só por terminal) liberados a pedido do usuário, como passo manual no PC; não entram no instalador.
- Skill roteadora `engenharia`: aciona sozinha os 31 métodos quando a etapa de programação pede, depois das skills e agents do Autonomia (uma só descrição no contexto). `skills.test.sh` confere que cada método está na tabela dela.

## 2026-10-19
- Skills `wrangler` e `workers-best-practices` atualizadas para o commit oficial `86505e4` da Cloudflare: Wrangler só em projeto que já tem `wrangler.jsonc/json/toml`; projeto novo segue o CLI `cf`. Skills do Firebase e do web-quality sem mudança relevante.

## 2026-10-18
- Regras de livros clássicos de programação nos agents: `debugger` (*Debugging*, de Agans, e *The Pragmatic Programmer*), `reviewer` e `/refatorar` (maus cheiros de *Refactoring*, de Fowler), `architect` (*A Philosophy of Software Design*, de Ousterhout, *Pragmatic Programmer* e *Working Effectively with Legacy Code*, de Feathers). Só checklists curtos; o corpo do agent carrega apenas quando ele roda, então o custo por turno não muda.
- Regras dos livros também no `developer` (ao escrever código) e no `tester` (teste de caracterização antes de mexer em código sem teste; um comportamento por teste). `skills.test.sh` limita cada agent a 600 palavras, para a rotina semanal trocar regra fraca em vez de inchar.
- Rotina semanal "Sabedoria e melhoria de programas" (quintas): pesquisa sabedoria de programação e atualiza os agents por PR com merge automático no CI verde; depois melhora um dos seus repositórios por PR pequeno com teste. Em dado de saúde, schema ou envio a órgão público, só PR em rascunho, sem merge.
- Atalho `/livros` criado e removido no mesmo dia: o usuário não vai ler os livros, e as regras deles já estão nos agents.

## 2026-10-16
- Skill de conta `protocolo-dev` incorporada ao Autonomia, para ter uma fonte só de regras: skills novas `spec` (tarefa de risco: caminhos com custo, spec curta e ok antes de codar) e `pecas-graficas` (Canva e checklist de design); `discover-resources/ferramentas-externas.md`; regras de GitHub Actions com agente na `automacao`; no `CLAUDE.md`, buscar pelos conectores antes de perguntar, gate da `spec` e confirmação para gasto de dinheiro. Depois de instalar, a `protocolo-dev` pode ser apagada da conta.
- README: a sessão na nuvem reaproveita a instalação antiga (vista em 16/10 com a de 09/10); como forçar a reinstalação.
- `CLAUDE.md`: com os testes locais e o CI do PR verdes, o Claude faz o merge sozinho e confere que chegou ao main (antes, só com pedido do usuário). CI vermelho ou ausente continua sem merge.

## 2026-10-12
- Agent `security`: investiga a origem da entrada e a proteção do framework antes de relatar, e separa falha confirmada de "precisa verificar" (método de `getsentry/skills`).
- Skills do Firebase atualizadas para o commit oficial `b5735e5` (metadado de autor e texto reformatado; auditoria sem achado novo).
- `conteudo`: mesma ideia reescrita para cada plataforma e plano de publicação (calendário) na frequência que a pessoa consegue manter.

## 2026-10-11
- `CLAUDE.md`: discordar com motivo, alternativa e risco; não ceder a insistência sem fato novo; resposta começa pelo mais útil, sem bajulação; afirmação sem prova marcada como [Provável] ou [Chute].
- `/conselheiro`: primeira frase sempre desafia a premissa e cada afirmação leva [Certeza], [Provável] ou [Chute] (prompt de @matheustilli).
- Atalho `/cliente-dificil`: o Claude faz o papel de um cliente difícil para treinar venda e atendimento, e avalia no fim (do mapa de @poderartificial).

## 2026-10-09
- `CLAUDE.md`: script Python é testado antes de entregar ou commitar, e envio a repositório só com teste passando, por branch e pull request (mesma regra do celular, agora também no PC).

## 2026-10-08
- `CLAUDE.md`: passos que rodam na máquina do usuário vêm primeiro em comandos para o Termux (celular), PC só se não houver como.
- Backup automático no Google Drive (`.github/workflows/backup-drive.yml`): de hora em hora envia todos os repositórios, cada um na sua pasta, só os que mudaram; repositório novo entra sozinho. Precisa do segredo `GDRIVE_TOKEN` (passo a passo pelo Termux no README).
- `CLAUDE.md`: não pedir licença para passo que já faz parte do pedido, dúvida pequena vira suposição declarada, mudar de abordagem após duas falhas iguais e parar ao concluir (do protocolo de autonomia enviado pelo usuário).
- Atalho `/conselheiro`: conselho franco sobre a própria situação (desculpas, risco subestimado, custo de oportunidade e plano), ideia do carrossel de @matheustilli.

## 2026-10-07
- `/skill-doctor` (nativo) no README para medir custo e uso de cada skill; substitui o plugin `session-report` da fila.
- Varredura com `NVIDIA/SkillSpector` na `auditoria.md`, como primeira triagem antes de instalar skill (com o aviso de falso positivo).
- Registro de decisões: listas de repositórios populares, carrosséis de ferramentas e skills, Clean APIs (recusado: revenda de acesso ao Claude) e `skill-eval-action` (recusado).

## 2026-10-06
- `/humanizar` ampliado com os padrões de texto de IA (ideia de `blader/humanizer`).
- Recusados: Find Skills, Deploy to Vercel e Excalidraw.

## 2026-10-05
- 35 atalhos de comando (`/resumir`, `/plano`, `/depurar`…) e a skill roteadora `atalhos`.
- Skills `produto`, `prompts-ia`, `cursos`, `mei-impostos`, `contratos`, `marca`, `rh` e `melhorar-projeto`.
- Skills oficiais: `wrangler` e `workers-best-practices` (Cloudflare), `firebase-hosting-basics`, `firebase-auth-basics` e `firebase-security-rules-auditor` (Firebase), `accessibility` e `performance` (web-quality).
- Guia de uso no PC e no celular; conectores MCP recomendados.

## 2026-10-04
- Agents `data-analyst`, `qa-web`, `docs-writer` e `researcher`.
- Skills `deploy-web`, `handoff`, `conteudo`, `seo`, `grill-me`, `banco-dados`, `api-backend`, `automacao`, `trafego-pago`, `negocios`, `projetos`, `atendimento-vendas`, `seguranca-digital`, `midia` e `lgpd`.
- `guard.sh` bloqueia `DROP`/`TRUNCATE`, exclusão irreversível na nuvem e commit de `.dev.vars`.
- `security`: checklist de falhas típicas de código gerado por IA; `qa-web`: sem evidência, o veredito é "não pronto".

## 2026-10-03
- Skills `analise-dados`, `frontend-design` e `webapp-testing`.
- `package.sh`/`package.ps1`: empacotam as skills em zip para o claude.ai.
- CI com `shellcheck`, teste do cabeçalho de skills e agents, `actions/checkout` fixado por hash e Dependabot.
- `guard.sh`: agents somente leitura não escrevem pelo shell; bloqueia pular os hooks do Git (`--no-verify`); chave Stripe no commit.
- Leitura de `~/.ssh`, `~/.aws/credentials` e `~/.gnupg` negada; pergunta antes de `pip3`, `python -m pip` e `npm publish`.
- `CLAUDE.md`: responder em português do Brasil, discordar com argumento, apresentar as duas leituras de um pedido ambíguo.

## 2026-10-02
- Hook `guard.sh` (comando destrutivo, segredo em commit, SQL sem `WHERE`, escrita na configuração) e sandbox nativo.
- `.env` bloqueado em qualquer subpasta; regras de bloqueio repetidas para o PowerShell.
- `scout` sem carregar o `CLAUDE.md` (`omitClaudeMd`) e com regras de precisão.
- Verificação semanal automática de novidades.

## 2026-10-01
- Primeira versão: `CLAUDE.md`, agents `architect`, `developer`, `debugger`, `tester`, `reviewer`, `security`, `devops` e `scout`, skill `discover-resources`, permissões e instaladores.
