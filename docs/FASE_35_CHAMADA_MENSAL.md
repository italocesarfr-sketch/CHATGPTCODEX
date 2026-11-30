# Fase 3.5 — chamada diária XLSX em abas mensais

Referência: [Issue #3](https://github.com/italocesarfr-sketch/CHATGPTCODEX/issues/3).
Base preservada: `sync/academic-commercial-onboarding-034`, `140bc57`.
Branch exclusiva: `feature/attendance-monthly-xlsx-035`. Início: 29/11/2026.

**Implementação validada na CI local direcionada e APK paralelo preparado.**
Não é uma release oficial. Leitura independente aprovada; inspeção visual no
Microsoft Excel/LibreOffice e impressão física permanecem não executadas.

## Implementação

Somente a projeção diária existente identifica quais aulas/matrículas são elegíveis.
`AttendanceExportProjection` conserva a grade original e acrescenta metadados
imutáveis de apresentação XLSX: mês real por ID de ocorrência e resumo numérico.
Não se infere mês pelo texto do cabeçalho ou pelo nome livre da turma.

`AttendanceWorkbookSheets` distribui as mesmas células por mês do intervalo
selecionado, em ordem cronológica, e acrescenta `Resumo`. Bimestre, quatro bimestres
e intervalo personalizado continuam definidos por `ExportPresentation` e calendário
existentes. Mês sem ocorrência elegível contém identificação/alunos e aviso, sem
colunas de aula inventadas. Duas aulas no mesmo dia continuam distintas; origens
históricas continuam identificadas no cabeçalho.

O resumo reflete o período diário exportado e usa `SchoolRules.frequency` e
`FrequencySummary.from`, já existentes, sobre o mesmo histórico elegível. Não cria
nova fórmula, média de percentuais ou mudança de política FJ. Preserva zero, nulo,
NR explícito, falta F, FJ com/sem motivo, matrícula parcial e remanejamentos.
NR e ausência de marcação continuam vazios na grade diária; o resumo apresenta os
não registrados segundo as regras existentes. Não grava nem converte marcações.

## Excel e impressão

- Abas como `Out 2026`, `Nov 2026`, `Dez 2026`, `Resumo`: únicas, válidas e até 31
  caracteres; caracteres livres da turma/disciplina aparecem em células, não no nome.
- Cabeçalhos padrão: turma, disciplina, mês/ano, período, legenda e ocorrência.
- Congela três linhas e Nº/nome (`C4`); sem número congela o nome (`B4`).
- Nomes largos, células de códigos centralizadas, bordas, títulos legíveis e alturas
  ajustadas ao texto. Mantém os ajustes existentes de cabeçalhos e número; quando
  desabilitados explicitamente, preserva essa opção em vez de reativá-la silenciosamente.
- A4 paisagem, identificação repetida e área de impressão. Meses extensos têm
  quebras horizontais a cada dez ocorrências, evitando reduzir 62 aulas a uma página
  minúscula. Resumo ajusta largura à página e mantém altura livre.
- Writer OOXML mantém o stream do chamador aberto e propaga falhas; SAF/compartilhar
  continuam no caminho local existente. Sem fórmulas em células, macros ou proteção.

## Compatibilidade e escopo

CSV, TSV, cópia e prévia usam a matriz diária original, sem abas ou resumo novo.
Notas, Frequência agregada, Planos, Consolidado e Resumo anual continuam em sua
única aba `Noctua` e com os mesmos valores/formatos. A metadata é exclusiva da
projeção diária, não de todo `ExportModel.FREQUENCY`.

Não há Room/migração/contrato remoto novo, gravação de `export_rows`, envio de
arquivos à nuvem ou mudança de autenticação/OTP/autorização/fila. Tudo é local.
Não se executa bateria de sincronização ou SQL hospedado para essa alteração.

## Verificações locais já executadas

- Suíte JVM completa: 345 casos, 340 aprovados, zero falhas/erros e cinco condicionais
  hospedados não executados. Oito testes novos para a chamada mensal.
- Compilação da instrumentação Android aprovada; dois novos casos usam Room real,
  36 alunos fictícios, FJ com motivo, NR, nota zero e diário preservados.
- Reexecução focada dos oito casos mensais após ampliar fixtures de cabeçalho/número.
- Leitor independente `openpyxl 3.1.5`: nove XLSX novos / 36 abas (oito combinações de
  cabeçalho, Nº e política FJ + mês de 62 ocorrências); dados esperados especificados
  separadamente, incluindo vazios, horários, resumo, larguras, congelamento e impressão.
- Regressões independentes: 30 XLSX de modelos regulares, um diário anterior,
  48 apresentações/períodos e dois planos. Total: **90 XLSX**, além de CSV/TSV.
- O leitor geral passou a conferir **todas** as abas nas fixtures diárias; conserva
  a conferência célula a célula e a exigência de aba única nos demais modelos.
- A inspeção inicial do leitor novo comparava paperSize com string; openpyxl retorna
  inteiro. A asserção foi corrigida para A4 = 9, sem afrouxar o formato exigido.

Comandos reproduzíveis:

```sh
./gradlew --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest
python3 scripts/validate-spreadsheets.py app/build/exports-validation
python3 scripts/validate-spreadsheets.py app/build/attendance-export-validation
python3 scripts/validate-spreadsheets.py app/build/export-term-validation
python3 scripts/validate-lesson-plans.py
python3 scripts/validate-monthly-attendance.py
```

## CI aprovada e geração de APK paralelo

[CI 46326362220](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46326362220):
**SUCCESS**, código `8cfe0a87d953cf6130bb45e5058a2571c41f3262`, 4m16s.
Os artefatos foram baixados e conferidos, inclusive 19 códigos nativos de aprovação.

| Bateria | Aprovados | Falhos/erros | Ignorados/condicionais |
| --- | ---: | ---: | ---: |
| JVM completa | 340 | 0 | 5 |
| Android pertinente | 19 | 0 | 0 |
| Leitor independente, arquivos JVM | 90 XLSX | 0 | 0 |
| Leitor independente, arquivo Android | 1 XLSX / 36 alunos | 0 | 0 |

Os cinco condicionais JVM são H01–H04 e SupabaseLiveAuthTest hospedados: sem
credenciais/autorização nesta tarefa, não contabilizados como aprovados.
Android: dois testes novos + quatro PromptTwoRoom + três AcademicAuxiliaryCapture +
seis ExportLayout + um fluxo UI de Chamada + três fluxos UI dos modelos/períodos.
Confirma snapshot acadêmico/fila/controle, motivo FJ e reabertura do banco; leitura
independente adicional conferiu os 36 nomes/números únicos em todas as quatro abas.
Rede do AVD desligada; nenhuma prova de Supabase hospedado ou assinatura oficial.

[Evidência redigida](evidence/phase35/ci-46326362220.json).
[Artefato da CI](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46326362220/artifacts/15336516908),
ZIP SHA-256 `2ab5565317bcf087e28dfba3bc76ee3fb8733c2423a5d5e4dcf4d2de426369f2`.

Após esse gate, foi iniciada a geração pelo caminho **existente**
`android.yml → homologacao.yml`, execução
[46327002970](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46327002970).
A chamada direta do reutilizável retornou 404 (não registrado como workflow
independente), sem iniciar job. Corrigiu-se somente a lista de branches do chamador.

Commits publicados:

- `9daf5b7`: projeção/repartição/escritor, testes e leitores independentes.
- `8cfe0a8`: CI direcionada e permissão explícita da branch no reutilizável.
- `7052603`: encaminhamento pelo chamador existente, somente workflow.

O SHA `7052603c65d9432a381f7918f6d5264954d5306b` usado no APK difere do validado
somente em `.github/workflows/android.yml`. A árvore Git `app/` é idêntica:
`99704a205c104fec4436bf32672ff3f2ffb3a27e`.
Encaminha somente a chave pública de homologação; sem secrets: inherit, credenciais
Auth, assinatura permanente ou fallback de produção. O resultado do APK foi conferido após a conclusão do próprio job, incluindo
leitura do artefato baixado e verificação local com apksigner.

Microsoft Excel/LibreOffice com interface gráfica e impressora física ainda não
foram utilizados; leitura OOXML independente não deve ser apresentada como esses
ensaios manuais. A planilha de exemplo contém exclusivamente dados fictícios.

## Planilha fictícia para revisão

[Baixar/inspecionar XLSX de exemplo](evidence/phase35/chamada-ficticia.xlsx).
Arquivo exato extraído da CI: 6.557 bytes, SHA-256
`6d69f75493f6a54f77784ced4e0dbf04864b4ea0c669285c2de615f6e8e2ccea`.
Sem macros/fórmulas, somente fixtures fictícias. Abas: Out 2026, Nov 2026,
Dez 2026 e Resumo. Cabeçalhos congelados em C4.

| Aluno fictício | Out: 31/10 • 1º | Out: 31/10 • 2º | Nov: 02/11 • 1º | Nov: 02/11 • 2º | Nov: 03/11 • 1º |
| --- | --- | --- | --- | --- | --- |
| 1 Áurea | P | F | FJ | vazio | vazio |
| 2 Bento (matrícula em novembro) | vazio | vazio | F | vazio | vazio |
| 3 Caio (saída em outubro) | P | vazio | vazio | vazio | vazio |

O resumo de Áurea mostra cinco aulas elegíveis, três registros válidos, uma
presença, uma falta e uma FJ; dois não registrados. Na política padrão dessa
fixture, faltas efetivas = 2 e frequência = 33,33% na exibição (valor numérico
completo preservado). Dezembro não inventa ocorrências.

## Arquivos de implementação

- `export/AttendanceExportProjection.kt`: mantém a projeção diária e delega o resumo
  à regra existente; adiciona metadados de mês por ID de aula.
- `export/AttendanceWorkbookSheets.kt`: repartição imutável por mês e resumo.
- `export/ExportProjection.kt`: metadata efêmera opcional em ExportTable.
- `export/SpreadsheetWriter.kt`: pacote OOXML multiaba e apresentação/impressão
  exclusiva da chamada; mantém comportamento dos demais modelos.
- `AttendanceMonthlyXlsxTest.kt`, `AttendanceMonthlyInstrumentedTest.kt`: casos novos.
  Fixtures anteriores de PromptTwoProjection/ExportPresentation adaptadas para
  conferir todas as abas, sem alterar sua expectativa de CSV/TSV.
- `validate-monthly-attendance.py`, `validate-spreadsheets.py`: leitura independente.
- `attendance-export.yml` e `test-attendance-export.sh`: testes locais direcionados.
  `android.yml`/`homologacao.yml`: apenas autorização da nova branch no build paralelo.

Nenhum arquivo de Auth/OTP, Room, regras de domínio, repositório acadêmico, fila,
protocolo ou SQL foi alterado. Main e ambientes hospedados permanecem intocados.

## APK paralelo aprovado pelos gates locais

[Execução 46327002970](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46327002970):
**SUCCESS**, job de homologação em 5m43s. Os demais jobs (hospedados, SQL, H13 e
assinatura/atualização oficial) ficaram corretamente fora da modalidade selecionada.

[Baixar `noctua-homologacao-comercial-debug`](https://github.com/italocesarfr-sketch/CHATGPTCODEX/actions/runs/46327002970/artifacts/15336138100).
No GitHub autenticado, clique no artefato, extraia o ZIP e localize
`app-homologacao.apk`. Instale **somente em AVD novo**, sem substituir instalações.

| Identidade | Verificação |
| --- | --- |
| Source SHA | 7052603c65d9432a381f7918f6d5264954d5306b |
| applicationId | br.com.diariodeclasse.homologacao |
| Versão / código | 0.22.0-dev-e2-homologacao / 45 |
| Projeto exclusivo | sscexzxtqdcsqdlcytum; sem fallback |
| Tamanho | 13.069.390 bytes |
| SHA-256 do APK | e67bdd786aae8bd9a1a75c4934d1b9ef132dcecdd32758e96d0fee221a4410d9 |
| Certificado Android Debug SHA-256 | c90b9b626a3291892a460c7c5b0197e8fe636c73be58e71c307bdff11af62713 |
| Certificado permanente utilizado | Não |
| Launcher real no APK paralelo | Aprovado, 12,48s incluindo instalação, rede desligada |

A assinatura debug **difere** da homologação da Fase 3.4, conferida no relatório
45276808241. Não desinstalar/limpar aplicativos para forçar atualização; criar
outro AVD. Nenhum APK foi instalado nos dispositivos do proprietário.

As suítes Debug e Homologacao desse workflow tiveram **cada uma** 345 casos:
340 aprovados, zero falhas/erros e cinco condicionais hospedados não executados.
Essa compilação não substitui os 19 testes instrumentados da CI dedicada anterior.

[Identidade, hash e contagens](evidence/phase35/apk-46327002970.json). ZIP SHA-256:
`f0c4e468823a70907cf0527f5f9a1c1c5eb5ea801c1a405b059da40eef59df5d`.

## Revisão manual mínima e limitações

1. Abrir a planilha fictícia acima no leitor Excel escolhido: conferir as duas
   ocorrências de 31/10, FJ em novembro, vazios e abas mensais/Resumo; revisar a
   visualização de impressão. Não requer abrir o app ou autenticar em Supabase.
2. Se desejar testar o fluxo Android, usar o APK paralelo em **novo AVD**, somente
   dados fictícios e ambiente de homologação autorizado. Não atualizar versões
   existentes nem usar celular/conta com registros escolares reais nesta etapa.

Não foram feitos ensaios com base real, Microsoft Excel gráfico ou impressora.
Não se declara compatibilidade visual em todos os leitores ou liberação estável.
OTP, regras pedagógicas, banco/fila, contratos e ambientes hospedados permaneceram
inalterados; nenhuma implantação ou concessão de direitos foi executada.
