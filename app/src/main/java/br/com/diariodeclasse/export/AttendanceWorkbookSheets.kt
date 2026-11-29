package br.com.diariodeclasse.export

import java.time.LocalDate
import java.time.YearMonth

internal data class SpreadsheetSheet(val name:String,val table:ExportTable,val calendar:Boolean=false,
    val summary:Boolean=false,val legend:String="") {
    fun rows():List<List<ExportCell>> {
        if(!calendar)return table.rows()
        if(!table.options.headers)return table.records.map{it.cells}
        fun line(text:String)=List(table.columns.size){if(it==0)ExportCell.text(text)else ExportCell.EMPTY}
        return listOf(line(table.title),line(legend),table.columns.map{ExportCell.text(it.label)})+table.records.map{it.cells}
    }
}

/** Partitions the existing matrix by occurrence identity; never infers a date from its label. */
internal object AttendanceWorkbookSheets {
    private val short=listOf("Jan","Fev","Mar","Abr","Mai","Jun","Jul","Ago","Set","Out","Nov","Dez")
    private val full=listOf("Janeiro","Fevereiro","Março","Abril","Maio","Junho","Julho","Agosto","Setembro","Outubro","Novembro","Dezembro")
    fun build(source:ExportTable):List<SpreadsheetSheet> {
        val a=source.attendance ?: return listOf(SpreadsheetSheet("Noctua",source))
        val first=YearMonth.from(LocalDate.parse(a.start));val last=YearMonth.from(LocalDate.parse(a.end))
        val sheets=mutableListOf<SpreadsheetSheet>();var month=first
        val legend="Período: ${a.start} a ${a.end}. P = presença • F = falta • FJ = falta justificada • Vazio = sem lançamento ou fora da matrícula."
        while(month<=last) {
            val selected=source.columns.indices.filter{source.columns[it].key in setOf("number","name")||a.lessonMonths[source.columns[it].key]==month}
            val hasLessons=selected.any{source.columns[it].key.startsWith("lesson:")}
            val table=source.copy(title="Noctua • ${a.className} • ${a.subject} • ${full[month.monthValue-1]} de ${month.year}",
                columns=selected.map{source.columns[it]},records=source.records.map{row->row.copy(cells=selected.map{row.cells[it]})},attendance=null)
            sheets+=SpreadsheetSheet("${short[month.monthValue-1]} ${month.year}",table,calendar=true,
                legend=legend+if(hasLessons) " Cada coluna representa uma ocorrência de aula." else " Sem aulas realizadas elegíveis neste mês.")
            month=month.plusMonths(1)
        }
        val indices=a.summary.columns.indices.filter{source.options.callNumber||a.summary.columns[it].key!="number"}
        val summary=a.summary.copy(options=a.summary.options.copy(headers=source.options.headers,callNumber=source.options.callNumber),
            columns=indices.map{a.summary.columns[it]},records=a.summary.records.map{r->r.copy(cells=indices.map{r.cells[it]})},attendance=null)
        sheets+=SpreadsheetSheet("Resumo",summary,calendar=true,summary=true,
            legend="Período: ${a.start} a ${a.end}. Totais pelas regras existentes. FJ ${if(a.countJustified)"contabilizada"else"não contabilizada"} como falta efetiva.")
        return sheets
    }
}
