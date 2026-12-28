import kotlin.test.*

class KaraokeTest {
    @Test fun estimatesWordsInsideTheLine() {
        val words=sung("Ala ma bardzo długiego kota",10.0,14.0)
        assertEquals(listOf("Ala","ma","bardzo","długiego","kota"),words.map { it.text })
        assertEquals(10.0,words.first().from,.001)
        assertTrue(words.last().to<=14.0)
        words.zipWithNext { a,b -> assertEquals(a.to,b.from,.001) }
    }
    /** Po krótkim wersie przed długą przerwą światło nie może się wlec. */
    @Test fun longPauseDoesNotStretchTheLine() = assertTrue(sung("Hej ty",0.0,30.0).last().to<3.0)
    @Test fun usesWordMarks() {
        val line=verses("[00:10.00] <00:10.00> Raz <00:11.50> dwa").single()
        assertEquals("Raz dwa",line.words)
        assertEquals(listOf(Sung("Raz",10.0,11.5)),sung(line.raw,10.0,null).take(1))
    }
    @Test fun languagesWithoutSpacesGoSignBySign() = assertEquals(8,sung("夜に駆ける君の声",0.0,null).size)
}
