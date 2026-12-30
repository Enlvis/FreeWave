import androidx.compose.runtime.*
import kotlin.io.encoding.Base64
import kotlin.math.abs
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

/** Bez I, O, 0 i 1, bo łatwo je pomylić przy dyktowaniu kodu. */
private const val signs="ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
internal fun newCode()=chance(8).map { signs[(it.toInt() and 255)%32] }.joinToString("").let { "${it.take(4)}-${it.drop(4)}" }
/** Porządkuje wpisany kod: wielkie litery i myślnik po czterech znakach. */
internal fun tidyCode(text:String)=text.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(8).let { if(it.length>4) it.take(4)+"-"+it.drop(4) else it }
internal fun validCode(code:String)=code.length==9 && code.filter { it!='-' }.all { it in signs }

/**
 * Klucze pokoju wyliczone z kodu. Przekaźnik widzi tylko [tag], z którego kodu nie da się odczytać,
 * a wielokrotne liczenie skrótu spowalnia zgadywanie kodów.
 */
internal class Keys(code:String) {
    private val root=(1..20000).fold(sha256("FreeWave pokój 1 $code".encodeToByteArray())) { key,_ -> sha256(key) }
    private fun part(name:String)=hmac(root,name.encodeToByteArray())
    private val cipher=part("szyfr")
    private val seal=part("pieczęć")
    val tag=part("adres").hex().take(40)
    fun lock(text:String):String {
        val nonce=chance(12)
        val body=nonce+chacha(cipher,nonce,text.encodeToByteArray())
        return Base64.encode(body+hmac(seal,body).copyOf(16))
    }
    /** Oddaje nic, gdy wiadomość jest uszkodzona albo napisał ją ktoś bez kodu. */
    fun open(text:String):String? {
        if(text.length>60000) return null
        val all=runCatching { Base64.decode(text) }.getOrNull()?.takeIf { it.size>28 } ?: return null
        val body=all.copyOf(all.size-16)
        val mark=hmac(seal,body)
        var wrong=0
        for(i in 0..15) wrong=wrong or (mark[i].toInt() xor all[body.size+i].toInt())
        return if(wrong!=0) null else chacha(cipher,body.copyOf(12),body.copyOfRange(12,body.size)).decodeToString()
    }
}

/** Polecenie z odtwarzacza gościa, które wykonuje prowadzący. */
internal class Order(val name:String,val songs:List<Track> = emptyList(),val value:Double=0.0)
internal data class Person(val id:String,val name:String,val since:Long,val seen:Long,val leads:Boolean)
internal class Spark(val key:Long,val kind:Int,val name:String)

private val addresses=mapOf(Source.Audius to Regex("[a-zA-Z0-9]{1,20}"),Source.Jamendo to Regex("[0-9]{1,12}"),Source.SoundCloud to Regex("[0-9]{1,18}"),Source.YouTube to Regex("[a-zA-Z0-9_-]{11}"),Source.Archive to Regex("[a-zA-Z0-9._-]{1,120}/[^\\\\?#<>\"]{1,300}"))
/** Czy adres ma postać, jaką nadaje mu serwis. */
internal fun knownAddress(url:String)=sourceOf(url)?.let { addresses.getValue(it).matches(url.removePrefix(it.prefix)) }==true
/** Utwór od innej osoby. Adres trafia do odtwarzacza, więc przechodzi tylko w znanej postaci. */
internal fun safeTrack(row:JsonElement):Track? {
    val s=(row as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull.orEmpty().take(500) }?.takeIf { it.size>=7 } ?: return null
    if(!knownAddress(s[0]) || ".." in s[0]) return null
    fun link(at:Int)=s[at].takeIf { it.startsWith("https://") }.orEmpty()
    return Track(s[1].ifBlank { "?" },s[0],s[2],s[3],link(4),link(5),s[6])
}
private fun JsonArrayBuilder.put(song:Track)=addJsonArray { listOf(song.url,song.name,song.artist,song.album,song.art,song.link,song.tags).forEach { add(it) } }

