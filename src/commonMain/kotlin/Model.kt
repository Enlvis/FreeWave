import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.serialization.json.*
import kotlin.random.Random

/** [art] i [link] mają tylko utwory z sieci: adres okładki i strona utworu w serwisie. */
data class Track(val name:String,val url:String,val artist:String="",val album:String="",val art:String="",val link:String="",
    /** Cechy do polecania, na przykład "g:Electronic;m:Peaceful;t:techno". Mają je utwory z sieci. */
    val tags:String="")
/** [cover]: "set:3" to gotowa okładka, "own:plik.jpg" to wgrana, a pusta oznacza okładkę pierwszego utworu. */
data class Playlist(val name:String,val urls:List<String>,val cover:String="")

/** Urządzenie, na którym może zagrać muzyka, na przykład telewizor. */
data class Output(val id:String,val name:String)
interface Outputs {
    val devices:List<Output>
    /** Nazwa urządzenia, na którym teraz gra. Pusta oznacza ten telefon. */
    val active:String
    /** System ma własne okno wyboru (AirPlay), więc nie pokazujemy listy. */
    val system:Boolean get()=false
    fun open()
    fun close() {}
    fun choose(device:Output?) {}
}

interface Audio {
    /** Granie na telewizorze. Brak, gdy urządzenie tego nie potrafi. */
    val outputs:Outputs? get()=null
    /** Pliki dla własnego okna wyboru. Brak oznacza okno systemowe. */
    val files:Files? get()=null
    /** Oficjalny odtwarzacz YouTube. Brak, gdy system nie ma widoku przeglądarki, który go uniesie. */
    val tube:Tube? get()=null
    /** Czy aplikacja jest w tle. Filmy z YouTube są wtedy pomijane. */
    val away:Boolean get()=false
    /** Opis utworu dla ekranu telewizora, podawany tuż przed [start]. */
    fun describe(song:Track) {}
    fun volume(level:Float)
    fun pick(add:(List<Track>)->Unit)
    fun start(url:String)
    fun toggle()
    fun stop()
    fun seek(seconds:Double)
    /** Okładka zapisana w pliku. Wywoływana poza głównym wątkiem. */
    fun cover(url:String):ImageBitmap?=null
    /** Kopiuje wybrany obraz do danych aplikacji i oddaje nazwę pliku. */
    fun pickImage(done:(String)->Unit)
    fun image(name:String):ImageBitmap?=null
    fun dropImage(name:String) {}
    /** Zamienia pobrany plik graficzny na obraz. */
    fun decode(data:ByteArray):ImageBitmap?=null
    val loading:Boolean get()=false
    val playing:Boolean
    val ended:Boolean
    val failed:Boolean
    val time:Double
    val duration:Double
}

/** Miejsce na dane, które mają przetrwać zamknięcie aplikacji. */
interface Store {
    fun read():String?
    fun write(value:String)
}
internal object NoStore:Store { override fun read():String?=null; override fun write(value:String) {} }

private val extensions=setOf("mp3","m4a","aac","wav","flac","ogg","opus","aif","aiff","wma","mp4","mka","amr")

/** Tytuł i artysta z tagów, a gdy ich nie ma, z nazwy pliku "Artysta - Tytuł.mp3". */
fun trackOf(file:String,url:String,title:String?=null,artist:String?=null,album:String?=null):Track {
    val plain=if(file.substringAfterLast('.',"").lowercase() in extensions) file.substringBeforeLast('.') else file
    val split=" - " in plain
    return Track(
        title?.trim().orEmpty().ifEmpty { if(split) plain.substringAfter(" - ").trim() else plain.trim() }.ifEmpty { t("Bez tytułu") },
        url,
        artist?.trim().orEmpty().ifEmpty { if(split) plain.substringBefore(" - ").trim() else "" },
        album?.trim().orEmpty())
}

internal enum class Loop { Off,All,One }

@Stable
@OptIn(kotlin.time.ExperimentalTime::class)
private fun epoch()=kotlin.time.Clock.System.now().toEpochMilliseconds()

