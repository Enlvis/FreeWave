import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.Density
import java.io.File
import kotlin.test.*

class PreviewTest {
    @Test fun timing() {
        assertEquals(listOf(Verse(72.5,"A"),Verse(null,"B")),verses("[01:12.50] A\nB"))
    }
    @Test fun links() {
        assertEquals("abcdEFG-123",youtubeId("https://youtu.be/abcdEFG-123?si=test"))
        assertEquals("abcdEFG-123",youtubeId("https://music.youtube.com/watch?v=abcdEFG-123&list=test"))
        assertNull(youtubeId("https://example.com/watch?v=abcdEFG-123"))
    }
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun screens() {
        val dir=File("screenshots/redesign").apply { mkdirs() }
        for((tab,name) in listOf(0 to "Pusta",2 to "Szukaj",0 to "Biblioteka",2 to "YouTube",3 to "Konto",0 to "Odtwarzacz")) {
            val audio=DesktopAudio()
            val scene=ImageComposeScene(824,1740,Density(2f)) {
                PlayerScreen(audio,initialTab=tab,initialQuery=if(name!="YouTube") "" else "https://youtu.be/abcdEFG-123",
                    library=if(name=="Pusta" || tab!=0) emptyList() else listOf("Low Tide","Szkło","Amber Sky","Miasto nocą","Afterglow","Błękit","Neon Coast").map { Track(it,it) },
                    showPlayer=name=="Odtwarzacz")
            }
            try {
                scene.render()
                File(dir,"$name.png").writeBytes(scene.render().encodeToData()!!.bytes)
            } finally { scene.close() }
        }
    }
}

