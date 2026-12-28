import androidx.compose.runtime.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import kotlin.test.*

/** Przechodzi pierwsze uruchomienie tak, jak człowiek: powitanie, język, gatunki. */
class FirstRunTest {
    @Test fun languageThenGenres() {
        val store=MemoryStore(); val player=Player(FakeAudio(),store)
        val queue=FrameQueue()
        val scene=ImageComposeScene(824,1740,Density(2f),queue) { CompositionLocalProvider(LocalBlur provides false) { if(player.language.isEmpty()) Welcome(player,done=player::speak) } }
        var frame=0L
        fun run(count:Int)=repeat(count) { Thread.sleep(9); queue.drain(); scene.render(++frame*16_000_000L) }
        fun tap(x:Float,y:Float) { listOf(PointerEventType.Move,PointerEventType.Press,PointerEventType.Release).forEach { scene.sendPointerEvent(it,Offset(x*2,y*2)); run(3) }; run(150) }
        try {
            run(60)
            tap(206f,820f) // Zaczynamy
            tap(206f,746f) // Polski
            assertEquals("",player.language,"Język zapisuje się dopiero po ostatnim kroku")
            tap(206f,447f) // Lo-fi, środek plastra
            tap(206f,820f) // Gotowe
        } finally { scene.close(); english=false }
        assertEquals("pl",player.language)
        val again=Player(FakeAudio(),store)
        assertTrue(again.taste.likes("Lo-Fi",again.now()))
        assertTrue(again.taste.known)
    }
}
