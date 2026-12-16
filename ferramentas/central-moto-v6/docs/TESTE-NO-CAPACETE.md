# Teste no capacete (uns 20 minutos, com a moto parada)

Este teste confirma o que o seu V6 Plus Riders manda para o celular. Os manuais da família V6 divergem; só o seu aparelho responde.

**Antes:** instale o APK, abra a Central V6, toque em **Conceder permissões** e em **Liberar acesso a notificações**. Pareie o capacete normalmente (segure o botão Moto até piscar vermelho/azul). Deixe o Spotify ou o YouTube Music tocando. No Samsung, confira que a seção **Configuração** do app mostra os três itens com ✔: permissões, acesso a notificações e bateria sem restrições. Na tela inicial, role até **Diagnóstico** e toque em **limpar**.

Faça uma ação por vez, olhe o Diagnóstico e anote o resultado. Se puder, mande um print do Diagnóstico depois de cada bloco.

| # | Ação no capacete | O que deve aparecer no Diagnóstico | Resultado |
|---|---|---|---|
| 1 | Ligar o capacete com o Bluetooth do celular ligado | `HFP (chamadas): … conectado` e `A2DP (música): … conectado` | |
| 2 | Toque curto no botão verde com música tocando | `Música: pausada`; toque de novo: `Música: tocando` | |
| 3 | Segurar **+** ~2 s | `Faixa: …` com outra música (anote se avançou ou voltou) | |
| 4 | Segurar **−** ~2 s | `Faixa: …` (anote o sentido) | |
| 5 | Toque em + e − | volume muda; o Diagnóstico não registra (normal) | |
| 6 | **Segurar o botão verde ~2 s, sem chamada** | **Esperado:** `Assistente acionado (botão do intercomunicador…)`. Se o Android perguntar o app, escolha **Central V6 → Sempre**. Se abrir o Google Assistente, veja a nota abaixo. Se rediscar, anote. | |
| 7 | Depois de "Pode falar", dizer "próxima música" | `Microfone do capacete aberto (SCO)`, `Ouvido: próxima música`, `Comando: Next` | |
| 8 | Repetir o 6 e dizer "quanto está a bateria" | resposta falada no capacete | |
| 9 | Dois toques rápidos no verde | anote: rediscar? assistente? nada? | |
| 10 | Peça para alguém te ligar, com o **Modo viagem** ligado | `Chamada recebida`; ouvir "Ligação de [nome]" no capacete | |
| 11 | Toque no verde para atender, toque de novo para desligar | `Ligação em andamento` → `Ligação encerrada` → `Música retomada…` (se tocava) | |
| 12 | Nova ligação: segurar o verde ~2 s | recusa: `Ligação encerrada` | |
| 13 | Ligação sem atender | `Chamada perdida` e aviso falado | |
| 14 | Assistente: "ligar para [nome de um contato]" → "sim" | pede confirmação e liga | |
| 15 | Desligar o capacete com o Modo viagem ativo | `Intercomunicador desconectado…` e aviso pelo alto-falante do celular | |
| 16 | Botões B, C, D, E e Moto (toque curto) | provavelmente nada no Diagnóstico: são do intercom entre capacetes | |
| 17 | **Tela bloqueada:** com o Modo viagem ligado, bloqueie o celular (botão lateral) e segure o verde ~2 s | a tela acende com o assistente por cima do bloqueio; diga "próxima música", depois "ligar para [contato]" → "sim". No Diagnóstico (depois de desbloquear): `Assistente acionado (…, tela bloqueada)` | |
| 18 | Tela bloqueada, sem música tocando: "tocar playlist [nome]" | o app de música só abre depois de desbloquear, e o assistente avisa. Com a música já tocando antes de bloquear, a playlist toca sem desbloquear se o app aceitar busca direta | |
| 19 | Desligue **"Ligar por voz com a tela bloqueada"**, bloqueie e diga "ligar para [contato]" | ouvir "Ligar com a tela bloqueada está desligado…" e nada é discado; "atender" e "desligar" continuam funcionando | |
| 20 | **Modo estrada** ligado (padrão), música tocando, segurar o verde | a música pausa enquanto o assistente fala, voz mais devagar, **bipe** logo antes de você falar; a música volta sozinha no fim | |
| 21 | Com o capacete desligado, toque em "Assistente de voz" na tela | ouvir "Microfone do capacete indisponível. Fale perto do celular." | |
| 22 | De luva: "ligar para [contato]" e, na pergunta, toque no botão grande **Não** da tela | "Ligação cancelada" e nada é discado; no Diagnóstico, `Confirmação pela tela: não`. Repita tocando em **Sim**: liga | |
| 23 | De luva: ligue e desligue o **Modo viagem** tocando em qualquer ponto da faixa dele | a faixa toda responde, não só a chavinha | |
| 24 | Salve 2 ou 3 playlists em **Minhas playlists** e diga "tocar minha playlist" | o assistente fala os nomes e pergunta qual; responda o nome (ou "a segunda") e ela toca. Repita tocando no botão da playlist na tela. Com uma só salva, toca direto | |
| 25 | Abra a Central V6 com internet, sem Modo viagem, e veja o cartão **Atualização** | `Atualização: nenhuma versão nova` ou `versão N baixada` no Diagnóstico. Se aparecer **Instalar atualização**, toque, confirme no Android e veja a versão nova no cartão; favoritos e playlists continuam lá | |
| 26 | No Spotify, abra uma playlist sua → Compartilhar → **Copiar link**; cole em **Minhas playlists** e toque em Adicionar | o nome certo aparece, com "pelo link do Spotify" embaixo. Diga "tocar minha playlist", escolha essa: toca **exatamente** ela. Repita com a tela bloqueada e o Spotify já tocando. Anote no Diagnóstico a linha `Playlist pelo link: …` (pedido direto ou abri o Spotify) e se a música começou sozinha. Playlist **privada**: o app avisa que o nome não aparece; cole de novo com o nome antes do link (`Estrada https://open.spotify.com/…`) e confira que toca | |
| 27 | Com a **tela bloqueada**, aperte o botão do assistente no capacete e diga "desligar modo estrada"; depois "ligar modo estrada" | responde "Modo estrada desligado" / "ligado"; ligado, volta o bipe antes de ouvir. Abra o app: a chave do Modo estrada mudou junto | |

**Se o item 6 abrir o Bixby ou o Google Assistente em vez da Central V6 (Samsung):** Configurações → Aplicativos → Escolher aplicativos padrão → **Aplicativo de assistente digital** → "Nenhum", e teste de novo. Em alguns celulares o diálogo "abrir com" só aparece se houver mais de um app de voz. Anote o modelo do celular e o que aconteceu.

**Se o item 6 não registrar nada:** o firmware do seu V6 pode não enviar o comando de assistente. A alternativa é acionar a Central V6 por outro caminho (por exemplo, dois toques no verde, se ele mandar rediscagem). Isso será decidido com o resultado deste teste.