class Player(val audio:Audio,private val store:Store=NoStore,internal val now:()->Long=::epoch) {
    var songs by mutableStateOf(emptyList<Track>()); private set
    var likes by mutableStateOf(emptySet<String>()); private set
    var recent by mutableStateOf(emptyList<String>()); private set
    var playlists by mutableStateOf(emptyList<Playlist>()); private set
    var lyrics by mutableStateOf(emptyMap<String,String>()); private set
    var host by mutableStateOf(""); private set
    var jamendo by mutableStateOf(""); private set
    internal var taste by mutableStateOf(Taste()); private set
    /** Czy po ostatnim utworze z sieci grać dalej podobne. */
    var flowing by mutableStateOf(true); private set
    /** Utwór, którego odsłuch jeszcze nie został oceniony. */
    private var hearing:Track?=null
    /** Czy pokazywać utwór w statusie Discorda. */
    var sharing by mutableStateOf(true); private set
    /** "pl" albo "en". Pusty oznacza pierwsze uruchomienie, więc aplikacja pokazuje powitanie. */
    var language by mutableStateOf(""); private set
    /** Utwory z sieci, które były słuchane, ale nie trafiły do biblioteki. */
    private var guests by mutableStateOf(emptyList<Track>())

    var queue by mutableStateOf(emptyList<Track>()); private set
    var index by mutableStateOf(-1); private set
    /** Skąd pochodzi kolejka, na przykład nazwa playlisty. */
    var source by mutableStateOf(""); private set
    var shuffled by mutableStateOf(false); private set
    internal var loop by mutableStateOf(Loop.Off); private set
    private var ordered=emptyList<Track>()
    private var loaded=false
    private var blocked=false

    var playing by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var output by mutableStateOf(""); private set
    var time by mutableStateOf(0.0); private set
    var total by mutableStateOf(0.0); private set
    var volume by mutableStateOf(1f); private set

    internal val active get()=loaded
    /** Imię widoczne w pokojach. */
    var nick by mutableStateOf(""); private set
    fun rename(value:String) { nick=value.take(20); save() }
    /** W cudzym pokoju polecenia jadą do prowadzącego. Prawda znaczy, że ktoś się nimi zajął. */
    internal var guide:((Order)->Boolean)?=null
    /** Gość nie dobiera sam podobnych utworów, robi to prowadzący. */
    internal var leads by mutableStateOf(true)
    private fun guided(name:String,songs:List<Track> = emptyList(),value:Double=0.0)=guide?.invoke(Order(name,songs,value))==true
    /** Wykonuje polecenie pokoju na tym urządzeniu, z pominięciem [guide]. */
    internal fun direct(action:Player.()->Unit) { val keep=guide; guide=null; try { action() } finally { guide=keep } }
    /** Ustawia kolejkę pokoju. Gdy bieżący utwór się zgadza, gra dalej bez przerwy. */
    internal fun obey(list:List<Track>) {
        val same=loaded && current?.url==list.first().url
        queue=list; ordered=list; shuffled=false; loop=Loop.Off; source=""
        if(same) index=0 else begin(0)
    }
    /** Czy bieżący utwór gra w odtwarzaczu YouTube, a nie w zwykłym. */
    internal var video by mutableStateOf(false); private set
    private val tube get()=audio.tube?.takeIf { video }

    internal val covers=mutableStateMapOf<String,ImageBitmap?>()
    val current get()=queue.getOrNull(index)
    val newest get()=songs.asReversed()
    fun owns(song:Track)=songs.any { it.url==song.url }
    /** Komunikat pod tytułem, gdy utwór nie chce grać. */
    val problem get()=when {
        !failed -> ""
        video && audio.tube?.error in listOf(101,150) -> t("Właściciel nie pozwala grać tego filmu poza YouTube")
        video -> t("Nie można odtworzyć filmu")+" (${audio.tube?.error})"
        blocked -> t("Podaj klucz Jamendo w Ustawieniach")
        output.isNotEmpty() && current?.let { sourceOf(it.url) }==null && audio.outputs?.system==false -> t("Na telewizorze zagra tylko muzyka z sieci")
        current?.let { sourceOf(it.url) }!=null -> t("Nie można odtworzyć. Sprawdź internet")
        else -> t("Nie można odtworzyć pliku")
    }

