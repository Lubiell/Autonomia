#!/usr/bin/env bash
# Teste de fumaça da Central V6 num Android de verdade ou emulador, via adb.
# Instala o APK, abre as telas, liga o Modo viagem e confere que nada travou.
# Uso: scripts/smoke-test.sh [caminho-do-apk] [pasta-de-saida] [apk-da-proxima-versao]
# Com o 3º argumento (mesmo app, versionCode maior, mesma assinatura), testa a atualização automática.
# Não testa o intercomunicador: isso só no capacete (ver docs/TESTE-NO-CAPACETE.md).
set -euo pipefail

APK="${1:-app/build/outputs/apk/release/app-release.apk}"
OUT="${2:-build/smoke}"
NEXT="${3:-}"
PKG=app.centralv6
mkdir -p "$OUT"

fail() { echo "FALHOU: $*" >&2; adb logcat -d > "$OUT/logcat.txt" || true; exit 1; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "tela salva: $OUT/$1.png"; }
# pidof não existe em todo Android; "ps" sem -A só lista tudo até o Android 7.
# O padrão "[a]pp..." não casa com a linha do próprio grep, que o ps também lista.
alive() { local pat="[${PKG:0:1}]${PKG:1}"; adb shell "pidof $PKG || ps -A 2>/dev/null | grep '$pat' || ps | grep '$pat'" >/dev/null 2>&1; }
# Quantas vezes o app registrou o texto $1 (texto exato, não expressão).
nlog() { adb logcat -d -s CentralV6 | grep -cF "$1" || true; }
espera_log() { # espera até 40 s o log $1 passar de $2 linhas
  for _ in $(seq 1 40); do [ "$(nlog "$1")" -gt "$2" ] && return 0; sleep 1; done; return 1
}
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
echo "== Android API $SDK"

# Roda um comando dentro da pasta de dados do app (ex.: gravar preferências de teste).
# APK de desenvolvimento: run-as. APK final (sem depuração): adb root do emulador, devolvendo os
# arquivos ao dono certo (usuário do app e contexto do SELinux), como se o próprio app os tivesse criado.
# O adb do Android 6 não devolve o código de saída do comando: o resultado vem pela saída ("OK-APP").
app_sh() {
  local cmd="$1" uid out
  if adb shell "run-as $PKG id" 2>&1 | grep -q 'uid='; then
    out=$(adb shell "run-as $PKG sh -c '$cmd && echo OK-APP'" 2>&1)
  else
    if ! adb shell id 2>/dev/null | grep -q 'uid=0('; then
      # O adbd reinicia como root e o "adb root" pode sair com erro nesse meio-tempo (visto no
      # API 36): o código de saída não vale; quem decide é o "uid=0" logo abaixo. Espera até 60 s.
      adb root >/dev/null 2>&1 || true
      for _ in $(seq 1 60); do
        timeout 5 adb wait-for-device >/dev/null 2>&1 || true
        adb shell id 2>/dev/null | grep -q 'uid=0(' && break
        adb root >/dev/null 2>&1 || true
        sleep 1
      done
      adb shell id 2>/dev/null | grep -q 'uid=0(' || { echo "adb root não funcionou neste aparelho"; return 1; }
    fi
    # Usuário do app: dono da pasta dele; senão pm (Android 8+); senão dumpsys (userId= ou appId=).
    uid=$(adb shell stat -c %u "/data/data/$PKG" 2>/dev/null | tr -d '\r' | grep -x '[0-9]\+' || true)
    [ -n "$uid" ] || uid=$(adb shell pm list packages -U "$PKG" 2>/dev/null | grep -o 'uid:[0-9]*' | head -1 | cut -d: -f2 || true)
    [ -n "$uid" ] || uid=$(adb shell dumpsys package "$PKG" | grep -o '\(userId\|appId\)=[0-9]*' | head -1 | cut -d= -f2 || true)
    [ -n "$uid" ] || { echo "não achei o usuário do app ($PKG)"; return 1; }
    out=$(adb shell "cd /data/data/$PKG && $cmd && for d in shared_prefs files; do if [ -d \$d ]; then chown -R $uid:$uid \$d && restorecon -R \$d || exit 1; fi; done && echo OK-APP" 2>&1)
  fi
  grep -q 'OK-APP' <<<"$out" || { echo "$out"; return 1; }
}

