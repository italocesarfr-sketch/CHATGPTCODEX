# Fase 3.6 — produtividade do professor

Referências: [Issue #1](https://github.com/italocesarfr-sketch/CHATGPTCODEX/issues/1)
e [Issue #2](https://github.com/italocesarfr-sketch/CHATGPTCODEX/issues/2).
Branch `feature/teacher-ux-navigation-036`, derivada de
`feature/attendance-monthly-xlsx-035` / `ec9a9c5`. Evidências conferidas em 30/11/2026.

**Implementação e CI pertinente aprovadas. APK paralelo gerado e verificado;
homologação física e liberação oficial não realizadas.**

## Implementação

- `894f4e7` — SchoolCalendar mantém o seletor dos 12 meses e adiciona setas anterior/
  próximo, com alvos de 48 dp e descrições acessíveis. Janeiro/dezembro desabilitam
  a saída do intervalo; o ano continua sendo `c.year`. Chamada e Diário usam o mesmo
  componente. Mudar o mês não abre datas nem grava dados acadêmicos.
- `570761a`, complementado por `8688809` — notas usam Next/Done e Enter físico. O
  próximo aluno é escolhido por ID na ordem atualmente exibida, respeitando busca,
  ordenação e histórico somente leitura. A lista rola antes de focar o próximo
  campo; o teclado permanece disponível. O último aluno encerra foco/teclado.

O onValueChange continua realizando um autosave por edição válida. O ViewModel
acompanha o commit dessa mesma operação com um ticket em memória; não é uma nova
fila persistente ou recibo do protocolo remoto. Enter espera a fila existente,
verifica falhas e relê o valor no Room, **sem salvar novamente**. O foco é solicitado
fora da passagem de medição, na fila UI Android. Mudança de filtro, ordem, edição
ou foco cancela o destino antigo.

Falha impede o avanço mesmo se o valor já coincidir com o anterior no banco e outro
comando limpar o erro global. O mecanismo existente de retry pode confirmar o
mesmo ticket. Zero, vazio/nulo e decimais preservam as regras anteriores. Valor
inválido permanece no campo, não grava e não avança. Não se promete durabilidade de
uma intenção ainda não confirmada pelo Room diante da morte do processo.

## CI aprovada e evidências

[Execução 46402246058](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46402246058):
**SUCCESS**, código `809a6f14a75b5c1f25d079ab5f66d95443f68599`.
Árvore `app/`: `2f26241cb9c3bfc912160ed21b8d670e1d2193bc`.

| Bateria | Aprovados | Falhos/erros | Ignorados/condicionais |
| --- | ---: | ---: | ---: |
| JVM completa | 344 | 0 | 5 |
| Teclado nativo / Room | 8 | 0 | 0 |
| Calendário e preservação Room | 6 | 0 | 0 |
| Regressões Android pertinentes | 20 | 0 | 0 |
| Leitor independente JVM | 90 XLSX | 0 | 0 |
| Leitor independente Android | 1 XLSX / 36 alunos / 4 abas | 0 | 0 |

Total Android: **34 casos**, com 34 códigos nativos de aprovação. Conferidos também
os resumos finais de cada instrumentação, a ausência de crash/assumptions e os
XMLs JVM. Os cinco condicionais JVM são H01–H04 e SupabaseLiveAuthTest hospedados;
sem credenciais/autorização nesta tarefa, não foram executados nem contados como
aprovados. Não foram repetidas as baterias completas de SQL/HTTP A–E, que não foram
alteradas por essa melhoria de UI.

Os oito casos de notas usam MainActivity real, Room, IME, acessibilidade nativa e
Choreographer, sem relógio artificial do Compose. Cobrem: 36 alunos sem rolagem
manual depois do primeiro, campo acima do teclado em cada avanço, Enter físico,
zero/nulo/decimal/inválido, filtro e ordem, último aluno, remanejado somente leitura,
edições pendentes durante mudança de filtro/ordem e falha SQLite sintética.

A auditoria SQL local contou **36 gravações para 36 edições**, sem gravação adicional
por Enter. Outra instância Room reabriu os mesmos 36 IDs e todos os valores exatos,
incluindo zero. O caso de falha confirma zero gravações antes do retry e uma após
retry, sem duplicação por Next. Os dois consumidores reais do calendário comparam
o snapshot acadêmico completo antes/depois, incluindo notas, FJ e diário.

As 20 regressões incluem as 19 da Fase 3.5 e a busca/ordenação/draft inválido com
recriação de Activity. XLSX mensais e modelos anteriores, CSV/TSV e planos foram
lidos independentemente com openpyxl 3.1.5. O arquivo produzido no Android também
foi baixado e conferido novamente localmente.

[Artefato completo](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46402246058/artifacts/15370626868).
ZIP SHA-256: `e977e5db2a17663813d71ac646de6309cda4c6a763cdabcf175fcb14c455898d`.
[Contagens/casos](evidence/phase36/ci-46402246058.json),
[reabertura do Room](evidence/phase36/room-reopen.txt).

Capturas reais inspecionadas, somente dados fictícios:

- [Calendário em fonte 1,6](evidence/phase36/calendar-font16.png).
- [Próximo aluno com teclado aberto](evidence/phase36/grade-next-keyboard.png).
- [Último aluno e teclado encerrado](evidence/phase36/grade-last-done.png).
- [Filtro e ordem alfabética](evidence/phase36/grade-filter-last-done.png).

Skill Impeccable aplicada aos controles/estados, preservando tokens e tema atuais;
detector local sem ocorrências. As capturas não comprovam todos os fabricantes de
teclado, TalkBack ou aparelhos físicos; esses ensaios permanecem pendentes.

## Falhas anteriores e correções do executor

As execuções falhas não foram omitidas ou declaradas como aprovação. O
[histórico sanitizado](evidence/phase36/ci-history.json) distingue falha,
não conclusão após crash e etapas não alcançadas de testes ignorados.

| Execução | Resultado observado |
| --- | --- |
| 46348657245 | 10/14 passaram; dois erros de medição Compose e duas colisões de gatilhos após limpeza interrompida. Regressões seguintes não alcançadas. |
| 46349673705 | Sete passaram, um falhou e seis não concluíram; 27 entradas confirmadas antes do erro de layout na posição 28. |
| 46350625153 | Prova nativa de 36 alunos passou; preparação da ordenação falhou na localização da etiqueta. |
| 46351304590 | Prova de 36 alunos passou; pesquisa fora da árvore após foco no dropdown. |
| 46352037868 | Foco inicial do caso filtrado ficou sob o IME na janela de teste ComponentActivity; falha anterior ao Enter. |
| 46352982439 | Dois casos nativos passaram na janela real; outros casos de teclado Compose voltaram a falhar em medição. |
| 46354000080 | Oito casos já nativos: cinco passaram; duas preparações de cabeçalho e uma consulta ao nó retirado após Done falharam. Sem reentrada de medição. |
| 46402246058 | Todos os 34 casos Android e os 344 JVM executáveis aprovados. |

Toda a interação de teclado migrou para o executor nativo existente, com a janela
real e os insets correspondentes. Os seis casos de calendário continuam no Compose,
sem misturar seu relógio com IME. A limpeza dos gatilhos sintéticos foi garantida em
finally. O executor aguarda etiquetas, resolve o ancestral acionável, usa rolagem
nativa para voltar aos cabeçalhos e admite ausência transitória do nó após Done,
mas continua exigindo teclado encerrado, tela de notas, valores/IDs reabertos e
contagem SQL exata. Mudar filtro/ordem é uma preparação manual que pode dispensar o
teclado; a sequência automática de 36 alunos não o dispensa antes do último.
Não há sleeps de estabilização, retries ilimitados ou aumento de deadlines.

## Arquivos e commits

- Issue #1: `894f4e7` — SchoolCalendar e CalendarMonthNavigationTest.
- Issue #2: `570761a`, `8688809` — GradeScreen, GradeInputNavigation,
  DiaryViewModel e GradeInputNavigationTest.
- Testes nativos/fixtures: `0d6179f`, `47de0f2`, `3c07801`, `32cdfef`,
  `4269145`, `809a6f1` — CommercialNativeUiRule, TeacherKeyboardNativeTest e
  TeacherGradeNavigationUiTest (agora restrito aos consumidores do calendário).
- CI local: `3c5d670` — teacher-ux.yml e scripts/ci/test-teacher-ux.sh.
- APK paralelo: `181b966` — somente autorização explícita da branch em
  android.yml → homologacao.yml; encaminha apenas a chave pública existente.
- `9cf9236` preservou o relatório parcial e o gate ainda bloqueado naquela etapa.

## Preservação e limites

[Hashes Git dos caminhos protegidos](evidence/phase36/protected-trees.json):
entidades/DAOs/repositórios, esquemas Room, autenticação, sincronização, exportadores,
SQL, Gradle e Manifest são idênticos à base 3.5. Não há nova migração, contrato,
fila, worker, autorização ou alteração das regras de remanejamento/frequência/notas.

Testes somente em AVD novo da CI, com nome exclusivo, rede desligada e dados
fictícios. Nenhuma requisição hospedada, alteração em Supabase, instalação existente,
assinatura permanente, main ou release oficial. O ledger UI é volátil e não substitui
a outbox persistente já existente. O backup e sua criptografia permanecem intactos.

## APK paralelo

Após conferir o gate, foi iniciada exclusivamente a geração existente
[android.yml → homologacao.yml, execução 46403449119](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46403449119),
no mesmo SHA aprovado `809a6f14a75b5c1f25d079ab5f66d95443f68599`: **SUCCESS**.
Jobs hospedados, SQL/H13 e assinatura/atualização oficial ficaram fora dessa modalidade.
O APK e seus relatórios foram baixados; SHA, tamanho, manifest/badging, assinatura
apksigner, exclusividade do projeto em DEX e ausência de credenciais administrativas/
clientes de teste foram conferidos novamente localmente. A árvore app/ é exatamente
a mesma da CI de 34 testes, inclusive após os commits documentais posteriores.

[Baixar noctua-homologacao-comercial-debug](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46403449119/artifacts/15370143471).
No GitHub autenticado, clique no artefato, extraia o ZIP e localize
`app/build/outputs/apk/homologacao/app-homologacao.apk`.

| Identidade | Resultado |
| --- | --- |
| applicationId | br.com.diariodeclasse.homologacao |
| Versão / código | 0.22.0-dev-e2-homologacao / 45 |
| Projeto exclusivo | sscexzxtqdcsqdlcytum, sem URL/chave de produção no DEX |
| Tamanho do APK | 13.085.774 bytes |
| SHA-256 APK | 4aaa552a69ba55bf30880c4f44aee19390b50b3dd714e25bd52491c37c59dcb3 |
| Certificado Android Debug SHA-256 | 3122ebdaab42f606afc541e61a55f8006864c826372837a552a7d026542597b8 |
| Assinatura permanente utilizada | Não |
| Launcher real | Ícone tocado, login vazio, rede desligada, 13,316 s incluindo instalação |

A assinatura **difere** da Fase 3.5 (`c90b9b62…`): não atualizar a instalação anterior,
não desinstalar/limpar seus dados para contornar a incompatibilidade. Usar AVD novo.
O APK paralelo tem sandbox/applicationId diferentes do oficial, callback próprio e
HTTPS; backup Android automático desabilitado conforme a configuração preservada.

Cada variante JVM deste workflow (Debug e Homologacao) teve 349 casos: 344 aprovados,
zero falhas/erros e cinco condicionais hospedados não executados. São repetições por
variante, não novos cenários de cobertura. O launcher do APK paralelo passou sem
instrumentação e sem Auth hospedado. A prova de 34 casos anterior usou Debug e fonte
compartilhada em AVD offline; não foi apresentada como ensaio de servidor hospedado.

[Identidade/assinatura/contagens](evidence/phase36/apk-46403449119.json),
[login aberto pelo ícone](evidence/phase36/launcher-login.png),
[SHA-256 para conferência](evidence/phase36/app-homologacao.sha256).
ZIP do APK SHA-256: `de3ebc64bb938bd1b1056f9afc6200476557e0bfd4920727f40c3e44e6664e72`.

Instalação somente em AVD novo e descartável. Não substituir/desinstalar a
homologação anterior para contornar assinatura incompatível. Revisão manual mínima
posterior: setas/seletor nas duas telas; notas com teclado do dispositivo, busca,
ordem e último aluno. Usar exclusivamente dados e conta fictícios autorizados.