    init { restore() }

    fun poll() {
        val film=tube
        if(film!=null) {
            film.poll()
            playing=film.playing
            loading=loaded && film.loading
            output=""
            time=if(loaded) film.time else 0.0
            total=if(loaded) film.duration else 0.0
            failed=loaded && film.failed
            if(loaded && film.ended) finished()
            return
        }
        playing=audio.playing
        loading=loaded && audio.loading
        output=audio.outputs?.active.orEmpty()
        time=audio.time.takeIf { loaded && it.isFinite() } ?: 0.0
        total=audio.duration.takeIf { loaded && it.isFinite() && it>0 } ?: 0.0
        failed=loaded && (audio.failed || blocked)
        if(loaded && audio.ended) finished()
    }
    private fun finished() {
        when {
            loop==Loop.One && fits(index) -> begin(index)
            after(index+1)!=null -> begin(after(index+1)!!)
            loop==Loop.All -> after(0)?.let(::begin)
        }
    }
    private fun fits(at:Int)=!(audio.away && queue[at].url.startsWith(Source.YouTube.prefix))
    /** Najbliższy utwór od [from], który może teraz zagrać. */
    private fun after(from:Int)=(from..queue.lastIndex).firstOrNull(::fits)
    /** Ocenia kończący się odsłuch: dosłuchany uczy, że się podobał, a szybko pominięty, że nie. */
    private fun judge() {
        val song=hearing ?: return
        hearing=null
        if(failed || total<=0 || (if(video) tube?.failed==true else audio.failed)) return
        val part=time/total
        val signal=when { (if(video) tube?.ended==true else audio.ended) || part>.8 || time>240 -> 1.0; part>.4 || time>90 -> .4; time in 2.0..30.0 && part<.25 -> -.8; else -> return }
        taste=taste.learn(song,signal,now(),true)
    }
    private fun begin(at:Int) {
        val song=queue.getOrNull(at) ?: return
        judge()
        hearing=song
        index=at
        loaded=true
        time=0.0; total=0.0
        val film=song.url.takeIf { it.startsWith(Source.YouTube.prefix) }?.removePrefix(Source.YouTube.prefix)
        if(video && film==null) audio.tube?.stop()
        video=film!=null && audio.tube!=null
        val address=if(video) null else streamUrl(song.url,jamendo)
        blocked=address==null && !video
        if(video) { audio.tube?.start(film!!); audio.tube?.volume(volume) }
        audio.describe(song)
        if(address!=null) audio.start(address) else audio.stop()
        recent=(listOf(song.url)+recent).distinct().take(24)
        guests=(listOf(song)+guests).distinctBy { it.url }.filter { it.url in recent && !owns(it) }
        save()
    }

    /** Gra listę w tej kolejności, w jakiej widać ją na ekranie. */
    fun play(list:List<Track>,song:Track?=null,shuffle:Boolean=false,from:String="") {
        if(list.isEmpty()) return
        if(guide!=null) { val first=song ?: if(shuffle) list.random() else list.first(); if(guided("play",listOf(first)+(if(shuffle) (list-first).shuffled() else list.dropWhile { it!=first }.drop(1)))) return }
        source=from
        ordered=list
        shuffled=shuffle
        val first=song ?: if(shuffle) list.random() else list.first()
        queue=if(shuffle) listOf(first)+(list-first).shuffled() else list
        begin(queue.indexOf(first).coerceAtLeast(0))
    }
    fun jump(at:Int) { if(!guided("jump",value=(at-index).toDouble())) begin(at) }
    fun toggle() { if(guided("toggle") || current==null) return; if(!loaded || failed || (if(video) tube?.ended==true else audio.failed || audio.ended)) begin(index) else tube?.toggle() ?: audio.toggle() }
    fun next() {
        if(guided("next") || queue.isEmpty()) return
        (after(index+1) ?: if(loop!=Loop.Off) after(0) else null)?.let(::begin)
    }
    fun previous() {
        if(guided("previous") || queue.isEmpty()) return
        if(time>3 || index==0) { if(loaded) seek(0.0) else begin(index) } else (index-1 downTo 0).firstOrNull(::fits)?.let(::begin)
    }
    fun seek(seconds:Double) { if(loaded && !guided("seek",value=seconds)) { time=seconds; tube?.seek(seconds) ?: audio.seek(seconds) } }
    fun gain(level:Float) { volume=level; audio.volume(level); audio.tube?.volume(level) }