# Acende a tela, chama o desbloqueio e digita o PIN do teste (1234) se o teclado de PIN aparecer.
unlock_pin() {
  adb shell input keyevent 224
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  sleep 1
  : > "$OUT/ui.xml"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || true
  if grep -q 'com.android.systemui:id/\(pinEntry\|digit_text\|key_enter\)' "$OUT/ui.xml"; then
    adb shell input text 1234
    adb shell input keyevent 66
    sleep 2
  fi
}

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
    <string name="playlistsSpotify">{&quot;Samba de Raiz&quot;:&quot;37i9dQZF1DXcBWIGoYBM5M&quot;}</string>
</map>
XML
adb push "$OUT/prefs.xml" /data/local/tmp/central-prefs.xml >/dev/null
adb shell "chmod 644 /data/local/tmp/central-prefs.xml"
app_sh "mkdir -p shared_prefs && cat /data/local/tmp/central-prefs.xml > shared_prefs/central_v6.xml" \
  || fail "não consegui gravar as preferências de exemplo"

echo "== abre a tela inicial"
adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null
sleep 5
alive || fail "o app fechou ao abrir"
shot 01-inicio
# Rola até as configurações e confere que as playlists salvas aparecem na lista.
achou=""
comlink=""  # a playlist "Samba de Raiz" (a última, onde a rolagem para) foi gravada com link do Spotify: a tela marca isso
for n in 1 2 3 4 5 6; do
  adb shell input swipe 500 1600 500 400 300; sleep 1; shot "0$((n + 1))-rolagem-$n"
  : > "$OUT/ui.xml"  # sem o dump desta tela, não sobra o da anterior
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || true
  grep -q "pelo link do Spotify" "$OUT/ui.xml" 2>/dev/null && comlink=1
  if grep -q "Samba de Raiz" "$OUT/ui.xml" 2>/dev/null; then achou=1; break; fi
done
[ -n "$achou" ] || fail "a lista de playlists salvas não apareceu nas configurações"
# O campo de adicionar fica logo abaixo da lista: rola um pouco mais se ainda não estiver na tela.
for _ in 1 2 3; do
  grep -q "Nome ou link da playlist" "$OUT/ui.xml" 2>/dev/null && break
  adb shell input swipe 500 1400 500 800 300; sleep 1
  : > "$OUT/ui.xml"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || true
  grep -q "pelo link do Spotify" "$OUT/ui.xml" 2>/dev/null && comlink=1
