#!/usr/bin/env bash
# Hook PreToolUse (Bash): reduz tokens passando a saída de alguns comandos de leitura e de
# teste pelo snip (github.com/edouard-claude/snip, MIT), que resume a saída e mantém erro e
# código de saída. Sem o snip instalado, não faz nada.
#
# Por que um filtro na frente do `snip hook`: o snip reescreve o comando para
# `snip run -- <comando>` e responde permissionDecision "allow" quando conhece o comando —
# o que inclui git push, curl, docker, kubectl e gh. Isso pularia as regras "ask" do
# settings.json, e o novo prefixo faria as regras "deny" por prefixo (rm -rf, git reset
# --hard) deixarem de casar. Ele também troca git diff/show por um resumo sem conteúdo.
# Por isso só passa o que está na lista abaixo, conferida do início ao fim de cada trecho;
# qualquer dúvida deixa o comando intacto para o Claude Code e o guard.sh decidirem.
# Atenção: testes (pytest, npm test, cargo test, ./gradlew test…) executam código do
# projeto e, com o snip, rodam sem pedir permissão — como o hook verify-stop.sh já faz.
# Desligar: AUTONOMIA_SNIP=off no ambiente.
# Entrada: JSON do Claude Code no stdin. Saída: JSON do snip (comando reescrito) ou nada.

[ "${AUTONOMIA_SNIP:-on}" = off ] && exit 0
command -v snip >/dev/null 2>&1 || exit 0
input="$(cat)"

if command -v jq >/dev/null 2>&1; then
  cmd="$(printf '%s' "$input" | jq -r '.tool_input.command // empty' 2>/dev/null)"
elif command -v python3 >/dev/null 2>&1 && python3 -c '' >/dev/null 2>&1; then
  cmd="$(printf '%s' "$input" | python3 -c 'import json,sys; print(json.load(sys.stdin).get("tool_input",{}).get("command") or "")' 2>/dev/null)"
else
  exit 0 # sem leitor de JSON confiável, não arrisca
fi
[ -z "$cmd" ] && exit 0

# Qualquer construção de shell além de && || ; | (subcomando, variável, redireção, aspas,
# fundo com &, quebra de linha): não mexe.
case "$cmd" in
  *$'\n'* | *'$'* | *'`'* | *'>'* | *'<'* | *'('* | *')'* | *'{'* | *'}'* | *"'"* | *'"'* | *'\'*) exit 0 ;;
esac
rest="${cmd//&&/;}"
rest="${rest//||/;}"
case "$rest" in *'&'*) exit 0 ;; esac
rest="${rest//|/;}"

A='[A-Za-z0-9_./~^@:+,=*%][A-Za-z0-9_./~^@:+,=*%-]*' # argumento que não começa com -
T='-{0,2}[A-Za-z0-9_./~^@:+,=*%][A-Za-z0-9_./~^@:+,=*%-]*' # argumento de teste (aceita flags)
set -f # sem expansão de * ao separar os trechos
ok=0
IFS=';'
for seg in $rest; do
  unset IFS
  # shellcheck disable=SC2086 # normaliza espaços
  set -- $seg
  seg="$*"
  # Flags de teste que gravam arquivo, executam outro programa ou carregam plugin: não mexe.
  for a in "$@"; do
    case "$a" in -exec | -exec=* | -o | -o=* | -p | -p* | --basetemp* | -*profile* | -toolexec* | \
      --junitxml* | --junit-xml* | --log-file* | --report-log* | --resultlog* | --cov-report* | --html* | \
      -c | --rootdir* | --confcutdir* | --cache-dir* | --outputfile* | -coverprofile*) exit 0 ;; esac
  done
  [ -z "$seg" ] && continue
  if printf '%s' "$seg" | grep -Eqx "cd $A" ||
    printf '%s' "$seg" | grep -Eqx "git status( (-s|-b|-sb|--short|--branch|--porcelain|$A))*" ||
    printf '%s' "$seg" | grep -Eqx "git log( (--oneline|--graph|--decorate|--all|--stat|--shortstat|--no-merges|-[0-9]+|-n [0-9]+|--max-count=[0-9]+|--|$A))*" ||
    printf '%s' "$seg" | grep -Eqx "ls( (-[alhtrRS1AdF]+|$A))*" ||
    printf '%s' "$seg" | grep -Eqx "(head|tail)( (-n [0-9]+|-[0-9]+|$A))*" ||
    printf '%s' "$seg" | grep -Eqx "wc( (-[lwc]+|$A))*" ||
    printf '%s' "$seg" | grep -Eqx "(pytest|python3? -m pytest|go test|cargo test|npm test|yarn test|pnpm test|\./gradlew (test|check)[A-Za-z]*|bash tests/[A-Za-z0-9_-]+(\.test)?\.sh)( $T)*"; then
    ok=1
  else
    exit 0
  fi
done
unset IFS
[ "$ok" = 1 ] || exit 0

printf '%s' "$input" | snip hook 2>/dev/null
exit 0
