import java.io.File
import kotlin.test.*

class WordsTest {
    @Test fun everyTextHasEnglish() {
        val used=File("src/commonMain/kotlin").walk().filter { it.extension=="kt" }.flatMap { Regex("""\bt\("([^"]*)"\)""").findAll(it.readText()).map { m -> m.groupValues[1] } }.toSet()
        assertTrue(used.size>100)
        assertEquals(emptySet(),used-words.keys)
        assertEquals(emptyList(),Tab.entries.map { it.label }.filter { it !in words })
    }
    @Test fun remembersLanguage() {
        val store=MemoryStore()
        val player=Player(FakeAudio(),store)
        assertEquals("",player.language)
        try {
            player.speak("en")
            assertEquals("Library",t("Biblioteka")); assertEquals("1 song",songCount(1))
            assertEquals("en",Player(FakeAudio(),store).language)
        } finally { english=false }
    }
}