done
grep -q "Nome ou link da playlist" "$OUT/ui.xml" || fail "o campo para adicionar playlist não apareceu"
[ -n "$comlink" ] || fail "a playlist salva pelo link não aparece marcada na tela"
shot 06a-playlists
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
# Abre o app, volta ao topo e toca a chave do Modo viagem; deixa em $services o estado do serviço.
liga_modo_viagem() {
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
  return 0  # quem chama confere $services (com set -e, o grep falho do laço derrubaria o roteiro sem mensagem)
}
liga_modo_viagem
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
  # Comando de voz de verdade com a tela bloqueada: no emulador a frase vem de files/voice-test.txt
  # (o emulador não tem microfone) e o resto do caminho é o mesmo do celular.
  echo "== comando \"desligar/ligar modo estrada\" com a tela bloqueada"
  for passo in "desligar modo estrada:false:desligado" "ligar modo estrada:true:ligado"; do
    IFS=: read -r frase esperado palavra <<<"$passo"
    app_sh "mkdir -p files && echo $frase > files/voice-test.txt" || fail "não consegui gravar a frase de teste"
    # Conta as linhas antes (sem apagar o log: passos seguintes leem o que veio antes).
    antes=$(adb logcat -d -s CentralV6 | grep -c "Modo estrada por voz: $palavra" || true)
    adb shell am start -a android.intent.action.VOICE_COMMAND -n "$PKG/.voice.VoiceCommandActivity" >/dev/null
    sleep 3
    wait_assistant_closed || fail "o assistente não terminou o comando \"$frase\" com a tela bloqueada"
    # As preferências gravam em segundo plano: confere por até 10 s.
    gravou=""
    for _ in $(seq 1 10); do
      if app_sh "grep -q roadMode.*$esperado shared_prefs/central_v6.xml" >/dev/null; then gravou=1; break; fi
      sleep 1
    done
    [ -n "$gravou" ] || fail "\"$frase\" com a tela bloqueada não deixou o Modo estrada = $esperado"
    depois=$(adb logcat -d -s CentralV6 | grep -c "Modo estrada por voz: $palavra" || true)
    [ "${depois:-0}" -gt "${antes:-0}" ] || fail "o comando \"$frase\" não aparece no log do app"
    echo "ok: \"$frase\" → Modo estrada = $esperado"
  done
  # Playlist com a tela bloqueada: "play list" separado e "aí" no fim têm que perguntar qual tocar
  # (antes virava busca e abria o app de música direto). A resposta vem da 2ª linha do arquivo.
  echo "== \"tocar play list aí\" com a tela bloqueada: pergunta qual playlist e entende a resposta"
  a1=$(nlog "Comando: PlaySearch(query=null, playlist=true)"); a2=$(nlog "Resposta ouvida: estrada")
  app_sh "mkdir -p files && echo tocar play list ai > files/voice-test.txt && echo estrada >> files/voice-test.txt" \
    || fail "não consegui gravar as frases de teste"
  adb shell am start -a android.intent.action.VOICE_COMMAND -n "$PKG/.voice.VoiceCommandActivity" >/dev/null
  sleep 3
  wait_assistant_closed || fail "o assistente não terminou a escolha de playlist com a tela bloqueada"
  [ "$(nlog "Comando: PlaySearch(query=null, playlist=true)")" -gt "${a1:-0}" ] || fail "\"tocar play list aí\" não virou pedido de playlist sem nome"
  [ "$(nlog "Resposta ouvida: estrada")" -gt "${a2:-0}" ] || fail "o assistente não perguntou qual playlist (ou não ouviu a resposta)"
  echo "ok: perguntou qual playlist e ouviu \"estrada\""
  echo "== \"toca a playlist samba pra mim\": usa a playlist salva \"Samba de Raiz\" (com link)"
  a3=$(nlog "salva \"Samba de Raiz\"")
  app_sh "mkdir -p files && echo toca a playlist samba pra mim > files/voice-test.txt" || fail "não consegui gravar a frase de teste"
  adb shell am start -a android.intent.action.VOICE_COMMAND -n "$PKG/.voice.VoiceCommandActivity" >/dev/null
  sleep 3
  wait_assistant_closed || fail "o assistente não terminou \"toca a playlist samba\" com a tela bloqueada"
  [ "$(nlog "salva \"Samba de Raiz\"")" -gt "${a3:-0}" ] || fail "\"playlist samba\" não achou a playlist salva Samba de Raiz"
  adb logcat -d -s CentralV6 | grep -E "Playlist pelo link|Busca de música|Não consegui abrir" | tail -2 || true
  echo "ok: \"samba\" → playlist salva \"Samba de Raiz\""
  services=$(adb shell dumpsys activity services "$PKG")
  grep -q "isForeground=true" <<<"$services" || fail "o Modo viagem parou depois do pedido de playlist"
  alive || fail "o app fechou depois do pedido de playlist"
  app_sh "rm -f files/voice-test.txt" || true
  # Desbloqueia digitando o PIN (como a pessoa faria) e só então tira a senha: o resto do teste
  # (inclusive a confirmação da atualização) precisa da tela desbloqueada.
  unlock_pin
  adb shell locksettings clear --old 1234 >/dev/null || echo "aviso: não consegui tirar a senha do emulador"
  unlock_pin
else
  echo "== tela bloqueada: pulado (o adb do Android $SDK não põe senha)"
fi

