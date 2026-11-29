# Fase 3.5 — chamada diária XLSX em abas mensais

Referência: [Issue #3](https://github.com/italocesarfr-sketch/CHATGPTCODEX/issues/3).
Base preservada: `sync/academic-commercial-onboarding-034`, `140bc57`.
Branch exclusiva: `feature/attendance-monthly-xlsx-035`. Início: 29/11/2026.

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

## CI e APK — gates ainda pendentes neste checkpoint

O workflow específico `attendance-export.yml` executará JVM, leitores independentes
e 19 casos Android pertinentes em AVD novo, rede desligada: exportação mensal,
Room/backup/layout, compartilhamento/cancelamento e apresentação dos modelos/períodos.
O XLSX escrito no Android será lido por openpyxl após extração do AVD do próprio job.
Não instala/limpa AVD do proprietário e não usa Secrets de Auth ou de assinatura.

Somente após CI aprovada será gerado APK paralelo pelo workflow **existente**
`homologacao.yml`, com sua chave pública e validações de isolamento. A alteração
nesse workflow só inclui esta branch na lista permitida e na prova do launcher;
nenhum endpoint, Secret, chave privada ou caminho oficial foi alterado.

Microsoft Excel/LibreOffice com interface gráfica e impressora física ainda não
foram utilizados; leitura OOXML independente não deve ser apresentada como esses
ensaios manuais. A planilha de exemplo contém exclusivamente dados fictícios.
