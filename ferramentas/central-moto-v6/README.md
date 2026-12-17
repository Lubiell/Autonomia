# Central V6 — central de controle para o intercomunicador V6 Plus Riders

App Android (Kotlin) que transforma o celular numa central para o intercomunicador de capacete V6 Plus Riders. Faz chamadas pelo nome, anuncia quem liga, controla música e tem um assistente de voz em português que você aciona **segurando o botão verde do capacete**.

> **Versão 0.1 (Etapas 4 e 5 da proposta).** Compila, os testes automáticos passam e o app abre no emulador. **Ainda não foi testada num V6 Plus real.** Faça o roteiro de [docs/TESTE-NO-CAPACETE.md](docs/TESTE-NO-CAPACETE.md) com a moto parada antes de usar na estrada.

- Análise técnica completa (o que o V6 permite, limites, permissões, arquitetura, plano): [docs/ANALISE.md](docs/ANALISE.md)

## O que funciona nesta versão

- **Painel** escuro com botões grandes: status do capacete (chamadas/música/microfone), Bluetooth, bateria, música atual com ⏮ ⏯ ⏭ e volume, favoritos, rediscar.
- **Assistente de voz** (botão do capacete ou da tela): "próxima música", "voltar música", "pausar", "tocar", "aumentar/diminuir volume", "que música é essa", "tocar minha playlist" (lê as playlists salvas no app, até 6, e pergunta qual; responda o nome, "a segunda" ou toque no botão), "tocar a playlist rock" (se "rock" for parte de uma playlist salva, toca a salva), "ligar para João", "ligar para minha esposa" (apelido de favorito), "rediscar", "atender", "recusar", "cancelar ligação", "quem está ligando", "quanto está a bateria", "ligar modo estrada" / "desligar modo estrada", "cancelar". Enquanto o assistente fala e ouve, a música pausa e volta sozinha no fim, para o microfone não ouvir a música junto com o pedido.
- **Teste dos botões** (no Diagnóstico): pede cada botão do V6 Plus Riders, na ordem do painel (B, telefone, C, volume −, botão do meio, volume +, E, moto e D; toque curto, dois toques e segurar 2 s), fala e mostra o que chegou ao celular (tocar/pausar, próxima, volume, assistente…) e guarda a tabela. Durante o teste a Central V6 fica no lugar do player para receber as teclas; a música volta no fim. Botões que só mexem no próprio capacete (intercom, rádio) aparecem como "Nada chega ao celular".
- **Funções dos botões** (no Diagnóstico): com o teste dos botões feito, escolha a função de cada botão e gesto (ex.: "B · toque duplo"). O celular só recebe o sinal, não qual botão foi: botões que mandam o mesmo sinal dividem a função (a tela avisa), e os que não chegam ao celular ou só mudam o volume aparecem sem escolha. Um aperto que manda o sinal duas vezes (ex.: segurar o B manda dois "pausar") roda a função uma vez só. Sem o teste, a escolha é por sinal: o que cada sinal do capacete faz — tocar/pausar, dois toques em tocar/pausar, próxima, anterior, avançar, voltar, parar e o "segurar telefone" — entre abrir o assistente, tocar playlist (pergunta qual), dizer a música, dizer a bateria, ligar/desligar o modo estrada, música e volume, ou nada. Com a chave ligada e o **Modo viagem** ativo, a Central V6 recebe os botões de música **com a tela desligada** (mantém uma sessão de mídia e um som mudo) e o assistente aberto pelo botão roda sem tela, no próprio Modo viagem (tipo "microfone" do Android 11+; ligue o Modo viagem com o app aberto). Precisa do acesso a notificações para repassar a música ao Spotify. Sem tela o app de música não abre: deixe o Spotify aberto (tocando ou pausado). Experimental: o comportamento com o Spotify e o capacete de verdade ainda não foi conferido.
- **Segurança:** frase não entendida não executa nada. Com dois contatos parecidos, o app pergunta. Ligação só depois de você dizer "sim" (dá para desligar a confirmação).
- **Modo viagem** (funciona com a tela desligada): anuncia quem liga, avisa chamada perdida, retoma a música após a ligação, avisa bateria fraca (20/10/5%) e queda do capacete, e informa a duração da viagem ao desligar.
- **Diagnóstico:** mostra na tela tudo o que o capacete manda para o celular.

Ainda **não** tem: navegação GPS, WhatsApp, previsão do tempo, modo silêncio e comandos personalizados (Etapa 6).

## Instalar no celular (sem programar)

