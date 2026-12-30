import androidx.compose.runtime.*
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.json.*

private const val day=24*60*60*1000L

/** Cechy utworu: "a:" artysta, "g:" gatunek, "m:" nastrój, "t:" tag. */
internal fun traits(song:Track):List<String> = song.tags.split(';').filter { it.length>2 }+if(song.artist.isBlank()) emptyList() else listOf("a:"+song.artist.trim().lowercase())

/**
 * Gust, którego aplikacja uczy się na urządzeniu. Każda cecha ma wagę: rośnie, gdy utwór został dosłuchany
 * lub polubiony, i maleje, gdy został pominięty. Po 30 dniach stara waga liczy się o połowę mniej, więc gust może się zmieniać.
 */
internal class Taste(private var marks:Map<String,Mark> = emptyMap(),private var heard:Map<String,Long> = emptyMap(),private var skipped:Map<String,Long> = emptyMap(),val events:Int=0) {
    class Mark(val value:Double,val at:Long)

    /** Od kilku sygnałów można coś sensownie polecić. */
    val known get()=events>=3 && marks.values.any { it.value>0 }
    fun weight(key:String,now:Long)=marks[key]?.let { it.value*.5.pow((now-it.at).coerceAtLeast(0).toDouble()/(30*day)) } ?: 0.0
    fun top(kind:String,count:Int,now:Long)=marks.keys.filter { it.startsWith(kind) }.map { it to weight(it,now) }.filter { it.second>.2 }.sortedByDescending { it.second }.take(count).map { it.first.drop(2) }
    fun since(url:String,now:Long)=heard[url]?.let { now-it }
    fun skippedLately(url:String,now:Long)=skipped[url]?.let { now-it<14*day }==true

    /** Gatunki wskazane przez słuchacza. Wskazany dostaje mocny start, a odznaczony jest zapominany. */
    fun choose(liked:Set<String>,asked:List<String>,now:Long):Taste {
        val next=marks.toMutableMap()
        for(genre in asked) {
            val key="g:$genre"
            if(genre in liked) next[key]=Mark(weight(key,now).coerceAtLeast(4.0),now) else if(likes(genre,now)) next.remove(key)
        }
        // Sam wybór wystarcza, żeby od razu polecać.
        return Taste(next,heard,skipped,if(liked.isEmpty()) events else events.coerceAtLeast(3))
    }
    fun likes(genre:String,now:Long)=weight("g:$genre",now)>=1.5

    /** Dopisuje sygnał. Dodatni znaczy, że się podobało. */
    fun learn(song:Track,signal:Double,now:Long,played:Boolean=false):Taste {
        val next=marks.toMutableMap()
        val tags=song.tags.split(';').count { it.startsWith("t:") }.coerceAtLeast(1)
        for(key in traits(song)) {
            // Gatunek mówi najwięcej, a pojedynczy tag tym mniej, im więcej ich jest.
            val share=when(key.first()) { 'a','g' -> 1.0; 'm' -> .5; else -> 1.2/tags }
            next[key]=Mark((weight(key,now)+signal*share).coerceIn(-12.0,24.0),now)
        }
        val kept=if(next.size<=400) next else next.entries.sortedByDescending { abs(weight(it.key,now)) }.take(300).associate { it.key to it.value }
        fun recent(map:Map<String,Long>)=(map+(song.url to now)).let { if(it.size<=500) it else it.entries.sortedByDescending { row -> row.value }.take(400).associate { row -> row.key to row.value } }
        return Taste(kept,if(played) recent(heard) else heard,if(played && signal<0) recent(skipped) else skipped,events+1)
    }

