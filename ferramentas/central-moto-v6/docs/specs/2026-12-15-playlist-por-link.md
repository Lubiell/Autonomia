# Spec — Playlists pelo link do Spotify
Data: 2026-12-15

## Problema
Hoje a playlist é salva só pelo nome e tocada por busca no app de música. Playlist pessoal com nome comum ("Rock Nacional") pode tocar outra playlist de mesmo nome, e o nome precisa ser digitado igual ao do Spotify.

## Solução escolhida (opção B)
- O campo de "Minhas playlists" aceita colar o link do Spotify (`https://open.spotify.com/playlist/ID?si=...`, com ou sem `/intl-pt/`, ou `spotify:playlist:ID`). Continua aceitando nome digitado, como hoje.
- Com link: o app guarda só o ID da playlist e descarta os parâmetros de rastreio (`si`, `utm_*`, `sci`). Ele pega o nome no serviço público do Spotify (`open.spotify.com/oembed`, sem login), só no momento de adicionar. Sem internet ou com link inválido, mostra o erro e não salva.
- O assistente continua falando os nomes e perguntando qual tocar.
- Ao tocar uma playlist que tem link, o app tenta nesta ordem:
  1. Pedir à sessão do Spotify já aberta que toque `spotify:playlist:ID` (`playFromUri`). Funciona com a tela bloqueada [Provável].
  2. Abrir o Spotify direto na playlist (`ACTION_VIEW spotify:playlist:ID:play`). Começar a tocar sozinho é [Chute], baseado só em relatos de usuários.
  3. Se nenhum funcionar, buscar pelo nome, como hoje.

  Cada caminho fica registrado no Diagnóstico.
- Armazenamento (ajustado na implementação: mais simples que a lista de objetos planejada antes):
  - A chave `playlists` continua igual, com a lista só de nomes. Nada a migrar: as playlists já salvas continuam valendo, sem link.
  - A chave nova `playlistsSpotify` guarda `{"nome": "ID"}`, só para as adicionadas pelo link. O link de uma playlist removida é apagado junto.
  - Uma versão anterior, se voltar, ignora a chave nova e segue funcionando.

Alternativas descartadas:
- **A**, usar o link só para preencher o nome: é a menor mudança, mas continua tocando por busca e não resolve a playlist errada.
- **C**, colar o link e digitar o nome à mão: o app não acessa a internet para isso, mas dá mais trabalho e pode errar o nome.

## Fora de escopo
- Link curto `spotify.link/...`, que exige seguir um redirecionamento. O app mostra a mensagem "use Copiar link no Spotify".
- Links do YouTube Music, de álbum, artista ou música.
- Login no Spotify, importação de todas as playlists da conta, renomear uma playlist salva.

## Arquivos afetados
- `core/Settings.kt`
- `media/PlaylistChooser.kt`
- novos `media/SpotifyLink.kt` (ler o link) e `media/SpotifyNames.kt` (buscar o nome)
- `media/MediaHub.kt` (playFromUri e abrir no Spotify)
- `voice/CommandExecutor.kt`
- `voice/VoiceCommandActivity.kt`
- `ui/Dashboard.kt`
- testes unitários
- `scripts/smoke-test.sh`
- `README.md` (Privacidade: o app só consulta open.spotify.com ao adicionar um link)
- `docs/TESTE-NO-CAPACETE.md`

## Como saber que deu certo
- Testes unitários:
  - o link do exemplo vira o ID `3ZRTge56KgVwj79hEucFBJ`, sem `si`, `utm` nem `sci`;
  - `/intl-pt/`, `spotify:playlist:` e texto com espaço em volta também são lidos; link de álbum, de música e `spotify.link` são recusados;
  - as listas antigas (só nomes) e as novas são lidas, gravadas e lidas de novo sem perda.
- CI nos 3 emuladores: a tela lista as playlists salvas no formato novo e no antigo. O Spotify não roda no emulador, então tocar fica para o celular.
- No celular (TESTE item novo):
  - colar o link mostra o nome certo;
  - "tocar minha playlist" seguido da escolha toca exatamente aquela playlist, com a tela ligada e com a tela bloqueada e o Spotify já aberto;
  - o Diagnóstico mostra qual caminho funcionou.

## Risco e volta atrás
- Tocar pelo link pode não funcionar em alguma versão do Spotify. Nesse caso o app cai na busca por nome, que é o comportamento de hoje, e o Diagnóstico mostra o motivo.
- Desfazer o PR é seguro: a chave `playlists` continua só com nomes, e a versão anterior ignora `playlistsSpotify`.
- O app passa a acessar `open.spotify.com` só quando você cola um link, enviando apenas o link sem os parâmetros de rastreio.
