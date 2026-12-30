#!/usr/bin/env bash
# Hook PreToolUse (Bash e PowerShell): bloqueia comandos destrutivos que escapam do
# bloqueio por prefixo do settings.json (ex.: "rm -r -f", "sudo rm -fr", "git push origin main -f"),
# segredo em commit, DELETE/UPDATE sem WHERE e escrita pelo shell na configuração do Claude Code.
# Nos agents architect, reviewer e security (agent_type no JSON, ou --readonly), bloqueia também
# qualquer escrita pelo shell.
# Entrada: JSON do Claude Code no stdin. Saída: exit 2 + motivo no stderr bloqueia; exit 0 libera.
# Sem dependências obrigatórias: usa jq ou python3 se houver; senão analisa o JSON bruto.

readonly_mode=0
[ "$1" = --readonly ] && readonly_mode=1
input="$(cat)"

# Lê um campo de tool_input ou do primeiro nível: extract command | extract cwd.
extract() {
  local key="$1"
  if command -v jq >/dev/null 2>&1; then
    printf '%s' "$input" | jq -r --arg k "$key" '.tool_input[$k] // .[$k] // empty' 2>/dev/null && return
  fi
  if command -v python3 >/dev/null 2>&1 && python3 -c '' >/dev/null 2>&1; then
    printf '%s' "$input" | python3 -c 'import json,sys; d=json.load(sys.stdin); k=sys.argv[1]; print(d.get("tool_input",{}).get(k) or d.get(k) or "")' "$key" 2>/dev/null && return
  fi
  # Último recurso: recorta o campo do JSON bruto e desfaz \" e \\.
  printf '%s' "$input" | tr '\n' ' ' |
    sed -nE 's/.*"'"$key"'"[[:space:]]*:[[:space:]]*"(([^"\\]|\\.)*)".*/\1/p' |
    sed -e 's/\\"/"/g' -e 's/\\\\/\\/g'
}

cmd="$(extract command)"
[ -z "$cmd" ] && exit 0
# Dentro de um subagent o Claude Code envia agent_type: os somente leitura ligam o modo sozinhos.
case "$(extract agent_type)" in architect | reviewer | security) readonly_mode=1 ;; esac

block() {
  echo "Bloqueado pelo hook guard.sh: $1. Se for mesmo necessário, peça ao usuário para rodar o comando manualmente." >&2
  exit 2
}

