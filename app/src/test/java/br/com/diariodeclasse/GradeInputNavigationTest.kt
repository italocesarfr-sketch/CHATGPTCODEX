package br.com.diariodeclasse

import br.com.diariodeclasse.data.Student
import br.com.diariodeclasse.ui.*
import org.junit.Assert.*
import org.junit.Test

class GradeInputNavigationTest {
    private val a=Student("a","pa","class","Fictícia A",1,"2026-01-01")
    @Test fun zeroPendingAndBothDecimalSeparatorsKeepTheirExistingMeaning() {
        assertEquals(GradeInputValue(true,0.0),gradeInputValue("0",10.0))
        assertEquals(GradeInputValue(true,null),gradeInputValue("  ",10.0))
        assertEquals(GradeInputValue(true,2.5),gradeInputValue("2,5",10.0))
        assertEquals(gradeInputValue("2,5",10.0),gradeInputValue("2.5",10.0))
        for(text in listOf("-1","10.1","NaN","Infinity","não","1,2,3"))assertFalse(text,gradeInputValue(text,10.0).valid)
    }
    @Test fun navigationUsesOnlyDisplayedStableIdentitiesAndSkipsReadOnlyRows() {
        val historical=a.copy(id="h",status="Remanejado");val last=a.copy(id="z",number=9)
        assertEquals("z",nextEditableGrade(listOf(a,historical,last),"a"))
        assertNull(nextEditableGrade(listOf(a,historical,last),"z"))
        assertNull(nextEditableGrade(listOf(a,historical),"a"))
        assertNull(nextEditableGrade(listOf(last),"a"))
        assertEquals("a",nextEditableGrade(listOf(last,a),"z"))
    }
    @Test fun olderAcknowledgementsCannotConfirmANewerEditOrAnotherStudent() {
        val ledger=GradeSaveLedger();val old=ledger.begin("activity","a",1.0)
        val latest=ledger.begin("activity","a",0.0);old.committed()
        assertSame(latest,ledger.latest("activity","a"));assertEquals(GradeSaveState.PENDING,latest.status)
        assertNull(ledger.latest("other-activity","a"));assertNull(ledger.latest("activity","b"))
        latest.failed();assertEquals(GradeSaveState.FAILED,latest.status)
        latest.pending();latest.committed();assertEquals(GradeSaveState.COMMITTED,latest.status)
        assertEquals(0.0,latest.value)
    }
    @Test fun pendingNullGetsItsOwnTicketAndDoesNotBecomeZero() {
        val ledger=GradeSaveLedger();val t=ledger.begin("a","s",null);t.committed()
        assertNull(t.value);assertEquals(GradeSaveState.COMMITTED,t.status)
        val zero=ledger.begin("a","s",0.0);assertNotSame(t,zero);assertEquals(0.0,zero.value)
    }
}
