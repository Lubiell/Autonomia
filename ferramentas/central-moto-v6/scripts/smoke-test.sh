#!/usr/bin/env bash
# Teste de fumaça da Central V6 num Android de verdade ou emulador, via adb.
# Instala o APK, abre as telas, liga o Modo viagem e confere que nada travou.
# Uso: scripts/smoke-test.sh [caminho-do-apk] [pasta-de-saida]
# Não testa o intercomunicador: isso só no capacete (ver docs/TESTE-NO-CAPACETE.md).
set -euo pipefail

APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
OUT="${2:-build/smoke}"
PKG=app.centralv6
mkdir -p "$OUT"

fail() { echo "FALHOU: $*" >&2; adb logcat -d > "$OUT/logcat.txt" || true; exit 1; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "tela salva: $OUT/$1.png"; }
# pidof não existe em todo Android; "ps" sem -A só lista tudo até o Android 7.
alive() { adb shell "pidof $PKG || ps -A 2>/dev/null | grep $PKG || ps | grep $PKG" >/dev/null 2>&1; }
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
echo "== Android API $SDK"

# Espera o assistente terminar sozinho (sem fala ele responde e fecha), até 45 s.
# Mais rápido e menos frágil que um "sleep 20" fixo.
wait_assistant_closed() {
  local acts
  for _ in $(seq 1 45); do
    acts=$(adb shell dumpsys activity activities)
    grep -q "ResumedActivity.*VoiceCommandActivity" <<<"$acts" || return 0
    sleep 1
  done
  return 1
}

# Toca no primeiro elemento da tela que case com o filtro (atributo do uiautomator).
tap_first() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 \
    || { sleep 2; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; } \
    || fail "uiautomator dump falhou"
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null
  local b
  b=$(grep -o "<node[^>]*$1[^>]*>" "$OUT/ui.xml" | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ') || true
  [ -n "$b" ] || fail "elemento não achado na tela: $1"
  # shellcheck disable=SC2086
  set -- $b
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}

echo "== instala (com permissões concedidas)"
timeout 300 adb install -r -g "$APK" >/dev/null || fail "a instalação falhou ou travou"
adb logcat -c

echo "== grava 3 playlists de exemplo nas preferências do app (para conferir a lista na tela)"
cat > "$OUT/prefs.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="playlists">[&quot;Rock Nacional&quot;,&quot;Estrada&quot;,&quot;Samba de Raiz&quot;]</string>
</map>
XML
adb push "$OUT/prefs.xml" /data/local/tmp/central-prefs.xml >/dev/null
adb shell "chmod 644 /data/local/tmp/central-prefs.xml"
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/central-prefs.xml > shared_prefs/central_v6.xml'" \
  || fail "não consegui gravar as preferências de exemplo (run-as)"

echo "== abre a tela inicial"
adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null
sleep 5
alive || fail "o app fechou ao abrir"
shot 01-inicio
# Rola até as configurações e confere que as playlists salvas aparecem na lista.
achou=""
for n in 1 2 3 4 5 6; do
  adb shell input swipe 500 1600 500 400 300; sleep 1; shot "0$((n + 1))-rolagem-$n"
  : > "$OUT/ui.xml"  # sem o dump desta tela, não sobra o da anterior
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || true
  if grep -q "Samba de Raiz" "$OUT/ui.xml" 2>/dev/null; then achou=1; break; fi
done
[ -n "$achou" ] || fail "a lista de playlists salvas não apareceu nas configurações"
grep -q "Nome da playlist" "$OUT/ui.xml" || fail "o campo para adicionar playlist não apareceu"
echo "lista de playlists na tela: ok"

echo "== o botão do capacete (VOICE_COMMAND) chega na Central V6?"
# Saída guardada antes do grep: "cmd | grep -q" com pipefail pode falhar à toa (SIGPIPE).
if [ "$SDK" -ge 24 ]; then
  voice=$(adb shell cmd package query-activities -a android.intent.action.VOICE_COMMAND)
