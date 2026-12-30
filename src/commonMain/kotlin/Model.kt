import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.serialization.json.*
import kotlin.io.encoding.Base64
import kotlin.math.pow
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
    /** Czy system ma okno logowania do SoundCloud. Bez niego sesję wkleja się ręcznie. */
    val canLogin:Boolean get()=false
    /** Otwiera okno logowania i oddaje sesję. Po zamknięciu okna nic się nie dzieje. */
    fun login(done:(String)->Unit) {}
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
    /** Bajty wgranej okładki, żeby mogła trafić do kopii zapasowej, i droga powrotna. */
    fun imageFile(name:String):ByteArray?=null
    fun putImage(name:String,data:ByteArray) {}
    /** Zapisuje plik tam, gdzie wskaże użytkownik. Gdy zamknie okno, nic się nie dzieje. */
    fun saveFile(name:String,text:String,done:(Boolean)->Unit) {}
    /** Otwiera jeden plik wskazany przez użytkownika. */
    fun openFile(done:(Picked)->Unit) {}
    /** Czy ten system pozwala kształtować dźwięk. */
    val tunable:Boolean get()=false
    /** Poziomy z [tones] w decybelach. Pusta lista wyłącza korektor. */
    fun equalize(gains:List<Float>) {}
    /** Zestawy głośników, na które system umie rozłożyć muzykę. Pusta lista oznacza brak dźwięku przestrzennego. */
    val stages:List<Rig> get()=emptyList()
    /** Brak ustawienia wyłącza dźwięk przestrzenny. */
    fun surround(space:Space?) {}
    /** Sprawdza, ile kanałów ma teraz wyjście. Zero oznacza, że nie wiadomo. */
    fun speakers(done:(Int)->Unit)=done(0)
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
/** Przez tyle ostatnich sekund wyłącznik czasowy ścisza muzykę. */
private const val fadeTime=30.0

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
    /** Sesja SoundCloud. Zostaje na urządzeniu i nie trafia do kopii zapasowej. */
    internal var cloud by mutableStateOf(""); private set
    internal var cloudName by mutableStateOf(""); private set
    /** Polubione, które już kiedyś przyszły z konta. Zdjęte tutaj serce nie wraca przy następnej synchronizacji. */
    private var cloudSeen=emptySet<String>()
    /** Playlisty z konta: numer w SoundCloud i nazwa we FreeWave. */
    private var cloudLists=emptyMap<String,String>()
    /** Szuka adresu dźwięku w serwisie, który podaje go dopiero na pytanie. Ustawia go App. */
    internal var finder:((Track,(String?)->Unit)->Unit)?=null
    private var finding=false
    /** Numer ostatniego polecenia. Spóźniony adres starszego utworu niczego już nie włączy. */
    private var turn=0
    private fun halt() { turn++; finding=false; audio.stop(); audio.tube?.stop(); video=false }
    /** Czy po ostatnim utworze z sieci grać dalej podobne. */
    var flowing by mutableStateOf(true); private set
    /** Utwór, którego odsłuch jeszcze nie został oceniony. */
    private var hearing:Track?=null
    /** Czy pokazywać utwór w statusie Discorda. */
    var sharing by mutableStateOf(true); private set
    /** "pl" albo "en". Pusty oznacza pierwsze uruchomienie, więc aplikacja pokazuje powitanie. */
    var language by mutableStateOf(""); private set
    /** Pliki z kopii zapasowej, które mogły zmienić adres. Dodane ponownie wracają na swoje miejsca. */
    internal var lost by mutableStateOf(emptySet<String>()); private set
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
        video && audio.tube?.error in listOf(101,150) -> t("YouTube nie pozwala zagrać tego filmu w aplikacji")
        video -> t("Nie można odtworzyć filmu")+" (${audio.tube?.error})"
        blocked && current?.let { sourceOf(it.url) }==Source.SoundCloud -> t("SoundCloud nie podał tego utworu. Spróbuj ponownie")
        blocked -> t("Podaj klucz Jamendo w Ustawieniach")
        output.isNotEmpty() && current?.let { sourceOf(it.url) }==null && audio.outputs?.system==false -> t("Na telewizorze zagra tylko muzyka z sieci")
        current?.let { sourceOf(it.url) }!=null -> t("Nie można odtworzyć. Sprawdź internet")
        else -> t("Nie można odtworzyć pliku")
    }

    /** Wyłącznik czasowy: liczba minut, zero na koniec bieżącego utworu albo nic, gdy jest wyłączony. */
    var sleepFor by mutableStateOf<Int?>(null); private set
    /** Ile sekund zostało. Liczy się tylko przy wyłączaniu po czasie. */
    var sleepLeft by mutableStateOf(0); private set
    /** Czy przed końcem powoli ściszać i czy dograć utwór, gdy czas minie. */
    var fading by mutableStateOf(true); private set
    var finishing by mutableStateOf(false); private set
    /** Pora się zatrzymać. App najpierw wychodzi z pokoju, bo prowadzący włączyłby muzykę z powrotem, a potem woła [rest]. */
    internal var tired=false; private set
    private var until=0L
    private var hush=1f
    fun sleep(minutes:Int) { sleepFor=minutes; until=now()+minutes*60_000L; sleepLeft=minutes*60; tired=false; hush=1f; doze() }
    fun wake() { sleepFor=null; sleepLeft=0; tired=false; hush=1f; blend() }
    /** Przełącza czasy jednym przyciskiem pilota. */
    internal fun nap() { when(val m=sleepFor) { null -> sleep(15); 0 -> wake(); else -> if(m<30) sleep(30) else if(m<60) sleep(60) else sleep(0) } }
    fun fade(value:Boolean) { fading=value; save(); doze() }
    fun finish(value:Boolean) { finishing=value; save(); doze() }
    private fun doze() {
        val minutes=sleepFor
        if(minutes!=null && !tired) {
            if(minutes>0) {
                val left=until-now()
                sleepLeft=((left+999)/1000).toInt().coerceAtLeast(0)
                if(left<=0) when {
                    // Muzyka już stoi, więc nie ma czego zatrzymywać.
                    !playing && !loading -> return wake()
                    finishing -> sleepFor=0
                    else -> tired=true
                }
            }
            val left=when { tired -> 0.0; sleepFor!=0 -> if(finishing) null else (until-now())/1000.0; total>0 -> total-time; else -> null }
            val span=if(sleepFor==0) minOf(fadeTime,total/2) else fadeTime
            hush=if(fading && left!=null) (left/span).toFloat().coerceIn(0f,1f) else 1f
        }
        blend()
    }
    /** Zatrzymuje muzykę na tym urządzeniu i zdejmuje wyłącznik. */
    internal fun rest() {
        val over=if(video) tube?.ended==true else audio.ended
        if(over || loading && !playing) {
            judge()
            halt(); loaded=false; playing=false; loading=false; time=0.0; total=0.0
            // Rano gra następny utwór, a nie ten, który właśnie się skończył.
            if(over && loop!=Loop.One) after(index+1)?.let { index=it }
        } else if(playing) direct { toggle() }
        wake()
    }

    /** Poziomy korektora w decybelach, po jednym na każdy z [tones]. */
    var gains by mutableStateOf(flat); private set
    var tuned by mutableStateOf(false); private set
    fun tune(value:Boolean) { tuned=value; shape(); save() }
    /** [keep] zapisuje wybór. Przy przeciąganiu suwaka wystarczy raz, na końcu. */
    fun tune(value:List<Float>,keep:Boolean=true) { gains=value.map { it.coerceIn(-ToneRange,ToneRange) }; tuned=true; shape(); if(keep) save() }
    private fun shape() { audio.equalize(if(tuned) gains else emptyList()); blend() }
    /** Zapas na podbite tony, żeby dźwięk nie trzeszczał. */
    private val spare get()=if(!tuned || !audio.tunable) 1f else 10f.pow(-gains.max().coerceAtLeast(0f)/20)

    /** Dźwięk przestrzenny: czy działa, na czym słuchasz i jak mocny jest (0, 1 albo 2). */
    var spacious by mutableStateOf(false); private set
    var stage by mutableStateOf(Rig.Headphones); private set
    var depth by mutableStateOf(1); private set
    fun space(value:Boolean) { spacious=value; surround(); save() }
    fun space(value:Rig) { stage=value; spacious=true; surround(); save() }
    fun space(value:Int) { depth=value.coerceIn(0,2); spacious=true; surround(); save() }
    /** Kopia z komputera może mieć zestaw, którego telefon nie zna. Wtedy zostają słuchawki. */
    private fun surround() { if(stage !in audio.stages) stage=Rig.Headphones; audio.surround(if(spacious && audio.stages.isNotEmpty()) Space(stage,depth) else null) }

    private var sent=1f
    private var sentFilm=1f
    /** Podaje głośność odtwarzaczom. Telewizor ma własną głośność, której ściszanie ani korektor nie ruszają. */
    private fun blend() {
        val soft=volume*hush
        if(soft!=sentFilm) { sentFilm=soft; audio.tube?.volume(soft) }
        if(audio.outputs?.let { !it.system && it.active.isNotEmpty() }==true) { sent=-1f; return }
        val level=soft*spare
        if(level!=sent) { sent=level; audio.volume(level) }
    }

    init { restore(); if(tuned) shape(); if(spacious) surround() }

    /** Odtwarzacz systemu potrafi rzucić błędem w trakcie zamykania. Stan odczyta wtedy następne odpytanie, a aplikacja działa dalej. */
    fun poll() { try { look() } catch(_:Exception) { }; doze() }
    private fun look() {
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
        playing=audio.playing && !finding
        loading=loaded && (finding || audio.loading)
        output=audio.outputs?.active.orEmpty()
        time=audio.time.takeIf { loaded && it.isFinite() } ?: 0.0
        total=audio.duration.takeIf { loaded && it.isFinite() && it>0 } ?: 0.0
        failed=loaded && !finding && (audio.failed || blocked)
        if(loaded && !finding && audio.ended) finished()
    }
    private fun finished() {
        if(sleepFor==0) { tired=true; return }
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
        turn++
        finding=!video && sourceOf(song.url)==Source.SoundCloud
        val address=if(video) null else streamUrl(song.url,jamendo)
        blocked=address==null && !video && !finding
        if(video) { audio.tube?.start(film!!); audio.tube?.volume(volume*hush) }
        audio.describe(song)
        if(address!=null) audio.start(address) else audio.stop()
        if(finding) find(song)
        recent=(listOf(song.url)+recent).distinct().take(24)
        guests=(listOf(song)+guests).distinctBy { it.url }.filter { it.url in recent && !owns(it) }
        save()
    }

    private fun find(song:Track) {
        val mine=turn
        val ask=finder ?: run { finding=false; blocked=true; return }
        ask(song) { address ->
            if(mine==turn) {
                finding=false
                blocked=address==null
                if(address!=null) { audio.describe(song); audio.start(address) }
            }
        }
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
    fun gain(level:Float) { volume=level; blend(); if(sent<0) audio.volume(level) }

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

    fun add(tracks:List<Track>) { tracks.forEach(::reclaim); songs=(songs+tracks).distinctBy { it.url }; save() }
    /** Ten sam plik pod nowym adresem przejmuje serce, playlisty i tekst starego wpisu. */
    private fun reclaim(song:Track) {
        if(song.url in lost) { lost=lost-song.url; return }
        if(lost.isEmpty() || sourceOf(song.url)!=null) return
        val old=songs.firstOrNull { it.url in lost && it.name.equals(song.name,true) && it.artist.equals(song.artist,true) } ?: return
        fun move(url:String)=if(url==old.url) song.url else url
        fun swap(list:List<Track>)=list.map { if(it.url==old.url) song else it }
        lost=lost-old.url
        songs=swap(songs); queue=swap(queue); ordered=swap(ordered)
        likes=likes.map(::move).toSet(); recent=recent.map(::move).distinct()
        lyrics=lyrics.mapKeys { move(it.key) }
        playlists=playlists.map { it.copy(urls=it.urls.map(::move).distinct()) }
    }
    fun remove(song:Track) {
        songs=songs.filter { it.url!=song.url }
        likes=likes-song.url
        lost=lost-song.url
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
            halt(); loaded=false; playing=false; time=0.0; total=0.0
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
    /** Zakłada playlistę z gotowej listy i oddaje jej nazwę. Zajęta nazwa dostaje numer. */
    internal fun collect(name:String,tracks:List<Track>,keep:Boolean=true):String {
        val base=name.trim().take(80).ifEmpty { t("Nowa playlista") }
        val title=generateSequence(1) { it+1 }.map { if(it==1) base else "$base $it" }.first { free -> playlists.none { it.name==free } }
        songs=(songs+tracks).distinctBy { it.url }
        guests=guests.filter { !owns(it) }
        playlists=playlists+Playlist(title,tracks.map { it.url }.distinct(),"set:${playlists.size%PresetCount}"); if(keep) save()
        return title
    }
    internal fun joinCloud(token:String,name:String) { cloud=token; cloudName=name; save() }
    /** Wylogowuje. Utwory i playlisty zostają, a po powrocie synchronizują się dalej te same. */
    internal fun leaveCloud() { cloud=""; cloudName=""; save() }
    /** Dokłada polubione od najnowszych i odświeża playlisty z konta. Tego, co usunięto tutaj, nie przywraca. */
    internal fun bring(liked:List<Track>,lists:List<Pair<Disc,List<Track>>>) {
        val fresh=liked.filter { it.url !in cloudSeen }.asReversed()
        songs=(songs+fresh).distinctBy { it.url }
        likes=likes+fresh.map { it.url }
        cloudSeen=cloudSeen+liked.map { it.url }
        for((disc,tracks) in lists) {
            if(tracks.isEmpty()) continue
            val name=cloudLists[disc.id]
            if(name==null) { cloudLists=cloudLists+(disc.id to collect(disc.title,tracks,false)); continue }
            if(playlists.none { it.name==name }) continue
            songs=(songs+tracks).distinctBy { it.url }
            // Utwory dołożone tutaj z innych źródeł zostają na końcu.
            playlists=playlists.map { own -> if(own.name!=name) own else own.copy(urls=(tracks.map { it.url }+own.urls.filter { sourceOf(it)!=Source.SoundCloud }).distinct()) }
        }
        guests=guests.filter { !owns(it) }
        save()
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

    private fun save()=store.write(data { put("cloud",cloud); put("cloudName",cloudName) }.toString())
    private fun data(extra:JsonObjectBuilder.()->Unit={})=buildJsonObject {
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
        put("fading",fading)
        put("finishing",finishing)
        put("tuned",tuned)
        putJsonArray("gains") { gains.forEach { add(it) } }
        put("spacious",spacious)
        put("stage",stage.name)
        put("depth",depth)
        putJsonArray("lost") { lost.forEach { add(it) } }
        putJsonArray("cloudSeen") { cloudSeen.forEach { add(it) } }
        putJsonObject("cloudLists") { cloudLists.forEach { (id,name) -> put(id,name) } }
        extra()
    }

    /** Kopia zapasowa: cała biblioteka i wgrane okładki w jednym pliku. */
    fun backup():String=data {
        put("backup",1)
        putJsonObject("pictures") {
            for(name in playlists.mapNotNull(::ownCover)) audio.imageFile(name)?.let { put(name,Base64.encode(it)) }
        }
    }.toString()
    /** Dokłada kopię do tego, co już jest. Niczego nie usuwa, a obecne ustawienia mają pierwszeństwo. */
    internal fun adopt(copy:Saved) {
        val before=songs.map { it.url }.toSet()
        val fresh=copy.playlists.filter { list -> playlists.none { it.name==list.name } }
        for(name in fresh.mapNotNull(::ownCover)) copy.pictures[name]?.let { audio.putImage(name,it) }
        lost=lost+copy.songs.filter { sourceOf(it.url)==null && it.url !in before }.map { it.url }
        songs=(copy.songs+songs).distinctBy { it.url }
        likes=copy.likes+likes
        recent=(recent+copy.recent).distinct().take(24)
        guests=(guests+copy.guests).distinctBy { it.url }.filter { it.url in recent && !owns(it) }
        playlists=playlists.map { own -> own.copy(urls=(own.urls+copy.playlists.firstOrNull { it.name==own.name }?.urls.orEmpty()).distinct()) }+
            fresh.map { list -> if(ownCover(list)?.let { it !in copy.pictures && audio.imageFile(it)==null }==true) list.copy(cover="") else list }
        lyrics=copy.lyrics+lyrics
        cloudSeen=cloudSeen+copy.cloudSeen
        cloudLists=copy.cloudLists+cloudLists
        if(host.isEmpty()) host=copy.host
        if(jamendo.isEmpty()) jamendo=copy.jamendo
        if(nick.isEmpty()) nick=copy.nick
        if(taste.events==0) taste=copy.taste
        if(gains==flat && copy.gains!=flat) { gains=copy.gains; tuned=copy.tuned; shape() }
        if(!spacious && copy.spacious) { spacious=true; stage=copy.stage; depth=copy.depth; surround() }
        save()
        if(current==null) recall()
    }

    private fun restore() {
        val old=Saved.read(store.read() ?: return) ?: return
        songs=old.songs; guests=old.guests; likes=old.likes; recent=old.recent; playlists=old.playlists; lyrics=old.lyrics; lost=old.lost
        host=old.host; jamendo=old.jamendo; nick=old.nick; language=old.language
        flowing=old.flowing; sharing=old.sharing; taste=old.taste
        cloud=old.cloud; cloudName=old.cloudName; cloudSeen=old.cloudSeen; cloudLists=old.cloudLists
        fading=old.fading; finishing=old.finishing; gains=old.gains; tuned=old.tuned; spacious=old.spacious; stage=old.stage; depth=old.depth
        recall()
    }
    /** Ostatni utwór wraca do miniodtwarzacza, ale nie gra bez kliknięcia. */
    private fun recall() {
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
