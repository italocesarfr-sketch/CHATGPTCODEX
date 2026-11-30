# Fase 3.6 — produtividade do professor

Referências: Issues #1 e #2. Branch `feature/teacher-ux-navigation-036`,
base `feature/attendance-monthly-xlsx-035` / `ec9a9c5`.

**Em validação: a CI completa ainda não foi aprovada. APK paralelo não gerado.**

## Implementação

`894f4e7` — o componente compartilhado SchoolCalendar conserva o seletor dos
12 meses e acrescenta duas setas de 48 dp com nomes acessíveis. Janeiro e dezembro
desabilitam, respectivamente, anterior/próximo: o ano permanece o da turma.
Chamada e Diário recebem a mesma alteração, sem novos callbacks acadêmicos.

`570761a` — notas usam Next/Done e Enter físico. O alvo é calculado na lista
exibida, por ID estável, respeitando busca, ordem e remanejados somente leitura.
O próximo aluno é trazido para a área visível antes de receber foco; o teclado
permanece aberto. No fim da lista, Done encerra foco/teclado.

O onValueChange conserva uma única gravação automática por edição válida. Um
recibo em memória no ViewModel acompanha apenas o commit dessa gravação existente;
não é uma fila nova nem recibo do protocolo remoto. Enter aguarda a fila existente,
confere falhas e relê o valor persistido no Room, sem gravá-lo novamente. Mudanças
de filtro, ordem, edição ou foco cancelam o destino antigo. Falha bloqueia avanço
mesmo se a nota já coincidir com o valor anterior e outro comando limpar o erro
visual global. Retry continua sendo o mecanismo existente.

Zero, vazio/nulo e decimais mantêm sua representação anterior. Valor inválido
permanece no campo, não grava e não avança. O aplicativo continua salvando durante
a edição, e não somente ao pressionar Enter; não se promete durabilidade de uma
intenção ainda não confirmada pelo Room em caso de morte do processo.

## Escopo preservado

Sem mudanças em entidades/migrações Room, Repository, DiaryCommands, SQL, contratos
ou engine de sincronização, autorização, autenticação/OTP ou XLSX mensal. Não houve
requisição hospedada, uso de dados reais, assinatura permanente ou instalação em
AVD existente. Os APKs debug dos testes são instalados somente em AVD novo exclusivo
da CI, com rede desligada. Não são entregas do aplicativo oficial.

## Testes e evidências

A primeira CI, [46348657245](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46348657245),
falhou: 10/14 casos Android aprovados, quatro falhos, nenhum ignorado. Os quatro
casos do calendário passaram. Dois casos de notas encontraram reentrada em
`performMeasureAndLayout` no relógio de frames do Compose; a limpeza interrompida
por essa falha deixou gatilhos sintéticos e causou duas colisões na preparação dos
casos seguintes. As 20 regressões adicionais não foram executadas nesse run devido
ao gate anterior falho; não se contam como aprovadas ou ignoradas.

`8688809` removeu a dependência do callback de frame para focar/realocar: espera o
alvo entrar no layout e agenda a ação na próxima passagem da fila UI Android,
fora da medição. Não usa atraso arbitrário, repetição ilimitada ou aumento de timeout.
A fixture agora garante a retirada dos seus gatilhos em `finally`, mesmo quando a
verificação UI falha, e conserva todas as asserções. Acrescenta registro sanitizado
de etapa/posição e a asserção de que a ordem alterada não foca o alvo antigo.

A segunda CI, [46349673705](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46349673705),
ainda falhou: sete casos aprovados, um falho, seis não concluídos por encerramento
do processo durante o layout; as 20 regressões não chegaram a executar. O registro
de etapas confirmou 27 entradas/avanços, com falha após a ação na posição 28.
A postagem fora do frame, isoladamente, não encerrou o problema do executor.