# Teste dos botões do capacete: no emulador as teclas vêm do adb (input keyevent), o mesmo caminho
# que o Android usa para as teclas que o capacete manda pelo Bluetooth.
echo "== teste dos botões do capacete"
adb shell input keyevent KEYCODE_HOME
sleep 1
adb shell am start -n "$PKG/.buttons.ButtonTestActivity" >/dev/null
sleep 3
grep -q "ResumedActivity.*ButtonTestActivity" <<<"$(adb shell dumpsys activity activities)" || fail "a tela de teste dos botões não abriu"
# Volume no meio, para o Volume + ter para onde subir (comando muda de nome entre versões).
adb shell cmd media_session volume --stream 3 --set 4 >/dev/null 2>&1 || adb shell media volume --stream 3 --set 4 >/dev/null 2>&1 || true
# Cada tecla só vai depois que o app termina de falar o passo ("esperando o aperto"): o que chega
# durante a fala é descartado (aperto atrasado ou volume mudando com a troca de áudio).
w1=$(nlog "esperando o aperto (passo 1/27)"); w2=$(nlog "esperando o aperto (passo 2/27)")
w3=$(nlog "esperando o aperto (passo 3/27)"); w4=$(nlog "esperando o aperto (passo 4/27)"); b5=$(nlog "Teste dos botões: passo 5/27")
bs=$(nlog "Teste dos botões: resultado salvo")
tap_first 'text="Começar"'
espera_log "esperando o aperto (passo 1/27)" "$w1" || fail "o teste dos botões não começou"
adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE
espera_log "esperando o aperto (passo 2/27)" "$w2" || fail "o passo 1 (B, toque curto) não terminou"
adb shell input keyevent KEYCODE_MEDIA_NEXT
espera_log "esperando o aperto (passo 3/27)" "$w3" || fail "o passo 2 (B, toque duplo) não terminou"
adb shell am start -a android.intent.action.VOICE_COMMAND -n "$PKG/.voice.VoiceCommandActivity" >/dev/null
espera_log "esperando o aperto (passo 4/27)" "$w4" || fail "o passo 3 (B, segurar) não terminou"
adb shell input keyevent KEYCODE_VOLUME_UP
espera_log "Teste dos botões: passo 5/27" "$b5" || fail "o passo 4 (telefone, toque curto) não terminou"
shot 08-teste-botoes
tap_first 'text="Parar"'
espera_log "Teste dos botões: resultado salvo" "$bs" || fail "o teste dos botões não salvou o resultado"
logs=$(adb logcat -d -s CentralV6)
for esperado in "B, toque curto → Tocar/pausar" "B, toque duplo → Próxima música" \
  "B, segurar 2 s → Assistente de voz" "Telefone, toque curto → Volume +"; do
  grep -qF "$esperado" <<<"$logs" || { grep -F "Teste dos botões" <<<"$logs" | tail -12; fail "teste dos botões: faltou \"$esperado\""; }
  echo "ok: $esperado"
done
grep -qF "Teste dos botões: volume mudou (música:" <<<"$logs" || fail "o Diagnóstico não mostrou de quanto para quanto o volume mudou"
echo "ok: o Diagnóstico mostra a mudança de volume"
app_sh "grep -q ASSISTANT shared_prefs/button_map.xml" >/dev/null || fail "a tabela dos botões não ficou guardada no app"
shot 09-teste-botoes-resultado
alive || fail "o app fechou no teste dos botões"
adb shell input keyevent KEYCODE_BACK

# Funções dos botões no Modo viagem, com a tela desligada: tocar/pausar foi configurado para dizer a
# bateria e próxima para abrir o assistente. O assistente roda sem tela (no serviço) e ouve
# "desligar modo estrada" (no emulador, de files/voice-test.txt).
if [ "$SDK" -ge 28 ]; then
  echo "== funções dos botões com a tela desligada"
  adb shell cmd notification allow_listener "$PKG/$PKG.media.MediaAccessService" >/dev/null 2>&1 \
    || adb shell settings put secure enabled_notification_listeners "$PKG/$PKG.media.MediaAccessService"
  adb shell am force-stop "$PKG"
  cat > "$OUT/prefs-botoes.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="playlists">[&quot;Rock Nacional&quot;,&quot;Estrada&quot;,&quot;Samba de Raiz&quot;]</string>
    <boolean name="roadMode" value="true" />
    <boolean name="buttonMode" value="true" />
    <string name="buttonActions">TOGGLE=BATTERY;NEXT=ASSISTANT</string>
