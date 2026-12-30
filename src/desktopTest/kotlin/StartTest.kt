import java.io.File
import kotlin.test.*

class StartTest {
    private val folder=File.createTempFile("start","").apply { delete() }
    private var clock=1_000_000L
    private var alive=true
    private fun start(build:String="1")=Start(folder,build,1,{ alive }) { clock }
    private fun later() { clock+=60_000 }
    @Test fun windowHiddenTwiceTurnsOnTheSimpleMode() {
        assertFalse(start().begin()); later()
        // Okno się nie pokazało, więc nikt nie zdjął znaku.
        assertFalse(start().begin(),"jeden raz to za mało"); later()
        assertTrue(start().begin())
        start().done()
        assertTrue(start().begin(),"prosty tryb zostaje")
        start().done()
        assertFalse(start("2").begin(),"nowa wersja próbuje od nowa")
    }
    @Test fun goodStartClearsTheCount() {
        for(i in 1..4) { assertFalse(start().begin()); later(); assertFalse(start().begin()); start().done() }
    }
    @Test fun clickingManyTimesIsNotAFailure() { for(i in 1..5) { assertFalse(start().begin()); clock+=1000 } }
    @Test fun crashesCountEvenWhenClickedAgainAtOnce() {
        alive=false
        assertFalse(start().begin()); clock+=1000
        assertFalse(start().begin()); clock+=1000
        assertTrue(start().begin())
    }
    @Test fun goodStartsStayNormal() { for(i in 1..3) start().apply { assertFalse(begin()); done() } }
}