# Heredoc com delimitador entre aspas (<<'EOF') que só vira texto sai da análise (mensagem de
# commit, corpo de PR): cat no início do segmento, git commit -F -, ou "$(cat ...)" entre aspas
# como valor de git commit -m ou gh pr/issue --body. $(cat, <(cat ou crase em qualquer outro lugar
# executariam o corpo, e por isso ficam. E só quando nada no comando executa código lido de texto
# (sh, bash, eval, source, ., python, node...), senão o texto viraria comando.
# "cat" sozinho só vale fora de bloco: depois de "$(", {, crase, do ou then em linha anterior, a saída
# dele pode ser executada ou ir para um banco (done | psql).
dcmd="$cmd"
# Sem awk (ou com falha dele), fica o comando inteiro: nunca analisar um texto vazio no lugar.
case "$cmd" in
  *"<<"*)
    command -v awk >/dev/null 2>&1 || stripped=""
    command -v awk >/dev/null 2>&1 && stripped="$(printf '%s\n' "$cmd" | awk '
      skip { if ($0 == delim || $0 ~ ("^\t+" delim "$")) { skip = 0; print } ; next }
      {
        print
        if (match($0, /<<-?[ \t]*["\047][A-Za-z_][A-Za-z0-9_]*["\047][ \t]*$/)) {
          pre = substr($0, 1, RSTART - 1)
          d = substr($0, RSTART); gsub(/^<<-?[ \t]*["\047]|["\047][ \t]*$/, "", d)
          if ((!aberto && pre !~ /[({`]/ && pre ~ /(^|[;&|][ \t]*)cat[ \t]*$/) ||
              pre ~ /(^|[;&|][ \t]*)git[ \t][^|;&()`]*commit[ \t][^|;&()`]*-F[ \t]*-[ \t]*$/ ||
              pre ~ /(^|[;&|][ \t]*)git[ \t][^|;&()`]*commit[ \t][^|;&()`]*(-m|--message)[ \t=]*"\$\(cat[ \t]*$/ ||
              pre ~ /(^|[;&|][ \t]*)gh[ \t]+(pr|issue)[ \t][^|;&()`]*(-b|--body)[ \t=]*"\$\(cat[ \t]*$/) {
            delim = d; skip = 1
          }
        }
        if ($0 ~ /[(){`]|(^|[ \t;])(do|then|else)([ \t;]|$)/) aberto = 1
      }')"
    if [ -n "$stripped" ] && ! printf '%s' "$stripped" | grep -Eiq '(^|[^a-z0-9_.-])(sh|bash|zsh|dash|ksh|eval|exec|source|python[0-9.]*|node|perl|ruby|php|lua|tclsh|pwsh|powershell|busybox|g?awk|make|xargs|iex|invoke-expression)([^a-z0-9_-]|$)|(^|[;&|{(][[:space:]]*)\.[[:space:]]'; then
      dcmd="$stripped"
    fi
    ;;
esac

# Texto de mensagem de commit (-m "...", --message '...') é dado, não comando: sai da análise
# estrutural abaixo. Aspas duplas com $ ou crase ficam, porque o shell executaria o $(...) ali dentro.
# Os checks de curl | sh e de SQL continuam olhando o comando inteiro (menos o heredoc de texto).
scmd="$dcmd"
for _ in 1 2 3; do
  scmd="$(printf '%s' "$scmd" | sed -E "s/(commit[^;&|]*[[:space:]](-[a-zA-Z]*m|--message)[= ]?[[:space:]]*)(\"[^\"\$\`;&|]*\"|'[^';&|]*')/\\1MSG/")"
done

# Baixar e executar direto (curl ... | sh).
dl='(curl|wget|iwr|irm|invoke-webrequest|invoke-restmethod|base64[[:space:]]+(-d|-D|--decode))'
# Até o 1º pipe vale qualquer texto (a URL pode ter & ou ;); pipes intermediários (| tee f | sh) contam.
# "||" não é pipe (vira \001, que a busca só atravessa dentro de (...) ou {...}); "|&" é; 2>&1 sai,
# para o & não parecer separador.
nop=$'\001'
dlcmd="$(printf '%s' "$dcmd" | sed -E "s/\\|\\|/$nop/g; s/\\|&/|/g; s/[0-9]*>&[0-9-]+//g; s/&>/>/g")"
meio="(\\|[^;&|$nop]*)*\\|[[:space:]]*"
# Depois do pipe: sudo/env opcionais e caminho opcional (/bin/bash).
pre='(sudo([[:space:]]+-[^[:space:]]+)*[[:space:]]+)?(env([[:space:]]+(-[^[:space:]]+|[A-Za-z_][A-Za-z0-9_]*=[^[:space:]]*))*[[:space:]]+)?([^[:space:]|;&]*/)?'
# Interpretador sem script (ou com "-") executa o que chega pela entrada; "python3 -c ..." não.
interp='(python[0-9.]*|perl|ruby|node)([[:space:]]+-)?[[:space:]]*($|[;&|)])'
if printf '%s' "$dlcmd" | grep -Eiq "${dl}([^|$nop]*|[^|]*[)}][[:space:]]*)${meio}(${pre}(ba|z|da|k)?sh([[:space:];&]|\$)|iex|invoke-expression)|${dl}([^|;&$nop]|&[^&])*${meio}${pre}${interp}|(ba|z|da|k)?sh[[:space:]]+(-c[[:space:]]+)?[\"']?(\\\$\\(|<\\()[[:space:]]*${dl}"; then
  block "download executado direto no shell (curl | sh)"
fi

# Exclusão irreversível de recurso na nuvem: Worker, banco D1, KV, R2, Firestore, função, repositório.
# Aceita versão no binário (wrangler@3) e opções antes do subcomando (--config x, -R dono/repo).
bo='(@[^[:space:]]*)?([[:space:]]+-[^[:space:]]+([[:space:]]+[^-[:space:]][^[:space:]]*)?)*[[:space:]]+'
if printf '%s' "$scmd" | tr '[:upper:]' '[:lower:]' | grep -Eq "(^|[^a-z0-9_-])(wrangler${bo}(delete|d1[[:space:]]+delete|kv[[:space:]:]+namespace[[:space:]]+delete|r2[[:space:]]+bucket[[:space:]]+delete|pages[[:space:]]+project[[:space:]]+delete|queues[[:space:]]+delete|vectorize[[:space:]]+delete)|firebase(-tools)?${bo}(firestore:delete|database:remove|functions:delete|hosting:disable)|gh${bo}(repo|release)[[:space:]]+delete|terraform${bo}destroy)([^a-z0-9_-]|\$)"; then
  block "exclusão irreversível de recurso na nuvem (wrangler/firebase/gh/terraform)"
fi
if printf '%s' "$scmd" | tr '[:upper:]' '[:lower:]' | grep -Eq "(^|[^a-z0-9_-])gh${bo}api([[:space:]][^;&|]*)?[[:space:]](-x|--method)(=|[[:space:]]*)delete([^a-z0-9_-]|\$)"; then
  block "exclusão pela API do GitHub (gh api -X DELETE)"
fi

# Aprovar o comando de verificação do repositório (hook verify-stop.sh) é decisão do usuário, no terminal dele.
if printf '%s' "$cmd" | grep -Eq 'verify-stop(\.sh)?[^;&|]*--aprovar|autonomia-verify-ok'; then
  block "aprovação do comando de verificação (verify-stop.sh --aprovar) é do usuário"
fi

# Segredo no commit: arquivo sensível ou chave conhecida no que vai ser commitado.
# Usa $commit_dir, $commit_all (git commit -a) e $add_any (git add no mesmo comando, que
# roda depois deste hook: aí vale a árvore de trabalho inteira, inclusive arquivos novos).
scan_secrets() {
  local cwd range=--cached untracked="" bad f
  cwd="$(extract cwd)"
  # Sem conseguir entrar na pasta não dá para saber o que vai no commit: não bloqueia por palpite.
  if [ -n "$cwd" ]; then cd "$cwd" 2>/dev/null || return 0; fi
  # "cd -" ou pasta que não existe: examina a pasta atual em vez de pular o exame.
  if [ -n "$commit_dir" ]; then cd "$commit_dir" 2>/dev/null || true; fi
  command -v git >/dev/null 2>&1 && git rev-parse --git-dir >/dev/null 2>&1 || return 0
  if [ "$commit_all" = 1 ] || [ "$add_any" = 1 ]; then
    git rev-parse --verify -q HEAD >/dev/null && range=HEAD
  fi
  [ "$add_any" = 1 ] && untracked="$(git ls-files -o --exclude-standard 2>/dev/null)"
  bad="$({ git diff $range --name-only --diff-filter=ACMR 2>/dev/null; printf '%s\n' "$untracked"; } |
    grep -Ei '(^|/)(\.env(\.[^/]*)?|\.dev\.vars|id_(rsa|dsa|ecdsa|ed25519)|[^/]*\.(pem|key|p12|pfx|jks|keystore)|credentials\.json|service[-_]?account[^/]*\.json)$' |
    grep -Eiv '\.(example|sample|template|dist)$' | head -3 | tr '\n' ' ')"
  [ -n "$bad" ] && block "arquivo sensível no commit: $bad"
  if {
    git diff $range -U0 --no-color --no-ext-diff 2>/dev/null | grep -E '^\+' | grep -Ev '^\+\+\+ '
    printf '%s\n' "$untracked" | while IFS= read -r f; do
      # Arquivo novo até 1 MB; maior que isso não é configuração nem código-fonte típico.
      [ -f "$f" ] && [ "$(wc -c <"$f")" -le 1048576 ] && cat -- "$f"
    done
  } | grep -Eq -- '-----BEGIN ([A-Z]+ )*PRIVATE KEY-----|AKIA[0-9A-Z]{16}|(^|[^A-Za-z0-9])(gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{22,}|sk-ant-[A-Za-z0-9_-]{20,}|sk-(proj-)?[A-Za-z0-9_-]{32,}|xox[baprs]-[A-Za-z0-9-]{10,}|AIza[0-9A-Za-z_-]{35}|glpat-[A-Za-z0-9_-]{20}|[sr]k_live_[A-Za-z0-9]{24,})'; then
    block "chave, token ou chave privada no conteúdo do commit"
  fi
}

# DELETE/UPDATE sem WHERE, DROP e TRUNCATE, quando o comando chama um cliente de banco.
if printf '%s' "$dcmd" | grep -Eiq '(^|[^a-z0-9_])(sqlite3|psql|mysql|mariadb|wrangler|turso|duckdb|sqlcmd|clickhouse-client)([^a-z0-9_]|$)'; then
  while IFS= read -r st; do
    if printf '%s' "$st" | grep -Eq '(^|[^a-z0-9_])(delete[[:space:]]+from|update[[:space:]]+[^[:space:]]+[[:space:]]+set)([^a-z0-9_]|$)' &&
      ! printf '%s' "$st" | grep -Eq '(^|[^a-z0-9_])where([^a-z0-9_]|$)'; then
      block "DELETE ou UPDATE sem WHERE"
    fi
    if printf '%s' "$st" | grep -Eq '(^|[^a-z0-9_])(drop[[:space:]]+(table|database|schema)|truncate)([^a-z0-9_]|$)'; then
      block "DROP TABLE/DATABASE ou TRUNCATE (apaga dados sem volta)"
    fi
  done <<<"$(printf '%s\n' "$dcmd" | tr '\n' ' ' | sed 's/\\n/ /g' | tr ';&|' '\n\n\n' | tr '[:upper:]' '[:lower:]')"
fi

# Escrita pelo shell em .claude/settings* ou .claude/hooks (Edit/Write já são protegidos pelo Claude Code).
# Aqui "$" não separa trechos, para "$HOME/.claude/settings.json" ficar junto do ">" ou do comando.
# Dentro de .claude/hooks qualquer escrita conta; dentro de .claude, a que cita settings ou hooks.
# A pasta começa no cwd da sessão (o cd de um comando vale no seguinte) e acompanha cada cd ("cd hooks", "cd ..").
cfgpath="" cfgdir=""
cfg_cd() {
  local t="$1" p out=""
  case "$t" in /* | "~"* | [a-z]:* | '$'*) ;; *) t="$cfgpath/$t" ;; esac
  while IFS= read -r p; do
    case "$p" in "" | .) ;; ..) out="${out%/*}" ;; *) out="$out/$p" ;; esac
  done <<<"$(printf '%s' "$t" | tr '/' '\n')"
  cfgpath="$out"
  case "$cfgpath/" in
    *.claude/hooks/* | *.claudehooks/) cfgdir=hooks ;;
    *.claude/) cfgdir=claude ;;
    *) cfgdir="" ;;
  esac
}
cwd0="/$(extract cwd | tr '\\' '/' | tr '[:upper:]' '[:lower:]')"
cfg_cd "$cwd0"
wr='>>?[[:space:]]*[^[:space:]/&]|(^|[[:space:]/])(sed|perl)([[:space:]].*)?[[:space:]](-[a-z]*i|--in-place)|(^|[[:space:]/])(tee|rm|mv|ln|truncate|chmod|dd|set-content|add-content|out-file|new-item|remove-item|move-item)([[:space:]]|$)'
while IFS= read -r seg; do
  read -ra w <<<"$seg"
  if [ "${w[0]}" = cd ] || [ "${w[0]}" = pushd ] || [ "${w[0]}" = set-location ]; then
    dst=""
    for t in "${w[@]:1}"; do case "$t" in -?*) ;; *) dst="$t"; break ;; esac; done
    case "$dst" in "" | -) cfg_cd "$cwd0" ;; *) cfg_cd "$dst" ;; esac
    continue
  fi
  if [ -n "$cfgdir" ]; then
    if printf '%s' "$seg" | grep -Eq "$wr"; then
      if [ "$cfgdir" = hooks ] || printf '%s' "$seg" | grep -Eq 'settings|hooks'; then
        block "escrita pelo shell na configuração do Claude Code (dentro de .claude)"
      fi
    fi
    # Cópia: conta o destino (último argumento).
    case " ${w[0]##*/} " in
      " cp " | " install " | " copy-item ")
        dst="${w[${#w[@]} - 1]}"
        if [ "$cfgdir" = hooks ] || printf '%s' "$dst" | grep -Eq 'settings|hooks'; then
          block "escrita pelo shell na configuração do Claude Code (dentro de .claude)"
        fi
        ;;
    esac
  fi
  case "$seg" in
    *.claude/settings* | *.claude/hooks* | *.claudesettings* | *.claudehooks*) ;;
    *) continue ;;
  esac
  cfg='\.claude/?(settings|hooks)'
  if printf '%s' "$seg" | grep -Eq ">[[:space:]]*[^[:space:]]*$cfg|(^|[[:space:]/])(sed|perl)([[:space:]].*)?[[:space:]](-[a-z]*i|--in-place)|(^|[[:space:]/])(tee|rm|mv|ln|truncate|chmod|dd|set-content|add-content|out-file|new-item|remove-item|move-item)([[:space:]]|$)"; then
    block "escrita pelo shell na configuração do Claude Code (.claude/settings ou .claude/hooks)"
  fi
  # Cópia só bloqueia quando o destino (último argumento) é a configuração.
  read -ra w <<<"$seg"
  n=${#w[@]}
  for ((i = 0; i < n; i++)); do
    case "${w[i]##*/}" in
      cp | install | copy-item)
        printf '%s' "${w[n - 1]}" | grep -Eq "$cfg" && block "escrita pelo shell na configuração do Claude Code (.claude/settings ou .claude/hooks)"
        ;;
    esac
  done
done <<<"$(printf '%s\n' "$scmd" | sed -e 's/>|/>/g' -e 's/\\n/\
/g' | tr ';|&()`' '\n\n\n\n\n\n' | tr -d "\"'\\\\" | tr '[:upper:]' '[:lower:]')"

# Modo somente leitura: nenhum comando que grave arquivo ou mude o Git. É melhor esforço, não sandbox:
# script que grava por dentro (python -c, node -e) não é visto.
# Olha o comando na posição de comando (depois de sudo, env, xargs, timeout, {, if...), não qualquer palavra.
if [ "$readonly_mode" = 1 ]; then
  ro() { block "agent somente leitura não grava arquivo nem altera o Git pelo shell ($1)"; }
  # Redirecionamento para arquivo, procurado fora das aspas (grep "a>b" passa); /dev/* passa.
  # >| vira >, e & separa 2>&1 antes da busca.
  for t in $(printf '%s\n' "$scmd" | sed -E "s/\"[^\"]*\"//g; s/'[^']*'//g; s/>\\|/>/g" | tr '&;|()`' '\n\n\n\n\n\n' |
    grep -oE '>>?[[:space:]]*[^[:space:]>]+' | sed -E 's/^>>?[[:space:]]*//'); do
    case "$t" in /dev/*) ;; *) ro "redirecionamento para $t" ;; esac
  done
  while IFS= read -r seg; do
    read -ra w <<<"$seg"
    n=${#w[@]} i=0
    while [ "$i" -lt "$n" ]; do
      case "${w[i]}" in
        sudo | env | nohup | time | command | exec | xargs | timeout | nice | ionice | stdbuf | \
          '{' | '}' | '!' | if | then | else | elif | do | while | until | *=*) i=$((i + 1)) ;;
        -u | -g | -n | -c | -k | -s) [ "$i" -gt 0 ] && i=$((i + 2)) || break ;;
        -* | [0-9]*) [ "$i" -gt 0 ] && i=$((i + 1)) || break ;;
        *) break ;;
      esac
    done
    [ "$i" -ge "$n" ] && continue
    # "command -v rm" só pergunta onde o comando está.
    [ "$i" -gt 0 ] && [ "${w[i - 1]}" = -v ] && [ "${w[0]}" = command ] && continue
    c="${w[i]##*/}"
    rest=("${w[@]:i+1}")
    for t in "${rest[@]}"; do case "$t" in --output*) ro "$c $t" ;; esac; done
    case "$c" in
      rm | rmdir | unlink | mv | cp | touch | mkdir | ln | chmod | chown | truncate | dd | tee | install | patch | wget | eval | \
        set-content | add-content | out-file | new-item | remove-item | move-item | copy-item | rename-item | \
        ni | ri | mi | cpi | rni | del | erase | rd | md) ro "$c" ;;
      bash | sh | zsh | dash | ksh)
        for t in "${rest[@]}"; do case "$t" in -c | -*c*) [ "${t#--}" = "$t" ] && ro "$c -c" ;; esac; done
        ;;
      sed | perl)
        for t in "${rest[@]}"; do
          case "$t" in --in-place*) ro "$c --in-place" ;; -*i*) [ "${t#--}" = "$t" ] && ro "$c -i" ;; esac
        done
        ;;
      sort | curl)
        # Os trechos estão em minúsculas: -O do curl chega como -o.
        for t in "${rest[@]}"; do case "$t" in -*o*) [ "${t#--}" = "$t" ] && ro "$c $t" ;; esac; done
        ;;
      find)
        for t in "${rest[@]}"; do
          case "$t" in -delete | -exec | -execdir | -ok | -okdir | -fprint* | -fls) ro "find $t" ;; esac
        done
        ;;
      git)
        sub="" j=$((i + 1))
        while [ "$j" -lt "$n" ]; do
          case "${w[j]}" in
            -c | --git-dir | --work-tree | --namespace) j=$((j + 2)) ;;
            -*) j=$((j + 1)) ;;
            *) sub="${w[j]}"; break ;;
          esac
        done
        args=("${w[@]:j+1}")
        case "$sub" in
          add | commit | push | pull | reset | checkout | switch | merge | rebase | cherry-pick | revert | restore | \
            clean | rm | mv | apply | am | init | clone | update-ref | symbolic-ref | gc | prune | bisect | notes | replace) ro "git $sub" ;;
          stash) case "${args[0]}" in list | show) ;; *) ro "git stash" ;; esac ;;
          worktree | submodule) case "${args[0]}" in list | status) ;; *) ro "git $sub" ;; esac ;;
          remote) case "${args[0]}" in "" | -v | --verbose | show | get-url) ;; *) ro "git remote ${args[0]}" ;; esac ;;
          config) case "${args[*]}" in *--get* | *--list* | *-l*) ;; *) ro "git config" ;; esac ;;
          branch | tag)
            listing=0
            for t in "${args[@]}"; do
              case "$t" in
                --list | -l) listing=1 ;;
                -a | -r | -v | -vv | --all | --remotes | --show-current | --contains* | --merged* | --no-merged* | --sort*) ;;
                -*) ro "git $sub $t" ;;
                *) [ "$listing" = 1 ] || ro "git $sub $t" ;;  # depois de --list, é o padrão a listar
              esac
            done
            ;;
        esac
        ;;
    esac
  done <<<"$(printf '%s\n' "$scmd" | sed 's/\\n/\
/g' | tr ';|&()`' '\n\n\n\n\n\n' | tr -d "\"'\\\\" | tr '[:upper:]' '[:lower:]')"
fi

