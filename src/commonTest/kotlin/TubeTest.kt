import kotlin.test.*

class TubeTest {
    private val sent=mutableListOf<String>()
    private var answer=""
    private fun tube()=Tube({}) { code,done -> if("look" in code) done(answer) else sent+=code }
    private val film=Track("Film","yt:abcdEFG-123","Ola")
    private val file=Track("Plik","plik.mp3")

    @Test fun queueMovesBetweenFilmAndFile() {
        val audio=FakeAudio(); audio.tube=tube()
        val player=Player(audio)
        player.play(listOf(film,file))
        assertTrue(player.video); assertTrue(audio.started.isEmpty())
        assertTrue(sent.any { "go('abcdEFG-123',1)" in it })
        answer="\"1|1|12.5|200|0\""; player.poll()
        assertTrue(player.playing); assertEquals(12.5,player.time); assertEquals(200.0,player.total)
        answer="\"1|0|200|200|0\""; player.poll()
        // Po końcu filmu gra plik, a film milknie.
        assertFalse(player.video); assertEquals(listOf("plik.mp3"),audio.started)
        assertTrue("go('',2)" in sent.last { "go(" in it })
    }
    @Test fun lateAnswerFromThePreviousFilmIsIgnored() {
        val tube=tube(); tube.start("aaaaaaaaaaa"); tube.start("bbbbbbbbbbb")
        sent.clear(); answer="1|0|200|200|0"; tube.poll()
        assertFalse(tube.ended)
        // Strona nie usłyszała drugiego polecenia, więc dostaje je jeszcze raz.
        assertTrue(sent.any { "go('bbbbbbbbbbb',2)" in it })
    }
    @Test fun blockedFilmSaysWhy() {
        val audio=FakeAudio(); audio.tube=tube()
        val player=Player(audio); player.play(listOf(film))
        answer="1|-1|0|0|150"; player.poll()
        assertTrue(player.failed); assertEquals("Właściciel nie pozwala grać tego filmu poza YouTube",player.problem)
    }
    @Test fun silentPageFails() {
        val tube=tube(); tube.start("aaaaaaaaaaa")
        repeat(100) { tube.poll() }; assertFalse(tube.failed)
        tube.poll(); assertTrue(tube.failed)
    }
    @Test fun withoutPlayerFilmDoesNotPretendToPlay() {
        val player=Player(FakeAudio()); player.play(listOf(film)); player.poll()
        assertFalse(player.video); assertTrue(player.failed)
    }
    @Test fun albumCoversComeFirst() = assertEquals(listOf("c","a","b"),coversFirst(listOf(Video("a","A","OlaVEVO"),Video("b","B","Ola"),Video("c","C","Ola - Topic"))).map { it.id })
    @Test fun titles() {
        assertEquals("Noc" to "Ola",tubeNames("Ola - Noc (Official Video)","Wytwórnia"))
        assertEquals("Noc" to "Ola",tubeNames("Noc","Ola - Topic"))
        assertEquals("Noc" to "Ola",tubeNames("Noc [Lyrics]","OlaVEVO"))
    }
    @Test fun filmsAreSkippedInTheBackground() {
        val audio=FakeAudio(); audio.tube=tube()
        val player=Player(audio)
        val other=Track("Drugi","drugi.mp3")
        player.play(listOf(file,film,other),file)
        audio.away=true; audio.ended=true; player.poll()
        assertEquals("Drugi",player.current?.name)
        player.previous(); assertEquals("Plik",player.current?.name)
        player.next(); assertEquals("Drugi",player.current?.name)
        audio.away=false; player.jump(1); assertTrue(player.video); assertNull(card(player))
        // Z ekranu blokady nie da się włączyć filmu w tle.
        audio.away=true; sent.clear(); obey(player,Press.Toggle); assertTrue(sent.isEmpty())
    }
    @Test fun lockScreenControlsTheQueue() {
        val audio=FakeAudio(); val player=Player(audio)
        assertNull(card(player))
        player.play(listOf(file,Track("Drugi","drugi.mp3","Ola"))); player.poll()
        assertEquals("Plik",card(player)?.title); assertTrue(card(player)!!.playing)
        obey(player,Press.Play); assertTrue(audio.playing)
        obey(player,Press.Pause); player.poll(); assertFalse(audio.playing); assertFalse(card(player)!!.playing)
        obey(player,Press.Next); player.poll(); assertEquals("Ola",card(player)?.artist)
        obey(player,Press.Seek(40.0)); assertEquals(40.0,audio.time)
    }
    /** YouTube wymaga co najmniej 200 na 200. */
    @Test fun neverSmallerThanAllowed() {
        for((w,h) in listOf(320 to 568,360 to 640,412 to 870,640 to 330,870 to 412,1240 to 790,834 to 1194)) {
            val s=stage(androidx.compose.ui.unit.Dp(w.toFloat()),androidx.compose.ui.unit.Dp(h.toFloat()),androidx.compose.ui.unit.Dp(24f),androidx.compose.ui.unit.Dp(0f))
            assertTrue(s.width.value>=200 && s.height.value>=200,"$w x $h")
            assertTrue(s.x.value>=0 && s.x.value+s.width.value<=w && s.y.value+s.height.value<=h,"$w x $h wychodzi poza ekran")
        }
    }
}
