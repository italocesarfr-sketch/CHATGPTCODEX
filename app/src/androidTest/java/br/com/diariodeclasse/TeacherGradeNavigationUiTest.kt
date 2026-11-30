package br.com.diariodeclasse

import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import br.com.diariodeclasse.data.*
import br.com.diariodeclasse.ui.*
import br.com.diariodeclasse.ui.theme.NoctuaTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** Real Room + existing autosave queue, synthetic accounts only, no remote requests. */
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
    private var screen by mutableStateOf("grades")
    private var month by mutableIntStateOf(10)
    private val gates=mutableListOf<CompletableDeferred<Unit>>()
    private fun id(n:Int)=students[n-1].id
    private fun field(n:Int)=compose.onNodeWithTag("grade-value-${id(n)}")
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
                    screen=="grades"->GradeScreen(vm,data,a,{}, {})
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
    private fun focus(n:Int){compose.onNodeWithTag("grades-list").performScrollToNode(hasTestTag("grade-value-${id(n)}"));field(n).performClick();focused(n)}
    private fun focused(n:Int) {
        try{compose.waitUntil(10000){runCatching{field(n).fetchSemanticsNode().config[SemanticsProperties.Focused]}.getOrDefault(false)}}
        catch(e:Throwable){shot("focus-$n-failed");throw e}
        field(n).assertIsFocused().assertIsDisplayed()
    }
    private fun settled(){compose.waitUntil(10000){!vm.saving.value}}
    private fun audit():Int=app.repository.db.openHelper.readableDatabase.query("SELECT count(*) FROM teacher_ux_audit").use{it.moveToFirst();it.getInt(0)}
    private fun grade(n:Int)=runBlocking{app.repository.dao.activityGrades(a.id).firstOrNull{it.studentId==id(n)}?.value}
    private fun shot(name:String){
        val folder=File(app.filesDir,"teacher-ux-screenshots").apply{mkdirs()}
        requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()).let{bitmap->File(folder,"$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()}
    }
    private fun trace(stage:String){File(app.filesDir,"teacher-ux-progress.txt").appendText("$stage\n")}
    private fun holdWrites()=CompletableDeferred<Unit>().also{gates+=it;vm.act{it.await()}}
    private fun chooseAlphabetical(){compose.onNodeWithTag("grades-list").performScrollToIndex(0);compose.onNodeWithText("Nº da chamada ▾").performClick();compose.onNodeWithText("Nome A–Z").performClick()}
    @Test fun thirtySixStudentsAdvanceWithImeScrollAndKeyboardWithoutDuplicateWrites() {
        focus(1)
        for(n in 1..36) {
            trace("36 students: editing position $n")
            val value=if(n==1)0.0 else n%10+0.5
            field(n).performTextReplacement(value.toString());field(n).performImeAction()
            trace("36 students: action sent at position $n")
            if(n<36) {
                focused(n+1)
                compose.waitUntil(10000){ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime())==true}
                if(n==1)shot("grade-next-keyboard")
            } else {settled();field(n).assertIsNotFocused();compose.waitUntil(10000){ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime())!=true}}
            assertEquals(value,grade(n)!!,0.0)
            trace("36 students: commit and focus confirmed at position $n")
        }
        assertEquals(36,audit());assertEquals(36,runBlocking{app.repository.dao.activityGrades(a.id).size})
        val file=File(app.filesDir,"teacher-ux-grade-reopen.txt")
        val reopened=DiaryDatabase.open(app,app.repository.db.openHelper.databaseName!!)
        try{assertEquals(36,runBlocking{reopened.dao().activityGrades(a.id).size});assertEquals(0.0,runBlocking{reopened.dao().activityGrades(a.id).single{it.studentId==id(1)}.value!!},0.0);file.writeText("36 fictitious grades persisted; zero preserved; no duplicate writes; reopened Room read passed.")}
        finally{reopened.close()}
    }
    @Test fun invalidDoesNotAdvanceAndDecimalZeroAndEmptyKeepTheirMeaning() {
        focus(1);field(1).performTextReplacement("99");field(1).performImeAction();field(1).assertIsFocused();assertEquals(7.5,grade(1)!!,0.0);assertEquals(0,audit())
        field(1).performTextReplacement("2,5");field(1).performImeAction();focused(2);assertEquals(2.5,grade(1)!!,0.0)
        field(2).performTextReplacement("0");field(2).performTextReplacement("");field(2).performImeAction();focused(3)
        assertNull(grade(2));assertEquals(3,audit());assertFalse(runBlocking{app.repository.dao.activityGrades(a.id).any{it.studentId==id(3)}})
    }
    @Test fun historicalReadOnlyStudentIsSkippedInTheDisplayedSequence() {
        runBlocking{app.repository.confirmRelocation(app.repository.previewRelocation(id(3),destination.id,null,"2026-11-02"))}
        compose.waitUntil(10000){vm.data.value.students.any{it.id==id(3)&&it.status=="Remanejado"}}
        compose.onNodeWithTag("grades-list").performScrollToIndex(0);compose.onNodeWithTag("show-relocated").performClick()
        val movements=runBlocking{app.backupManager.snapshot().relocations}
        focus(2);field(2).performTextReplacement("4");field(2).performImeAction();focused(4)
        assertNull(grade(3));assertEquals(movements,runBlocking{app.backupManager.snapshot().relocations})
    }
    @Test fun filteredAlphabeticalOrderUsesIdsAndTheLastVisibleStudentFinishes() {
        chooseAlphabetical();compose.onNodeWithTag("grades-list").performScrollToIndex(1)
        compose.onNodeWithTag("grade-search").performTextReplacement("FICTICIA");compose.onNodeWithTag("grade-search").performImeAction()
        focus(2);field(2).performTextReplacement("6");field(2).performImeAction();focused(1)
        field(1).performTextReplacement("3,5");field(1).performImeAction();settled();field(1).assertIsNotFocused()
        assertEquals(6.0,grade(2)!!,0.0);assertEquals(3.5,grade(1)!!,0.0);assertEquals(2,audit())
        assertEquals(listOf(1,2,3),runBlocking{app.repository.dao.roster(c.id)}.sortedBy{it.number}.take(3).map{it.number})
    }
    @Test fun filterChangedWhileSavingCannotStealFocusOrAddressAnotherStudent() {
        focus(1);val gate=holdWrites();field(1).performTextReplacement("4");field(1).performImeAction()
        compose.onNodeWithTag("grades-list").performScrollToIndex(1);compose.onNodeWithTag("grade-search").performTextReplacement("Áurea")
        gate.complete(Unit);settled();compose.waitForIdle();assertEquals(4.0,grade(1)!!,0.0);assertNull(grade(2))
        compose.onNodeWithTag("grade-search").assertIsFocused();assertEquals(1,audit())
    }
    @Test fun orderChangedWhileSavingCancelsTheOldTarget() {
        focus(1);val gate=holdWrites();field(1).performTextReplacement("4");field(1).performImeAction();chooseAlphabetical()
        gate.complete(Unit);settled();compose.waitForIdle();assertEquals(4.0,grade(1)!!,0.0);assertNull(grade(2));assertEquals(1,audit())
        compose.onAllNodes(hasTestTag("grade-value-${id(2)}") and isFocused()).assertCountEquals(0)
    }
    @Test fun physicalEnterUsesTheSameConfirmedNavigation() {
        focus(1);field(1).performTextReplacement("5.25")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_ENTER)
        focused(2);assertEquals(5.25,grade(1)!!,0.0);assertEquals(1,audit())
    }
    @Test fun failedSameValueWriteBlocksEvenIfAnotherCommandClearsTheGlobalError() {
        for(event in listOf("INSERT","UPDATE"))app.repository.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER ux_fail_$event BEFORE $event ON grades WHEN NEW.activityId='${a.id}' BEGIN SELECT RAISE(ABORT,'Synthetic grade failure'); END")
        focus(1);field(1).performTextReplacement("x");field(1).performTextReplacement("7,5");settled()
        compose.waitUntil(10000){vm.gradeSaves.latest(a.id,id(1))?.status==GradeSaveState.FAILED}
        vm.act{};runBlocking{vm.awaitPendingWrites()};assertNull(vm.error.value)
        field(1).performImeAction();compose.waitUntil(10000){compose.onAllNodesWithText("Falha ao salvar. Edite a nota para tentar novamente.").fetchSemanticsNodes().isNotEmpty()}
        field(1).assertIsFocused();assertEquals(7.5,grade(1)!!,0.0);assertEquals(0,audit());shot("grade-save-failure")
        dropFailure();vm.retry();runBlocking{vm.awaitPendingWrites()}
        field(1).performImeAction();focused(2);assertEquals(1,audit())
    }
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
