# Spec — descadastro e consentimento no disparo de WhatsApp
Data: 2026-12-17

## Problema
Quem pediu para sair pode receber de novo, sem nenhum aviso: o `descadastro.csv` só é lido na 1ª coluna, então com cabeçalho `nome,telefone` ninguém é bloqueado. Com `--enviar` e o arquivo ausente (erro de digitação no caminho), o envio real segue sem lista nenhuma.

## Solução escolhida
1. **Descadastro lido em qualquer coluna.** Cada linha vale por todos os campos que viram telefone. Linha sem nenhum dígito (cabeçalho, linha vazia) é ignorada. Linha com dígitos e nenhum telefone válido entra na contagem de "linhas não lidas" e vira aviso na simulação. Com `--enviar`, ela para o disparo antes do 1º envio e mostra o número das linhas. Alternativa descartada: exigir cabeçalho `telefone`, que quebra os arquivos de uma coluna que já existem.
2. **Sem `descadastro.csv`, o `--enviar` para.** Só segue com `--sem-descadastro` explícito, para a 1ª campanha, antes de alguém ter pedido para sair. A simulação continua só avisando. Alternativa descartada: manter o aviso, que é o comportamento de hoje e se perde no meio da saída.
3. **Consentimento negativo pela 1ª palavra.** Hoje só a palavra exata conta ("não"). "sem consentimento", "pendente", "negou" e "aguardando" passam como sim. Passa a valer a 1ª palavra do campo contra `NEGATIVOS`, que ganha `sem`, `pendente`, `negou` e `aguardando`.
4. **Queda de conexão no meio do envio vira `incerto`, não `erro`.** Conexão recusada e nome que não resolve (o servidor nem recebeu) continuam `erro`. Conexão cortada depois do pedido (`ConnectionResetError`, `RemoteDisconnected`, `BrokenPipeError`) no envio vira `incerto`. Assim a mensagem que pode ter saído não é reenviada.

**Ajustes na implementação:** entram também `ConnectionAbortedError` (o mesmo corte, no Windows) e `http.client.HTTPException` (resposta cortada, como `IncompleteRead`, que antes derrubava o script com traceback e reenviava na rodada seguinte). Consentimento sem nenhuma palavra (só `-`) passa a contar como não, como o campo vazio. No descadastro, **todo** campo da linha que vira telefone entra (não só o 1º): com `cpf,telefone`, o CPF escondia o telefone. O consentimento é comparado em NFC (texto de Mac/iPhone separa o til), e `NEGATIVOS` ganha também `nunca`, `nenhum`, `cancelou`, `revogou` e `desistiu`.

**Correção de 2026-12-30 (revisão do PR):** a 1ª palavra não bastava: "recusado", "negado", "cancelado", "ainda não" e "descadastrado" recebiam. A recusa ou pendência passa a valer em **qualquer posição** e pelo radical da palavra, sem acento; `n`, `0`, `no` e `false` continuam só como 1ª palavra ("sim, no balcão" é válido). Alternativa descartada: exigir um "sim" explícito, que cortaria o formato documentado (`2026-10-01 balcão`). No descadastro, linha com telefone incompleto e um CPF não era acusada, porque o CPF tem 11 dígitos como o celular; agora só conta como telefone lido o número de 11 dígitos com 9 depois do DDD e fora do formato `000.000.000-00`, ou o de 10. Limite conhecido: CPF sem pontuação e com 9 na 3ª posição ainda passa por celular.

## Fora de escopo
- Linha repetida com consentimentos diferentes (1ª "não", 2ª "sim"): continua não enviando. É o lado seguro, e o dado é contraditório.
- `--teste`: continua ignorando descadastro e limite, porque o número é digitado pelo próprio usuário.
- Mascarar telefone no terminal e no `envios.csv`, e trava contra duas execuções ao mesmo tempo.
- Validação de DDD.

## Arquivos afetados
`ferramentas/disparo-whatsapp/disparo.py`, `ferramentas/disparo-whatsapp/README.md`, `tests/disparo_whatsapp_test.py`, `CHANGELOG.md`.

## Como saber que deu certo
Testes novos passando em `python3 tests/disparo_whatsapp_test.py`:
- `descadastro.csv` com `nome,telefone` / `Ana,11987654321` bloqueia a Ana;
- linha `98765-43` (dígitos, mas sem telefone) para o `--enviar` com o número da linha e não envia nada;
- `--enviar` sem o arquivo para, e com `--sem-descadastro` envia;
- consentimento "sem consentimento" e "pendente" não recebem;
- "recusado", "ainda não" e "2026-10-01 balcão, depois cancelou" não recebem; "2026-10-01 balcão" e "sim, no balcão" recebem;
- linha `98765-4321;123.456.789-09` no descadastro para o `--enviar`;
- conexão cortada no POST grava `incerto` e não reenvia na rodada seguinte; conexão recusada no check continua `erro`.

Os 29 testes atuais seguem passando.

## Risco e volta atrás
O risco é bloquear mais do que antes. Um CPF numa coluna do descadastro vira "telefone", bloqueia um número a mais e nunca bloqueia a menos. Quem rodava `--enviar` sem descadastro passa a precisar de `--sem-descadastro`. Para voltar atrás, reverter o commit; o formato do `envios.csv` não muda.
