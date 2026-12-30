# Revisão automática mensal

Uma tarefa agendada na conta do Claude roda estas instruções todo dia 1, às 20h34 (horário de Brasília), numa sessão nova na nuvem. Ninguém acompanha ao vivo, então ela não pergunta nada: o que precisaria de decisão vira pendência no relatório.

Para mudar o comportamento, edite este arquivo no `main`; a próxima rodada já lê a versão nova. Para pausar ou mudar o horário, use as tarefas agendadas do Claude (claude.ai/code).

## 1. Preparar
1. Clone `Lubiell/Autonomia` (`main`) numa pasta nova e rode `AUTONOMIA_SEM_SANDBOX=1 bash install.sh`. O container da nuvem já é isolado.
2. Liste os repositórios da conta (`list_repos`). Ficam os que tiveram push nos últimos 35 dias. Fica de fora quem já tem um PR aberto chamado "Revisão automática", porque a rodada anterior ainda espera o dono.
3. Pegue no máximo 3, do push mais recente para o mais antigo. O limite poupa a cota do plano; os outros entram no mês em que tiverem push.

## 2. Revisar cada repositório
1. Anexe com `add_repo` (acesso `push`) e clone.
2. Siga `.claude/skills/ceo/SKILL.md` no modo `rapido` (só `reviewer`, `security` e `tester`), sem esperar ok entre as etapas.
3. Corrija só o que a consolidação pôs em **ERROS**, com confiança 7 ou mais e um caso concreto. Para cada um:
   - primeiro um teste que falha;
   - depois a menor correção;
   - o mesmo teste passando.
4. Não corrija, só liste no relatório:
   - melhorias;
   - tarefas de risco do `CLAUDE.md` (schema, dado pessoal, de saúde ou financeiro, dinheiro, apagar dado, contrato de API), que pedem spec e o ok do dono;
   - o que pede dependência nova;
   - o que mexe em `.env`, segredos ou arquivos de dados.
5. Antes do push, rode os lints e testes do CI do projeto, como o `CLAUDE.md` manda.
6. Use a branch `claude/revisao-auto-AAAA-MM` e abra um PR **pronto para revisão**, não rascunho, chamado "Revisão automática AAAA-MM". No corpo vai o relatório daquele repositório.
7. **Não faça o merge.** O dono revisa e faz o merge, porque mudança feita sem ninguém olhando não entra no `main` sozinha.
8. Sem nada em ERROS: não abra PR; o repositório aparece no relatório como "sem erro".

## 3. Relatório final
A última mensagem da sessão vai como notificação para o celular. Em português, curta, um bloco por repositório:
- **Erros corrigidos:** quantos, com o link do PR.
- **Pendências:** o que precisa do dono (risco, melhoria, teste que não roda na nuvem).
- **Sem revisão:** repositório pulado e o motivo (limite da cota, falha no clone, PR anterior aberto).

## Limites
- Acabou a cota do plano: pare onde estiver e relate o que foi feito.
- Nada de código, dado de cliente ou de receita vai para serviço de fora do GitHub.
- Repositório privado de farmácia (`digifarma-*`, `receitas-*`, `sngpc`): revisão só do código. Nunca abra bancos (`.db`), senhas (`admin.json`) nem planilhas de cliente.