    fun shuffle(random:Random=Random) {
        val song=current ?: return
        // Wspólnej kolejki gość nie miesza.
        if(guide?.invoke(Order("shuffle"))==true) return
        shuffled=!shuffled
        if(shuffled) {
            ordered=queue
            queue=queue.take(index+1)+queue.drop(index+1).shuffled(random)
        } else {
            val known=queue.toSet()
            queue=ordered.filter { it in known }+queue.filter { it !in ordered }
            index=queue.indexOf(song)
        }
    }
    internal fun cycle() { if(guided("loop")) return; loop=Loop.entries[(loop.ordinal+1)%Loop.entries.size] }
    fun playNext(song:Track) {
        if(guided("after",listOf(song))) return
        if(current==null) return play(listOf(song))
        queue=queue.toMutableList().apply { add(index+1,song) }
    }
    fun enqueue(song:Track) { if(guided("add",listOf(song))) return; if(current==null) play(listOf(song)) else queue=queue+song }
    fun dequeue(at:Int) {
        if(at==index || at !in queue.indices || guided("drop",value=(at-index).toDouble())) return
        queue=queue.toMutableList().apply { removeAt(at) }
        if(at<index) index--
    }

    fun add(tracks:List<Track>) { songs=(songs+tracks).distinctBy { it.url }; save() }
    fun remove(song:Track) {
        songs=songs.filter { it.url!=song.url }
        likes=likes-song.url
        recent=recent-song.url
        lyrics=lyrics-song.url
        playlists=playlists.map { it.copy(urls=it.urls-song.url) }
        ordered=ordered.filter { it.url!=song.url }
        val active=current?.url==song.url
        val before=queue.take(index.coerceAtLeast(0)).count { it.url==song.url }
        queue=queue.filter { it.url!=song.url }
        index-=before
        if(active) {
            val go=playing
            audio.stop(); audio.tube?.stop(); video=false; loaded=false; playing=false; time=0.0; total=0.0
            if(queue.isEmpty()) index=-1 else { index=index.coerceIn(0,queue.lastIndex); if(go) begin(index) }
        }
        save()
    }
    fun liked(song:Track)=song.url in likes
    fun like(song:Track) { keep(song); taste=taste.learn(song,if(liked(song)) -2.5 else 2.5,now()); likes=if(liked(song)) likes-song.url else likes+song.url; save() }
    fun write(song:Track,text:String) { lyrics=if(text.isBlank()) lyrics-song.url else lyrics+(song.url to text); save() }
    /** Ulubione i playlisty trzymają tylko utwory z biblioteki, więc utwór z sieci trafia do niej od razu. */
    private fun keep(song:Track) { if(!owns(song)) { songs=songs+song; guests=guests.filter { it.url!=song.url } } }
    fun key(value:String) { jamendo=value.trim(); save() }
    fun server(value:String) { host=value; save() }
    fun flow(value:Boolean) { flowing=value; save() }
    internal fun prefer(liked:Set<String>,asked:List<String>) { taste=taste.choose(liked,asked,now()); save() }
    fun forget() { taste=Taste(); save() }
    fun share(value:Boolean) { sharing=value; save() }
    fun speak(value:String) { language=value; english=value=="en"; save() }

