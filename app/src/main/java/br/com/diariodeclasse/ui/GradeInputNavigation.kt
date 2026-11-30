package br.com.diariodeclasse.ui

import br.com.diariodeclasse.data.Student
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

internal data class GradeInputValue(val valid:Boolean,val value:Double?)
internal fun gradeInputValue(text:String,maximum:Double):GradeInputValue {
    if(text.isBlank())return GradeInputValue(true,null)
    val n=decimal(text)
    return GradeInputValue(n!=null&&n.isFinite()&&n in 0.0..maximum,n)
}
internal fun nextEditableGrade(students:List<Student>,current:String):String? {
    val at=students.indexOfFirst{it.id==current}
    if(at<0)return null
    return students.drop(at+1).firstOrNull{it.status!="Remanejado"}?.id
}
internal enum class GradeSaveState { PENDING, COMMITTED, FAILED }
internal class GradeSaveTicket(val value:Double?) {
    private val state=AtomicReference(GradeSaveState.PENDING)
    val status:GradeSaveState get()=state.get()
    fun pending(){state.set(GradeSaveState.PENDING)}
    fun committed(){state.set(GradeSaveState.COMMITTED)}
    fun failed(){state.set(GradeSaveState.FAILED)}
}
/** UI acknowledgements only: no persistence, retry queue or academic operations.
 * Account-scoped ViewModel retains these tickets across Activity recreation.
 */
internal class GradeSaveLedger {
    private val latest=ConcurrentHashMap<Pair<String,String>,GradeSaveTicket>()
    fun begin(activity:String,student:String,value:Double?)=GradeSaveTicket(value).also{latest[activity to student]=it}
    fun latest(activity:String,student:String)=latest[activity to student]
}
