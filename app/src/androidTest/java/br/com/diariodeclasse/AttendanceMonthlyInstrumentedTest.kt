package br.com.diariodeclasse

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import br.com.diariodeclasse.data.*
import br.com.diariodeclasse.export.*
import br.com.diariodeclasse.sync.academic.AcademicStore
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.File
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Room + actual local XLSX/SAF bytes; no session, server or academic mutation on export. */
class AttendanceMonthlyInstrumentedTest {
    private val context=ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db:DiaryDatabase
    private lateinit var name:String
    private val repo get()=DiaryRepository(db)
    private val store get()=AcademicStore(db,"11111111-1111-4111-8111-111111111111")
    private val c=SchoolClass("month-room",name="Turma Fictícia Mensal",subject="História",year=2026)
    @Before fun setup():Unit=runBlocking {
        name="month-${newId()}.db";db=DiaryDatabase.open(context,name);assertTrue(store.prepareCommercialBootstrap())
        repo.saveClass(c,"2026-01-01")
        (1..36).forEach{repo.saveStudent(Student("month-$it","person-$it",c.id,"Estudante Fictício $it",it,"2026-01-01"))}
        repo.setDayHours(c.id,"2026-10-31",2);repo.setDayHours(c.id,"2026-11-02",2)
        val october=repo.dao.day(c.id,"2026-10-31");val november=repo.dao.day(c.id,"2026-11-02")
        repo.mark(october[0].id,"month-1","P");repo.mark(october[1].id,"month-1","F")
        repo.mark(november[0].id,"month-1","FJ")
        repo.setJustification(repo.dao.attendance(november[0].id).single(),"Atestado médico")
        repo.mark(november[1].id,"month-1","NR")
        repo.dao.save(Activity("month-activity",c.id,"Atividade Fictícia",date="2026-10-31",term=4,maximum=5.0))
        repo.dao.save(Grade("month-activity","month-1",0.0))
        repo.dao.save(LessonRecord("month-journal",c.id,"2026-10-31","Diário Fictício","Conteúdo preservado"))
    }
    @After fun close(){db.close();context.deleteDatabase(name)}
    @Test fun monthlyFilePreservesAcademicSnapshotQueuesReasonsAndDatabaseReopen():Unit=runBlocking {
        val before=ClassLifecycle.snapshot(repo.readSnapshot());val states=store.dao.states();val control=store.dao.control();val pending=store.dao.pendingHeaders()
        val table=ExportPresentation.build(repo.readSnapshot(),c,4,SpreadsheetKind.ATTENDANCE,SpreadsheetPreferences())
        val file=ExportFiles.prepare(context.cacheDir,table,ExportFormat.XLSX)
        val parts=linkedMapOf<String,String>();ZipInputStream(file.inputStream()).use{z->while(true){val e=z.nextEntry?:break;parts[e.name]=z.readBytes().toString(Charsets.UTF_8)}}
        assertEquals(4,parts.keys.count{it.startsWith("xl/worksheets/")})
        parts.values.forEach{DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it.byteInputStream())}
        assertTrue(parts.getValue("xl/workbook.xml").contains("Out 2026"));assertTrue(parts.getValue("xl/workbook.xml").contains("Resumo"))
        file.copyTo(File(context.filesDir,"phase35-monthly.xlsx"),overwrite=true);file.delete()
        assertEquals(before,ClassLifecycle.snapshot(repo.readSnapshot()));assertEquals(states,store.dao.states())
        assertEquals(control,store.dao.control());assertEquals(pending,store.dao.pendingHeaders());assertTrue(repo.dao.exportRows(c.id).isEmpty())
        db.close();db=DiaryDatabase.open(context,name)
        assertEquals(before,ClassLifecycle.snapshot(repo.readSnapshot()))
        assertEquals("Atestado médico",repo.dao.attendance(repo.dao.day(c.id,"2026-11-02")[0].id).single().reason)
    }
    @Test fun monthlyShareContentUriIsLocalAndDoesNotChangeAcademicOrSyncRecords():Unit=runBlocking {
        val before=ClassLifecycle.snapshot(repo.readSnapshot());val states=store.dao.states()
        val table=AttendanceExportProjection.build(repo.readSnapshot(),c,"2026-10-01","2026-11-30")
        val file=SpreadsheetShare.prepare(context,table);val intent=SpreadsheetShare.intent(context,file)
        val uri=requireNotNull(intent.clipData).getItemAt(0).uri
        context.contentResolver.openInputStream(uri)!!.use{input->ZipInputStream(input).use{assertNotNull(it.nextEntry)}}
        assertEquals(before,ClassLifecycle.snapshot(repo.readSnapshot()));assertEquals(states,store.dao.states());file.delete()
    }
}
