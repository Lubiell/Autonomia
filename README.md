# Claude Code — Orquestrador

Configuração de orquestração para o Claude Code: regras permanentes, 15 agents especializados, 44 skills (mais 28 métodos de terceiros, acionados pelo roteador `engenharia`), 40 atalhos de comando (desenvolvimento, dados, marketing, produto, negócios, projetos, atendimento, educação, escrita, finanças pessoais, saúde e rotina, segurança, mídia, IA generativa e LGPD). É o cérebro geral do Claude: instala na pasta global e vale para qualquer projeto ou pedido, permissões, sandbox e um hook de segurança.

```text
CLAUDE.md                 regras permanentes e roteamento
install.sh / install.ps1  instalação no nível do usuário (~/.claude)
package.sh / package.ps1  empacota as skills em zip para o claude.ai
CHANGELOG.md              o que mudou, por data
.claude/
├── settings.json         bloqueios reais (deny/ask), sandbox e hook; não dependem do modelo
├── hooks/
│   ├── guard.sh          bloqueia comando destrutivo, segredo em commit, SQL sem WHERE
│   ├── snip.sh           resume a saída de comandos de leitura e teste pelo snip, se instalado
│   └── verify-stop.sh    roda os testes antes de encerrar, se o código mudou
├── agents/
│   ├── architect.md      planeja, somente leitura (opus)
│   ├── developer.md      implementa (sonnet)
│   ├── debugger.md       causa raiz + menor correção (sonnet)
│   ├── tester.md         testes (haiku)
│   ├── reviewer.md       revisão do diff, somente leitura (sonnet)
│   ├── security.md       auditoria, somente leitura (sonnet)
│   ├── devops.md         Git, CI/CD, deploy (haiku)
│   ├── scout.md          localiza código, somente leitura (sonnet)
│   ├── data-analyst.md   processa base de dados e traz só o resultado (sonnet)
│   ├── qa-web.md         testa o site no navegador real, não edita (sonnet)
│   ├── docs-writer.md    README, guias e CHANGELOG a partir do código real (sonnet)
│   ├── marketer.md       plano de conteúdo, campanha, lançamento e análise de resultados (sonnet)
│   ├── business-advisor.md  preço, viabilidade, proposta, impostos e contratos com as contas (sonnet)
│   ├── writer.md         texto longo: artigo, e-book, roteiro, relatório, material de estudo (sonnet)
│   └── researcher.md     pesquisa na internet com fontes e datas, sem alterar arquivos (sonnet)
└── skills/
    ├── analise-dados/        diagnóstico de dados e dashboard, etapa por etapa
    ├── frontend-design/      direção visual de sites (oficial Anthropic, Apache-2.0)
    ├── webapp-testing/       teste de site no navegador com Playwright (oficial Anthropic, Apache-2.0)
    ├── deploy-web/           checklist de publicação: GitHub Pages, Cloudflare, Firebase
    ├── spec/                 tarefa de risco: caminhos com custo, spec curta e ok antes de codar
    ├── wrangler/             CLI da Cloudflare (oficial Cloudflare, Apache-2.0)
    ├── workers-best-practices/ Workers em produção (oficial Cloudflare, Apache-2.0)
    ├── firebase-hosting-basics/, firebase-auth-basics/, firebase-security-rules-auditor/ (oficiais Firebase, Apache-2.0)
    ├── accessibility/, performance/  WCAG 2.2 e desempenho web (addyosmani/web-quality-skills, MIT)
    ├── engenharia/           roteador: aciona sozinho os 28 métodos abaixo quando a etapa pede
    ├── claude-md-improver/, revise-claude-md/, receipts/  plugins oficiais claude-md-management e receipts (Apache-2.0)
    ├── ponytail*/ (3)        pelo roteador ou por comando: /ponytail, /ponytail-review… menos código (DietrichGebert/ponytail, MIT, sem os hooks)
    ├── (23 de agent-skills)  pelo roteador ou por comando: /spec-driven-development, /code-review-and-quality… (addyosmani/agent-skills, MIT)
    ├── mei-impostos/         MEI, DAS, DASN-SIMEI, NFS-e, quando virar ME
    ├── contratos/            contrato e proposta de prestação de serviço
    ├── marca/                posicionamento, tom de voz, paleta, tipografia, guia de marca
    ├── pecas-graficas/       cartaz, etiqueta, folheto e post pelo Canva, checklist de design
    ├── rh/                   CLT, PJ, estágio, vaga, entrevista sem viés, onboarding
    ├── melhorar-projeto/     diagnóstico por área e o agent ou skill indicado para cada melhoria
    ├── ceo/                  /ceo: auditoria do projeto com todos os agents, lista única priorizada
    ├── revisao-ceo/          vale fazer? premissa, o que já existe, rumo de 12 meses e tamanho do escopo
    ├── banco-dados/          modelagem, migração, query segura, índices, Firestore, backup, LGPD
    ├── api-backend/          contrato HTTP, validação, autenticação e autorização, CORS, webhooks
    ├── automacao/            scripts e rotinas agendadas idempotentes, robô de navegador, planilhas
    ├── seo/                  título, meta, headings, sitemap, dados estruturados, Core Web Vitals
    ├── conteudo/             post, legenda, carrossel, roteiro de vídeo e anúncio, no tom do usuário
    ├── trafego-pago/         Meta, Google e TikTok Ads: rastreamento, estrutura, métricas, relatório
    ├── negocios/             preço, margem, ponto de equilíbrio, fluxo de caixa, proposta, plano
    ├── projetos/             escopo, cronograma, prioridades, riscos, status semanal
    ├── atendimento-vendas/   WhatsApp, FAQ, objeções, follow-up, CRM simples, NPS
    ├── seguranca-digital/    senhas, duas etapas, backup, golpes, conta invadida, estudo em laboratório
    ├── midia/                vídeo, áudio e imagem com ffmpeg e ImageMagick
    ├── lgpd/                 dado pessoal: base legal, cookies, política, direitos, incidente
    ├── produto/              descoberta, feedback, PRD, priorização RICE, MVP, métricas
    ├── prompts-ia/           prompts para imagem, vídeo, texto e assistentes em outras IAs
    ├── cursos/               curso, aula, treinamento: objetivos, módulos, roteiro, avaliação
    ├── atalhos/              roteador: escolhe e aplica sozinho um dos 40 atalhos abaixo
    ├── (40 atalhos)          /humanizar, /resumir, /email, /plano, /depurar… — ver "Atalhos"
    ├── handoff/              /handoff: documento para outra sessão continuar (só por comando)
    ├── grill-me/             /grill-me: entrevista até o plano não ter pontas soltas (só por comando)
    └── discover-resources/   avaliar recurso externo antes de instalar
        ├── auditoria.md      checklist de segurança antes de instalar
        ├── ferramentas-externas.md  browser-use, n8n, CrewAI, Aider…: quando cada um serve
        └── decisoes.md       registro do que foi adotado ou recusado
tests/                    testes do hook e dos instaladores
.github/workflows/test.yml  CI: Linux, macOS (bash 3.2) e Windows (Git Bash, PowerShell 7 e 5.1)
```