    fun create(name:String):Boolean {
        val title=name.trim()
        if(title.isEmpty() || playlists.any { it.name==title }) return false
        playlists=playlists+Playlist(title,emptyList(),"set:${playlists.size%PresetCount}"); save()
        return true
    }
    fun delete(list:String) { dress(list,""); playlists=playlists.filter { it.name!=list }; save() }
    fun dress(list:String,cover:String) {
        val old=playlists.firstOrNull { it.name==list }?.cover ?: return
        if(old!=cover && old.startsWith("own:")) { covers.remove(old); audio.dropImage(old.removePrefix("own:")) }
        playlists=playlists.map { if(it.name==list) it.copy(cover=cover) else it }; save()
    }
    fun put(list:String,song:Track) { keep(song); taste=taste.learn(song,1.5,now()); edit(list) { (it+song.url).distinct() } }
    fun take(list:String,song:Track)=edit(list) { it-song.url }
    private fun edit(list:String,change:(List<String>)->List<String>) {
        playlists=playlists.map { if(it.name==list) it.copy(urls=change(it.urls)) else it }; save()
    }
    fun resolve(urls:Collection<String>):List<Track> {
        val byUrl=(guests+songs).associateBy { it.url }
        return urls.mapNotNull(byUrl::get)
    }

    private fun save() = store.write(buildJsonObject {
        fun rows(name:String,list:List<Track>)=putJsonArray(name) { list.forEach { s -> addJsonArray { listOf(s.url,s.name,s.artist,s.album,s.art,s.link,s.tags).forEach { add(it) } } } }
        rows("songs",songs)
        rows("guests",guests)
        putJsonArray("likes") { likes.forEach { add(it) } }
        putJsonArray("recent") { recent.forEach { add(it) } }
        putJsonArray("playlists") { playlists.forEach { p -> addJsonObject { put("name",p.name); put("cover",p.cover); putJsonArray("urls") { p.urls.forEach { add(it) } } } } }
        putJsonObject("lyrics") { lyrics.forEach { (url,text) -> put(url,text) } }
        put("host",host)
        put("jamendo",jamendo)
        put("language",language)
        put("sharing",sharing)
        put("nick",nick)
        put("flowing",flowing)
        put("taste",taste.save())
    }.toString())

    private fun restore() {
        val root=runCatching { store.read()?.let { Json.parseToJsonElement(it).jsonObject } }.getOrNull() ?: return
        fun strings(value:JsonElement?)=(value as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        // Starsze zapisy mają cztery pola, bo nie znały utworów z sieci.
        fun rows(name:String)=(root[name] as? JsonArray).orEmpty().mapNotNull { row ->
            strings(row).takeIf { it.size>=4 }?.let { Track(it[1],it[0],it[2],it[3],it.getOrElse(4) { "" },it.getOrElse(5) { "" },it.getOrElse(6) { "" }) }
        }
        songs=rows("songs")
        guests=rows("guests")
        likes=strings(root["likes"]).toSet()
        recent=strings(root["recent"])
        playlists=(root["playlists"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { p ->
            (p["name"] as? JsonPrimitive)?.contentOrNull?.let { Playlist(it,strings(p["urls"]),(p["cover"] as? JsonPrimitive)?.contentOrNull.orEmpty()) }
        }
        lyrics=(root["lyrics"] as? JsonObject).orEmpty().mapNotNull { (url,text) -> (text as? JsonPrimitive)?.contentOrNull?.let { url to it } }.toMap()
        host=(root["host"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        jamendo=(root["jamendo"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        nick=(root["nick"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        flowing=(root["flowing"] as? JsonPrimitive)?.contentOrNull!="false"
        taste=Taste.load(root["taste"])
        sharing=(root["sharing"] as? JsonPrimitive)?.contentOrNull!="false"
        language=(root["language"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        // Ostatni utwór wraca do miniodtwarzacza, ale nie gra bez kliknięcia.
        resolve(recent.take(1)).firstOrNull()?.let { last ->
            queue=if(owns(last)) newest else listOf(last); ordered=queue; index=queue.indexOf(last)
        }
    }
}

internal fun clock(s:Double):String { val t=s.toInt().coerceAtLeast(0); return "${t/60}:${(t%60).toString().padStart(2,'0')}" }
internal fun plural(n:Int,one:String,few:String,many:String)="$n "+when {
    n==1 -> one
    n%10 in 2..4 && n%100 !in 12..14 -> few
    else -> many
}
internal fun songCount(n:Int)=if(english) "$n song${if(n==1) "" else "s"}" else plural(n,"utwór","utwory","utworów")
