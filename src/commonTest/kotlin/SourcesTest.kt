import kotlin.test.*

internal const val AudiusSample="""{"data":[
{"id":"x5dg3","title":"The Night Air Was Cool","permalink":"/attlas/the-night-air","duration":287,"is_streamable":true,"is_stream_gated":false,"access":{"stream":true},"artwork":{"480x480":"https://img/480x480.jpg"},"album_backlink":null,"user":{"name":"ATTLAS"}},
{"id":"gated1","title":"Za bramką","permalink":"/a/b","is_streamable":true,"is_stream_gated":true,"access":{"stream":false},"artwork":null,"user":{"name":"X"}},
{"id":"n2","title":"Night Drive","permalink":"/b/night-drive","is_streamable":true,"artwork":null,"album_backlink":{"playlist_name":"Roads"},"user":{"name":"Konzyk"}},
{"id":"n3","title":"Golden Skin","permalink":"/c/golden","artwork":{},"user":{"name":"Sasha Raven"}},
{"id":"n4","title":"Velvet","permalink":"/d/velvet","artwork":null,"user":{"name":"Lune"}},
{"id":"n5","title":"Midnight Tram","permalink":"/e/tram","artwork":null,"user":{"name":"Orbit"}},
{"id":"n6","title":"Slow Neon","permalink":"/f/neon","artwork":null,"user":{"name":"Mori"}}]}"""
internal const val ArchiveSearchSample="""{"responseHeader":{"status":0},"response":{"numFound":2,"start":0,"docs":[
{"identifier":"rainbow","title":"Rainbow Reef EP","creator":"Monday Night Fever"},{"identifier":"live1","title":"Night Live","creator":["Ola","Jan"]},{"identifier":"zly id/","title":"x"}]}}"""
internal const val ArchiveAlbumSample="""{"metadata":{"title":"Rainbow Reef EP","creator":"Monday Night Fever"},"files":[
{"name":"02 Samba.mp3","source":"original","format":"VBR MP3","title":"Monday Night Fever - Samba","track":"2","artist":"Monday Night Fever"},
{"name":"01-Sunday Lovers.mp3","source":"original","format":"VBR MP3","title":"Sunday Lovers","track":"1/3"},
{"name":"01-Sunday Lovers.ogg","format":"Ogg Vorbis","original":"01-Sunday Lovers.mp3"},
{"name":"03.flac","format":"Flac"},{"name":"03_64kb.mp3","format":"64Kbps MP3","original":"03.flac"},{"name":"03_vbr.mp3","format":"VBR MP3","original":"03.flac","track":"3"},
{"name":"okladka.jpg","format":"JPEG"}]}"""

internal object FakeWeb:Web {
    override suspend fun text(url:String)=when {
        "genre=Rock" in url -> error("brak sieci")
        "audius" in url -> AudiusSample
        "advancedsearch" in url -> ArchiveSearchSample
        "metadata" in url -> ArchiveAlbumSample
        else -> error("nieznany adres")
    }
    override suspend fun bytes(url:String)=error("bez obrazów")
}

class SourcesTest {
    @Test fun audiusSkipsGatedTracks() {
        val found=parseAudius(AudiusSample)
        assertEquals(6,found.size)
        assertEquals(Track("The Night Air Was Cool","audius:x5dg3","ATTLAS","","https://img/480x480.jpg","https://audius.co/attlas/the-night-air"),found[0])
        assertEquals("Roads",found[1].album)
    }
    @Test fun archiveKeepsSafeIds() = assertEquals(listOf(ArchiveItem("rainbow","Rainbow Reef EP","Monday Night Fever"),ArchiveItem("live1","Night Live","Ola, Jan")),parseArchive(ArchiveSearchSample))
    @Test fun archiveTakesOneFilePerSong() {
        val (album,songs)=parseArchiveAlbum("rainbow",ArchiveAlbumSample)
        assertEquals("Rainbow Reef EP",album.title)
        assertEquals(listOf("Sunday Lovers","Samba"),songs.take(2).map { it.name })
        assertEquals(listOf("ia:rainbow/01-Sunday%20Lovers.mp3","ia:rainbow/02%20Samba.mp3","ia:rainbow/03_vbr.mp3"),songs.map { it.url })
        assertEquals("https://archive.org/download/rainbow/01-Sunday%20Lovers.mp3",streamUrl(songs[0].url,""))
    }
    @Test fun jamendo() {
        val body="""{"headers":{"status":"success"},"results":[{"id":"1848357","name":"Rock &amp; roll","artist_name":"fankel","album_name":"A","image":"https://i","shareurl":"https://www.jamendo.com/track/1848357"}]}"""
        assertEquals(Track("Rock & roll","jamendo:1848357","fankel","A","https://i","https://www.jamendo.com/track/1848357"),parseJamendo(body).single())
        assertFails { parseJamendo("""{"headers":{"status":"failed"},"results":[]}""") }
        assertNull(streamUrl("jamendo:1",""))
    }
    @Test fun localFilesStayUntouched() = listOf("content://a/1","file:///C:/a.mp3","ABC-1.m4a").forEach { assertEquals(it,streamUrl(it,"")) }
    @Test fun soundCloudLinks() {
        assertEquals("https://w.soundcloud.com/player/?url=https%3A%2F%2Fsoundcloud.com%2Fola%2Futwor&color=%23fd037a&auto_play=true&visual=true",soundCloudPlayer("https://m.soundcloud.com/ola/utwor?si=1"))
        listOf("ola utwor","https://soundcloud.com/","https://soundcloud.com.zly.pl/a","https://zly.pl/soundcloud.com/a").forEach { assertNull(soundCloudPlayer(it)) }
    }
}