    fun save()=buildJsonObject {
        put("events",events)
        putJsonObject("marks") { marks.forEach { (key,mark) -> putJsonArray(key) { add(mark.value); add(mark.at) } } }
        putJsonObject("heard") { heard.forEach { (url,at) -> put(url,at) } }
        putJsonObject("skipped") { skipped.forEach { (url,at) -> put(url,at) } }
    }
    companion object {
        fun load(value:JsonElement?):Taste = runCatching {
            val root=value!!.jsonObject
            fun times(name:String)=root[name]!!.jsonObject.mapValues { it.value.jsonPrimitive.long }
            Taste(root["marks"]!!.jsonObject.mapValues { (_,row) -> Mark(row.jsonArray[0].jsonPrimitive.double,row.jsonArray[1].jsonPrimitive.long) },times("heard"),times("skipped"),root["events"]!!.jsonPrimitive.int)
        }.getOrDefault(Taste())
    }
}

/** Jak bardzo podobne są dwa utwory, od 0 do 1. */
internal fun alike(a:Track,b:Track):Double {
    if(a.artist.isNotBlank() && a.artist.equals(b.artist,true)) return 1.0
    val x=a.tags.split(';').filter { it.isNotEmpty() }.toSet()
    val y=b.tags.split(';').filter { it.isNotEmpty() }.toSet()
    return if(x.isEmpty() || y.isEmpty()) 0.0 else .6*(x intersect y).size/(x union y).size
}

private val talk=setOf("g:Podcasts","g:Audiobooks","g:Comedy","g:Spoken Word")

/**
 * Układa polecane z [pool], w której utwory stoją od najpopularniejszych.
 * Najpierw ocenia każdy utwór, a potem wybiera po jednym, odejmując punkty za podobieństwo do już wybranych.
 * Co piąte miejsce dostaje coś spoza znanych gatunków, żeby lista nie zamknęła się w jednym stylu.
 */
internal fun suggest(pool:List<Track>,taste:Taste,now:Long,count:Int,seed:Long=now/day,owned:Set<String> = emptySet()):List<Track> {
    val random=Random(seed)
    val songs=pool.distinctBy { it.url }.filter { song -> song.tags.split(';').none { it in talk } }
    val peak=songs.flatMap(::traits).filter { !it.startsWith("a:") }.maxOfOrNull { abs(taste.weight(it,now)) }?.coerceAtLeast(1.0) ?: 1.0
    fun kind(song:Track,prefix:String)=traits(song).filter { it.startsWith(prefix) }.map { taste.weight(it,now)/peak }
    class Row(val song:Track,val score:Double,val fresh:Boolean)
    val rows=songs.mapIndexed { i,song ->
        val genre=kind(song,"g:").maxOrNull() ?: 0.0
        val mood=kind(song,"m:").maxOrNull() ?: 0.0
        val tags=kind(song,"t:").sum().coerceIn(-1.0,1.0)
        val artist=traits(song).firstOrNull { it.startsWith("a:") }?.let { tanh(taste.weight(it,now)/3) } ?: 0.0
        val ago=taste.since(song.url,now)
        val tired=when { ago==null -> 0.0; ago<2*day -> 1.4; ago<14*day -> .5; else -> .1 }+if(song.url in owned) 1.2 else 0.0
        val score=1.0*genre+.35*mood+.45*tags+.8*artist+.35*(1-i.toDouble()/songs.size)+.2*random.nextDouble()-tired-if(taste.skippedLately(song.url,now)) 2.0 else 0.0
        Row(song,score,abs(genre)<.08 && artist==0.0 && ago==null)
    }.toMutableList()
    val out=ArrayList<Track>()
    while(out.size<count && rows.isNotEmpty()) {
        val near=out.takeLast(6)
        val open=rows.filter { row -> row.song.artist.isBlank() || out.count { it.artist.equals(row.song.artist,true) }<if("g:Classical" in row.song.tags) 6 else 2 }.ifEmpty { break }
        val discover=out.size%5==4
        val from=if(discover) open.filter { it.fresh }.ifEmpty { open } else open
        val best=from.maxBy { row -> row.score-.9*(near.maxOfOrNull { alike(it,row.song) } ?: 0.0) }
        out+=best.song; rows-=best
    }
    return out
}

/** Gatunki, które słuchacz lubi na tyle, żeby trzymać się tylko ich. */
internal fun Taste.genres(now:Long)=top("g:",6,now).filter { likes(it,now) }