# Separa em trechos por ; | & && || ( ) $( ` e quebras de linha; tira aspas e escapes.
# Só tr e sed com quebra de linha literal: o sed do macOS não entende \n na substituição.
# osegments mantém maiúsculas (caminhos); segments vai em minúsculas (comandos e flags).
osegments="$(printf '%s\n' "$scmd" | sed 's/\\n/\
/g' | tr ';|&()`$' '\n\n\n\n\n\n\n' | tr -d "\"'\\\\")"
segments="$(printf '%s\n' "$osegments" | tr '[:upper:]' '[:lower:]')"

commit=0 commit_all=0 add_any=0 commit_dir="" wd=""
while IFS= read -r seg && IFS= read -r oseg <&3; do
  read -ra w <<<"$seg"
  read -ra ow <<<"$oseg"
  n=${#w[@]}
  # Acompanha "cd dir" para saber em que repositório o commit roda.
  if [ "${w[0]}" = cd ] && [ -n "${ow[1]}" ]; then
    d="${ow[1]}"
    case "$d" in
      "~"*) wd="$HOME${d#\~}" ;;
      /*) wd="$d" ;;
      *) wd="${wd:+$wd/}$d" ;;
    esac
  fi
  for ((i = 0; i < n; i++)); do
    base="${w[i]##*/}"
    case "$base" in
      rm)
        rec=0 force=0
        for ((j = i + 1; j < n; j++)); do
          t="${w[j]}"
          case "$t" in
            --recursive) rec=1 ;;
            --force) force=1 ;;
            --*) ;;
            -re*) block "Remove-Item recursivo (rm -Recurse)" ;;
            -*) [[ "$t" == *r* ]] && rec=1; [[ "$t" == *f* ]] && force=1 ;;
          esac
        done
        [ "$rec" = 1 ] && [ "$force" = 1 ] && block "rm recursivo forçado"
        ;;
      mkfs | mkfs.*) block "mkfs (formata um disco)" ;;
      dd)
        for ((j = i + 1; j < n; j++)); do
          case "${w[j]}" in
            of=/dev/null | of=/dev/zero | of=/dev/stdout | of=/dev/stderr) ;;
            of=/dev/*) block "dd gravando direto num dispositivo (${w[j]})" ;;
          esac
        done
        ;;
      remove-item | ri | del | erase | rd | rmdir)
        for ((j = i + 1; j < n; j++)); do
          t="${w[j]}"
          [[ "$t" == -r || "$t" == -re* ]] && block "Remove-Item recursivo"
        done
        ;;
      git)
        sub="" rest=() gdir="" si=$n
        for ((j = i + 1; j < n; j++)); do
          t="${w[j]}"
          if [ -z "$sub" ]; then
            case "$t" in
              -c | --git-dir | --work-tree | --namespace)
                [ "${ow[j]}" = -C ] && gdir="${ow[j + 1]}"
                [ "${ow[j]}" = -c ] && [[ "${w[j + 1]}" == core.hookspath* ]] && block "git com core.hooksPath (desliga os hooks do Git)"
                j=$((j + 1))
                ;;
              --config-env)
                [[ "${w[j + 1]}" == core.hookspath* ]] && block "git com core.hooksPath (desliga os hooks do Git)"
                j=$((j + 1))
                ;;
              *core.hookspath*) block "git com core.hooksPath (desliga os hooks do Git)" ;;
              -*) ;;
              *) sub="$t" si=$j ;;
            esac
          else
            rest+=("$t")
          fi
        done
        case "$sub" in
          push)
            for t in "${rest[@]}"; do
              case "$t" in
                --force) block "git push forçado" ;;
                --no-veri*) block "git push --no-verify (pula os hooks do Git)" ;;
                --delete | --mirror | --prune) block "git push $t (apaga branch ou tag no remoto)" ;;
                --*) ;;
                -*f*) block "git push forçado" ;;
                -*d*) block "git push -d (apaga branch ou tag no remoto)" ;;
                +*) block "git push forçado (refspec com +)" ;;
                :*) block "git push $t (refspec vazia apaga a branch no remoto)" ;;
              esac
            done
            ;;
          add)
            add_any=1
            ;;
          config)
            # Apontar core.hooksPath para um diretório do projeto (.githooks) é legítimo; para o nada, não.
            # --unset desfaz, não desliga; --get/--list só leem.
            case " ${rest[*]} " in *" --unset"* | *" --get"* | *" --list "* | *" -l "*) rest=() ;; esac
            for ((k = 0; k < ${#rest[@]}; k++)); do
              case "${rest[k]}" in
                core.hookspath)
                  if ((k + 1 >= ${#rest[@]})); then  # sem valor: só lê, menos com "" (o vazio some das palavras)
                    printf '%s' "$cmd" | grep -Eiq "core\.hookspath[[:space:]]+(\"\"|'')" &&
                      block "git config core.hooksPath vazio (desliga os hooks do Git)"
                    continue
                  fi
                  case "${rest[k + 1]}" in "" | /dev/null | nul) block "git config core.hooksPath vazio (desliga os hooks do Git)" ;; esac ;;
                core.hookspath=*) case "${rest[k]#*=}" in "" | /dev/null | nul) block "git config core.hooksPath vazio (desliga os hooks do Git)" ;; esac ;;
              esac
            done
            ;;
          clone)
            # -c/--config no clone vale já no clone: core.sshCommand ou core.fsmonitor executam comando.
            # Colado (-ccore.x=y), agrupado (-qc) e abreviado (--conf) o Git também aceita.
            clone_re='^(-[lsnqv46]*[cu]|--co|--u|--te)'
            for t in "${rest[@]}"; do
              [[ "$t" =~ $clone_re ]] && block "git clone com configuração ou programa externo ($t)"
            done
            ;;
          commit)
            commit=1
            case "$gdir" in
              "") commit_dir="$wd" ;;
              /*) commit_dir="$gdir" ;;
              *) commit_dir="${wd:+$wd/}$gdir" ;;
            esac
            endopt=0
            for t in "${rest[@]}"; do
              [ "$endopt" = 1 ] && continue
              case "$t" in
                --) endopt=1 ;;
                --all) commit_all=1 ;;
                --no-veri*) block "git commit --no-verify (pula os hooks do Git)" ;;
                --*) ;;
                -*)
                  [[ "$t" == *a* ]] && commit_all=1
                  # -n = --no-verify; letras depois de m/F/C/c/t/u são o valor da opção
                  o="${t#-}"
                  while [ -n "$o" ]; do
                    case "${o:0:1}" in
                      n) block "git commit -n (--no-verify, pula os hooks do Git)" ;;
                      m | f | c | t | u) break ;;
                    esac
                    o="${o:1}"
                  done
                  ;;
              esac
            done
            ;;
          merge | rebase)
            for t in "${rest[@]}"; do [[ "$t" == --no-veri* ]] && block "git $sub --no-verify (pula os hooks do Git)"; done
            ;;
          reset)
            for t in "${rest[@]}"; do [ "$t" = "--hard" ] && block "git reset --hard"; done
            ;;
          # Descarte sem volta de trabalho não commitado ou de branch não mesclada (ideia dos packs do dcg).
          # Opções curtas lidas no original (ow): -D/-d e -S/-s mudam de sentido com a caixa.
          stash)
            for t in "${rest[@]}"; do
              case "$t" in
                -*) ;;
                clear) block "git stash clear (apaga todos os stashes)" ;;
                *) break ;;
              esac
            done
            ;;
          branch)
            del=0 force=0
            for ((k = si + 1; k < n; k++)); do
              t="${ow[k]}"
              case "$t" in
                --delete) del=1 ;;
                --force) force=1 ;;
                --*) ;;
                -*) [[ "$t" == *D* ]] && del=1 force=1; [[ "$t" == *d* ]] && del=1; [[ "$t" == *f* ]] && force=1 ;;
              esac
            done
            [ "$del" = 1 ] && [ "$force" = 1 ] && block "git branch -D (apaga branch sem conferir se foi mesclada)"
            ;;
          checkout | restore)
            # Sem --worktree, "restore --staged" só tira do índice; o -s do restore é --source.
            staged=0 wt=0 dot=0
            for ((k = si + 1; k < n; k++)); do
              t="${ow[k]}"
              case "$t" in
                --staged) staged=1 ;;
                --worktree) wt=1 ;;
                --*) ;;
                -*) [ "$sub" = restore ] && { [[ "$t" == *S* ]] && staged=1; [[ "$t" == *W* ]] && wt=1; } ;;
                . | ./ | :/ | '*') dot=1 ;;
              esac
            done
            [ "$dot" = 1 ] && { [ "$staged" = 0 ] || [ "$wt" = 1 ]; } && block "git $sub . (descarta todas as alterações não commitadas)"
            ;;
          clean)
            dry=0 force=0
            for t in "${rest[@]}"; do
              case "$t" in
                -n | --dry-run) dry=1 ;;
                --force) force=1 ;;
                --*) ;;
                -*) [[ "$t" == *n* ]] && dry=1; [[ "$t" == *f* ]] && force=1 ;;
              esac
            done
            [ "$force" = 1 ] && [ "$dry" = 0 ] && block "git clean forçado"
            ;;
        esac
        ;;
    esac
  done
done <<<"$segments" 3<<<"$osegments"

[ "$commit" = 1 ] && scan_secrets
exit 0
