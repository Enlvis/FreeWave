import kotlin.test.*

class TasteTest {
    private val day=24*60*60*1000L
    private fun song(id:Int,genre:String,artist:String="Artysta $id",tags:String="")=Track("Utwór $id","audius:$id",artist,tags="g:$genre"+tags)
    private val rock=(1..15).map { song(it,"Rock") }
    private val techno=(16..30).map { song(it,"Techno") }

    @Test fun prefersWhatWasFinished() {
        val taste=(100..104).fold(Taste()) { sum,i -> sum.learn(song(i,"Techno"),1.0,0,true) }
        val out=suggest(rock+techno,taste,0,10)
        assertTrue(out.count { "Techno" in it.tags }>=7,out.map { it.tags }.toString())
        // Lista nie może się zamknąć w jednym gatunku.
        assertTrue(out.any { "Rock" in it.tags })
    }
    @Test fun skipsPushDown() {
        val taste=(100..104).fold(Taste()) { sum,i -> sum.learn(song(i,"Rock"),-.8,0,true) }
        assertTrue(suggest(rock+techno,taste,0,10).count { "Rock" in it.tags }<=2)
    }
    @Test fun oneArtistDoesNotTakeOver() {
        val same=(1..20).map { song(it,"Rock","Vela") }
        val taste=Taste().learn(same[0],3.0,0)
        assertEquals(2,suggest(same+techno,taste,0,12).count { it.artist=="Vela" })
    }
    @Test fun recentlyHeardWaits() {
        val taste=Taste().learn(rock[0],1.0,0,true)
        assertTrue(rock[0] !in suggest(rock,taste,day,10))
        assertTrue(rock[0] in suggest(rock,taste,60*day,15))
    }
    @Test fun newSongsComeBeforeOwned() {
        val taste=Taste().learn(rock[0],2.5,0)
        val owned=rock.take(5).map { it.url }.toSet()
        assertTrue(suggest(rock,taste,0,8,owned=owned).none { it.url in owned })
    }
    @Test fun chosenGenresWorkFromTheStart() {
        val asked=listOf("Rock","Techno")
        val taste=Taste().choose(setOf("Techno"),asked,0)
        assertTrue(taste.known)
        assertTrue(suggest(rock+techno,taste,0,10).count { "Techno" in it.tags }>=6)
        assertFalse(Taste().choose(emptySet(),asked,0).known)
        assertFalse(taste.choose(setOf("Rock"),asked,0).likes("Techno",0))
    }
    /** Zgłoszenie: po wyborze klasyki w polecanych było disco polo. */
    @Test fun classicalMeansClassical()=kotlinx.coroutines.runBlocking {
        val web=object:Web {
            private fun row(id:String,title:String,genre:String)="""{"id":"$id","title":"$title","genre":"$genre","user":{"name":"Autor $id"},"is_streamable":true}"""
            override suspend fun text(url:String)=when {
                "metadata/musopen-chopin" in url -> """{"metadata":{"title":"Chopin"},"files":["""+(1..12).joinToString(",") { """{"name":"Nocturne $it.mp3","format":"VBR MP3","title":"Nocturne $it"}""" }+"]}"
                "metadata" in url -> error("brak")
                "query=Bach" in url -> """{"data":["""+listOf(row("b1","Bach - Air","Classical"),row("b2","Bach Remix","Classical"),row("b3","Disco polo mix","Classical"),row("b4","Bach w klubie","House")).joinToString(",")+"]}"
                "search" in url -> """{"data":[]}"""
                else -> """{"data":["""+(1..20).joinToString(",") { row("d$it","Disco polo $it",if(it%2==0) "Pop" else "Classical") }+"]}"
            }
            override suspend fun bytes(url:String)=ByteArray(0)
        }
        val player=Player(FakeAudio()) { 0 }
        player.prefer(setOf("Classical"),listOf("Classical","Pop"))
        val out=(0..9L).flatMap { day -> Catalog(web).forYou(Player(FakeAudio()) { day*24*60*60*1000 }.also { it.prefer(setOf("Classical"),listOf("Classical","Pop")) }) }
        assertTrue(out.any { it.artist=="Fryderyk Chopin" })
        assertTrue(out.any { it.name=="Bach - Air" })
        assertTrue(out.none { "Remix" in it.name || "klubie" in it.name },out.map { it.name }.toString())
        assertTrue(Catalog(web).forYou(player).count { "Disco polo" in it.name }==0,Catalog(web).forYou(player).map { it.name }.toString())
    }
    @Test fun otherGenresStayOut() {
        val taste=Taste().choose(setOf("Techno"),listOf("Rock","Techno"),0)
        assertTrue(keepTo(taste.genres(0),rock+techno,taste,0).all { "Techno" in it.tags })
    }
    @Test fun oldTasteFades() {
        val taste=Taste().learn(rock[0],4.0,0)
        assertEquals(4.0,taste.weight("g:Rock",0),.001)
        assertEquals(2.0,taste.weight("g:Rock",30*day),.001)
    }
    @Test fun playerLearnsAndRemembers() {
        val store=MemoryStore(); val audio=FakeAudio()
        val player=Player(audio,store) { 0 }
        player.play(rock)
        audio.time=195.0; player.poll(); player.next()
        assertTrue(player.taste.weight("g:Rock",0)>.9)
        audio.time=10.0; player.poll(); player.next()
        assertTrue(player.taste.weight("g:Rock",0)<.5)
        val again=Player(audio,store) { 0 }
        assertEquals(player.taste.weight("g:Rock",0),again.taste.weight("g:Rock",0),.0001)
        again.forget(); assertEquals(0,Player(audio,store) { 0 }.taste.events)
    }
    @Test fun brokenSaveStartsOver() = assertEquals(0,Taste.load(null).events)
}