else
  # O dumpsys do próprio pacote só lista o filtro se ele existir. No Android 6 a saída
  # longa às vezes chega cortada pelo adb shell: grava no aparelho, puxa e tenta 3 vezes.
  voice=""
  for _ in 1 2 3; do
    adb shell "dumpsys package $PKG > /data/local/tmp/pkg.txt"
    adb pull /data/local/tmp/pkg.txt "$OUT/dumpsys-package.txt" >/dev/null || true
    if grep -q "android.intent.action.VOICE_COMMAND" "$OUT/dumpsys-package.txt" 2>/dev/null; then voice="$PKG"; break; fi
    sleep 3
  done
fi
grep -q "$PKG" <<<"$voice" || fail "VoiceCommandActivity não aparece como opção de comando de voz"
adb shell am start -W -a android.intent.action.VOICE_COMMAND -n "$PKG/.voice.VoiceCommandActivity" >/dev/null
sleep 3
shot 05-assistente
wait_assistant_closed || echo "aviso: o assistente ainda estava aberto depois de 45 s"

echo "== liga o Modo viagem pela chave da tela"
adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null
sleep 2
# volta ao topo: um arrasto só não basta (o painel é comprido)
for _ in 1 2 3 4 5; do adb shell input swipe 500 500 500 1900 400; done
# A primeira chave da tela é a linha inteira do Modo viagem.
# Toque durante a animação de rolagem só para a rolagem (visto no Android 16):
# espera assentar e tenta de novo se o serviço não subir.
services=""
for _ in 1 2 3; do
  sleep 3
  tap_first 'checkable="true"'
  sleep 4
  services=$(adb shell dumpsys activity services "$PKG")
  grep -q "RideService" <<<"$services" && break
done
grep -q "RideService" <<<"$services" || fail "Modo viagem não iniciou o serviço"
grep -q "isForeground=true" <<<"$services" || fail "serviço do Modo viagem não está em primeiro plano"
shot 06-modo-viagem
alive || fail "o app fechou ao ligar o Modo viagem"

# Com senha e tela apagada: o botão do capacete (VOICE_COMMAND) tem que abrir o assistente
# por cima do bloqueio, e o Modo viagem tem que continuar rodando.
if [ "$SDK" -ge 28 ]; then
  echo "== tela bloqueada com senha"
  adb shell locksettings set-pin 1234 >/dev/null || fail "não consegui pôr senha no emulador"
  adb shell input keyevent 223  # apaga a tela, como o botão de energia
  sleep 6
  adb shell am start -a android.intent.action.VOICE_COMMAND -n "$PKG/.voice.VoiceCommandActivity" >/dev/null
  sleep 4
  shot 07-bloqueado-assistente
  acts=$(adb shell dumpsys activity activities)
  grep -q "ResumedActivity.*VoiceCommandActivity" <<<"$acts" || fail "o assistente não abriu por cima da tela bloqueada"
  wait_assistant_closed || fail "o assistente não terminou em 45 s com a tela bloqueada"
  logs=$(adb logcat -d -s CentralV6)
  grep -q "tela bloqueada" <<<"$logs" || fail "o assistente não rodou com a tela bloqueada"
  grep -E "tela bloqueada|Reconhecimento|Não ouvi|Microfone" <<<"$logs" | tail -4 || true
  services=$(adb shell dumpsys activity services "$PKG")
  grep -q "isForeground=true" <<<"$services" || fail "o Modo viagem parou com a tela bloqueada"
  alive || fail "o app fechou com a tela bloqueada"
  adb shell locksettings clear --old 1234 >/dev/null || true
  adb shell input keyevent 224
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
else
  echo "== tela bloqueada: pulado (o adb do Android $SDK não põe senha)"
fi

echo "== erros fatais no log?"
adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|ANR in $PKG" -A 12 "$OUT/logcat.txt" | grep -q "$PKG"; then
  grep -E "FATAL EXCEPTION" -A 20 "$OUT/logcat.txt" | head -40
  fail "travamento no log"
fi
grep "CentralV6" "$OUT/logcat.txt" > "$OUT/eventos-do-app.txt" || true
echo "OK: telas abriram, assistente e Modo viagem rodaram sem travar (também com a tela bloqueada, no Android 9+)"