</map>
XML
  adb push "$OUT/prefs-botoes.xml" /data/local/tmp/central-prefs.xml >/dev/null
  adb shell "chmod 644 /data/local/tmp/central-prefs.xml"
  app_sh "cat /data/local/tmp/central-prefs.xml > shared_prefs/central_v6.xml" || fail "não consegui gravar as funções dos botões"
  # O Android religa o app sozinho depois do force-stop (para o acesso a notificações), e esse app já
  # leu as preferências antigas: fecha de novo para a próxima abertura ler a chave ligada.
  adb shell am force-stop "$PKG"
  app_sh "grep -q buttonMode shared_prefs/central_v6.xml" >/dev/null || fail "a chave das funções dos botões não ficou gravada"
  k0=$(nlog "Botões do capacete: ligados"); km=$(nlog "microfone liberado para a tela desligada")
  liga_modo_viagem
  grep -q "isForeground=true" <<<"$services" || fail "o Modo viagem não ligou para o teste das funções dos botões"
  espera_log "Botões do capacete: ligados" "$k0" || { adb logcat -d -s CentralV6 | tail -8; fail "as funções dos botões não ligaram junto com o Modo viagem"; }
  if [ "$SDK" -ge 30 ]; then
    [ "$(nlog "microfone liberado para a tela desligada")" -gt "$km" ] || { adb logcat -d -s CentralV6 | grep -i microfone | tail -3; fail "o Modo viagem não pegou o tipo microfone"; }
    echo "ok: Modo viagem com o microfone liberado para a tela desligada"
  fi
  adb shell input keyevent KEYCODE_HOME
  adb shell input keyevent 223  # apaga a tela
  sleep 4
  # A tecla vai pelo serviço de mídia do Android, o mesmo caminho das teclas do capacete pelo Bluetooth
  # (com a tela desligada, o Android 16 descarta a tecla injetada como se fosse do teclado).
  # No Android 12 (API 31/32) a tecla mandada pelo shell com a tela desligada dá erro dentro do sistema
  # antes de chegar a qualquer app (o comando imprime a ajuda e o erro). Lá o teste manda a tecla com a
  # tela ligada e o app em segundo plano; as teclas do Bluetooth vêm por outro caminho do sistema.
  tecla_tela_ligada=""
  tecla_midia() {
    if [ -z "$tecla_tela_ligada" ]; then
      out=$(adb shell cmd media_session dispatch "$1" 2>&1 | tr -d '\r' || true)
      grep -qiE "usage:|error|exception" <<<"$out" || return 0
      echo "aviso: a tecla pelo serviço de mídia falhou neste Android: $(grep -iE 'error|exception' <<<"$out" | tail -1)"
      echo "aviso: neste Android a tecla vai com a tela ligada e o app em segundo plano"
      tecla_tela_ligada=1
      adb shell input keyevent 224  # acende a tela
      sleep 1
      adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
      adb shell input keyevent KEYCODE_HOME
      sleep 2
    fi
    adb shell input keyevent "$2"
  }
  # Diagnóstico se a tecla não chegar: quem recebe as teclas e onde o app está parado.
  diag_botoes() {
    adb shell cmd media_session dispatch play-pause 2>&1 | head -3 || true
    adb shell dumpsys media_session 2>/dev/null | grep -iE "media button|centralv6|active=" | head -12 || true
    pid=$(adb shell pidof "$PKG" | tr -d '\r')
    if [ -n "$pid" ]; then
      adb shell kill -3 "$pid" >/dev/null 2>&1 || true
      sleep 3
      t=$(adb shell "ls -t /data/anr 2>/dev/null | head -1" | tr -d '\r')
      [ -n "$t" ] && adb shell "cat /data/anr/$t" 2>/dev/null | grep -A25 '"main"' | head -30 || true
    fi
    adb logcat -d -s CentralV6 | tail -8
  }
  k1=$(nlog "Botão do capacete: Tocar/pausar → Dizer a bateria do celular"); k2=$(nlog "Comando: Battery")
  tecla_midia play-pause KEYCODE_MEDIA_PLAY_PAUSE
  espera_log "Botão do capacete: Tocar/pausar → Dizer a bateria do celular" "$k1" || { diag_botoes; fail "tocar/pausar com a tela desligada não chegou às funções dos botões"; }
  espera_log "Comando: Battery" "$k2" || fail "tocar/pausar não disse a bateria"
  cond="tela desligada"; [ -n "$tecla_tela_ligada" ] && cond="tela ligada, app em segundo plano"
  echo "ok: $cond, tocar/pausar → bateria"
  sleep 4
  app_sh "mkdir -p files && echo desligar modo estrada > files/voice-test.txt" || fail "não consegui gravar a frase de teste"
  # Com a tela desligada o app acrescenta ", tela desligada" (no Android 12 o teste usa a tela ligada).
  acionado="Assistente acionado (botão do capacete no Modo viagem"
  [ -z "$tecla_tela_ligada" ] && acionado="Assistente acionado (botão do capacete no Modo viagem, tela desligada)"
  k3=$(nlog "$acionado"); k4=$(nlog "Modo estrada por voz: desligado")
  tecla_midia next KEYCODE_MEDIA_NEXT
  espera_log "$acionado" "$k3" \
    || { adb logcat -d -s CentralV6 | tail -8; fail "próxima com a tela desligada não abriu o assistente"; }
  espera_log "Modo estrada por voz: desligado" "$k4" || { adb logcat -d -s CentralV6 | tail -8; fail "o assistente sem tela não executou o pedido"; }
  grep -q "ResumedActivity.*VoiceCommandActivity" <<<"$(adb shell dumpsys activity activities)" && fail "o assistente abriu tela (devia rodar sem tela)"
  gravou=""
  for _ in $(seq 1 10); do
    if app_sh "grep -q roadMode.*false shared_prefs/central_v6.xml" >/dev/null; then gravou=1; break; fi
    sleep 1
  done
  [ -n "$gravou" ] || fail "o pedido pelo botão com a tela desligada não desligou o Modo estrada"
  echo "ok: $cond, próxima → assistente sem tela → \"desligar modo estrada\""
  if [ -z "$tecla_tela_ligada" ]; then
    power=$(adb shell dumpsys power)
    grep -q "mWakefulness=Awake" <<<"$power" && echo "aviso: a tela acendeu durante o teste"
  fi
  services=$(adb shell dumpsys activity services "$PKG")
  grep -q "isForeground=true" <<<"$services" || fail "o Modo viagem parou no teste das funções dos botões"
  alive || fail "o app fechou no teste das funções dos botões"
  adb shell input keyevent 224
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  sleep 2
  adb shell am start -n "$PKG/.buttons.ButtonConfigActivity" >/dev/null
  sleep 3
  shot 10-funcoes-dos-botoes
  grep -q "ResumedActivity.*ButtonConfigActivity" <<<"$(adb shell dumpsys activity activities)" || fail "a tela das funções dos botões não abriu"
  # Com o teste feito, a lista é por botão: "B · toque curto", com o sinal que chega.
  achou=""
  for _ in 1 2 3 4; do
    adb shell input swipe 500 1800 500 700 400
    sleep 1
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || true
    if grep -q 'text="B · toque curto"' "$OUT/ui.xml" && grep -q 'text="Chega: Tocar/pausar"' "$OUT/ui.xml"; then achou=1; break; fi
  done
  [ -n "$achou" ] || fail "a tela das funções não mostrou a lista por botão (B · toque curto)"
  echo "ok: funções escolhidas por botão (B · toque curto → chega Tocar/pausar)"
  shot 10a-funcoes-por-botao
  alive || fail "o app fechou na tela das funções dos botões"
  adb shell input keyevent KEYCODE_BACK
