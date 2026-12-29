import java.io.File
import kotlin.test.*

class StartTest {
    private val folder=File.createTempFile("start","").apply { delete() }
    @Test fun hiddenWindowTurnsOnTheSimpleMode() {
        assertFalse(Start(folder,"1").begin())
        // Okno się nie pokazało, więc nikt nie zdjął znaku.
        assertTrue(Start(folder,"1").begin())
        Start(folder,"1").done()
        assertTrue(Start(folder,"1").begin(),"prosty tryb zostaje")
        Start(folder,"1").done()
        assertFalse(Start(folder,"2").begin(),"nowa wersja próbuje od nowa")
    }
    @Test fun goodStartsStayNormal() { for(i in 1..3) Start(folder,"1").apply { assertFalse(begin()); done() } }
}