/**
 * Pokój, w którym wszyscy słyszą to samo. Muzyka nim nie płynie: prowadzący mówi, co gra i w której sekundzie,
 * a każdy pobiera utwór sam. Gdy prowadzący wyjdzie, przejmuje go osoba, która jest w pokoju najdłużej.
 */
@Stable
internal class Room(private val player:Player,val code:String,founder:Boolean,private val wire:Wire) {
    private val keys=Keys(code)
    private val me=chance(6).hex()
    private val now get()=player.now()
    private val since=now
    var leading by mutableStateOf(founder); private set
    /** Czy goście mogą zatrzymywać i zmieniać utwory. Dodawać do kolejki może każdy. */
    var shared by mutableStateOf(true); private set
    var people by mutableStateOf(listOf(Person(me,player.nick,since,since,founder))); private set
    var links by mutableStateOf(0); private set
    /** Czy ktoś już prowadzi. Gość bez prowadzącego jeszcze szuka pokoju. */
    var found by mutableStateOf(founder); private set
    var sparks by mutableStateOf(emptyList<Spark>()); private set
    /** Krótki komunikat, na przykład że ktoś dołączył. */
    var note by mutableStateOf(""); private set
    private var noteAt=0L
    /** Utwór prowadzącego, którego nie da się pobrać, bo jest plikiem na jego urządzeniu. */
    var foreign by mutableStateOf(""); private set

    private var count=now
    private val last=HashMap<String,Long>()
    private fun say(kind:String,build:JsonObjectBuilder.()->Unit={}) {
        wire.send(keys.tag,keys.lock(buildJsonObject { put("k",kind); put("m",me); put("n",++count); put("d",now); build() }.toString()))
    }
    private fun tell(text:String) { note=text; noteAt=now }

    suspend fun live() = coroutineScope {
        val ear=launch { wire.listen(keys.tag,::hear) }
        player.guide=::guide
        try { while(!gone) { tick(); player.leads=leading || !found; delay(200) } } finally { player.guide=null; player.leads=true; ear.cancel() }
    }
    private var gone=false
    /** Żegna się, zanim połączenie zniknie, żeby inni nie czekali. */
    suspend fun leave() { player.guide=null; say("bye"); delay(500); gone=true }
    fun share(value:Boolean) { if(leading) { shared=value; sentAt=0 } }
    fun react(kind:Int) { say("wow") { put("w",kind) }; spark(kind,player.nick) }
    private fun spark(kind:Int,name:String) { if(kind in 0..4) sparks=(sparks+Spark(chance(8).fold(0L) { a,b -> a*256+(b.toInt() and 255) },kind,name)).takeLast(14) }
    fun fade(spark:Spark) { sparks=sparks-spark }

    // Prowadzący
    private var sentAt=0L
    private var sentWhat=""
    private var sentPlace=0.0
    private var sentPlaying=false
    private var revision=0
    private var sentList=emptyList<Track>()
    private fun lead(full:Boolean=false) {
        val song=player.current
        val list=player.queue.drop(player.index.coerceAtLeast(0)).take(16).filter { sourceOf(it.url)!=null }
        val changed=list!=sentList
        if(changed) { revision++; sentList=list }
        sentAt=now; sentWhat=song?.url.orEmpty(); sentPlace=player.time; sentPlaying=player.playing
        say("state") {
            put("s",since); put("p",player.time); put("on",player.playing || player.loading); put("wait",player.loading); put("all",shared); put("r",revision)
            put("u",song?.url?.takeIf { sourceOf(it)!=null }.orEmpty())
            if(song!=null && sourceOf(song.url)==null) put("x",song.name.take(120))
            if(changed || full) putJsonArray("q") { list.forEach { put(it) } }
        }
    }