## Áreas cobertas
| Área | Agents | Skills |
|---|---|---|
| Desenvolvimento | architect, developer, debugger, tester, reviewer, devops, scout, docs-writer | spec, api-backend, banco-dados, automacao, deploy-web, wrangler, workers-best-practices, firebase-hosting-basics, firebase-auth-basics, firebase-security-rules-auditor |
| Sites | qa-web | frontend-design, seo, webapp-testing, accessibility, performance |
| Dados | data-analyst | analise-dados |
| Marketing | marketer | conteudo, trafego-pago |
| Negócios e gestão | business-advisor | negocios, projetos, atendimento-vendas, produto, mei-impostos, contratos, rh |
| Marca | — | marca, pecas-graficas |
| Educação e estudo | writer | cursos, estudo |
| Escrita | writer | escrita |
| Vida pessoal | — | financas-pessoais, saude-rotina |
| IA generativa | — | prompts-ia |
| Segurança e privacidade | security | seguranca-digital, lgpd |
| Mídia | — | midia |
| Pesquisa e processo | researcher | apis-gratuitas, organizar-arquivos, discover-resources, grill-me, handoff, melhorar-projeto, revisao-ceo |

Documentos Word, planilhas, PDF e apresentações ficam com as skills da conta (`docx`, `xlsx`, `pdf`, `pptx`).

## Atalhos (comandos /)
Rodam sozinhos: a skill `atalhos` (uma só descrição no contexto) reconhece o pedido — resumir, revisar, mudar o tom, montar pauta, decidir… — e segue as instruções do atalho certo. Também dá para chamar direto pelo comando (ex.: `/humanizar <texto>`). Atalho novo precisa entrar na tabela do roteador; o `skills.test.sh` confere.

