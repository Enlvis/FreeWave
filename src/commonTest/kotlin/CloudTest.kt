import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

class CloudTest {
    private val api="https://api-v2.soundcloud.com"
    /** Serwer na niby: zapisuje pytania i odpowiada z [answers]. */
    private class Server(val answers:(String,String)->Answer?):Web {
        val asked=ArrayList<Pair<String,String>>()
        override suspend fun text(url:String)=error("nieużywane")
        override suspend fun bytes(url:String)=error("nieużywane")
        override suspend fun ask(url:String,token:String):Answer {
            asked+=url to token
            answers(url,token)?.let { return it }
            return if("sndcdn.com" in url || url=="https://soundcloud.com/") FakeWeb.ask(url,token) else Answer(404,"",url)
        }
    }
    private fun ok(body:String)=Answer(200,body,"")
    private fun row(text:String)=Json.parseToJsonElement(text).jsonObject

    @Test fun listsOnlyFullSongs()=runBlocking {
        val song=Cloud(FakeWeb).search("night").single()
        assertEquals(Track("Night Bus","sc:101","Mira Sol","","https://i1.sndcdn.com/a-101-t500x500.jpg","https://soundcloud.com/mira/101","g:Hip-Hop/Rap"),song)
        assertTrue(knownAddress(song.url)); assertFalse(knownAddress("sc:set-1"))
        assertEquals("sc:set-501",Cloud(FakeWeb).albums("night").single().key)
        listOf("SNIP","BLOCK").forEach { assertNull(cloudTrack(row(cloudRow(1,"a",it)))) }
        assertNull(cloudTrack(row(cloudRow(1,"a",more=""","sharing":"private""""))))
        assertEquals("Ada" to "Lato",cloudTrack(row(cloudRow(1,"a",more=""","publisher_metadata":{"artist":"Ada","album_title":"Lato"}""")))!!.let { it.artist to it.album })
    }
    @Test fun picksFormats() {
        fun kind(name:String,way:String,type:String,cut:Boolean=false)="""{"preset":"$name","url":"$api/media/$name/$way","snipped":$cut,"format":{"protocol":"$way","mime_type":"$type"}}"""
        val rows=listOf(kind("aac_160k","hls","audio/mp4; codecs=\\\"mp4a.40.2\\\""),kind("mp3_128k","hls","audio/mpeg"),kind("opus_64k","hls","audio/ogg"),kind("aac_256k","ctr-encrypted-hls","audio/mp4"),
            kind("aac_96k","hls","audio/mp4"),kind("mp3_128k","progressive","audio/mpeg"),kind("cut","progressive","audio/mpeg",true),"""{"preset":"zly","url":"https://zly.pl/a","format":{"protocol":"hls","mime_type":"audio/mpeg"}}""")
        fun found(policy:String)=cloudFormats(row(cloudRow(1,"a",policy,""","media":{"transcodings":[${rows.joinToString(",")}]}""")))
        assertEquals(listOf("mp3_128k/progressive","mp3_128k/hls","aac_160k/hls","aac_96k/hls"),found("MONETIZE").map { it.substringAfter("/media/") })
        assertTrue(found("SNIP").isEmpty())
    }
    @Test fun renewsExpiredClient()=runBlocking {
        var homes=0
        val server=Server { url,_ -> when {
            url=="https://soundcloud.com/" -> { homes++; null }
            "sndcdn.com" in url -> ok("""{client_id:"${(if(homes==1) "a" else "b").repeat(32)}"}""")
            "client_id=${"a".repeat(32)}" in url -> Answer(401,"",url)
            else -> ok(CloudSearchSample)
        } }
        val cloud=Cloud(server)
        assertEquals(1,cloud.search("rock & roll").size); cloud.search("jazz")
        assertEquals(2,homes)
        assertTrue(server.asked.any { "q=rock+%26+roll" in it.first || "q=rock%20%26%20roll" in it.first },server.asked.toString())
    }
    @Test fun streamSkipsBrokenFormat()=runBlocking {
        val media=""","track_authorization":"podpis","media":{"transcodings":[{"preset":"mp3_128k","url":"$api/media/a","format":{"protocol":"progressive","mime_type":"audio/mpeg"}},{"preset":"mp3_128k","url":"$api/media/b","format":{"protocol":"hls","mime_type":"audio/mpeg"}}]}"""
        val server=Server { url,_ -> when {
            "/tracks/101" in url -> ok(cloudRow(101,"a",more=media))
            "/media/a" in url -> Answer(404,"",url)
            "/media/b" in url -> ok("""{"url":"https://cf-hls-media.sndcdn.com/playlist.m3u8?Policy=x"}""")
            else -> null
        } }
        assertEquals("https://cf-hls-media.sndcdn.com/playlist.m3u8?Policy=x",Cloud(server).stream("101"))
        assertTrue(server.asked.filter { "/media/" in it.first }.all { "track_authorization=podpis" in it.first && "client_id=$CloudClient" in it.first })
        Unit
    }
    @Test fun opensLinks()=runBlocking {
        assertEquals("https://soundcloud.com/ola/utwor",cloudLink("m.soundcloud.com/ola/utwor?si=1#t=1")); assertEquals("https://on.soundcloud.com/AbC",cloudLink("https://on.soundcloud.com/AbC"))
        listOf("ola utwor","https://soundcloud.com/","https://soundcloud.com.zly.pl/a","https://zly.pl/soundcloud.com/a").forEach { assertNull(cloudLink(it)) }
        val server=Server { url,_ -> when {
            url=="https://on.soundcloud.com/AbC" -> Answer(200,"","https://soundcloud.com/ola/sets/lista?si=1")
            "/resolve" in url -> ok("""{"kind":"playlist","id":7,"title":"Lista","user":{"username":"Ola"},"tracks":[${cloudRow(1,"a")},{"id":2,"kind":"track"},{"id":3,"kind":"track"}]}""")
            "/tracks?" in url -> ok("[${cloudRow(3,"c")},${cloudRow(2,"b")}]")
            else -> null
        } }
        val found=Cloud(server).open("https://on.soundcloud.com/AbC")
        assertEquals("sc:set-7",found.disc?.key); assertEquals(listOf("a","b","c"),found.songs.map { it.name })
        assertTrue(server.asked.any { "sets%2Flista" in it.first && "si%3D1" !in it.first },server.asked.toString())
    }

    @Test fun acceptsOnlyTheSession() {
        assertEquals("2-123456-789-abcdefXYZ",cloudCookie("a=1; oauth_token=2-123456-789-abcdefXYZ; b=2")); assertEquals("",cloudCookie("pref_oauth_token=2-123456-789-abcdefXYZ")); assertEquals("",cloudCookie(null))
        assertEquals("",cloudToken("2-123456-789-abc%0D%0AInjected")); assertEquals("",cloudToken("krótki"))
        assertTrue(cloudPage("https://secure.soundcloud.com/web-auth"))
        listOf("http://soundcloud.com/a","https://soundcloud.com.example.org/signin","https://example.org@soundcloud.com/signin","https://soundcloud.com:444/signin").forEach { assertFalse(cloudPage(it),it) }
    }
    private val token="2-123456-789-abcdefXYZ"
    private fun member(url:String,mine:String):Answer? = if(mine!=token) null else when {
        "/me?" in url -> ok("""{"id":9,"username":"Ada"}""")
        "/users/9/track_likes" in url -> if("offset=1" in url) ok("""{"collection":[{"track":${cloudRow(1,"stara")}}],"next_href":null}""") else ok("""{"collection":[{"track":${cloudRow(2,"nowa")}}],"next_href":"$api/users/9/track_likes?offset=1"}""")
        "/users/9/playlists/liked_and_owned" in url -> ok("""{"collection":[{"playlist":{"id":7,"title":"Lista"}}],"next_href":null}""")
        "/playlists/7" in url -> ok("""{"id":7,"title":"Lista","tracks":[${cloudRow(3,"c")},${cloudRow(1,"stara")}]}""")
        else -> null
    }
    private suspend fun Account.settle(done:()->Boolean) = coroutineScope { val job=launch { live() }; withTimeout(5000) { while(!done() || busy) delay(10) }; job.cancelAndJoin() }
    @Test fun accountFillsTheLibrary()=runBlocking {
        val store=MemoryStore(); val player=Player(FakeAudio(),store); val server=Server(::member)
        val account=Account(player,Cloud(server))
        account.enter(token); account.settle { player.playlists.isNotEmpty() }
        assertEquals("Ada",player.cloudName); assertEquals("",account.problem)
        assertEquals(listOf("sc:2","sc:1"),player.newest.map { it.url }.filter { it!="sc:3" }); assertEquals(setOf("sc:1","sc:2"),player.likes)
        assertEquals(Playlist("Lista",listOf("sc:3","sc:1"),"set:0"),player.playlists.single())
        assertTrue(server.asked.filter { it.second.isNotEmpty() }.all { it.first.startsWith("$api/") })
        // Zdjęte serce i usunięta playlista nie wracają, a sesja nie trafia do kopii.
        player.like(player.songs.first { it.url=="sc:1" }); player.delete("Lista")
        val again=Player(FakeAudio(),store); assertEquals(token,again.cloud)
        val calls=server.asked.count { "/playlists/7" in it.first }
        Account(again,Cloud(server)).settle { server.asked.count { "/playlists/7" in it.first }>calls }
        assertEquals(setOf("sc:2"),again.likes); assertTrue(again.playlists.isEmpty())
        assertFalse(token in again.backup()); assertTrue(token in store.value!!)
        assertEquals("",Saved.read(store.value!!,true)!!.cloud)
    }
    @Test fun expiredSessionSignsOut()=runBlocking {
        val player=Player(FakeAudio()); player.joinCloud(token,"Ada")
        val account=Account(player,Cloud(Server { url,mine -> if(mine.isNotEmpty()) Answer(401,"",url) else null }))
        account.settle { account.problem.isNotEmpty() }
        assertEquals("",player.cloud)
    }
    @Test fun syncKeepsOwnAdditions() {
        val p=Player(FakeAudio()); val own=Track("Mój","plik"); val a=Track("a","sc:1"); val b=Track("b","sc:2"); val disc=Disc("set-7","Lista","",Source.SoundCloud)
        p.bring(emptyList(),listOf(disc to listOf(a))); p.put("Lista",own); p.bring(emptyList(),listOf(disc to listOf(b)))
        assertEquals(listOf("sc:2","plik"),p.playlists.single().urls)
    }

    @Test fun playerWaitsForAddress() {
        val audio=FakeAudio(); val p=Player(audio); val waiting=ArrayList<Pair<Track,(String?)->Unit>>()
        p.finder={ song,done -> waiting+=song to done }
        val a=Track("a","sc:1"); val b=Track("b","sc:2"); val c=Track("c","c")
        p.play(listOf(a,b,c)); audio.ended=true; p.poll()
        assertTrue(p.loading); assertFalse(p.failed); assertEquals(a,p.current)
        p.next(); waiting[0].second("https://stary"); assertTrue(audio.started.isEmpty())
        waiting[1].second("https://nowy"); p.poll(); assertEquals(listOf("https://nowy"),audio.started); assertTrue(p.playing); assertFalse(p.loading)
        p.next(); assertEquals("c",audio.started.last())
        p.jump(0); waiting.last().second(null); p.poll(); assertTrue(p.failed); assertTrue("SoundCloud" in p.problem)
        p.toggle(); assertEquals(4,waiting.size)
        p.remove(a); p.next(); val before=audio.started.size; waiting[3].second("https://usuniety"); assertEquals(before,audio.started.size)
    }
}