    // Gość
    private class State(val at:Long,val place:Double,val on:Boolean,val waiting:Boolean,val url:String,val revision:Int)
    private var state:State?=null
    private var stateSeen=0L
    private var leader=""
    private var list=emptyList<Track>()
    private var listRevision=-1
    private var askedAt=0L
    /** O ile zegar prowadzącego wyprzedza nasz. Liczy się pomiar z najkrótszą drogą tam i z powrotem. */
    private var ahead:Long?=null
    private var bestTrip=Long.MAX_VALUE
    private var pingAt=0L
    private var pings=0
    private var joinedAt=0L
    private var fixAt=0L
    private var oddAt=0L
    /** Poprawka na czas buforowania po przewinięciu. Uczy się tylko z błędu, który został po własnej korekcie. */
    private var boost=0.0
    private var corrected=false
    /** Wynik pomiaru zegara, do testu na żywo. */
    internal val clock get()="przesunięcie $ahead ms, droga $bestTrip ms"
    internal fun target():Double? = state?.let { s -> if(s.on && !s.waiting) s.place+(now+(ahead ?: 0)-s.at).coerceAtLeast(0)/1000.0 else s.place }

    private fun follow() {
        val s=state ?: return
        if(s.revision!=listRevision) { if(now-askedAt>2000) { askedAt=now; say("want") }; return }
        if(s.url.isEmpty() || list.firstOrNull()?.url!=s.url) { if(player.playing) player.direct { toggle() }; return }
        val here=player.current?.url
        if(here!=s.url || !player.active) {
            // Na końcu utworu gość bywa o chwilę szybszy, więc nie cofa się od razu.
            if(oddAt==0L) oddAt=now
            val early=here!=null && here==list.getOrNull(1)?.url && player.time<8
            if(now-oddAt<(if(early) 3500 else 0)) return
            oddAt=0; boost=0.0; corrected=false; fixAt=now+1500
            player.direct { obey(list) }
            return
        }
        oddAt=0
        if(player.queue.drop(player.index)!=list) player.direct { obey(list) }
        if(player.failed || player.loading || player.total<=0) return
        val place=target() ?: return
        if(s.on!=player.playing && now>fixAt) { fixAt=now+1200; player.direct { toggle() }; return }
        val late=place-player.time
        if(now>fixAt && abs(late)>(if(s.on && now-joinedAt>20000) .7 else .35) && place<player.total-1) {
            if(corrected && s.on && abs(late)<4) boost=(boost+late*.8).coerceIn(0.0,3.0)
            corrected=true; fixAt=now+3500
            player.direct { seek((place+if(s.on) boost else 0.0).coerceAtLeast(0.0)) }
        } else if(now>fixAt+4000) corrected=false
    }

    /** Przechwytuje przyciski gościa. Oddaje prawdę, gdy polecenie pojechało do prowadzącego. */
    internal fun guide(order:Order):Boolean {
        if(leading || !found) return false
        val adds=order.name=="add" || order.name=="after"
        if(!adds && !shared) { tell(t("Teraz steruje tylko prowadzący")); return true }
        val songs=order.songs.filter { sourceOf(it.url)!=null }.take(20)
        if(order.songs.isNotEmpty() && songs.isEmpty()) { tell(t("Plików z urządzenia inni nie usłyszą. Wybierz muzykę z sieci.")); return true }
        say("do") { put("o",order.name); put("v",order.value); putJsonArray("q") { songs.forEach { put(it) } } }
        if(adds) tell(t("Dodano do wspólnej kolejki"))
        return true
    }
    private fun apply(order:Order,name:String) {
        when(order.name) {
            "toggle" -> player.toggle()
            "next" -> player.next()
            "previous" -> player.previous()
            "seek" -> player.seek(order.value.coerceIn(0.0,36000.0))
            "jump" -> player.jump(player.index+order.value.toInt().coerceIn(0,40))
            "drop" -> player.dequeue(player.index+order.value.toInt().coerceIn(1,40))
            "play" -> if(order.songs.isNotEmpty()) player.play(order.songs,from=name)
            "add" -> order.songs.forEach(player::enqueue)
            "after" -> order.songs.firstOrNull()?.let(player::playNext)
        }
        sentAt=0
    }