| Grupo | Comandos |
|---|---|
| Auditar o projeto | `/ceo` — todos os agents em paralelo, só leitura, com passadas de aparência e desempenho e economia de tokens (`/ceo rapido` para a versão curta); devolve ERROS, CORREÇÕES, MELHORIAS e RUMO priorizados e pergunta o que corrigir |
| Analisar e decidir | `/advogado-do-diabo` `/conselheiro` `/cliente-dificil` `/critica-plano` `/pros-contras` `/tldr` `/pontos-chave` |
| Escrever melhor | `/humanizar` `/enxugar` `/reescrever` `/tom` `/revisar-texto` |
| Criar conteúdo | `/expandir` `/gancho` `/titulos` `/estrutura` `/historia` |
| Resolver o trabalho | `/email` `/responder` `/resumir` `/tarefas` `/pauta` |
| Planejar e organizar | `/ideias` `/decidir` `/plano` `/checklist` `/modelo` |
| Programar | `/depurar` `/explicar-codigo` `/refatorar` `/otimizar` `/testes` |
| Publicar e aprender | `/regex` `/mensagem-commit` `/documentar` `/quiz` `/comparar` |

Pacotes de terceiros: o roteador `engenharia` (uma só descrição no contexto) os aciona sozinho quando a etapa de programação pede — especificar, TDD, revisar, depurar, lançar… —, sempre depois das skills e agents daqui. Também dá para chamar direto pelo comando: `/ponytail` (`lite`, `full`, `ultra`, `off`), `/ponytail-review`, `/ponytail-debt`, as 23 do `addyosmani/agent-skills` (lista na tabela do roteador `engenharia`), `/claude-md-improver` (audita o `CLAUDE.md`; também dispara sozinho), `/revise-claude-md` (grava no `CLAUDE.md` o que a sessão ensinou) e `/receipts` (relatório do seu uso do Claude Code; precisa de Node).

## Conectores (MCP) recomendados — opcionais
Dão ao Claude acesso às suas contas e ferramentas. Não vêm instalados: cada um pede login ou chave sua. Instale só o que for usar, com o menor acesso possível (somente leitura quando existir), seguindo o README oficial de cada um.

| Conector | Para quê | Cuidado |
|---|---|---|
| Playwright MCP (`microsoft/playwright-mcp`) | navegar e testar sites de forma interativa | **já vem no `.mcp.json` do repositório** (versão fixada); o Claude pede aprovação na primeira vez; baixa navegadores; não roda no Termux |
| Chrome DevTools MCP (`ChromeDevTools/chrome-devtools-mcp`) | desempenho real (LCP/INP), rede, console | desligue a telemetria (`--no-usage-statistics`) |
| GitHub MCP (`github/github-mcp-server`) | PRs, issues, Actions | use `--read-only` e token de escopo mínimo |
| Cloudflare MCP (`cloudflare/mcp-server-cloudflare`) | Workers, logs, documentação | token de API com escopo mínimo |
| Firebase MCP (`firebase-tools`) | projetos Firebase | usa o login do Firebase CLI |
| Google Analytics MCP (`googleanalytics/google-analytics-mcp`) | relatórios do GA4 | credencial somente leitura |
| Meta Ads MCP (oficial, remoto) | relatórios de campanhas do Instagram/Facebook | também cria e edita campanhas: confira antes de aprovar |
| Canva MCP (oficial, remoto) | gerar e editar designs | alguns recursos exigem Canva Pro |
| DeepL MCP (`DeepLcom/deepl-mcp-server`) | tradução de texto e documentos | chave da API (há plano gratuito) |
| Context7 (`upstash/context7`) | documentação atualizada de bibliotecas | consultas vão para serviço de terceiros |
| mcp-fiscal-brasil (`DeHor-Labs/mcp-fiscal-brasil`) | CNPJ, NF-e, Simples/MEI | experimental: confira os números |

Antes de instalar, a skill `discover-resources` e o agent `security` avaliam o conector.

## Instalação

**Num projeto:** copie `CLAUDE.md`, `.claude/` e `.mcp.json` (navegador pelo Playwright MCP) para a raiz do repositório.

**Windows, em um clique:** baixe [`instalar-autonomia.bat`](instalar-autonomia.bat) e dê dois cliques. Ele baixa a versão mais nova do GitHub e roda o `install.ps1`; rode de novo sempre que quiser atualizar. O CI roda esse `.bat` num Windows a cada mudança.