else
  echo "== funções dos botões com a tela desligada: pulado no Android $SDK"
fi

# versionCode instalado (dumpsys gravado no aparelho e puxado: no Android 6 a saída longa chega cortada).
installed_code() {
  # Vazio se não der para ler (o chamador trata); nunca derruba o script pelo set -e.
  : > "$OUT/pkg.txt"
  adb shell "dumpsys package $PKG > /data/local/tmp/pkg.txt" >/dev/null 2>&1 || true
  adb pull /data/local/tmp/pkg.txt "$OUT/pkg.txt" >/dev/null 2>&1 || true
  { grep -o 'versionCode=[0-9]*' "$OUT/pkg.txt" || true; } | head -1 | cut -d= -f2
}

echo "== a consulta de atualização rodou ao abrir o app (GitHub de verdade)?"
grep -E "Atualização: (nenhuma versão nova|falha ao consultar|versão)" <(adb logcat -d -s CentralV6) | tail -2 \
  || fail "o app não consultou a atualização ao abrir"

if [ -n "$NEXT" ]; then
  echo "== atualização automática: o app baixa e instala uma versão mais nova servida pelo computador"
  before=$(installed_code)
  [ -n "$before" ] || fail "não consegui ler a versão instalada"
  next=$((before + 1))
  srv="$OUT/servidor"
  mkdir -p "$srv/central-v6-$next"
  cp "$NEXT" "$srv/central-v6-$next/central-v6.apk"
  # O emulador enxerga o computador em 10.0.2.2. Formato igual ao da API do GitHub.
  cat > "$srv/releases.json" <<JSON
[{"tag_name": "central-v6-$next", "draft": false, "prerelease": false,
  "assets": [{"name": "central-v6.apk", "browser_download_url": "http://10.0.2.2:8765/central-v6-$next/central-v6.apk"}]}]
