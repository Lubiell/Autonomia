# Passada de desempenho (/ceo)

Adaptado de **unslop-anything** (erkamyaman/unslop-anything, licença MIT), arquivo `reference/performance.md`. Resumido e traduzido.

Travamento, lentidão e crash somam a maior parte das reclamações em avaliações ruins de app. Por isso esta passada nunca é pulada, e nunca é "medida" só lendo código.

## A regra
Toda linha de desempenho no relatório diz de onde veio:
- **`Não medido.`** + as suspeitas achadas no código (padrão quando só se leu o código). Vão como "suspeita", nunca como problema medido.
- **`Medido em <aparelho ou emulador>, <build>, com <ferramenta>:`** + os números. Emulador e build de debug não provam velocidade; diga qual produziu o número.

## O que o código mostra (suspeitas)
**Listas**
- Itens renderizados num contêiner com rolagem simples em vez de lista virtualizada
- Android Compose: `LazyColumn` com `items` sem `key`, ou lambdas e coleções instáveis que recompõem todas as linhas; Views: `RecyclerView` sem `DiffUtil` ou com `notifyDataSetChanged()` a cada mudança
- Flutter: `ListView(children:)` com muitos filhos em vez de `ListView.builder`
- React Native: `FlatList` sem `keyExtractor`, com `renderItem` recriado a cada render ou sem `getItemLayout` em linhas de altura fixa

**Thread principal**
- Parse de JSON, ordenação, filtro ou processamento de imagem dentro do render, `build` ou composable
- Leitura síncrona de armazenamento (`SharedPreferences.commit()` na thread principal, `localStorage` em laço, `AsyncStorage` em laço)
- Rede ou banco disparados na construção da tela em vez de numa tarefa, efeito ou `ViewModel`

**Imagens**
- Imagem remota em tamanho cheio mostrada como miniatura, sem redimensionar nem cache (Coil/Glide no Android já resolvem)
- PNG grande onde vetor ou WebP/AVIF serviriam

**Inicialização**
- Todos os SDKs iniciados antes do primeiro quadro; fontes, configuração remota e analytics travando a primeira tela

**Web**
- `<img>` sem `width`/`height` ou `aspect-ratio` (a página pula ao carregar → CLS)
- Imagem do topo sem `preload`/`fetchpriority="high"`; todas as outras sem `loading="lazy"`
- Fonte web sem `font-display: swap`, ou várias famílias e pesos onde um bastaria
- JS e CSS grandes carregados na primeira tela sem necessidade; biblioteca inteira para usar uma função
- Ler e escrever layout no mesmo quadro dentro de evento de rolagem

**Animação**
- Animar propriedades de layout em vez de `transform`/`opacity`; animação de layout em cada linha de lista
- React Native: animação em JS onde o driver nativo ou o Reanimated estão disponíveis

## Como medir, por stack (quando dá para rodar)
Prefira build de release ou profile em aparelho real.

| Stack | Ferramenta | O que ler |
|---|---|---|
| Web | Lighthouse em build de produção (`npx lighthouse <url>`), painel Performance do DevTools com CPU desacelerada, `ferramentas/simulador-dispositivos/` (rede 3G) | LCP < 2,5 s, INP < 200 ms, CLS < 0,1; tarefas longas |
| Android (Compose ou Views) | Android Studio Profiler, Macrobenchmark, `adb shell dumpsys gfxinfo <pacote>` | % de quadros travados, tempo de inicialização, contagem de recomposição |
| Flutter | DevTools, aba Performance, em modo profile | build e raster acima de 16 ms, jank de shader |
| React Native / Expo | Perf Monitor, profiler do React DevTools | FPS das threads JS e UI na rolagem |
| Capacitor / WebView | Chrome DevTools remoto no WebView do aparelho | tarefas longas, deslocamento de layout, FPS da rolagem |
| Script ou API | `time`, `cProfile` (Python), `console.time` / `--cpu-prof` (Node) | onde o tempo vai, consultas repetidas (N+1) |

## No relatório do /ceo
Cada suspeita vira linha em MELHORIAS (ou CORREÇÕES, se trava a tela ou derruba o app): `arquivo:linha` · suspeita · correção · "não medido" ou o número. Em "Sem verificação", sempre: "Desempenho não medido", salvo se mediu. Implementação, depois do ok, com as skills `performance` (web) e `performance-optimization`.