    private var hereAt=0L
    internal fun tick() {
        links=wire.links
        if(note.isNotEmpty() && now-noteAt>3500) note=""
        if(now-hereAt>7000 || hereAt==0L) { hereAt=now; say("here") { put("a",player.nick); put("s",since); put("l",leading) } }
        val alive=people.filter { it.id==me || now-it.seen<24000 }.map { if(it.id==me && (it.leads!=leading || it.name!=player.nick)) it.copy(name=player.nick,leads=leading) else it }
        if(alive!=people) people=alive
        if(leading) {
            val drift=abs(player.time-(sentPlace+if(sentPlaying) (now-sentAt)/1000.0 else 0.0))
            val news=player.current?.url.orEmpty()!=sentWhat || player.playing!=sentPlaying || drift>1.2 || player.queue.drop(player.index.coerceAtLeast(0)).take(16).filter { sourceOf(it.url)!=null }!=sentList
            if(now-sentAt>4000 || news && now-sentAt>350) lead()
            return
        }
        if(found && now-stateSeen>13000) {
            // Prowadzący zniknął. Wszyscy wybierają tak samo, więc nie muszą się naradzać.
            val heir=people.filter { it.id!=leader }.minWithOrNull(compareBy({ it.since },{ it.id }))
            if(heir?.id==me) { leading=true; foreign=""; sentList=emptyList(); revision=listRevision+1; tell(t("Teraz prowadzisz ten pokój")); return }
        }
        // Pierwszy pomiar potrafi czekać na połączenie, dlatego na początku jest ich kilka.
        if(found && now-pingAt>(if(pings<6) 700 else 15000)) { pingAt=now; pings++; say("ping") { put("t",now) } }
        follow()
    }

    internal fun hear(text:String) {
        val row=keys.open(text)?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return
        fun word(key:String)=(row[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
        fun number(key:String)=word(key).toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        fun long(key:String)=word(key).toLongOrNull() ?: 0L
        val from=word("m").take(20)
        if(from.isEmpty() || from==me) return
        // Stara albo powtórzona wiadomość nic nie zmienia.
        if(abs(now-long("d"))>15*60*1000 || long("n")<=(last[from] ?: 0L)) return
        if(last.size>200) last.clear()
        last[from]=long("n")
        val name=people.firstOrNull { it.id==from }?.name ?: t("Słuchacz")
        fun songs()=(row["q"] as? JsonArray).orEmpty().take(20).mapNotNull(::safeTrack)
        when(word("k")) {
            "here" -> {
                val who=Person(from,word("a").filter { it>=' ' }.trim().take(20).ifEmpty { t("Słuchacz") },long("s"),now,word("l")=="true")
                val new=people.none { it.id==from }
                if(new && people.size>=50) return
                people=(people.filter { it.id!=from }+who).sortedWith(compareBy({ it.since },{ it.id }))
                if(new) { hereAt=0; if(found) tell(who.name+" "+t("dołącza")); if(leading) lead(true) }
            }
            "bye" -> { people=people.filter { it.id!=from }; tell(name+" "+t("wychodzi")); if(from==leader) stateSeen=0 }
            "want" -> if(leading) lead(true)
            "ping" -> if(leading) say("pong") { put("to",from); put("t",long("t")); put("h",now) }
            "pong" -> if(from==leader && word("to")==me) {
                val trip=now-long("t")
                if(trip in 0..8000 && trip<=bestTrip) { bestTrip=trip+30; ahead=long("h")-(long("t")+now)/2 }
            }
            "wow" -> spark(number("w").toInt(),name)
            "do" -> if(leading && (shared || word("o") in listOf("add","after"))) apply(Order(word("o").take(10),songs(),number("v")),name)
            "state" -> {
                // Dwóch prowadzących naraz zdarza się po zerwaniu sieci. Zostaje ten, kto jest dłużej.
                if(leading) { if(compareValuesBy(long("s") to from,since to me,{ it.first },{ it.second })<0) { leading=false; found=true } else return }
                if(from!=leader) { leader=from; listRevision=-1; ahead=null; bestTrip=Long.MAX_VALUE; pings=0; joinedAt=now }
                found=true; stateSeen=now
                shared=word("all")=="true"
                foreign=word("x").take(120)
                (row["q"] as? JsonArray)?.let { list=songs(); listRevision=number("r").toInt() }
                if(ahead==null) ahead=long("d")-now
                state=State(long("d"),number("p").coerceIn(0.0,360000.0),word("on")=="true",word("wait")=="true",word("u"),number("r").toInt())
            }
        }
    }
}
