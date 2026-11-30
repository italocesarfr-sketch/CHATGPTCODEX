package br.com.diariodeclasse

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import br.com.diariodeclasse.ui.*
import br.com.diariodeclasse.ui.theme.NoctuaTheme
import org.junit.*
import org.junit.Assert.*
import java.io.File

class CalendarMonthNavigationTest {
    @get:Rule val compose=createComposeRule()
    private var month by mutableIntStateOf(10)
    private var opens=0
    private fun show(font:Float=1f,tag:String="attendance-calendar") {
        compose.setContent {
            val density=LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density,font)) {
                NoctuaTheme {Surface(Modifier.widthIn(max=360.dp).fillMaxSize()){
                    SchoolCalendar(2026,month,"2026-10-31",{month=it},{opens++},marker={day->
                        CalendarMarker(if(day=="2026-11-02")"✓"else"",if(day=="2026-11-02")"chamada preenchida"else"sem aulas")
                    },instruction="",legend="Dados fictícios",tag=tag)
                }}
            }
        }
    }
    private fun next(tag:String="attendance-calendar")=compose.onNodeWithTag("$tag-month-next").performClick()
    private fun previous(tag:String="attendance-calendar")=compose.onNodeWithTag("$tag-month-previous").performClick()
    @Test fun consecutiveMonthsReplaceDaysAndMarkersWithoutOpeningOrChangingAttendance() {
        show();next();assertEquals(11,month)
        compose.onNodeWithTag("date-2026-10-31").assertDoesNotExist()
        compose.onNodeWithTag("date-2026-11-02").assertContentDescriptionContains("chamada preenchida",substring=true)
        next();assertEquals(12,month);compose.onNodeWithTag("date-2026-12-31").assertExists()
        previous();previous();previous();assertEquals(9,month)
        compose.onNodeWithTag("date-2026-09-30").assertExists();assertEquals(0,opens)
    }
    @Test fun schoolYearBoundsDisableArrowsInsteadOfWrapping() {
        month=1;show();compose.onNodeWithTag("attendance-calendar-month-previous").assertIsNotEnabled()
        repeat(11){next()};assertEquals(12,month)
        compose.onNodeWithTag("attendance-calendar-month-next").assertIsNotEnabled()
        compose.onNodeWithText("Mês do ano letivo 2026").assertExists();assertEquals(0,opens)
    }
    @Test fun allTwelveMonthSelectorRemainsAvailableAlongsideArrows() {
        show();compose.onNodeWithText("10 • outubro ▾").performClick()
        compose.onNodeWithText("1 • janeiro").performScrollTo().performClick();assertEquals(1,month)
        compose.onNodeWithText("1 • janeiro ▾").performClick()
        compose.onNodeWithText("12 • dezembro").performScrollTo().performClick();assertEquals(12,month)
        previous();assertEquals(11,month);assertEquals(0,opens)
    }
    @Test fun journalEmptyMonthAndLargeFontsHaveAccessibleFortyEightDpControls() {
        show(1.6f,"journal-calendar");previous("journal-calendar");assertEquals(9,month)
        compose.onNodeWithTag("date-2026-09-01").assertContentDescriptionContains("sem aulas",substring=true)
        compose.onNodeWithContentDescription("Mês anterior").assertTouchHeightIsEqualTo(48.dp).assertTouchWidthIsEqualTo(48.dp)
        compose.onNodeWithContentDescription("Próximo mês").assertIsEnabled()
        val context=ApplicationProvider.getApplicationContext<android.content.Context>()
        val folder=File(context.filesDir,"teacher-ux-screenshots").apply{mkdirs()}
        File(folder,"calendar-font16.png").outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
        assertEquals(0,opens)
    }
}