/** Zostawia utwory z [genres] i od lubianych artystów. Bez znanych gatunków przepuszcza wszystko. */
internal fun keepTo(genres:List<String>,pool:List<Track>,taste:Taste,now:Long):List<Track> {
    if(genres.isEmpty()) return pool
    val wanted=genres.map { "g:$it" }
    return pool.filter { song -> traits(song).any { it in wanted || it.startsWith("a:") && taste.weight(it,now)>.8 } }
}
/** Zbiera kandydatów tylko z lubianych gatunków i od lubianych artystów. Ogólne hity są dopiero wtedy, gdy nic o guście nie wiadomo. */
private suspend fun Catalog.pool(taste:Taste,now:Long,genres:List<String>):List<Track> = coroutineScope {
    val asks:List<suspend ()->List<Track>> = genres.take(4).flatMap { genre -> if(genre=="Classical") listOf(suspend { classical(now/day) }) else listOf(suspend { trending(genre) },suspend { trending(genre,"month") }) }+
        taste.top("a:",3,now).map { artist -> suspend { audius(artist).filter { it.artist.equals(artist,true) } } }+
        // Oznaczenie Classical na Audius nic nie znaczy, więc klasyka jest tylko z wybranych źródeł.
        suspend { underground().filter { "g:Classical" !in it.tags } }+(if(genres.isEmpty()) listOf(suspend { trending() }) else emptyList())
    val found=asks.map { ask -> async { try { ask() } catch(e:CancellationException) { throw e } catch(_:Exception) { emptyList() } } }.awaitAll()
    keepTo(genres,weave(found),taste,now)
}
/** Utwory, które już masz w bibliotece lub ulubionych, ustępują miejsca nowym. */
internal suspend fun Catalog.forYou(player:Player,count:Int=30):List<Track> {
    val taste=player.taste
    val now=player.now()
    if(!taste.known) return emptyList()
    val pool=pool(taste,now,taste.genres(now))
    return suggest(pool,taste,now,count,owned=pool.filter { player.liked(it) || player.songs.any { song -> song.url==it.url } }.map { it.url }.toSet())
}

/** Radio z utworu: jego cechy ważą więcej niż cały dotychczasowy gust. */
internal suspend fun Catalog.similar(song:Track,taste:Taste,now:Long,known:Set<String>,count:Int=20):List<Track> {
    val focus=(1..2).fold(taste) { sum,_ -> sum.learn(song,8.0,now) }
    // Radio trzyma się gatunku utworu, a gdy go nie zna, gatunków słuchacza.
    val own=song.tags.split(';').filter { it.startsWith("g:") }.map { it.drop(2) }
    // SoundCloud sam wie, co jest podobne do jego utworu.
    val near=if(sourceOf(song.url)==Source.SoundCloud) runCatchingNetwork { cloud.related(song.url.removePrefix(Source.SoundCloud.prefix)) }.orEmpty() else emptyList()
    return suggest(near.ifEmpty { pool(focus,now,own.ifEmpty { taste.genres(now) }) }.filter { it.url!=song.url && it.url !in known },focus,now,count,now)
}

/** Dokłada podobne utwory, gdy kolejka z muzyką z sieci dochodzi do końca. */
@Composable
internal fun KeepPlaying(player:Player,catalog:Catalog) {
    // Stan jest śledzony poza rysowaniem ekranu, dlatego działa też przy zgaszonym telefonie.
    LaunchedEffect(player,catalog) {
        snapshotFlow {
            player.current?.takeIf { player.flowing && player.leads && player.loop==Loop.Off && player.playing && player.index==player.queue.lastIndex && sourceOf(it.url)!=null }
        }.collectLatest { song ->
            if(song==null) return@collectLatest
            val more=catalog.similar(song,player.taste,player.now(),player.queue.map { it.url }.toSet())
            if(player.current?.url==song.url && player.index==player.queue.lastIndex) more.forEach(player::enqueue)
        }
    }
}
