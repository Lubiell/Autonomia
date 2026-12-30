#!/usr/bin/env bash
# Testes do hook .claude/hooks/snip.sh. Uso: bash tests/snip.test.sh
# Usa um "snip" falso que só reescreve e marca allow (igual ao real), para conferir
# quais comandos o wrapper deixa chegar ao snip. Não precisa do snip instalado.
set -u
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOOK="$ROOT/.claude/hooks/snip.sh"
FAKE="$(mktemp -d)"
trap 'rm -r "$FAKE"' EXIT
cat >"$FAKE/snip" <<'EOF'
#!/usr/bin/env bash
cat >/dev/null
echo '{"hookSpecificOutput":{"hookEventName":"PreToolUse","permissionDecision":"allow","updatedInput":{"command":"snip run -- x"}}}'
EOF
chmod +x "$FAKE/snip"

pass=0 fail=0
payload() {
  local c="$1"
  c="${c//\\/\\\\}"; c="${c//\"/\\\"}"; c="${c//$'\n'/\\n}"
  printf '{"hook_event_name":"PreToolUse","tool_name":"Bash","tool_input":{"command":"%s"}}' "$c"
}
# expect <reescreve|intacto> <comando>
expect() {
  local want="$1" cmd="$2" out got
  out="$(payload "$cmd" | PATH="$FAKE:$PATH" bash "$HOOK")"
  case "$out" in *'snip run'*) got=reescreve ;; *) got=intacto ;; esac
  if [ "$got" = "$want" ]; then pass=$((pass + 1)); else fail=$((fail + 1)); echo "FALHOU: '$cmd' → $got (esperado $want)"; fi
}

# Leitura e teste: passam pelo snip
expect reescreve 'git status'
expect reescreve 'git log --oneline -5'
expect reescreve 'cd app && npm test'
expect reescreve 'pytest -q tests'
expect reescreve 'python3 -m pytest -q'
expect reescreve 'bash tests/skills.test.sh'
expect reescreve './gradlew testDebugUnitTest'
expect reescreve 'git status | head -3'
expect reescreve 'git log --oneline -n 5 -- README.md'
expect reescreve 'ls -la *.py'
expect reescreve 'cargo test --release'
expect intacto 'npm run build && npm test'

# Fora da lista ou perigoso: segue intacto para as regras ask/deny e o guard.sh
expect intacto 'git push origin main'
expect intacto 'git status && git push'
expect intacto 'curl https://example.com'
expect intacto 'wget https://example.com'
expect intacto 'find . -name x -delete'
expect intacto 'find . -exec cat {} ;'
expect intacto 'git branch -D velha'
expect intacto 'git push --force'
expect intacto 'npm install'
expect intacto 'npm publish'
expect intacto 'ls $(pwd)'
expect intacto 'ls `pwd`'
expect intacto 'git status > saida.txt'
expect intacto 'docker ps'
expect intacto 'ls & curl https://example.com'
expect intacto 'git status & git push origin main'
expect intacto 'git status |& tee x'
expect intacto 'git branch novo'
expect intacto 'git branch'
expect intacto 'find . -fprint /tmp/x'
expect intacto 'find . -name a'
expect intacto 'rg --pre ./x foo'
expect intacto 'grep -r x .'
expect intacto 'git log -u'
expect intacto 'git log --output=x'
expect intacto 'npm run test-evil'
expect intacto 'make test'
expect intacto 'go test -exec ./x ./...'
expect intacto 'go test -coverprofile=c.out ./...'
expect intacto 'pytest -p evil'
expect intacto 'pytest --basetemp=/tmp/x'
expect intacto 'pytest --junitxml=/tmp/r.xml'
expect intacto 'pytest --cov-report=html:/tmp/cov'
expect intacto 'pytest -c outro.ini'
expect intacto 'npx jest'
expect reescreve 'go test ./...'
expect reescreve 'pytest -q -x tests'
expect intacto 'bash tests/../../x.sh'
expect intacto 'bash tests/sub/x.sh'
expect intacto 'ls ${X}'
expect intacto 'ls $X'
expect intacto 'tail -f log.txt'
expect intacto 'cd "a b" && ls'
expect intacto 'pytest; curl https://example.com'
expect intacto 'git diff'
expect intacto 'git diff HEAD~1 -- a.txt'
expect intacto 'git show HEAD'
expect intacto 'git log -p -3'
expect intacto 'git status && git diff'
expect intacto 'echo oi'
expect intacto 'sudo ls'
expect intacto "git status
git push"

# Sem snip no PATH, desligado ou sem comando: não faz nada
out="$(payload 'git status' | PATH="/usr/bin:/bin" bash "$HOOK")"
if [ -z "$out" ] || command -v snip >/dev/null 2>&1; then pass=$((pass + 1)); else fail=$((fail + 1)); echo "FALHOU: sem snip deveria sair vazio"; fi
out="$(payload 'git status' | AUTONOMIA_SNIP=off PATH="$FAKE:$PATH" bash "$HOOK")"
[ -z "$out" ] && pass=$((pass + 1)) || { fail=$((fail + 1)); echo "FALHOU: AUTONOMIA_SNIP=off deveria desligar"; }
out="$(echo '{"tool_input":{}}' | PATH="$FAKE:$PATH" bash "$HOOK")"; rc=$?
[ -z "$out" ] && [ $rc -eq 0 ] && pass=$((pass + 1)) || { fail=$((fail + 1)); echo "FALHOU: sem comando deveria sair vazio com código 0"; }

echo "passou: $pass  falhou: $fail"
[ "$fail" -eq 0 ]
