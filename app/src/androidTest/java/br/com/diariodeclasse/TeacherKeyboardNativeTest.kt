package br.com.diariodeclasse

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.View
import android.view.accessibility.AccessibilityWindowInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import br.com.diariodeclasse.data.*
import br.com.diariodeclasse.ui.*
import br.com.diariodeclasse.ui.theme.NoctuaTheme
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import java.io.File

/** Same two long keyboard scenarios, real Android frames/IME/accessibility.
 * Reuses the established native executor, with no Compose test clock installed.
 * No manual scrolling after the first pupil, no DAO shortcut to trigger Next.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class TeacherKeyboardNativeTest {
    @get:Rule val ui=CommercialNativeUiRule()
    private val instrument get()=InstrumentationRegistry.getInstrumentation()
    private lateinit var app:DiaryApplication
    private lateinit var vm:DiaryViewModel
    private lateinit var root:View
    private val models=ViewModelStore()
    private val c=SchoolClass("ux-native-class-${newId()}",name="Turma Fictícia Teclado",subject="História",year=2026)
    private val a=Activity("ux-native-activity-${newId()}",c.id,"Avaliação Fictícia",date="2026-10-31",term=4,maximum=10.0)
    private val students=(1..36).map{n->Student("ux-native-student-$n-${newId()}","ux-native-person-$n-${newId()}",c.id,
        when(n){1->"Zuleica Fictícia 01";2->"Áurea Fictícia 02";3->"Bento Fictício 03";else->"Estudante Fictício ${n.toString().padStart(2,'0')}"},n,"2026-01-01")}
    private fun id(n:Int)=students[n-1].id
    private fun field(n:Int)="grade-value-${id(n)}"
    @Before fun setup() {
        app=ApplicationProvider.getApplicationContext();vm=DiaryViewModel(app);models.put("teacher-native",vm)
        runBlocking {
            vm.awaitPendingWrites();app.repository.saveClass(c,"2026-01-01")
            students.forEach{app.repository.saveStudent(it)};app.repository.saveActivity(a);app.repository.saveGrade(a.id,id(1),7.5)
        }
        app.repository.db.openHelper.writableDatabase.execSQL("CREATE TABLE teacher_native_audit(student TEXT,value REAL)")
        for(event in listOf("INSERT","UPDATE"))app.repository.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER ux_native_$event AFTER $event ON grades WHEN NEW.activityId='${a.id}' BEGIN INSERT INTO teacher_native_audit VALUES(NEW.studentId,NEW.value); END")
        val activity=ui.activity
        instrument.runOnMainSync{activity.setContent {
            val data by vm.data.collectAsState();root=LocalView.current
            // MainActivity's actual edge-to-edge window, with the same system/IME
            // inset handling as DiaryApp. A plain test ComponentActivity can pan
            // instead of delivering those insets and conceal a focused field.
            NoctuaTheme {Surface(Modifier.widthIn(max=360.dp).fillMaxSize().systemBarsPadding().imePadding().semantics{testTagsAsResourceId=true}) {
                if(data.students.count{it.classId==c.id}==36)GradeScreen(vm,data,a,{}, {})else Text("Carregando fixture")
            }}
        }}
        ui.waitUntil(10000){ui.exists("grades-list")}
    }
    @After fun cleanup() {
        val activity=ui.activity
        try{shot("grade-native-last-view");instrument.runOnMainSync{activity.setContent{Text("Concluído")}};instrument.waitForIdleSync()}
        finally {
            runBlocking{vm.awaitPendingWrites()}
            for(event in listOf("INSERT","UPDATE"))app.repository.db.openHelper.writableDatabase.execSQL("DROP TRIGGER IF EXISTS ux_native_$event")
            app.repository.db.openHelper.writableDatabase.execSQL("DROP TABLE IF EXISTS teacher_native_audit")
            models.clear()
            runBlocking{if(app.repository.dao.schoolClass(c.id)!=null){val p=app.repository.previewClassDeletion(c.id);app.repository.deleteClass(p,p.confirmation)}}
        }
    }
    private fun grade(n:Int)=runBlocking{app.repository.dao.activityGrades(a.id).firstOrNull{it.studentId==id(n)}?.value}
    private fun audit()=app.repository.db.openHelper.readableDatabase.query("SELECT count(*) FROM teacher_native_audit").use{it.moveToFirst();it.getInt(0)}
    private fun keyboardVisible():Boolean {
        var visible=false;instrument.runOnMainSync{visible=ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime())==true};return visible
    }
    private fun focused(n:Int) {
        ui.waitUntil(10000){ui.exists(field(n))&&ui.focused(field(n))&&ui.visible(field(n))}
        assertTrue(ui.focused(field(n)))
        ui.waitUntil(10000){keyboardVisible()}
        val ime=Rect()
        ui.waitUntil(10000){instrument.uiAutomation.windows.firstOrNull{it.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD}?.let{it.getBoundsInScreen(ime);true}==true}
        ui.waitUntil(10000){instrument.uiAutomation.windows.firstOrNull{it.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD}?.let{it.getBoundsInScreen(ime);ui.bounds(field(n)).bottom<=ime.top}==true}
        assertTrue("Focused field must be fully above the real IME",ui.bounds(field(n)).bottom<=ime.top)
    }
    private fun shot(name:String){
        val folder=File(app.filesDir,"teacher-ux-screenshots").apply{mkdirs()}
        requireNotNull(instrument.uiAutomation.takeScreenshot()).let{bitmap->File(folder,"$name.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()}
    }
    private fun trace(stage:String){File(app.filesDir,"teacher-ux-progress-native.txt").appendText("$stage\n")}
    @Test fun thirtySixStudentsAdvanceWithImeScrollAndKeyboardWithoutDuplicateWrites() {
        ui.scrollTo(field(1));ui.click(field(1));focused(1)
        for(n in 1..36) {
            trace("editing position $n")
            val value=if(n==1)0.0 else n%10+0.5
            ui.replaceText(field(n),value.toString());ui.imeAction(field(n))
            if(n<36){focused(n+1);if(n==1)shot("grade-next-keyboard")}
            else ui.waitUntil(10000){!vm.saving.value&&!ui.focused(field(n))&&!keyboardVisible()}
            assertEquals(value,grade(n)!!,0.0);trace("commit and focus confirmed at position $n")
        }
        assertEquals(36,audit());assertEquals(36,runBlocking{app.repository.dao.activityGrades(a.id).size})
        val reopened=DiaryDatabase.open(app,app.repository.db.openHelper.databaseName!!)
        try {
            val grades=runBlocking{reopened.dao().activityGrades(a.id)}
            assertEquals(students.map{it.id}.toSet(),grades.map{it.studentId}.toSet())
            for(n in 1..36)assertEquals(if(n==1)0.0 else n%10+0.5,grades.single{it.studentId==id(n)}.value!!,0.0)
            File(app.filesDir,"teacher-ux-grade-reopen.txt").writeText("36 fictitious grades persisted; exact student IDs and values; zero preserved; 36 SQL writes; reopened Room passed; real native IME verified.")
        }finally{reopened.close()}
        shot("grade-last-done")
    }
    @Test fun filteredAlphabeticalOrderUsesIdsAndTheLastVisibleStudentFinishes() {
        trace("filtered: opening order")
        ui.clickText("Nº da chamada ▾");ui.clickText("Nome A–Z")
        ui.waitUntil(10000){ui.textExists("Nome A–Z ▾")&&!ui.textExists("Nome A–Z")}
        trace("filtered: order committed; recovering search header")
        // Accessibility focus on the dropdown anchor may scroll that header to
        // the top, disposing the preceding search item. Restore its visibility.
        ui.scrollTo("grade-search",backwards=true);ui.click("grade-search")
        ui.replaceText("grade-search","FICTICIA")
        trace("filtered: query entered")
        ui.scrollTo(field(2));ui.click(field(2));focused(2)
        ui.replaceText(field(2),"6");ui.imeAction(field(2));focused(1)
        trace("filtered: next followed alphabetical IDs")
        ui.replaceText(field(1),"3,5");ui.imeAction(field(1))
        ui.waitUntil(10000){!vm.saving.value&&!ui.focused(field(1))&&!keyboardVisible()}
        assertEquals(6.0,grade(2)!!,0.0);assertEquals(3.5,grade(1)!!,0.0);assertEquals(2,audit())
        assertEquals(listOf(1,2,3),runBlocking{app.repository.dao.roster(c.id)}.sortedBy{it.number}.take(3).map{it.number})
        shot("grade-filter-last-done")
        trace("filtered: exact values, numbers, writes and Done confirmed")
    }
}
