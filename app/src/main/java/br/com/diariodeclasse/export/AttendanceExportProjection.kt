package br.com.diariodeclasse.export

import br.com.diariodeclasse.data.*
import br.com.diariodeclasse.reports.SchoolReports
import java.time.LocalDate
import java.time.YearMonth
import br.com.diariodeclasse.domain.SchoolRules
import br.com.diariodeclasse.reports.FrequencySummary
import java.time.format.DateTimeFormatter

/** Chamada por horário; usa o mesmo histórico elegível dos relatórios, sem gravar nada. */
object AttendanceExportProjection {
    fun build(data:DiarySnapshot,c:SchoolClass,start:String,end:String):ExportTable {
        val first=LocalDate.parse(start);val last=LocalDate.parse(end)
        require(first<=last && first.year==c.year && last.year==c.year) {"Informe um período válido dentro do ano letivo da turma."}
        require(data.classes.any{it.id==c.id})
        val included=ExportLayout.project(data,ExportLayout.rows(data,c.id)).filter{it.included}.mapNotNull{it.student?.id}.toSet()
        val students=data.currentRoster(c.id).filter{it.id in included}.sortedWith(compareBy<Student>{it.number}.thenBy{it.name}.thenBy{it.id})
        val reports=SchoolReports(data,c)
        val histories=students.associate{student->student.id to reports.attendanceHistory(student).filter{
            it.eligible && it.lesson.state=="REALIZADA" && it.lesson.date in start..end
        }.associateBy{it.lesson.id}}
        val lessons=histories.values.flatMap{it.values}.distinctBy{it.lesson.id}.sortedWith(
            compareBy<br.com.diariodeclasse.reports.AttendanceHistory>{it.lesson.date}.thenBy{it.lesson.ordinal}.thenBy{it.school.id}.thenBy{it.lesson.id})
        val date=DateTimeFormatter.ofPattern("dd/MM")
        val columns=listOf(ExportColumn("number","Nº da chamada"),ExportColumn("name","Nome completo"))+lessons.map{
            ExportColumn("lesson:${it.lesson.id}","${LocalDate.parse(it.lesson.date).format(date)} • ${it.lesson.ordinal}º horário"+
                if(it.school.id!=c.id) " • ${it.school.name} (origem)" else "")
        }
        val records=students.map{student->ExportRecord(student.id,listOf(ExportCell.number(student.number,NumberStyle.INTEGER),ExportCell.text(student.name))+lessons.map{
            histories.getValue(student.id)[it.lesson.id]?.mark?.takeIf{it in setOf("P","F","FJ")}?.let(ExportCell::text) ?: ExportCell.EMPTY
        })}
        val summaryColumns=listOf(ExportColumn("number","Nº da chamada"),ExportColumn("name","Nome completo"))+
            listOf("performed" to "Aulas realizadas elegíveis","valid" to "Registros válidos","present" to "Presenças",
                "absent" to "Faltas","justified" to "Faltas justificadas","effective" to "Faltas efetivas",
                "nr" to "Não registrados","percent" to "Frequência (%)").map{ExportColumn(it.first,it.second)}
        val summaryRecords=students.map{student->
            // The exact same eligible history as the daily matrix; the existing domain
            // function remains the only source of frequency mathematics, including FJ.
            val f=FrequencySummary.from(SchoolRules.frequency(start,end,histories.getValue(student.id).values.map{
                SchoolRules.AttendanceEntry(it.lesson.date,it.lesson.state,it.mark)
            },c.countJustified),c.countJustified)
            ExportRecord(student.id,listOf(ExportCell.number(student.number,NumberStyle.INTEGER),ExportCell.text(student.name))+
                listOf(f.performed,f.valid,f.present,f.absent,f.justified,f.effectiveAbsences,f.unregistered).map{ExportCell.number(it,NumberStyle.INTEGER)}+
                ExportCell.number(f.percent,NumberStyle.PERCENT))
        }
        val summary=ExportTable("Noctua • ${c.name} • ${c.subject} • ${c.year} • Resumo da chamada • $start a $end",
            ExportOptions(model=ExportModel.FREQUENCY,term=null),summaryColumns,summaryRecords)
        val workbook=AttendanceWorkbookLayout(c.name,c.subject,c.year,start,end,
            lessons.associate{"lesson:${it.lesson.id}" to YearMonth.from(LocalDate.parse(it.lesson.date))},summary,c.countJustified)
        return ExportTable("Noctua • ${c.name} • ${c.subject} • ${c.year} • Chamada • $start a $end",
            ExportOptions(model=ExportModel.FREQUENCY,term=null),columns,records,attendance=workbook)
    }
}
