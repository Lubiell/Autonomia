# Análise técnica: Central V6 para o intercomunicador V6 Plus Riders

Data: 11/12/2026. Legenda: **[Confirmado]** = está em manual ou na documentação oficial do Android; **[Provável]** = padrão da categoria, falta conferir no seu aparelho; **[A testar]** = só o teste no capacete responde.

## Resumo em 5 linhas

1. O V6 Plus Riders funciona, para o celular, como um **fone Bluetooth comum**. Não existe protocolo próprio, aplicativo oficial nem forma de reprogramar os botões.
2. O que o app recebe do capacete são os comandos-padrão: atender/desligar (HFP), play/pausa/faixa (AVRCP) e, se o firmware mandar, **"ativar assistente de voz"** (HFP, comando `AT+BVRA`).
3. Esse último é a ponte principal: segurar o botão verde faz o Android abrir o app de voz escolhido. A Central V6 se registra como esse app, e o botão do capacete passa a abrir o **nosso** assistente em português.
4. Tudo o mais (ligar pelo nome, anunciar quem liga, ler a música, retomar a música, avisos) é feito **pelo Android**, não pelo capacete.
5. Limites que nenhum software contorna: botões fixos, microfone do capacete em qualidade de telefone, música pausa enquanto o microfone está aberto e não dá para "forçar" a reconexão do capacete.

## 1. O equipamento

**O que a foto mostra.** Botões B (alto, esquerda), C (baixo, esquerda), D (baixo, direita), E (alto, direita), telefone verde, − e + no centro com o LED entre eles, e o botão com o desenho de moto (Moto/A). Marca serigrafada: "V6 Plus Riders".

**Identificação.** Não há manual público da marca "Riders". O layout é o da família **V6 genérica** (linhagem Vnetphone/EJEAS V6-1200 e clones), vendida com várias marcas no Brasil. **Não é o EJEAS V6 Plus**, que tem botões A, B e FM. Os manuais da família V6 não concordam entre si nos detalhes, então **o mapa abaixo é um ponto de partida, não um fato**. O app traz uma tela de **Diagnóstico** justamente para confirmar no seu aparelho (veja `TESTE-NO-CAPACETE.md`).

**Perfis Bluetooth.** Fones de capacete desta categoria implementam [Provável]:

| Perfil | Para quê | O app usa? |
|---|---|---|
| HFP (Hands-Free) | chamadas, microfone, atender/desligar, rediscagem, ativar assistente | sim |
| A2DP | música em estéreo | só para mostrar o status |
| AVRCP | play/pausa/próxima/anterior | indiretamente: o Android repassa ao player |
| HID | teclado/controle | **não esperado** neste aparelho [A testar]; a família V6 não anuncia |
| BLE / app próprio | configuração por aplicativo | **não existe** para esta linha |

Versão do Bluetooth e chip não aparecem em nenhum manual encontrado.

## 2. Funções que já existem nos botões físicos

Segundo manuais da família V6 [Provável, varia por firmware]:

| Botão | Toque curto | Segurar | Observação |
|---|---|---|---|
| Telefone (verde) | atende / desliga / play-pausa | ~2 s: recusa chamada; em espera: rediscar **ou** assistente de voz | é este que abre a Central V6 |
| Vol + / Vol − | volume | ~2 s: próxima/anterior faixa (o sentido muda entre manuais) | |
| Moto (A) | conectar intercom A | ligar/desligar; ~5–10 s: parear com o celular (LED vermelho/azul) | |
| B, C, D, E | conectar o intercom com o piloto daquele canal | desconectar o canal | intercom é capacete↔capacete; o celular não participa |
| Telefone + B | — | apaga pareamentos | |

## 3. O que o Android acrescenta (e como)