`0d6179f` transferiu os mesmos dois cenários longos para o executor nativo já usado
nas fases comerciais. Reutiliza Accessibility ACTION_IME_ENTER, foco real, IME real,
Room e Choreographer, sem instalar relógio artificial do Compose. As asserções foram
preservadas e ampliadas: o campo deve estar inteiramente acima da janela IME.
A regra existente continua usando MainActivity por padrão; o parâmetro opcional
ComponentActivity atende somente a este teste de componente. Sem alterar auth ou
inicialização dos testes comerciais anteriores.

Na [CI 46350625153](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46350625153),
o cenário nativo de 36 alunos **passou**: 36 gravações SQL, 36 IDs/valores exatos
reabertos em outra instância Room, nota zero, foco/rolagem e teclado real verificados.
O cenário filtrado falhou antes de editar notas: a localização da etiqueta de
ordenação exigia que o nó do texto fosse clicável e não aguardava sua publicação.
Uma aprovação parcial não libera o APK; 12 casos adicionais e 20 regressões não
foram alcançados nesse run.

`47de0f2` mantém a exigência de um único alvo UI, aguarda a etiqueta e resolve seu
ancestral acionável/visível, inclusive ACTION_CLICK, usando acessibilidade nativa.
Não modifica a tela ou as expectativas de notas. Compilação Android local passou.
A [CI 46351304590](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46351304590)
está em andamento; falta confirmar seus três blocos: nativo 2, navegação 12 e
regressões 20. Nenhum caso foi marcado como ignorado para superar essas falhas.

Local: Gradle JVM + compilação da instrumentação passaram. 349 casos JVM: 344
aprovados, zero falhas/erros, cinco condicionais hospedados não executados (H01–H04
e SupabaseLiveAuthTest). Não são contados como aprovados. Leitores independentes
openpyxl 3.1.5 preservam 90 XLSX, CSV/TSV e planos anteriores.

Novos casos nativos usam calendário compartilhado, Room real e 36 alunos fictícios:
meses consecutivos, seletor, limites, fonte 1,6 e controles acessíveis; Chamada e
Diário sem alteração do snapshot; 36 entradas seguidas sem rolagem manual, IME
visível, ausência de gravação duplicada, reabertura do Room, zero/nulo/decimal,
inválido, filtro/ordem, mudança enquanto salva, Enter físico, remanejado somente
leitura e falha SQLite controlada em ambiente descartável.

O ledger de UI é volátil e não substitui os mecanismos persistentes existentes.
A prova de reabertura verifica notas já confirmadas, não o salvamento de alterações
ainda aguardando a fila. Teclados físicos/IMEs de fabricantes e TalkBack em aparelho
físico continuam como homologação manual pertinente; CI não comprova esses aparelhos.

## Commits e arquivos

- `894f4e7`: SchoolCalendar + quatro testes de calendário (Issue #1).
- `570761a`: GradeScreen, GradeInputNavigation, DiaryViewModel, quatro testes JVM e
  testes Android de notas (Issue #2).
- `3c5d670`: teacher-ux.yml + test-teacher-ux.sh; AVD novo/offline e leitura XLSX.
- `8688809`: foco fora do layout, limpeza garantida da fixture e etapas sanitizadas.
- `181b966`: somente lista explícita da branch no caminho existente
  android.yml → homologacao.yml, usando apenas a chave pública já autorizada.
- `0d6179f`: TeacherKeyboardNativeTest e reuso parametrizado de CommercialNativeUiRule.
- `47de0f2`: localização segura da etiqueta e do alvo de clique na automação nativa.

## Continuidade e gates

Conferir a última CI antes de disparar outra. Exigir todos os 34 casos Android e
344 casos JVM executáveis, sem falhas. Cinco casos JVM hospedados são condicionais
sem autorização/credenciais nesta etapa e não contam como aprovados. Inspecionar
capturas, reabertura do Room e códigos de saída. Somente após esse gate, usar o
workflow existente android.yml com homologacao_only=true, sem jobs hospedados ou
assinatura oficial. Conferir identidade .homologacao, projeto sscexzxtqdcsqdlcytum,
SHA e certificado; nunca substituir instalação anterior com chave incompatível.

Main, Supabase hospedado, instalações do proprietário e assinatura permanente
permanecem intocados. Não há homologação física nova nem declaração de release.
