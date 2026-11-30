package br.com.diariodeclasse.ui

import br.com.diariodeclasse.ui.theme.NoctuaSpace
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.coroutines.resume
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.com.diariodeclasse.data.*

private data class GradeNavigationContext(val activityId:String,val classId:String,val date:String,val maximum:Double,
    val query:String,val order:String,val relocated:Boolean,val rows:List<Pair<String,Boolean>>)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun GradeScreen(vm: DiaryViewModel, data: DiarySnapshot, a: Activity, edit: () -> Unit, deleted: () -> Unit, dirty: (Boolean) -> Unit = {}) {
    val focus=LocalFocusManager.current
    var showRelocated by rememberSaveable(a.id) {mutableStateOf(false)}
    var query by rememberSaveable(a.id) { mutableStateOf("") }
    var orderName by rememberSaveable(a.id) { mutableStateOf(GradeRosterOrder.NUMBER.name) }
    val students=GradeRoster.select(data.currentRoster(a.classId,showRelocated).filter{it.enrolled(a.date)},query,GradeRosterOrder.valueOf(orderName))
    val list=rememberLazyListState()
    val keyboard=LocalSoftwareKeyboardController.current
    val view=LocalView.current
    val scope=rememberCoroutineScope()
    val requesters=remember(a.id){mutableMapOf<String,FocusRequester>()}
    val visibility=remember(a.id){mutableMapOf<String,BringIntoViewRequester>()}
    var focusedId by remember(a.id){mutableStateOf<String?>(null)}
    var focusEpoch by remember(a.id){mutableLongStateOf(0)}
    var advancingFrom by remember(a.id){mutableStateOf<String?>(null)}
    var completed by remember(a.id){mutableStateOf<String?>(null)}
    var navigationErrors by remember(a.id){mutableStateOf(mapOf<String,String>())}
    val saveError by vm.error.collectAsState()
    val saving by vm.saving.collectAsState()
    val context=GradeNavigationContext(a.id,a.classId,a.date,a.maximum,query,orderName,showRelocated,students.map{it.id to (it.status!="Remanejado")})
    val currentContext by rememberUpdatedState(context)
    val currentStudents by rememberUpdatedState(students)
    // Lazy layout can publish visible items during its measure pass. Focus and
    // bring-into-view must run on the next Android UI turn, outside that pass;
    // a frame-clock callback alone does not guarantee this (including in tests).
    suspend fun afterLayout()=suspendCancellableCoroutine<Unit>{continuation->
        val posted=Runnable{if(continuation.isActive)continuation.resume(Unit)}
        view.post(posted)
        continuation.invokeOnCancellation{view.removeCallbacks(posted)}
    }
    fun advance(id:String,text:String,editVersion:Long,currentDraft:()->Pair<String,Long>) {
        val input=gradeInputValue(text,a.maximum)
        if(!input.valid||advancingFrom!=null||focusedId!=id)return
        val originalContext=context;val originalFocus=focusEpoch
        val ticket=vm.gradeSaves.latest(a.id,id)
        fun unchanged()=currentContext==originalContext&&query==originalContext.query&&orderName==originalContext.order&&showRelocated==originalContext.relocated&&
            currentDraft()==(text to editVersion)&&vm.gradeSaves.latest(a.id,id)===ticket
        advancingFrom=id;navigationErrors=navigationErrors-id
        scope.launch {
            try {
                // Barrier observes the existing queue; it never saves the grade again.
                vm.awaitPendingWrites()
                if(!unchanged()||focusEpoch!=originalFocus||focusedId!=id)return@launch
                if(vm.error.value!=null||ticket?.status==GradeSaveState.FAILED) {
                    navigationErrors=navigationErrors+(id to (vm.error.value ?: "Falha ao salvar. Edite a nota para tentar novamente."));return@launch
                }
                if(ticket!=null&&ticket.status!=GradeSaveState.COMMITTED) {
                    navigationErrors=navigationErrors+(id to "Lançamento ainda não confirmado. Confira a nota antes de continuar.");return@launch
                }
                val persisted=withContext(Dispatchers.IO){vm.repository.dao.activityGrades(a.id).firstOrNull{it.studentId==id}?.value}
                if(!unchanged()||focusEpoch!=originalFocus||focusedId!=id)return@launch
                if(persisted!=input.value) {
                    navigationErrors=navigationErrors+(id to "O lançamento mudou. Confira a nota antes de continuar.");return@launch
                }
                val next=nextEditableGrade(currentStudents,id)
                if(next==null){completed=id;focus.clearFocus();keyboard?.hide();return@launch}
                // Four stable header items precede the student rows. Recheck after
                // scroll/layout: a filter, reorder or manual focus cancels this request.
                list.scrollToItem(4+currentStudents.indexOfFirst{it.id==next})
                snapshotFlow{list.layoutInfo.visibleItemsInfo.any{it.key==next}||!unchanged()||focusEpoch!=originalFocus}.first{it}
                afterLayout()
                if(!unchanged()||focusEpoch!=originalFocus)return@launch
                requesters[next]?.requestFocus()
                afterLayout()
                if(unchanged()&&focusedId==next){visibility[next]?.bringIntoView();keyboard?.show()}
            }catch(e:CancellationException){throw e}
            catch(_:Exception){if(unchanged())navigationErrors=navigationErrors+(id to "Não foi possível avançar. Confira a nota e tente novamente.")}
            finally{advancingFrom=null}
        }
    }
    LaunchedEffect(context){completed=null}
    var confirm by remember { mutableStateOf(false) }
    var invalidDrafts by rememberSaveable(a.id, a.maximum) { mutableStateOf(mapOf<String,String>()) }
    val invalid=invalidDrafts.keys.toList()
    LaunchedEffect(invalid) { dirty(invalid.isNotEmpty()) }
    DisposableEffect(a.id) { onDispose { dirty(false) } }
    LazyColumn(state=list,modifier=Modifier.testTag("grades-list"),contentPadding = PaddingValues(NoctuaSpace.page), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            if(data.roster(a.classId).any {it.status=="Remanejado"}) RelocatedFilter(showRelocated) {showRelocated=it}
            Section(a.name, "${a.term}º bimestre • ${shortDate(a.date)} • máximo ${number(a.maximum)}")
            Text("Vazio: pendente • 0: nota zero")
        }
        item {
            OutlinedTextField(query,{query=it},placeholder={Text("Buscar por nome ou nº")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true,keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),modifier=Modifier.fillMaxWidth().testTag("grade-search").onFocusChanged{if(it.isFocused){focusedId=null;focusEpoch++}})
        }
        item { Choice("Ordenar alunos",GradeRosterOrder.entries.map{it.label},GradeRosterOrder.valueOf(orderName).label) { selected->orderName=GradeRosterOrder.entries.first{it.label==selected}.name } }
        item {
            TextButton(onClick = edit) { Text("Editar atividade") }
            TextButton(onClick = { confirm = true }) { Text("Excluir atividade") }
        }
        if(students.isEmpty()) item { Text("Nenhum aluno encontrado.") }
        items(students, key = { it.id }) { student ->
            val grade = data.grades.firstOrNull { it.activityId == a.id && it.studentId == student.id }?.value
            var text by rememberSaveable(a.id, student.id, a.maximum) { mutableStateOf(invalidDrafts[student.id] ?: grade?.let { editableNumber(it) } ?: "") }
            var editVersion by remember(a.id,student.id,a.maximum){mutableLongStateOf(0)}
            val input=gradeInputValue(text,a.maximum);val valid=input.valid
            val requester=requesters.getOrPut(student.id){FocusRequester()}
            val bring=visibility.getOrPut(student.id){BringIntoViewRequester()}
            val failure=navigationErrors[student.id] ?: if(vm.gradeSaves.latest(a.id,student.id)?.status==GradeSaveState.FAILED)saveError else null
            fun next(){advance(student.id,text,editVersion){text to editVersion}}
            Card(Modifier.fillMaxWidth().testTag("grade-student-${student.id}")) { Column(Modifier.padding(NoctuaSpace.medium)) {
                Text("${student.number}. ${student.name}", style = MaterialTheme.typography.titleMedium)
                if(student.status=="Remanejado") Text("Histórico somente leitura: ${grade?.let(::number) ?: "Pendente"}")
                else OutlinedTextField(value = text, onValueChange = { value ->
                    text=value;editVersion++;completed=null;navigationErrors=navigationErrors-student.id
                    val parsed=gradeInputValue(value,a.maximum)
                    invalidDrafts=if(parsed.valid)invalidDrafts-student.id else invalidDrafts+(student.id to value)
                    if(parsed.valid)vm.autoSaveGrade(a.id,student.id,parsed.value)
                }, label = { Text("Nota (0 a ${number(a.maximum)})") }, isError = !valid||failure!=null,
                    supportingText = { Text(when {
                        !valid->"Valor inválido — não salvo";failure!=null->failure
                        advancingFrom==student.id->"Conferindo gravação…"
                        completed==student.id->if(text.isBlank())"Fim da lista • Pendente"else"Fim da lista • salvo no aparelho"
                        saving&&vm.gradeSaves.latest(a.id,student.id)?.status==GradeSaveState.PENDING->"Salvando…"
                        text.isBlank()->"Pendente";else->"Salvamento automático"
                    },Modifier.semantics{liveRegion=LiveRegionMode.Polite}) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal,imeAction=if(nextEditableGrade(students,student.id)==null)ImeAction.Done else ImeAction.Next),
                    keyboardActions=KeyboardActions(onNext={next()},onDone={next()}),singleLine=true,
                    modifier=Modifier.fillMaxWidth().testTag("grade-value-${student.id}").focusRequester(requester).bringIntoViewRequester(bring)
                        .onFocusChanged{if(it.isFocused){focusedId=student.id;focusEpoch++}else if(focusedId==student.id)focusedId=null}
                        .onPreviewKeyEvent{event->
                            if((event.key==Key.Enter||event.key==Key.NumPadEnter)&&!event.isCtrlPressed&&!event.isAltPressed&&!event.isShiftPressed){
                                if(event.type==KeyEventType.KeyUp)next();true
                            }else false
                        })
            } }
        }
    }
    if (confirm) DeleteActivityDialog(vm, a.id, { confirm = false }) { confirm = false; deleted() }
}