**Para todos os projetos e conversas (nível do usuário):** rode o instalador na pasta do repositório.

```bash
./install.sh                                          # Linux / macOS
powershell -ExecutionPolicy Bypass -File .\install.ps1  # Windows
```

Ele copia `CLAUDE.md`, os agents, as skills e os hooks para `~/.claude/` e junta ao seu `settings.json` as regras `deny`/`ask`, o hook e a seção `sandbox` (esta só se você ainda não tiver uma), sem apagar o que você já tem. Os arquivos que ele substitui vão para `~/.claude/backup-orquestrador-<data>/`. Pode rodar de novo para atualizar. Para instalar em outra pasta, defina `CLAUDE_HOME`.

Use **um** dos dois modos. Se o `CLAUDE.md` estiver no nível do usuário e também na raiz do projeto, os dois são carregados em toda conversa e as regras são pagas em dobro. No projeto, deixe só o que for específico dele.

## No PC e no celular
| Onde você usa | Como o Autonomia chega lá |
|---|---|
| **PC** — Claude Code no terminal, VS Code ou app desktop | instalador acima (`install.sh` / `install.ps1`) |
| **Celular controlando o PC** | no PC, rode `claude remote-control` na pasta do projeto; a sessão aparece no app Claude do celular (Code) com tudo o que está instalado no PC. O PC precisa ficar ligado. |
| **Celular com sessão na nuvem** — app Claude > Code, sem o PC | a sessão roda num container novo, sem o seu `~/.claude`. Nas configurações do ambiente da nuvem (menu do ambiente na barra de título da sessão > Editar), em **Script de configuração**, cole a linha abaixo. Atenção: uma sessão aberta em 16/10 ainda tinha a instalação de 09/10 (`ls -l ~/.claude/CLAUDE.md` mostra a data), ou seja, o ambiente reaproveita o resultado do script. [Provável] Editar o script (trocar a data do comentário no fim da linha) faz o ambiente instalar de novo; confira a data na sessão seguinte. |
| **Chat do app Claude** — celular, web e desktop | skills por zip (seção seguinte): ficam na conta e valem em todos os aparelhos. As regras do `CLAUDE.md` entram coladas nas instruções da conta ou de um Projeto. No chat não há agents nem hook: quando uma skill indica um agent, o próprio Claude faz a tarefa seguindo a skill. |

```bash
git clone --depth 1 https://github.com/Lubiell/Autonomia.git /tmp/autonomia && AUTONOMIA_SEM_SANDBOX=1 bash /tmp/autonomia/install.sh  # 2026-10-16
```

`AUTONOMIA_SEM_SANDBOX=1` instala tudo menos o sandbox, porque o container da nuvem já é isolado. A política de rede do ambiente precisa liberar o `github.com`.

## Usar as skills no claude.ai (chat, desktop e Cowork)
As skills de `~/.claude/skills` valem só no Claude Code; no claude.ai elas entram por upload de zip. Para gerar os zips:

```bash
./package.sh                                            # Linux / macOS / Git Bash (usa zip ou python)
powershell -ExecutionPolicy Bypass -File .\package.ps1   # Windows
```

Sai um `dist/<skill>.zip` por skill, com a pasta da skill no topo, como o claude.ai exige; passe nomes para empacotar só algumas (`./package.sh analise-dados`). Envie em **Personalizar > Skills** e ative cada uma. Não há sincronização: ao mudar uma skill, gere e envie o zip de novo. A `discover-resources` fala de instalar no Claude Code; no chat ela serve só para avaliar.