1. Baixe o APK: no GitHub, abra **Actions → central-moto-v6**, entre na execução mais recente com ✔ e baixe o artefato **central-v6-apk** (vem em .zip; o arquivo dentro é `app-release.apk`).
2. No celular, abra o `app-release.apk` e permita "instalar apps desconhecidos" para o navegador ou o gerenciador de arquivos.
3. Abra a **Central V6** → **Conceder permissões** → **Liberar acesso a notificações** (ative "Central V6").
   - Samsung / Android 13+: se aparecer **Configuração restrita**, vá em Configurações → Aplicativos → Central V6 → ⋮ (canto superior direito) → **Permitir configurações restritas**, e ative de novo.
   - Samsung: em Configurações → Aplicativos → Central V6 → Bateria, escolha **Sem restrições**, para o Modo viagem não ser fechado com a tela desligada.
4. Segure o botão verde do capacete. Se o Android perguntar o app, escolha **Central V6 → Sempre**. Faça isso com o celular desbloqueado: com a tela bloqueada o Android não mostra essa pergunta. Depois disso o botão funciona também com a tela bloqueada.

Requisitos: Android 6.0 ou mais novo (testado no CI em emuladores Android 6, 12 e 16; o celular de referência é um Galaxy A21s com Android 12). O reconhecimento de voz usa o serviço do Google. Para funcionar sem internet, baixe "Português (Brasil)" em Configurações → Google → Voz → Reconhecimento offline (o caminho varia por marca).

## Compilar (para desenvolvedor)

Requisitos: JDK 17 ou mais novo e Android SDK (platform 36). Crie `local.properties` com `sdk.dir=/caminho/do/android-sdk`, ou defina `ANDROID_HOME`.

```bash
./gradlew testReleaseUnitTest # testes do interpretador de comandos, contatos, bateria, atualização
./gradlew lintRelease         # verificação do Android
./gradlew assembleRelease     # gera app/build/outputs/apk/release/app-release.apk (o que vai para o celular)
scripts/smoke-test.sh         # com um emulador ligado no adb: instala e testa as telas
```

O CI (`.github/workflows/central-moto-v6.yml`) roda tudo isso e um teste nos emuladores Android 6, 12 e 16 a cada mudança, e publica o APK e as capturas de tela como artefatos.

O APK que vai para o celular é o de versão final (`release`): sem depuração, para que um computador ligado por cabo USB não leia os dados do app (favoritos, playlists). O teste de fumaça usa o acesso de administrador do emulador (`adb root`) para gravar dados de teste; num celular de verdade ele não consegue isso, e o app só escreve no log do sistema (`adb logcat`) quando roda em emulador.

**Assinatura fixa (opcional):** sem ela, cada máquina assina o APK com uma chave diferente e o Android recusa instalar por cima ("app não instalado"; é preciso desinstalar antes, o que apaga favoritos e ajustes). Com os segredos `CENTRAL_V6_KEYSTORE_B64` (o arquivo `.jks` em base64), `CENTRAL_V6_KEYSTORE_PASSWORD` e `CENTRAL_V6_KEY_ALIAS` no repositório, todo APK do CI sai com a mesma assinatura. Localmente, as mesmas variáveis sem o `_B64` (`CENTRAL_V6_KEYSTORE` = caminho do `.jks`). O arquivo da chave nunca vai para o repositório.

**Atualização automática:** a cada mudança que entra no `main`, o CI publica uma *release* `central-v6-<versão>` com o arquivo `central-v6.apk`, desde que o APK esteja assinado com a chave fixa (sem os segredos, o passo avisa e não publica). O número da versão é a contagem de commits (`git rev-list --count HEAD`). O app consulta as releases do GitHub ao abrir e, em segundo plano, a cada 12 h só no Wi-Fi (nunca com o Modo viagem ligado), baixa a versão nova, confere nome do pacote, número da versão e assinatura, e avisa: **Instalar atualização** na tela ou na notificação. O Android pede um toque para confirmar a instalação de app fora da Play Store; a primeira vez também pede para liberar "instalar apps desconhecidos" para a Central V6. Dá para desligar em **Atualização → Atualizar automaticamente**.

## Estrutura

```
app/src/main/java/app/centralv6/
  bluetooth/HeadsetMonitor.kt     perfis HFP/A2DP, microfone do capacete
  calls/                          atender/encerrar/ligar, agenda, anúncio de chamadas
  media/                          música atual e controles (qualquer player compatível)
  voice/                          tela do assistente, interpretador pt-BR, executor
  speech/Speaker.kt               voz (TTS) abaixando a música
  service/RideService.kt          Modo viagem
  ui/                             painel (Jetpack Compose)
app/src/test/                     testes unitários
docs/                             análise técnica e roteiro de teste no capacete
```

## Privacidade

Favoritos e preferências ficam só no celular. O app não envia nada para servidor próprio. O app só se conecta sozinho ao GitHub, para ver se há versão nova (sem enviar dados seus); dá para desligar em **Atualização**. Quando você cola o link de uma playlist do Spotify, o app consulta `open.spotify.com` uma vez para saber o nome dela; vai só o link da playlist, sem os códigos de rastreio do fim (`si`, `utm`, `sci`). O reconhecimento de voz é feito pelo serviço de voz do Android (normalmente o Google), como em qualquer assistente.