JSON
  python3 -m http.server 8765 --bind 127.0.0.1 --directory "$srv" > "$OUT/servidor.log" 2>&1 &
  SRV=$!
  trap 'kill "$SRV" 2>/dev/null || true' EXIT
  sleep 2
  # App fechado (desliga o Modo viagem), aponta para o servidor de teste e zera a última consulta.
  adb shell am force-stop "$PKG"
  app_sh "mkdir -p files && echo http://10.0.2.2:8765 > files/update-source.txt && rm -f shared_prefs/central_v6_update.xml" \
    || fail "não consegui apontar o app para o servidor de teste"
  # Com o acesso a notificações liberado, o Android religa o app logo depois do force-stop, e esse app já
  # tem a última consulta na memória: fecha de novo para ele abrir lendo o servidor de teste.
  adb shell am force-stop "$PKG"
  if [ "$SDK" -ge 26 ]; then
    adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow
  else
    adb shell settings put secure install_non_market_apps 1
  fi
  adb logcat -c
  adb shell am start -W -n "$PKG/.ui.MainActivity" >/dev/null
  baixou=""
  for _ in $(seq 1 60); do
    logs=$(adb logcat -d -s CentralV6)
    if grep -q "versão $next baixada" <<<"$logs"; then baixou=1; break; fi
    if grep -q "Atualização: versão $next recusada\|falha ao consultar" <<<"$logs"; then break; fi
    sleep 1
  done
  grep "Atualização" <<<"$logs" | tail -4 || true
  [ -n "$baixou" ] || fail "o app não baixou a versão $next"
  shot 08-atualizacao-baixada

  # Toque na notificação = abre o app com a ação de instalar.
  adb shell am start -n "$PKG/.ui.MainActivity" -a app.centralv6.INSTALL_UPDATE >/dev/null
  now=""
  for _ in $(seq 1 30); do
    sleep 2
    now=$(installed_code)
    [ "$now" = "$next" ] && break
    # Confirmação do Android ("Install", "Update", "Install anyway", "Instalar", "Atualizar"…): toca se aparecer.
    : > "$OUT/ui.xml"
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || true
    # Tela bloqueada por cima do instalador: desbloqueia e tenta de novo.
    if grep -q 'com.android.systemui:id/\(pinEntry\|digit_text\|key_enter\)' "$OUT/ui.xml"; then
      echo "tela bloqueada por cima do instalador: desbloqueando"
      unlock_pin
      continue
    fi
    # Janela de erro de outro app por cima (ex.: "Pico TTS has stopped", a voz do emulador Android 6
    # trava quando o app que a usa é fechado à força): fecha no OK e segue.
    if grep -qi 'has stopped\|isn.t responding\|parou\|não está respondendo' "$OUT/ui.xml"; then
      b=$(grep -o '<node[^>]*resource-id="android:id/button1"[^>]*>' "$OUT/ui.xml" | head -1 \
        | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ') || true
      if [ -n "$b" ]; then
        echo "fechando janela de erro do sistema: $(grep -oi 'text="[^"]*\(stopped\|responding\|parou\)[^"]*"' "$OUT/ui.xml" | head -1)"
        # shellcheck disable=SC2086
        set -- $b
        adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
        continue
      fi
    fi
    b=$(grep -io '<node[^>]*text="\(install\|update\|next\|instalar\|atualizar\|próxima\|avançar\)[^"]\{0,20\}"[^>]*>' "$OUT/ui.xml" | head -1 \
      | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ') || true
    if [ -n "$b" ]; then
      shot 09-confirmacao-do-android
      # shellcheck disable=SC2086
      set -- $b
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
    fi
  done
  [ "$now" = "$next" ] || { adb logcat -d -s CentralV6 | grep "Atualização" | tail -5; fail "a atualização não instalou (versão $now, esperada $next)"; }
  echo "atualização instalada: versão $before -> $now"
  kill "$SRV" 2>/dev/null || true
fi

echo "== erros fatais no log?"
adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|ANR in $PKG" -A 12 "$OUT/logcat.txt" | grep -q "$PKG"; then
  grep -E "FATAL EXCEPTION" -A 20 "$OUT/logcat.txt" | head -40
  fail "travamento no log"
fi
grep "CentralV6" "$OUT/logcat.txt" > "$OUT/eventos-do-app.txt" || true
echo "OK: telas abriram, assistente e Modo viagem rodaram sem travar (também com a tela bloqueada, no Android 9+)"