## Economia de tokens
- `CLAUDE.md` entra em todo turno: mantenha-o curto. A `description` de cada skill e agent também; o teste `skills.test.sh` barra description acima de 450 caracteres. Instrução longa e rara vai para uma skill (só a `description` fica no contexto até ela ser usada).
- A `description` dos agents decide quando o Claude delega. Cada subagent começa do zero e relê contexto, então architect e reviewer só disparam em mudança não trivial.
- Modelo por custo: `haiku` para execução (tester, devops), `sonnet` onde a qualidade pesa (scout, developer, debugger, reviewer, security, data-analyst, qa-web, docs-writer, researcher) e `opus` só no architect, que é raro.
- O `scout` localiza código e devolve só `arquivo:linha`, para a sessão principal ler apenas os trechos certos. Ele roda com `omitClaudeMd: true` (Claude Code v2.1.271+), sem carregar o `CLAUDE.md`.
- **Saída de comando resumida — hook `snip.sh`** (PreToolUse em Bash): com o [snip](https://github.com/edouard-claude/snip) (MIT) instalado, uma lista curta de comandos de leitura e de teste (`git status`, `git log`, `ls`, `head`, `tail`, `wc`, `pytest`, `npm test`, `cargo test`, `go test`, `./gradlew test…`, `bash tests/*.sh`), conferidos do começo ao fim, passam por ele e chegam ao Claude resumidos (ex.: `git status` de 313 para 52 bytes); erro, teste que falhou e código de saída continuam completos. Ficam de fora, de propósito: `git diff`/`git show`/`-p` (o snip os troca por um resumo sem conteúdo, e a revisão precisa do diff), qualquer comando fora da lista (o snip liberaria `git push` e `curl` sem perguntar, passando por cima do `ask`), `&` solto, `$`, aspas, parênteses, redireção, `npx` (pode baixar pacote) e flags de teste que gravam ou executam (`-exec`, `-o`, `-p`, `--basetemp`, profile). Os testes executam código do projeto e, com o snip, rodam sem pedir permissão, como o `verify-stop.sh` já faz. Sem o snip instalado, o hook não faz nada. Desligar: `AUTONOMIA_SNIP=off`. Teste: `bash tests/snip.test.sh`.
  - **Instalar** (versão fixada; com Go 1.25+): `go install github.com/edouard-claude/snip/cmd/snip@v0.27.0` e deixe a pasta `$(go env GOPATH)/bin` no `PATH` (ou use `GOBIN=/usr/local/bin`). Windows: o mesmo comando no PowerShell ou o zip `windows_amd64` da [página de versões](https://github.com/edouard-claude/snip/releases/tag/v0.27.0). Termux (Android): `pkg install golang` e o mesmo `go install`; [Provável] funciona (o snip não usa C), não testado num aparelho. Não rode `snip init`: o hook do Autonomia já chama o snip com o filtro de segurança acima.
- `settings.json` nega leitura de `node_modules`, `.venv`, `venv`, `__pycache__` e `coverage` para o Claude não carregar arquivos gerados no contexto.
- **Medir antes de acrescentar:** `/skill-doctor` (nativo, Claude Code v2.1.252+) mostra o custo de contexto de cada skill, quantas vezes foi usada nos últimos 7 dias e quais nunca dispararam. Rode no seu PC depois de algumas semanas de uso: skill que nunca dispara vira atalho (`disable-model-invocation: true`) ou sai. Em 2026-10-07 cada skill automática custava ~50–160 tokens por turno e os atalhos, zero.
- `claude plugin validate ~/.claude/skills` confere o frontmatter de todas as skills instaladas.

## Segurança em camadas
- **Permissões (`deny`/`ask`)**: bloqueio por prefixo de comando e leitura de arquivos sensíveis, inclusive `~/.ssh`, `~/.aws/credentials` e `~/.gnupg` pela ferramenta Read, que não passa pelo sandbox. Também nega a leitura de `~/.git-credentials`, `~/.config/gh/hosts.yml`, `~/.npmrc`, `~/.claude/.credentials.json` e keystores Android (`*.jks`, `*.keystore`). Pergunta antes de `git push` (inclusive `git -C dir push`), `curl`/`wget`, `pip install` (também `pip3` e `python -m pip`), `npm install -g` e `npm publish`.
- **Hook `guard.sh`** (PreToolUse em Bash e PowerShell): analisa o comando inteiro, separado por `;`, `|`, `&&`, `$( )` etc., e bloqueia:
  - `rm` recursivo forçado (`-rf`, `-r -f`, `-fr`, `sudo`, `xargs`, `bash -c`), `Remove-Item -Recurse`, `git push --force`/`-f`/`+ref`, `git push` que apaga no remoto (`--delete`/`-d`, `origin :branch`, `--mirror`, `--prune`), `git reset --hard`, `git clean -f` sem `-n`, `git stash clear`, `git branch -D`, `git checkout .`/`git restore .` (sem `--staged`) `curl … | sh` (também `| /bin/bash`, `| env bash`, `| tee f | sh`, `| python3` lendo da entrada e `base64 -d | sh`), `mkfs` e `dd` gravando em `/dev/…`; `--force-with-lease` passa;
  - pular os hooks do Git: `--no-verify` (ou abreviado) em `commit`, `push`, `merge` e `rebase`, `git commit -n` `core.hooksPath` passado ao `git` (`-c`, `--config-env`) ou apontado para o vazio (`git config core.hooksPath /dev/null`), e `git clone` com `-c`/`--config`/`--upload-pack`/`--template` (podem executar comando);
  - `git commit` (inclusive `-a`) com `.env`, `.dev.vars`, `*.pem`, `*.key`, `*.p12`, `*.jks`, `*.keystore`, `id_rsa` ou chave conhecida (AWS, GitHub, Anthropic, OpenAI, Slack, Google, GitLab, Stripe, chave privada) nas linhas adicionadas; `.env.example` passa. Com `git add` no mesmo comando, examina a árvore de trabalho inteira, inclusive arquivos novos (pode bloquear por um arquivo não rastreado que não ia entrar); segue `cd dir` e `git -C dir` (pasta que não dá para seguir, como `cd -`, examina a pasta atual);
  - `DELETE`/`UPDATE` sem `WHERE`, `DROP TABLE`/`DATABASE`/`SCHEMA` e `TRUNCATE` quando o comando chama `sqlite3`, `psql`, `mysql`, `wrangler` etc.;
  - exclusão irreversível na nuvem: `wrangler delete`, `wrangler d1 delete`, `kv namespace delete`, `r2 bucket delete`, `pages project delete`, `queues delete`, `vectorize delete`, `firebase firestore:delete`, `database:remove`, `functions:delete`, `hosting:disable`, `gh repo delete`, `gh release delete`, `gh api -X DELETE`, `terraform destroy`;
  - escrita pelo shell em `.claude/settings*` ou `.claude/hooks/` (`>`, `sed -i`, `cp`, `mv`, `tee`, `Set-Content`…), inclusive depois de `cd .claude` ou `cd .claude/hooks`. As ferramentas Edit/Write já são protegidas pelo Claude Code, que nunca aprova sozinho escrita em `.claude/`;
  - **agents somente leitura:** quando quem chama é o `architect`, o `reviewer` ou o `security` (campo `agent_type` que o Claude Code envia ao hook), bloqueia qualquer escrita pelo shell: redirecionamento para arquivo, `rm`, `mv`, `cp`, `touch`, `sed -i`, `tee`, `find -delete`, `git add/commit/push/checkout/reset` e afins. Leitura, `git diff/log/status` e testes passam. É melhor esforço, não sandbox: script que grava por dentro (`python -c`, `node -e`) não é visto.
  Texto de mensagem de commit (`-m "..."`, e heredoc com delimitador entre aspas lido por `cat` no início do comando, por `git commit -F -` ou como `"$(cat <<'EOF' …)"` em `git commit -m` e `gh pr/issue --body`) não dispara os bloqueios de comando, desde que nada no comando execute texto (`sh`, `bash`, `eval`, `python`…); sem `awk`, vale a regra antiga, mais restritiva. Continua sem ser visto: comando montado em variável (`$x -rf`), `find -delete`, `rm -r` sem `-f` e leitura de `.env` pelo shell (o sandbox é a camada para isso). Usa `jq` ou `python3` se houver; senão lê o JSON bruto. Teste: `bash tests/guard.test.sh`.
- **Hook `verify-stop.sh`** (Stop): antes de o Claude encerrar a resposta, roda a verificação do projeto se o código mudou desde a última verificação que passou. Se ela falhar, o Claude recebe o fim da saída e continua para corrigir.
  - **Comando:** primeira linha útil de `.claude/verify-cmd` na raiz do repositório (escreva `off` para desligar). Sem esse arquivo, `npm test` (só com script de teste real e `node_modules` presente) ou `pytest -q` (só com configuração do pytest). Sem comando, não faz nada.
  - **Quando não roda:** só documentação mudou (`.md`, `.txt`, `.rst`, LICENSE, CHANGELOG), nada mudou desde a última verificação que passou, ou é a primeira vez no repositório com a árvore limpa (só marca o ponto de partida).
  - **Sem loop:** nunca bloqueia duas vezes seguidas. Erro do próprio hook não bloqueia. O estado fica em `.git/autonomia-verified`. Limite de 280 s para o comando (com `timeout`, quando existe), dentro dos 5 minutos do hook: passando disso, conta como falha.
  - **Custo:** o tempo dos testes em cada resposta que mexeu em código. Para desligar num projeto: `echo off > .claude/verify-cmd`.
  - **Aprovação:** o comando vem do repositório, então só roda depois que você o aprova, no seu terminal, na raiz do repositório: `bash ~/.claude/hooks/verify-stop.sh --aprovar`. A aprovação fica em `.git/autonomia-verify-ok` (não vem no clone) e vale só para aquele comando; se ele mudar, o hook avisa uma vez e para de rodar até nova aprovação. O `guard.sh` impede o Claude de aprovar sozinho.
  - **Falha repetida:** o mesmo código que já falhou não bloqueia de novo (turno só de conversa passa); qualquer mudança de código volta a verificar. A correção feita no turno em que o hook bloqueou só é conferida na resposta seguinte.
  - **Teste:** `bash tests/verify-stop.test.sh`.
- **Sandbox nativo** (`sandbox.enabled`): o sistema operacional limita escrita e rede dos comandos de shell e esconde `~/.ssh`, `~/.aws/credentials` e `~/.gnupg` deles. Funciona em macOS, Linux e WSL2; no Linux/WSL2 precisa de `bubblewrap` e `socat` (ex.: `sudo apt-get install bubblewrap socat`); veja o estado com `/sandbox`. Sem eles, ou no Windows nativo, os comandos rodam fora do sandbox. `autoAllowBashIfSandboxed: false` mantém os pedidos de permissão de sempre; mude para `true` se quiser que comandos dentro do sandbox rodem sem perguntar. Repetir um comando fora do sandbox sempre pergunta (`Bash(dangerouslyDisableSandbox:true)` em `ask`).

## Plugins e referências (opcional)
Não vêm instalados; avalie com a skill `discover-resources`.
- **Language server** da sua linguagem (`/plugin` → Discover, marketplace `claude-plugins-official`): navegação de código mais barata que Grep.
- **`claude-security@claude-plugins-official`**: varredura de segurança do repositório ou só do diff, sob demanda (`/claude-security`), com cada achado verificado antes do relatório; não aplica nada sozinho. Preferido ao `security-guidance`, que faz uma chamada de LLM ao fim de todo turno.
- **`claude-code-setup@claude-plugins-official`**: lê o projeto e recomenda hooks, skills, MCP e subagents. Somente leitura; rode uma vez por projeto.
- `code-review` e `feature-dev` repetem o `reviewer` e o `architect`/`developer`; não instale junto.
- Referências: [anthropics/skills](https://github.com/anthropics/skills) (formato de skills), [obra/superpowers](https://github.com/obra/superpowers) (TDD e depuração, de onde vieram os passos do `tester` e do `debugger`), os livros *Debugging* (Agans), *The Pragmatic Programmer* (Hunt e Thomas), *Refactoring* (Fowler), *A Philosophy of Software Design* (Ousterhout) e *Working Effectively with Legacy Code* (Feathers) (checklists do `debugger`, `reviewer`, `architect` e `/refatorar`), [karanb192/claude-code-hooks](https://github.com/karanb192/claude-code-hooks) e [disler/claude-code-damage-control](https://github.com/disler/claude-code-damage-control) (hooks de segurança).

## Revisão automática mensal
Todo dia 1, uma tarefa agendada na sua conta do Claude revisa até 3 repositórios que tiveram push no último mês. Ela usa o `/ceo` no modo rápido, corrige só os erros confirmados por teste e abre um PR em cada repositório para você revisar e fazer o merge. Melhorias e tarefas de risco vão só para o relatório, que chega como notificação no celular. As regras ficam em `docs/revisao-automatica.md`: mudou o arquivo no `main`, a próxima rodada já segue. Cada rodada gasta a cota do seu plano. Para pausar, use as tarefas agendadas em claude.ai/code.

## Backup no Google Drive
O workflow `.github/workflows/backup-drive.yml` (com `.github/scripts/backup-drive.sh`) faz backup de **todos os seus repositórios**, cada um na própria pasta `Backups-GitHub/<repositório>/` do Drive:
- `<repositório>.zip`: o código da branch principal, abre em qualquer lugar;
- `<repositório>.bundle`: o histórico completo (restaura com `git clone <repositório>.bundle`);
- `<repositório>-versao.txt`: commit e data da branch principal no backup;
- `<repositório>-refs.txt`: marca de todas as branches e tags, usada para saber se algo mudou.

Roda a cada 15 minutos (o GitHub pode atrasar agendamentos em horário de pico), a cada atualização do `main` do Autonomia e pelo botão **Run workflow** em Actions. Só reenvia o repositório em que alguma branch ou tag mudou, inclusive push fora da branch principal; repositório novo entra sozinho no próximo ciclo. Cada envio substitui o arquivo anterior de mesmo nome; o Drive guarda as versões antigas no histórico do arquivo (30 dias). Sem o segredo abaixo, o job só avisa e não falha. Em repositório público, o GitHub pausa agendamentos depois de 60 dias sem atividade; um commit ou um **Run workflow** reativa.

**Configurar uma vez, pelo celular no Termux (~5 min):**
1. No Termux: `pkg install rclone`.
2. `rclone config` e responda: `n` (novo) → nome `gdrive` → tipo `drive` → `client_id` e `client_secret` em branco → escopo **`drive.file`** (o rclone só enxerga os arquivos que ele mesmo criou, não o resto do seu Drive) → demais perguntas no padrão → `y` em "Use web browser to automatically authenticate". Abra o link `http://127.0.0.1:53682/auth...` que aparecer no navegador do celular e autorize com sua conta Google.
3. `rclone config show gdrive` e copie só o valor de `token` (o texto que começa com `{"access_token"`).
4. No GitHub (navegador do celular), no repositório **Autonomia**: **Settings > Secrets and variables > Actions > New repository secret**, nome `GDRIVE_TOKEN`, valor = o token copiado.
5. **Actions > backup-drive > Run workflow** e confira a pasta `Backups-GitHub` no Drive.

No PC o processo é o mesmo, instalando o rclone com `winget install Rclone.Rclone`.

**Versões publicadas:** os arquivos das releases do Autonomia (o APK de cada versão da Central V6) vão para `Backups-GitHub/Autonomia/versoes/<versão>/`, com um `.sha256` ao lado; cada um vai uma vez só.

**Repositórios privados:** sem mais nada, entram só os públicos (o job avisa). Para incluir os privados, crie um token de acesso (GitHub > Settings > Developer settings > Fine-grained tokens, acesso a todos os repositórios, permissão **Contents: Read-only**) e salve no Autonomia como segredo `BACKUP_GH_TOKEN`.

Os tokens dão acesso só ao necessário; não cole em chat nem em arquivo do repositório. Para revogar o do Drive: myaccount.google.com/permissions.

## Testes
```bash
bash tests/guard.test.sh      # hook
bash tests/verify-stop.test.sh  # hook Stop (testes antes de encerrar)
bash tests/snip.test.sh         # hook snip.sh (só leitura e teste passam pelo snip)
bash tests/install.test.sh    # install.sh, em pastas temporárias
bash tests/skills.test.sh     # cabeçalho de skills e agents (name igual à pasta, description presente e até 450 caracteres)
bash tests/package.test.sh    # package.sh: um zip por skill, pasta no topo, com zip e com python
pwsh -NoProfile -File tests/install.test.ps1   # install.ps1 (Windows)
pwsh -NoProfile -File tests/package.test.ps1   # package.ps1 (Windows)
```
O CI (`.github/workflows/test.yml`) roda tudo em todo PR, mais o `shellcheck` nos scripts. O Dependabot (`.github/dependabot.yml`) abre PR quando sai versão nova das actions. Na reinstalação, `decisoes.md` é substituído pelo do repositório; a versão anterior fica no backup.

## Limites
- Regras do `CLAUDE.md` e dos agents são orientação ao modelo, não garantia.
- `settings.json` bloqueia por prefixo de comando; o hook `guard.sh` cobre as variações comuns (ex.: `rm -r -f`), mas é análise de texto: comando ofuscado (variáveis, `eval`, base64) pode passar, e texto citado fora de mensagem de commit, como `echo "rm -rf x"`, é bloqueado por precaução. Escrita em `.claude/` por script (ex.: Python) não é pega pelo hook; o sandbox nega essa escrita. Isolamento real só com o sandbox.
- As regras `Bash(...)` não valem para a ferramenta PowerShell (Windows); por isso o `settings.json` repete os bloqueios como `PowerShell(...)`. O hook roda com `bash`: no Windows precisa do Git Bash à frente do `bash.exe` do WSL no `PATH`. Sem ele, até a versão 2.1.309 do Claude Code o hook falhava e deixava o comando passar; a partir da 2.1.310 o Claude Code barra a chamada. Instale o Git for Windows (`winget install Git.Git`) antes de atualizar.
- `Read(**/.env)` bloqueia `.env` em qualquer subpasta do projeto; `Read(./.env)` pegaria só o da raiz.
- Agents com `tools:` restrito (architect, reviewer, security) não têm Edit/Write; a escrita pelo shell é barrada pelo hook no modo somente leitura. Script que grava arquivo por dentro (ex.: `python -c`) não é pego.
