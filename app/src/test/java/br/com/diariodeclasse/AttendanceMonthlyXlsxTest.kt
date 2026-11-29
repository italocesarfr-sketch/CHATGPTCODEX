package br.com.diariodeclasse

import br.com.diariodeclasse.data.*
import br.com.diariodeclasse.export.*
import br.com.diariodeclasse.backup.*
import br.com.diariodeclasse.reports.SchoolReports
import kotlinx.serialization.json.*
import org.junit.Test
import org.junit.Assert.*
import java.io.*
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class AttendanceMonthlyXlsxTest {
    private val c=SchoolClass("monthly-class",name="Turma Fictícia 1º K [A/B]",subject="História",year=2026)
    private val a=Student("monthly-a","person-a",c.id,"Áurea Fictícia",1,"2026-01-01")
    private val b=a.copy(id="monthly-b",personId="person-b",name="Bento Fictício",number=2,joined="2026-11-01")
    private val t=a.copy(id="monthly-t",personId="person-t",name="Caio Fictício",number=3,left="2026-10-31",status="Transferido")
    private fun data():DiarySnapshot {
        val lessons=listOf(Lesson("o1",c.id,"2026-10-31",1,"REALIZADA"),Lesson("o2",c.id,"2026-10-31",2,"REALIZADA"),
            Lesson("n1",c.id,"2026-11-02",1,"REALIZADA"),Lesson("n2",c.id,"2026-11-02",2,"REALIZADA"),Lesson("n3",c.id,"2026-11-03",1,"REALIZADA"))
        return DiarySnapshot(classes=listOf(c),students=listOf(t,b,a),terms=listOf(Term(c.id,4,"2026-10-01","2026-12-31")),
            lessons=lessons+lessons.last().copy(id="cancel",state="CANCELADA")+lessons.last().copy(id="planned",state="PREVISTA"),
            marks=listOf(Attendance("o1",a.id,"P"),Attendance("o2",a.id,"F"),Attendance("n1",a.id,"FJ","Atestado médico"),Attendance("n2",a.id,"NR"),
                Attendance("n1",b.id,"F"),Attendance("o1",t.id,"P"),Attendance("n1",t.id,"F")))
    }
    private fun table(d:DiarySnapshot=data(),p:SpreadsheetPreferences=SpreadsheetPreferences())=ExportPresentation.build(d,d.classes.single(),4,SpreadsheetKind.ATTENDANCE,p)
    private fun parts(t:ExportTable):Map<String,String> {
        val bytes=ByteArrayOutputStream().also{SpreadsheetWriter.xlsx(t,it)}.toByteArray();val parts=linkedMapOf<String,String>()
        ZipInputStream(bytes.inputStream()).use{z->while(true){val e=z.nextEntry?:break;parts[e.name]=z.readBytes().toString(Charsets.UTF_8)}}
        parts.values.forEach{DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it.byteInputStream())};return parts
    }
    @Test fun monthPartitionKeepsOccurrencesAndExplicitBlankAndCancelledSemantics() {
        val s=AttendanceWorkbookSheets.build(table())
        assertEquals(listOf("Out 2026","Nov 2026","Dez 2026","Resumo"),s.map{it.name})
        assertEquals(listOf("number","name","lesson:o1","lesson:o2"),s[0].table.columns.map{it.key})
        assertEquals(listOf("number","name","lesson:n1","lesson:n2","lesson:n3"),s[1].table.columns.map{it.key})
        assertEquals(listOf("FJ",null,null),s[1].table.records[0].cells.drop(2).map{it.text})
        assertTrue(s[0].table.records[1].cells.drop(2).all{it==ExportCell.EMPTY})
        assertTrue(s[1].table.records[2].cells.drop(2).all{it==ExportCell.EMPTY})
        assertEquals(2,s[2].table.columns.size);assertTrue(s[2].legend.contains("Sem aulas"))
    }
    @Test fun summaryDelegatesToExistingFrequencyAndRetainsJustifiedPolicy() {
        for(policy in listOf(true,false)) {
            val d=data().let{it.copy(classes=listOf(c.copy(countJustified=policy)))};val summary=AttendanceWorkbookSheets.build(table(d)).last().table
            for(student in listOf(a,b,t)) {
                val expected=SchoolReports(d,d.classes.single()).student(student,4).attendance!!
                val cells=summary.records.single{it.enrollmentId==student.id}.cells.drop(2)
                assertEquals(listOf(expected.performed,expected.valid,expected.present,expected.absent,expected.justified,expected.effectiveAbsences,expected.unregistered).map{it.toDouble()},cells.take(7).map{it.number})
                assertEquals(expected.percent,cells.last().number)
            }
        }
    }
    @Test fun customRangeAndCalendarBoundariesDoNotLeakLessonsFromOtherMonths() {
        val t=table(p=SpreadsheetPreferences(customRange=true,start="2026-11-02",end="2026-11-02"))
        val sheets=AttendanceWorkbookSheets.build(t)
        assertEquals(listOf("Nov 2026","Resumo"),sheets.map{it.name});assertEquals(4,sheets.first().table.columns.size)
        val annual=AttendanceWorkbookSheets.build(table(p=SpreadsheetPreferences(customRange=true,start="2026-01-01",end="2026-12-31")))
        assertEquals(13,annual.size);assertEquals(12,annual.dropLast(1).map{it.name}.distinct().size)
    }
    @Test fun headerAndNumberPreferencesDoNotChangeTheFlatClipboardOrData() {
        val d=data();val before=ClassLifecycle.fingerprint(d)
        for(headers in listOf(true,false))for(number in listOf(true,false)) {
            val t=table(p=SpreadsheetPreferences(headers=headers,callNumber=number))
            assertEquals(t.records.map{it.cells},if(headers)t.rows().drop(2)else t.rows())
            for(s in AttendanceWorkbookSheets.build(t))assertEquals(number,s.table.columns.any{it.key=="number"})
            assertEquals(before,ClassLifecycle.fingerprint(d));parts(t)
        }
    }
    @Test fun historicalOriginsSurviveClassDeletionAndKeepSeparateSourceOccurrences() {
        val source=BackupCodec.json.decodeFromString<BackupSnapshot>(javaClass.classLoader!!.getResourceAsStream("history-deletion.json")!!.bufferedReader().use{it.readText()}).diarySnapshot()
        val school=source.classes.single{it.id=="history-h"};val after=ClassLifecycle.without(ClassLifecycle.without(source,"history-x"),"history-g")
        val a=AttendanceExportProjection.build(source,school,"2026-01-01","2026-12-31")
        val b=AttendanceExportProjection.build(after,school,"2026-01-01","2026-12-31")
        assertEquals(AttendanceWorkbookSheets.build(a),AttendanceWorkbookSheets.build(b));assertTrue(a.columns.any{it.label.contains("(origem)")})
        assertEquals(a.columns.map{it.key}.distinct().size,a.columns.size);parts(b)
    }
    @Test fun longMonthHasPrintBreaksAndMoreThanAlphabetColumnsWithoutOoxmlDamage() {
        val lessons=(1..31).flatMap{day->(1..2).map{n->Lesson("dense-$day-$n",c.id,LocalDate.of(2026,10,day).toString(),n,"REALIZADA")}}
        val t=table(data().copy(lessons=lessons,marks=emptyList()));val p=parts(t)
        assertTrue(p.getValue("xl/worksheets/sheet1.xml").contains("BL"));assertTrue(p.getValue("xl/worksheets/sheet1.xml").contains("<colBreaks count=\"6\""))
        assertTrue(p.getValue("xl/workbook.xml").contains("_xlnm.Print_Titles"));assertTrue(p.getValue("xl/workbook.xml").contains("Out 2026"))
    }
    @Test fun streamOwnershipAndFailurePropagationAreRetainedAcrossMultipleSheets() {
        var closed=false;val stream=object:ByteArrayOutputStream(){override fun close(){closed=true;super.close()}}
        SpreadsheetWriter.xlsx(table(),stream);assertFalse(closed)
        try{SpreadsheetWriter.xlsx(table(),object:OutputStream(){override fun write(b:Int){throw IOException("Synthetic failure")}});fail()}catch(_:IOException){}
    }
    @Test fun generateMonthlyFictionalWorkbooksForAnIndependentReader() {
        val folder=File("build/monthly-attendance-validation").apply{mkdirs()}
        val cases=buildJsonArray {
            for(policy in listOf(true,false))for(headers in listOf(true,false))for(number in listOf(true,false)) {
                val d=data().copy(classes=listOf(c.copy(countJustified=policy)));val p=SpreadsheetPreferences(headers=headers,callNumber=number);val t=table(d,p)
                val name="chamada-${if(policy)"fj-conta"else"fj-abonada"}-${if(headers)"com-cabecalho"else"dados"}-${if(number)"com-numero"else"sem-numero"}"
                File(folder,"$name.xlsx").outputStream().use{SpreadsheetWriter.xlsx(t,it)}
                File(folder,"$name.csv").outputStream().use{SpreadsheetWriter.csv(t,it)};File(folder,"$name.tsv").writeText(SpreadsheetWriter.clipboard(t))
                add(buildJsonObject{put("name",name);put("headers",headers);put("number",number);put("countJustified",policy)})
            }
        };File(folder,"cases.json").writeText(cases.toString())
        val dense=(1..31).flatMap{day->(1..2).map{n->Lesson("dense-$day-$n",c.id,LocalDate.of(2026,10,day).toString(),n,"REALIZADA")}}
        File(folder,"chamada-mes-62-aulas.xlsx").outputStream().use{SpreadsheetWriter.xlsx(table(data().copy(lessons=dense,marks=emptyList())),it)}
    }
}
