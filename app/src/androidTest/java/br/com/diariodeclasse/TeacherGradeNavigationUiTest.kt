package br.com.diariodeclasse

import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import br.com.diariodeclasse.data.*
import br.com.diariodeclasse.ui.*
import br.com.diariodeclasse.ui.theme.NoctuaTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*

/** Calendar consumers preserve the complete real Room snapshot; no keyboard/test-clock mixing. */
class TeacherGradeNavigationUiTest {
    @get:Rule val compose=createComposeRule()
    private lateinit var app:DiaryApplication
    private lateinit var vm:DiaryViewModel
    private lateinit var root:View
    private val models=ViewModelStore()
    private val c=SchoolClass("ux-class-${newId()}",name="Turma Fictícia Produtividade",subject="História",year=2026)
    private val destination=c.copy(id="ux-destination-${newId()}",name="Destino Fictício")
    private val a=Activity("ux-activity-${newId()}",c.id,"Avaliação Fictícia",date="2026-10-31",term=4,maximum=10.0)
    private val students=(1..36).map{n->Student("ux-student-$n-${newId()}","ux-person-$n-${newId()}",c.id,
        when(n){1->"Zuleica Fictícia 01";2->"Áurea Fictícia 02";3->"Bento Fictício 03";else->"Estudante Fictício ${n.toString().padStart(2,'0')}"},n,"2026-01-01")}
    private var screen by mutableStateOf("attendance")
    private var month by mutableIntStateOf(10)
    private val gates=mutableListOf<CompletableDeferred<Unit>>()
    private fun id(n:Int)=students[n-1].id
    @Before fun setup() {
        app=ApplicationProvider.getApplicationContext();vm=DiaryViewModel(app);models.put("teacher-ux",vm)
        runBlocking {
            vm.awaitPendingWrites();app.repository.saveClass(c,"2026-01-01");app.repository.saveClass(destination,"2026-01-01")
            students.forEach{app.repository.saveStudent(it)};app.repository.saveActivity(a);app.repository.saveGrade(a.id,id(1),7.5)
            app.repository.setDayHours(c.id,"2026-10-31",1);app.repository.setDayHours(c.id,"2026-11-02",1)
            app.repository.mark(app.repository.dao.day(c.id,"2026-11-02").single().id,id(1),"FJ")
            app.repository.dao.save(LessonRecord("ux-journal-${a.id}",c.id,"2026-11-02","Diário Fictício","Conteúdo preservado"))
        }
        app.repository.db.openHelper.writableDatabase.execSQL("CREATE TABLE IF NOT EXISTS teacher_ux_audit(student TEXT,value REAL)")
        for(event in listOf("INSERT","UPDATE"))app.repository.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER ux_audit_$event AFTER $event ON grades WHEN NEW.activityId='${a.id}' BEGIN INSERT INTO teacher_ux_audit VALUES(NEW.studentId,NEW.value); END")
        compose.setContent {
            val data by vm.data.collectAsState();root=LocalView.current
            NoctuaTheme {Surface(Modifier.widthIn(max=360.dp).fillMaxSize().imePadding()) {
                when {
                    screen=="closed"->Text("Concluído")
                    !data.lessonRecords.any{it.classId==c.id}->Text("Carregando dados fictícios")
                    screen=="attendance"->CalendarScreen(vm,data,c,4,{}, {},month,{month=it})
                    else->ClassJournalArea(vm,data,c,4,{}, {},"Diário",{},null,{}, {},{it()})
                }
            }}
        }
        compose.waitUntil(10000){vm.data.value.lessonRecords.any{it.classId==c.id}}
    }
    private fun dropFailure(){for(event in listOf("INSERT","UPDATE"))app.repository.db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS ux_fail_$event")}
    @After fun clean() {
        gates.forEach{it.complete(Unit)}
        try{compose.runOnIdle{screen="closed"};compose.waitForIdle()}
        finally {
            // A failed UI assertion must not strand synthetic SQL triggers and
            // turn the next test into a misleading fixture collision.
            runBlocking{vm.awaitPendingWrites()};dropFailure();vm.retry();runBlocking{vm.awaitPendingWrites()}
            for(event in listOf("INSERT","UPDATE"))app.repository.db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS ux_audit_$event")
            app.repository.db.openHelper.writableDatabase.execSQL("DROP TABLE IF EXISTS teacher_ux_audit")
            models.clear()
            runBlocking {for(school in listOf(c,destination))if(app.repository.dao.schoolClass(school.id)!=null){val p=app.repository.previewClassDeletion(school.id);app.repository.deleteClass(p,p.confirmation)}}
        }
    }
    private fun audit():Int=app.repository.db.openHelper.readableDatabase.query("SELECT count(*) FROM teacher_ux_audit").use{it.moveToFirst();it.getInt(0)}
    @Test fun attendanceMonthNavigationUpdatesMarkersWithoutWritingSchoolData() {
        val before=runBlocking{app.backupManager.snapshot()};compose.runOnIdle{screen="attendance"}
        compose.onNodeWithTag("attendance-calendar-month-next").performClick();assertEquals(11,month)
        compose.onNodeWithTag("date-2026-11-02").assertContentDescriptionContains("chamada parcial",substring=true)
        compose.onNodeWithTag("attendance-calendar-month-next").performClick();assertEquals(12,month)
        compose.onNodeWithTag("attendance-calendar-month-previous").performClick();assertEquals(11,month)
        assertEquals(before,runBlocking{app.backupManager.snapshot()});assertEquals(0,audit())
    }
    @Test fun journalUsesTheSameArrowsAndKeepsItsRecordsUntouched() {
        val before=runBlocking{app.backupManager.snapshot()};compose.runOnIdle{screen="journal"}
        compose.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("journal-calendar-month-selector"))).performClick()
        compose.onNodeWithText("10 • outubro").performScrollTo().performClick()
        compose.onNodeWithTag("journal-calendar-month-next").performClick()
        compose.onNodeWithTag("date-2026-11-02").assertContentDescriptionContains("registro de aula",substring=true)
        compose.onNodeWithTag("journal-calendar-month-next").performClick();compose.onNodeWithTag("date-2026-12-01").assertContentDescriptionContains("sem registro de aula",substring=true)
        assertEquals(before,runBlocking{app.backupManager.snapshot()});assertEquals(0,audit())
    }
}
