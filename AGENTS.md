# Autonomia

Configuração do Claude Code (skills, agents e hooks) e ferramentas pequenas. O Claude escreve e faz o merge; o Codex revisa os PRs. Escreva a revisão em português do Brasil.

## Code Review Rules

### Proteção de comandos (`.claude/hooks/guard.sh`)
- Aponte comando destrutivo que o `main` bloqueia e o PR deixa passar, com o comando exato que reproduz.
  Caminho seguro: na dúvida, o hook bloqueia. A exceção é texto que nada executa, como mensagem de commit.
- Aponte o que quebra no bash 3.2 e no `sed`/`grep` do macOS, ou passa a exigir `jq`, `python3` ou `awk`: o hook funciona sem eles.

### Mensagens e dado pessoal (`ferramentas/disparo-whatsapp`)
- Aponte qualquer caminho em que receba mensagem quem não autorizou, recusou ou pediu para sair, inclusive com arquivo ausente ou linha ilegível.
  Caminho seguro: não enviar e avisar. Deixar de enviar para quem autorizou é problema menor.

### Repositório público
- Aponte chave, senha, telefone, CPF ou dado de cliente reais em código, teste, exemplo ou documentação.
  Exceção: números claramente fictícios nos testes.