| Função pedida | Como | Situação na v0.1 |
|---|---|---|
| Atender, recusar, encerrar | o próprio capacete (HFP) + `TelecomManager` por voz | **feito** (voz: "atender", "recusar", "cancelar ligação") |
| Ligar pelo nome / favoritos / apelido ("minha esposa") | agenda + favoritos com apelido + confirmação "sim/não" | **feito** |
| Rediscar | `CallLog.getLastOutgoingCall` | **feito** (voz e tela) |
| Anunciar quem liga / "quem está ligando?" | estado do telefone + agenda + TTS | **feito** (Modo viagem) |
| Chamada perdida | idem | **feito** |
| Música: play, pausa, faixa, volume | `MediaController` / teclas de mídia / `AudioManager` | **feito** |
| Qual música toca, falar nome e artista | `MediaSessionManager` (exige "acesso a notificações") | **feito** |
| Tocar playlist por voz | `MEDIA_PLAY_FROM_SEARCH` no app padrão (Spotify / YT Music) | **feito**; o resultado depende do app [A testar] |
| Retomar música após ligação | lembra se tocava e manda play se o capacete não retomou | **feito** |
| Assistente de voz pt-BR com resposta no capacete | `VOICE_COMMAND` + `startVoiceRecognition` (microfone do capacete) + `SpeechRecognizer` + TTS | **feito (núcleo)** |
| Bateria do celular por voz e aviso de bateria fraca | `BatteryManager` | **feito** |
| Aviso de desconexão do intercomunicador | perfis HFP/A2DP | **feito** (Modo viagem) |
| Duração da viagem | Modo viagem | **feito** (anuncia ao desligar) |
| GPS: abrir rota por voz | intents do Google Maps / Waze | Etapa 6 |
| GPS: próxima conversão, distância, chegada, repetir | Maps e Waze **não têm API pública**; único caminho é ler a notificação de navegação deles | Etapa 6, com ressalva [A testar] |
| Reduzir música nas instruções do GPS | o Android já faz (foco de áudio) | já funciona sem o app |
| Ler WhatsApp / responder por ditado | ler a notificação; responder pela ação "Responder" da notificação | Etapa 6 (dado pessoal: pede seu ok) |
| Modo silêncio | `NotificationManager` (Não Perturbe) | Etapa 6 |
| Previsão do tempo | API gratuita sem chave (ex.: Open-Meteo) + localização | Etapa 6 (dependência nova: pede seu ok) |
| Histórico de destinos | guardar só no aparelho | Etapa 6 (dado de localização: pede seu ok) |
| Comandos personalizados | frase → ação | Etapa 6 |
| Reconexão automática | **o capacete reconecta sozinho**; o Android não deixa um app comum forçar | limitação |

## 4. Permissões especiais

| Permissão | Para quê | Tipo |
|---|---|---|
| Dispositivos próximos (`BLUETOOTH_CONNECT`) | ver o capacete e abrir o microfone dele | runtime |
| Microfone | comandos de voz | runtime |
| Telefone (`READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`, `CALL_PHONE`) | saber que toca, atender/encerrar, ligar | runtime |
| Registro de chamadas | número de quem liga, rediscar | runtime (a Play Store restringe; no APK direto não) |
| Contatos | ligar pelo nome, falar o nome de quem liga | runtime |
| Notificações | aviso fixo do Modo viagem | runtime (Android 13+) |
| **Acesso a notificações** | ler a música atual (e, no futuro, GPS e WhatsApp) | tela especial nas Configurações |
| App de comando de voz | o botão do capacete abrir a Central V6 | escolha no diálogo do Android ou em "Apps padrão" |
| Otimização de bateria | Samsung/Xiaomi podem matar o Modo viagem | ajuste manual se acontecer |

## 5. Limitações que software não resolve

1. **Botões fixos.** O firmware decide o que cada botão manda. O app só reage ao que chega.
2. **Microfone = modo telefone.** Ao abrir o microfone (SCO), a música **pausa** e o áudio vira qualidade de ligação. Por isso o assistente só escuta quando você aperta o botão.
3. **"Oi assistente" sem apertar botão** exigiria o microfone aberto o tempo todo: sem música e com bateria do capacete e do celular indo embora. Não recomendo. Alternativa futura: detector de palavra local usando o microfone **do celular** (não ouve bem no vento).
4. **Bateria do capacete**: alguns fones informam ao Android, mas não há API pública confiável para um app ler.
5. **Reconexão forçada**: só o capacete ou o próprio Android conseguem.
6. **Intercom entre pilotos** (B–E) é rádio capacete↔capacete; o celular não vê nem controla.
7. **Google Maps/Waze** não oferecem API de rota em tempo real para outros apps.
8. **APIs de chamada obsoletas.** `acceptRingingCall`/`endCall` ainda funcionam, mas o Google as marcou como obsoletas. Se um Android futuro as retirar, a saída é a Central virar o app de telefone padrão (bem mais complexo).
9. **Reconhecimento de voz** usa o serviço do Android (normalmente o Google). Offline só funciona se o pacote pt-BR estiver baixado.

## 5b. O seu celular: Samsung Galaxy A21s, Android 12, One UI 4.1 (Etapa 2)

