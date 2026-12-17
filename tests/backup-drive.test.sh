#!/usr/bin/env bash
# Testa .github/scripts/backup-drive.sh sem Drive nem GitHub: repositórios git
# locais e um rclone falso que grava numa pasta.
set -euo pipefail

raiz="$(cd "$(dirname "$0")/.." && pwd)"
script="$raiz/.github/scripts/backup-drive.sh"
tmp="$(mktemp -d)"
trap 'rm -r -f -- "$tmp"' EXIT

# rclone falso: "cat <remoto>:<caminho>" e "copyto <local> <remoto>:<caminho>".
mkdir -p "$tmp/bin" "$tmp/drive"
cat > "$tmp/bin/rclone" <<'EOF'
#!/usr/bin/env bash
set -e
local_de() { printf '%s/%s' "$FAKE_DRIVE" "${1#*:}"; }
case "$1" in
  cat) cat "$(local_de "$2")" ;;
  copyto)
    # FAKE_FALHA=<trecho>: o envio para um destino com esse trecho falha (Drive fora do ar, cota).
    if [ -n "${FAKE_FALHA:-}" ] && [[ "$3" == *"$FAKE_FALHA"* ]]; then echo "rclone falso: falha simulada" >&2; exit 1; fi
    mkdir -p "$(dirname "$(local_de "$3")")"; cp "$2" "$(local_de "$3")" ;;
  *) echo "rclone falso: comando $1 não suportado" >&2; exit 2 ;;
esac
EOF
chmod +x "$tmp/bin/rclone"
export PATH="$tmp/bin:$PATH" FAKE_DRIVE="$tmp/drive"
export BACKUP_OWNER=teste BACKUP_REMOTE="gdrive:Backups-GitHub"
export GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t

origem="$tmp/origem"
git init -q -b main "$origem"
git -C "$origem" commit -q --allow-empty -m inicial
export BACKUP_REPOS_TSV="repo	main	$origem"
pasta="$tmp/drive/Backups-GitHub/repo"

falhas=0
confere() { # descrição, saída esperada (trecho), saída obtida
  if [[ "$3" == *"$2"* ]]; then echo "ok: $1"; else echo "FALHOU: $1"; echo "$3"; falhas=$((falhas + 1)); fi
}

saida="$(bash "$script")"
confere "primeiro backup envia" "repo: backup enviado" "$saida"
for f in repo.zip repo.bundle repo-versao.txt repo-refs.txt; do
  [ -s "$pasta/$f" ] || { echo "FALHOU: $f não foi criado"; falhas=$((falhas + 1)); }
done

saida="$(bash "$script")"
confere "sem mudança não reenvia" "repo: já atualizado" "$saida"

git -C "$origem" branch outra
git -C "$origem" checkout -q outra
git -C "$origem" commit -q --allow-empty -m "só na outra branch"
git -C "$origem" checkout -q main
saida="$(bash "$script")"
confere "push em branch que não é a principal reenvia" "repo: backup enviado" "$saida"
git clone -q "$pasta/repo.bundle" "$tmp/restaurado"
git -C "$tmp/restaurado" log --oneline origin/outra | grep -q "só na outra branch" \
  && echo "ok: bundle traz a outra branch" || { echo "FALHOU: bundle sem a outra branch"; falhas=$((falhas + 1)); }

git -C "$origem" tag v1
saida="$(bash "$script")"
confere "tag nova reenvia" "repo: backup enviado" "$saida"

saida="$(BACKUP_FORCE=1 bash "$script")"
confere "BACKUP_FORCE reenvia sem mudança" "repo: backup enviado" "$saida"

# Repositório que não dá para ler (sem acesso, rede) tem que falhar o job, não sumir calado.
if saida="$(BACKUP_REPOS_TSV="sumiu	main	$tmp/nao-existe" bash "$script" 2>&1)"; then
  echo "FALHOU: repositório ilegível não falhou o backup"; falhas=$((falhas + 1))
else
  confere "repositório ilegível conta como falha" "1 falhas" "$saida"
fi

# Arquivos das versões publicadas (ex.: o APK): vão uma vez para <repo>/versoes/<tag>/, com o .sha256.
printf 'apk de teste' > "$tmp/app.apk"
export BACKUP_RELEASES_TSV="repo	v1	app.apk	$tmp/app.apk"
saida="$(bash "$script")"
confere "arquivo de versão publicada enviado" "repo v1: app.apk enviado" "$saida"
confere "resumo conta o arquivo de versão" "1 arquivos de versões publicadas enviados" "$saida"
v="$pasta/versoes/v1"
cmp -s "$tmp/app.apk" "$v/app.apk" && echo "ok: arquivo de versão igual ao original" \
  || { echo "FALHOU: arquivo de versão diferente ou ausente"; falhas=$((falhas + 1)); }
(cd "$v" && sha256sum -c app.apk.sha256 >/dev/null) && echo "ok: .sha256 confere com o arquivo" \
  || { echo "FALHOU: .sha256 não confere"; falhas=$((falhas + 1)); }
saida="$(bash "$script")"
[[ "$saida" != *"app.apk enviado"* ]] && echo "ok: arquivo de versão já enviado não vai de novo" \
  || { echo "FALHOU: arquivo de versão reenviado"; falhas=$((falhas + 1)); }
if saida="$(BACKUP_RELEASES_TSV="repo	v2	x.apk	$tmp/nao-existe.apk" bash "$script" 2>&1)"; then
  echo "FALHOU: arquivo de versão que não baixa não falhou o backup"; falhas=$((falhas + 1))
else
  confere "arquivo de versão que não baixa conta como falha" "1 falhas" "$saida"
fi
# Nome de arquivo com & não pode estragar o .sha256 (era substituição do sed).
export BACKUP_RELEASES_TSV="repo	v3	app&1.apk	$tmp/app.apk"
bash "$script" >/dev/null
grep -q '  app&1.apk$' "$pasta/versoes/v3/app&1.apk.sha256" && echo "ok: .sha256 com & no nome do arquivo" \
  || { echo "FALHOU: .sha256 com & no nome"; falhas=$((falhas + 1)); }
unset BACKUP_RELEASES_TSV

# Envio que falha num repositório conta como falha e não impede os seguintes.
if saida="$(FAKE_FALHA="quebra/" BACKUP_FORCE=1 BACKUP_REPOS_TSV="quebra	main	$origem
segue	main	$origem" bash "$script" 2>&1)"; then
  echo "FALHOU: envio com erro não falhou o backup"; falhas=$((falhas + 1))
else
  confere "envio com erro conta como falha" "1 falhas" "$saida"
  confere "repositório seguinte é enviado mesmo assim" "segue: backup enviado" "$saida"
fi

[ "$falhas" -eq 0 ] && echo "backup-drive: todos os testes passaram"
exit "$falhas"