| Ponto | Efeito | O que fazer |
|---|---|---|
| Android 12 | permissão "Dispositivos próximos" (Bluetooth) pedida na tela; o A21s não recebe mais versões novas do Android | já atendido; o app instala do Android 6.0 em diante e o CI testa em emuladores Android 6, 12 e 16 |
| Primeira tentativa de instalação | o APK com mínimo Android 14 deu "Ocorreu um problema ao analisar o pacote" | resolvido: mínimo de volta para Android 6.0 |
| "Configuração restrita" | só existe do Android 13 em diante: **não afeta o A21s** | o app só mostra a instrução no 13+ |
| Aparelho de entrada (Exynos 850, 3–4 GB de RAM) | a One UI fecha apps em segundo plano com mais força | Bateria → **Sem restrições** é obrigatório para o Modo viagem |
| One UI: suspensão de apps | a Samsung fecha apps em segundo plano e pode derrubar o Modo viagem | Informações do app → Bateria → **Sem restrições**; o app mostra o status e um atalho |
| Assistente padrão (Bixby ou Google) | pode "pegar" o botão do capacete antes da Central V6 [A testar] | Configurações → Aplicativos → Escolher aplicativos padrão → Aplicativo de assistente digital → **Nenhum** |
| Voz (TTS) | a Samsung usa o próprio motor de voz; o português costuma vir instalado | se a voz sair em inglês: Configurações → Gerenciamento geral → Saída de texto para voz |
| Reconhecimento de voz | usa o serviço do Google ("Serviços de fala do Google") | para funcionar sem internet, baixe o português offline nesse serviço |

## 6. Arquitetura

**Kotlin nativo.** Tudo o que o projeto precisa é API nativa do Android: perfis Bluetooth, Telecom, sessões de mídia, acesso a notificações, reconhecimento de voz, TTS e serviço em primeiro plano. Em Flutter ou React Native cada uma dessas peças exigiria um plugin nativo escrito em Kotlin de qualquer jeito. E o iPhone não permite boa parte disso. A interface é Jetpack Compose, e o projeto não usa nenhuma biblioteca além das oficiais do Android.

```
 V6 Plus ──HFP/A2DP/AVRCP──► Android ──► Central V6
                                          ├─ bluetooth/HeadsetMonitor   status, microfone do capacete (SCO)
                                          ├─ media/MediaHub             música atual e controles
                                          ├─ calls/CallManager          atender, encerrar, ligar, agenda
                                          ├─ calls/CallWatcher          anúncio de chamada, perdida, retomar música
                                          ├─ voice/VoiceCommandActivity ouvir → entender → agir → responder
                                          │    ├─ CommandParser          frase pt-BR → comando (testado)
                                          │    └─ CommandExecutor        comando → ação
                                          ├─ speech/Speaker             voz (TTS) abaixando a música
                                          ├─ service/RideService        Modo viagem (tela desligada)
                                          └─ ui/Dashboard               painel escuro, botões grandes, diagnóstico
```

**Segurança no código:** frase não reconhecida não executa nada. Dois contatos parecidos fazem o app perguntar em vez de escolher. Ligação só com "sim" (configurável). O app nunca liga sem uma ação sua. Nada é enviado para servidor próprio; preferências e favoritos ficam só no celular.

## 7. Planejamento

| Etapa | Conteúdo | Situação |
|---|---|---|
| 1 | Análise do V6 Plus | feita (este documento); falta confirmar o mapa no capacete |
| 2 | Análise do smartphone | feita: Galaxy A21s, Android 12 (seção 5b) |
| 3 | Arquitetura | feita (seção 6) |
| 4 | Bluetooth, música, chamadas | **v0.1 feita**: compila, testes passam; falta teste no capacete |
| 5 | Assistente de voz | núcleo feito; refinar depois do teste real |
| 6 | GPS, WhatsApp, silêncio, clima, histórico, comandos próprios | próxima, depois da validação |
| 7 | Testes | unitários + emulador no CI; teste no capacete com você |
| 8 | Entrega | APK de depuração já sai do CI; versão assinada quando estabilizar |

## Fontes

- Manual EJEAS V6 Plus (layout diferente: A, B, FM): https://www.manualslib.com/manual/2571021/Ejeas-V6-Plus.html
- Família V6-1200 (Vnetphone/EJEAS), botões telefone e A–E: https://coeleveld.com/ejeas-vnetphone-v6-1200-bluetooth-intercom/
- Vnetphone Riders V6: https://www.manualslib.com/manual/1577012/Vnetphone-Riders-V6.html
- EJEAS V6 Pro (A–E e telefone): https://manuals.plus/ejeas/v6-pro-bluetooth-intercom-headset-manual
- Android `BluetoothHeadset.startVoiceRecognition`: https://developer.android.com/reference/android/bluetooth/BluetoothHeadset
- Bluetooth do Android: quando o pedido de voz vem do fone, o sistema abre `ACTION_VOICE_COMMAND` e espera o app abrir o microfone em até 5 s (`START_VR_TIMEOUT_MS = 5000`): https://gitlab.e.foundation/e/os/android_packages_modules_bluetooth/-/commit/a0d5d285eede65fe2a697d6d286088a253e06c84
