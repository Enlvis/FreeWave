import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

internal enum class Tab(val label:String,val icon:ImageVector) { Home("Start",Glyph.home),Search("Przeglądaj",Glyph.browse),Library("Biblioteka",Glyph.library) }
internal enum class Kind { Root,Songs,Liked,Artists,Albums,Playlists,Artist,Album,List,Settings,Privacy,Terms,Genre,Online }
internal data class Page(val kind:Kind,val key:String="")

/** Gdzie jest użytkownik: zakładka, otwarte strony, odtwarzacz i menu utworu. */
@Stable
internal class Nav {
    var tab by mutableStateOf(Tab.Home)
    private val stacks=mutableStateMapOf<Tab,List<Page>>()
    val page get()=stacks[tab]?.lastOrNull() ?: Page(Kind.Root)
    val depth get()=stacks[tab]?.size ?: 0
    var query by mutableStateOf("")
    /** Prosi pole wyszukiwania o klawiaturę po dotknięciu lupy na Starcie. */
    var typing by mutableStateOf(false)
    /** Serwis wybrany nad wynikami. Pusty oznacza wszystkie. */
    var filter by mutableStateOf("")
    fun search() { choose(Tab.Search); typing=true }
    var player by mutableStateOf(false)
    var view by mutableStateOf(View.Cover)
    var menu by mutableStateOf<Menu?>(null)
    /** Nazwa playlisty, dla której otwarto wybór okładki. */
    var dressing by mutableStateOf<String?>(null)
    var compact by mutableStateOf(false)
    var casting by mutableStateOf(false)
    /** Szklane okno w Ustawieniach: jamendo, youtube, soundcloud, reset, backup albo import. */
    var popup by mutableStateOf<String?>(null)
    /** Baner na Starcie. Pamięta planszę po powrocie z innej zakładki. */
    val reel=Reel()
    /** Konto SoundCloud. Podglądy ekranów go nie mają. */
    var account by mutableStateOf<Account?>(null)
    /** Import playlisty, który trwa także po zamknięciu okna. */
    var importer by mutableStateOf<Importer?>(null)
    /** Otwarte strony wyłącznika czasowego, korektora i dźwięku przestrzennego. */
    var dozing by mutableStateOf(false)
    var tuning by mutableStateOf(false)
    var spacing by mutableStateOf(false)
    fun expand() { dozing=false; tuning=false; spacing=false; view=View.Cover; player=true }
    /** Pokój, w którym jesteś, i otwarte okno pokoju. */
    var room by mutableStateOf<Room?>(null)
    var rooming by mutableStateOf(false)
    var leaving by mutableStateOf(false)
    /** Otwarte okno wyboru muzyki. */
    var picking by mutableStateOf(false)
    /** Otwarte pytanie o ulubione gatunki. */
    var asking by mutableStateOf(false)
    /** Ktoś pisze w polu tekstowym, więc skróty klawiszowe czekają. */
    val writing=mutableStateOf(false)
    /** Wybrana półka Biblioteki na telewizorze. */
    var shelf by mutableStateOf(Kind.Songs)
    fun open(kind:Kind,key:String="") { rooming=false; dozing=false; tuning=false; spacing=false; stacks[tab]=stacks[tab].orEmpty()+Page(kind,key); compact=false }
    fun choose(next:Tab) { rooming=false; dozing=false; tuning=false; spacing=false; if(tab==next) stacks[next]=emptyList(); tab=next; compact=false }
    val canGoBack get()=dozing || tuning || spacing || rooming || popup!=null || picking || casting || menu!=null || dressing!=null || player || depth>0 || tab!=Tab.Home
    /** Strony wybierane z menu bocznego, które na szerokim ekranie nie potrzebują strzałki cofania. */
    val fromRail get()=depth==1 && page.kind in setOf(Kind.Songs,Kind.Liked,Kind.Albums,Kind.Artists,Kind.Playlists,Kind.List,Kind.Settings)
    fun upIf(wide:Boolean):(()->Unit)?=if(wide && fromRail) null else ::back
    fun back() {
        when {
            dozing -> dozing=false
            tuning -> tuning=false
            spacing -> spacing=false
            rooming -> rooming=false
            popup!=null -> popup=null
            picking -> picking=false
            casting -> casting=false
            menu!=null -> menu=null
            dressing!=null -> dressing=null
            player && view!=View.Cover -> view=View.Cover
            player -> player=false
            depth>0 -> stacks[tab]=stacks[tab].orEmpty().dropLast(1)
            tab!=Tab.Home -> tab=Tab.Home
        }
        compact=false
    }
}
internal enum class View { Cover,Lyrics,Queue }
internal data class Menu(val song:Track,val list:String?=null,val choosing:Boolean=false)

@Composable
fun App(audio:Audio,store:Store,embed:((String)->Unit)?=null,blur:Boolean=true,tv:Boolean=false,glass:((Lens)->RenderEffect)?=null,desk:Desk?=null,updater:Updater?=null,presence:Presence?=null,remote:Remote?=null,bar:Dp=0.dp,lights:Boolean=false,back:@Composable (Boolean,()->Unit)->Unit={ _,_ -> }) {
    val player=remember { Player(audio,store).also { english=(it.language.ifEmpty { Locale.current.language })!="pl" } }
    val web=LocalWeb.current
    val cloud=remember(web) { Cloud(web) }
    val account=remember(player,cloud) { Account(player,cloud) }
    val nav=remember { Nav() }.also { it.account=account }
    LaunchedEffect(account) { account.live() }
    LaunchedEffect(player) {
        player.finder={ song,done -> launch { done(runCatchingNetwork { cloud.stream(song.url.removePrefix(Source.SoundCloud.prefix)) }) } }
        remote?.press={ obey(player,it) }
        while(true) {
            player.poll()
            if(player.tired) {
                nav.room?.let { going -> nav.leaving=true; going.leave(); nav.room=null; nav.leaving=false }
                player.rest()
            }
            remote?.show(card(player)); delay(200)
        }
    }
    // Pokój działa ponad ekranami, więc nie rozłącza się przy ich zmianie ani w tle.
    LaunchedEffect(nav.room) { nav.room?.live() }
    LaunchedEffect(nav.importer) { nav.importer?.run() }
    // Okładka na ekran blokady wczytuje się także wtedy, gdy aplikacji nie widać.
    if(remote!=null) LaunchedEffect(player) { snapshotFlow { player.current }.collectLatest { if(it!=null) loadCover(player,web,it) } }
    val updates=remember(updater) { updater?.let { Updates(it,Internet) } }
    LaunchedEffect(updates) { while(updates!=null) { updates.check(); delay(if(updates.reached) 6*60*60*1000L else 10*60*1000L) } }
    val fresh=player.language.isEmpty()
    if(!fresh && !nav.asking) back(nav.canGoBack,nav::back)
    if(desk!=null) SideEffect { desk.key={ shortcut(player,nav,it) }; desk.drop=player::add }
    if(presence!=null) Share(player,nav,presence)
    CompositionLocalProvider(LocalCloud provides cloud,LocalPresence provides presence,LocalUpdates provides updates,LocalBar provides bar,LocalLights provides lights,LocalBlur provides blur,LocalGlass provides glass) {
        Crossfade(if(fresh) 0 else if(nav.asking) 1 else 2,animationSpec=tween(500)) { part -> if(part==0) Welcome(player,tv=tv,back=back,done=player::speak) else if(part==1) Welcome(player,2,tv,true,back) { nav.asking=false } else if(tv) TvShell(player,nav) else Shell(player,nav,embed) }
    }
}

@Composable
internal fun Shell(player:Player,nav:Nav,embed:((String)->Unit)?=null) = FreeWaveTheme {
    val web=LocalWeb.current
    val cloud=LocalCloud.current
    val catalog=remember(web,cloud) { Catalog(web,cloud ?: Cloud(web)) }
    val scroll=remember {
        object:NestedScrollConnection {
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset {
                if(available.y<-5f) nav.compact=true else if(available.y>5f) nav.compact=false
                return Offset.Zero
            }
        }
    }
    KeepPlaying(player,catalog)
    BoxWithConstraints(Modifier.fillMaxSize().background(Tone.base)) {
        // Tablet w pionie i poziomie, ale nie telefon obrócony na bok.
        val tablet=maxWidth>=720.dp && maxHeight>=560.dp
        val rail=if(tablet) railWidth else 0.dp
        val columns=if(tablet) ((maxWidth-rail)/165.dp).toInt().coerceIn(3,6) else 2
    CompositionLocalProvider(LocalCatalog provides catalog,LocalRail provides rail,LocalColumns provides columns,LocalWriting provides nav.writing) { Box(Modifier.fillMaxSize()) {
        Layers(under={
            Box(Modifier.fillMaxSize().background(Tone.base).nestedScroll(scroll)) {
                AnimatedContent(Triple(nav.tab,nav.page,nav.depth),transitionSpec={
                    if(initialState.first!=targetState.first) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    else {
                        val way=if(targetState.third>=initialState.third) 1 else -1
                        (slideInHorizontally(tween(300)) { it*way/3 }+fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(300)) { -it*way/5 }+fadeOut(tween(160)))
                    }
                }) { (tab,page) ->
                    // Start sam podkłada baner pod panel boczny, reszta zaczyna się obok niego.
                    if(page.kind==Kind.Root && tab==Tab.Home) HomeScreen(player,nav)
                    else Box(Modifier.fillMaxSize().padding(start=rail)) {
                        when {
                            page.kind!=Kind.Root -> LibraryPage(player,nav,page)
                            tab==Tab.Library -> LibraryScreen(player,nav)
                            else -> SearchScreen(player,nav,embed)
                        }
                    }
                }
            }
            if(!nav.player) Pages(player,nav,rail)
            if(tablet) player.current?.let { song -> Mood(player,song,Modifier.width(rail).fillMaxHeight().graphicsLayer { alpha=if(nav.tab==Tab.Home && nav.page.kind==Kind.Root) 0f else .75f; compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(.55f to Color.Black,1f to Color.Transparent),blendMode=BlendMode.DstIn)
            }) }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Transparent,Tone.base.copy(.7f)))))
        }        ) {
            if(tablet) {
                Sidebar(player,nav,Modifier.align(Alignment.CenterStart))
                player.current?.let { song ->
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start=rail).navigationBarsPadding().padding(horizontal=24.dp).padding(bottom=14.dp),contentAlignment=Alignment.Center) {
                        MiniPlayer(player,nav,song,Modifier.widthIn(max=540.dp).fillMaxWidth().height(62.dp),nav::expand)
                    }
                }
            } else BottomBar(player,nav,Modifier.align(Alignment.BottomCenter))
            // W Ustawieniach aktualizacja ma własny wiersz.
            LocalUpdates.current?.takeIf { nav.page.kind!=Kind.Settings }?.let { updates ->
                val scope=rememberCoroutineScope()
                UpdatePill(updates,Modifier.align(Alignment.TopCenter).padding(start=rail).windowInsetsPadding(safeArea).padding(horizontal=16.dp,vertical=10.dp)) { scope.launch { updates.go() } }
            }
            SettingsPopup(player,nav,rail)
            FilePicker(player,nav,rail)
            if(!nav.player) nav.room?.let { RoomSky(it,rail) }
        }
        PlayerSheet(player,nav)
        SongMenu(player,nav)
        CoverMenu(player,nav)
        OutputPage(player,nav)
        if(nav.player) {
            Pages(player,nav,0.dp)
            CompositionLocalProvider(LocalBlur provides false) { nav.room?.let { RoomSky(it,0.dp,84.dp) } }
        }
        TubeWindow(player,nav,rail)
    } } }
}

/** Pełne strony ze szkła. Nad otwartym odtwarzaczem leżą na wierzchu, a poza nim obok panelu bocznego. */
@Composable
private fun BoxScope.Pages(player:Player,nav:Nav,rail:Dp) {
    RoomPage(player,nav,rail)
    SleepPage(player,nav,rail)
    if(player.audio.tunable) TunePage(player,nav,rail)
    if(player.audio.stages.isNotEmpty()) SpacePage(player,nav,rail)
}

private fun mix(a:Dp,b:Dp,t:Float)=a+(b-a)*t

/** Pływający pasek. Przy przewijaniu zwija się do ikony, a miniodtwarzacz zjeżdża obok niej. */
@Composable
private fun BottomBar(player:Player,nav:Nav,modifier:Modifier) {
    val song=player.current
    val c by animateFloatAsState(if(nav.compact && song!=null) 1f else 0f,spring(dampingRatio=.86f,stiffness=420f))
    BoxWithConstraints(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom)).padding(horizontal=20.dp).padding(bottom=10.dp).widthIn(max=560.dp)) {
        val h=64.dp
        val mini=58.dp
        val gap=9.dp
        val full=maxWidth
        Box(Modifier.fillMaxWidth().height(if(song!=null) h+gap+mini else h)) {
            if(song!=null) MiniPlayer(player,nav,song,Modifier.offset(x=(h+gap)*c,y=(h+gap-(h-mini)/2)*c).width(full-(h+gap)*c).height(mini),nav::expand)
            Box(Modifier.align(Alignment.BottomStart).size(mix(full,h,c).coerceAtLeast(h),h).glass(CircleShape)) {
                if(c<.6f) Tabs(nav,Modifier.requiredWidth(full).fillMaxHeight().graphicsLayer { alpha=(1f-c*1.8f).coerceIn(0f,1f) })
                if(c>.4f) Box(Modifier.fillMaxSize().graphicsLayer { alpha=((c-.4f)*2f).coerceIn(0f,1f) }.press(label=t("Pokaż zakładki")) { nav.compact=false },contentAlignment=Alignment.Center) {
                    Icon(nav.tab.icon,t(nav.tab.label),Modifier.size(26.dp),tint=Tone.accentSoft)
                }
            }
        }
    }
}

/** Zakładki z kapsułą, która w ruchu zamienia się w szklaną soczewkę i powiększa ikony pod sobą. Można ją też przeciągnąć palcem. */
@Composable
private fun Tabs(nav:Nav,modifier:Modifier) {
    BoxWithConstraints(modifier.padding(4.dp)) {
        val cell=maxWidth/Tab.entries.size
        val last=Tab.entries.size-1f
        val scope=rememberCoroutineScope()
        val spot=remember { Animatable(nav.tab.ordinal.toFloat()) }
        var held by remember { mutableStateOf(false) }
        LaunchedEffect(nav.tab,held) { if(!held) spot.animateTo(nav.tab.ordinal.toFloat(),spring(.72f,340f)) }
        val busy by remember { derivedStateOf { held || abs(spot.value-spot.targetValue)>.03f } }
        val lens by animateFloatAsState(if(busy) 1f else 0f,tween(if(busy) 90 else 260))
        val stretch=1f+.16f*minOf(1f,abs(spot.value-spot.targetValue))
        val icons=rememberGraphicsLayer()
        val slide=with(LocalDensity.current) { cell.toPx() } // Wewnątrz nagrywanej warstwy nie wolno już przeliczać wymiarów.
        Box(Modifier.matchParentSize().pointerInput(slide) {
            detectHorizontalDragGestures({ held=true },{
                held=false
                val chosen=Tab.entries[spot.value.roundToInt().coerceIn(0,Tab.entries.size-1)]
                if(chosen!=nav.tab) nav.choose(chosen)
            },{ held=false }) { change,by -> change.consume(); scope.launch { spot.snapTo((spot.value+by/slide).coerceIn(0f,last)) } }
        }) {
        Box(Modifier.offset(x=cell*spot.value).width(cell).fillMaxHeight().graphicsLayer { alpha=1f-lens }.clip(CircleShape).background(Color.White.copy(.15f)))
        if(lens>.01f) {
            // Pod soczewką nie może być widać zwykłych ikon, dlatego kapsuła wycina swoje miejsce.
            Box(Modifier.offset(x=cell*spot.value).width(cell).fillMaxHeight().graphicsLayer { scaleX=stretch; scaleY=1f-(stretch-1f)*.3f; alpha=lens }.zIndex(1f)
                .glass(CircleShape,6.dp,Color.White.copy(.08f),soft=2.dp) {
                    scale(1.1f) { translate(-slide*spot.value) { drawLayer(icons) } }
                })
        }
        Row(Modifier.fillMaxSize().drawWithContent { icons.record { this@drawWithContent.drawContent() }; drawLayer(icons) }) {
            Tab.entries.forEach { tab ->
                val active=nav.tab==tab
                val tint by animateColorAsState(if(active) Tone.accentSoft else Tone.text)
                Column(Modifier.weight(1f).fillMaxHeight().semantics { this.selected=active }.press { nav.choose(tab) },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Icon(tab.icon,null,Modifier.size(25.dp),tint=tint)
                    Text(t(tab.label),Modifier.padding(top=2.dp),color=tint,fontSize=11.sp,lineHeight=13.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                }
            }
        }
        }
    }
}

@Composable
internal fun SearchField(nav:Nav,modifier:Modifier,hint:String=t("Utwór, artysta lub link")) {
    val focus=LocalFocusManager.current
    val target=remember { FocusRequester() }
    LaunchedEffect(nav.typing) { if(nav.typing) { nav.typing=false; runCatching { target.requestFocus() } } }
    Row(modifier.height(50.dp).clip(CircleShape).background(Color.White.copy(.10f)).border(.8.dp,Color.White.copy(.10f),CircleShape).padding(start=16.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(Glyph.search,null,Modifier.size(20.dp),tint=Tone.muted)
        BasicTextField(nav.query,{nav.query=it},Modifier.weight(1f).padding(horizontal=10.dp).focusRequester(target).writing().semantics { contentDescription=t("Szukaj muzyki") },singleLine=true,
            textStyle=LocalTextStyle.current.copy(fontSize=17.sp,color=Tone.text),cursorBrush=SolidColor(Tone.accent),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),
            decorationBox={ field ->
                Box(contentAlignment=Alignment.CenterStart) {
                    if(nav.query.isEmpty()) Text(hint,color=Tone.muted,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    field()
                }
            })
        if(nav.query.isNotEmpty()) IconTap(Glyph.close,t("Wyczyść"),size=18.dp,tint=Tone.muted) { nav.query="" }
    }
}

@Composable
private fun MiniPlayer(player:Player,nav:Nav,song:Track,modifier:Modifier,open:()->Unit) {
    BoxWithConstraints(modifier.press(label=t("Otwórz odtwarzacz"),action=open).glass(CircleShape)) {
        val roomy=maxWidth>300.dp
        Row(Modifier.fillMaxSize().padding(start=if(roomy) 18.dp else 12.dp,end=if(roomy) 10.dp else 5.dp),verticalAlignment=Alignment.CenterVertically) {
            // Nowy utwór wjeżdża od dołu, a stary ucieka w górę.
            val change:AnimatedContentTransitionScope<Track>.()->ContentTransform={ (slideInVertically(spring(.8f,340f)) { it }+fadeIn(tween(200))) togetherWith (slideOutVertically(tween(220)) { -it }+fadeOut(tween(140))) }
            AnimatedContent(song,transitionSpec=change,contentKey={ it.url }) { shown -> Cover(player,shown,Modifier.size(38.dp).clip(RoundedCornerShape(9.dp))) }
            AnimatedContent(song,Modifier.weight(1f).padding(start=11.dp,end=4.dp),transitionSpec=change,contentKey={ it.url }) { song -> Column(Modifier.fillMaxWidth()) {
                Text(song.name,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,fontSize=15.sp,lineHeight=19.sp)
                val under=player.problem.ifEmpty { nav.room?.let(::roomLine) ?: song.artist }
                if(under.isNotEmpty()) Text(under,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=13.sp,lineHeight=17.sp,color=if(player.failed) Tone.accentSoft else Color.White.copy(.72f))
            } }
            PlayTap(player,Modifier,25.dp)
            if(roomy) IconTap(Glyph.forward,t("Następny"),size=27.dp,action=player::next)
        }
    }
}

/** Odtwórz lub pauza, a podczas wczytywania z sieci kółko postępu. */
@Composable
internal fun PlayTap(player:Player,modifier:Modifier,size:Dp) {
    if(player.loading) Box(modifier.sizeIn(minWidth=44.dp,minHeight=44.dp),contentAlignment=Alignment.Center) {
        CircularProgressIndicator(Modifier.size(size*.72f).semantics { contentDescription=t("Wczytywanie") },color=Color.White,strokeWidth=size*.08f)
    } else Box(modifier.sizeIn(minWidth=44.dp,minHeight=44.dp).press(action=player::toggle),contentAlignment=Alignment.Center) {
        Morph(if(player.playing) Glyph.pause else Glyph.play,if(player.playing) t("Pauza") else t("Odtwórz"),size,Color.White)
    }
}

/** Panel wysuwany od dołu. Podczas zamykania pokazuje ostatnią treść. */
@Composable
private fun <T:Any> BoxScope.Sheet(value:T?,close:()->Unit,content:@Composable ColumnScope.(T)->Unit) {
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if(value!=null) last=value }
    AnimatedVisibility(value!=null,enter=fadeIn(tween(160)),exit=fadeOut(tween(160))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.55f)).pointerInput(Unit) { detectTapGestures { close() } })
    }
    AnimatedVisibility(value!=null,Modifier.align(Alignment.BottomCenter),
        enter=slideInVertically(spring(.9f,450f)) { it },exit=slideOutVertically(tween(180)) { it }) {
        val shown=value ?: last ?: return@AnimatedVisibility
        Column(Modifier.widthIn(max=560.dp).fillMaxWidth().windowInsetsPadding(safeArea).padding(8.dp).clip(RoundedCornerShape(34.dp)).background(Tone.sheet)
            .pointerInput(Unit) { detectTapGestures { } }.padding(vertical=10.dp).verticalScroll(rememberScrollState())) { content(shown) }
    }
}

@Composable
private fun BoxScope.SongMenu(player:Player,nav:Nav) {
    val catalog=LocalCatalog.current
    val scope=rememberCoroutineScope()
    Sheet(nav.menu,{nav.menu=null}) { menu ->
        val song=menu.song
        fun done(action:()->Unit) { action(); nav.menu=null }
        var naming by remember(menu) { mutableStateOf(false) }
        val handler=LocalUriHandler.current
        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Cover(player,song,Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f).padding(start=13.dp)) {
                Text(song.name,fontWeight=FontWeight.Bold,fontSize=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(song.artist.ifEmpty { t("Nieznany artysta") },color=Tone.muted,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
        HorizontalDivider(Modifier.padding(vertical=6.dp),color=Tone.line)
        if(menu.choosing) {
            if(naming) NameField(t("Nazwa playlisty")) { name -> if(player.create(name)) done { player.put(name.trim(),song) } }
            else MenuRow(Glyph.plus,t("Nowa playlista"),Tone.accentSoft) { naming=true }
            player.playlists.forEach { list -> MenuRow(Glyph.playlist,list.name) { done { player.put(list.name,song) } } }
        } else {
            val liked=player.liked(song)
            MenuRow(if(liked) Glyph.heartFull else Glyph.heart,if(liked) t("Usuń z ulubionych") else t("Dodaj do ulubionych")) { done { player.like(song) } }
            MenuRow(Glyph.playNext,t("Odtwórz jako następny")) { done { player.playNext(song) } }
            MenuRow(Glyph.shuffle,t("Graj podobne")) { done {
                val known=setOf(song.url)
                scope.launch {
                    val more=catalog.similar(song,player.taste,player.now(),known,30)
                    player.play(listOf(song)+more,song,from=song.name)
                }
            } }
            MenuRow(Glyph.queue,t("Dodaj na koniec kolejki")) { done { player.enqueue(song) } }
            MenuRow(Glyph.playlist,t("Dodaj do playlisty")) { nav.menu=menu.copy(choosing=true) }
            if(menu.list!=null) MenuRow(Glyph.close,t("Usuń z tej playlisty")) { done { player.take(menu.list,song) } }
            val source=sourceOf(song.url)
            if(source!=null && song.link.isNotEmpty()) MenuRow(Glyph.link,t("Otwórz w")+" ${source.label}") { done { runCatching { handler.openUri(song.link) } } }
            if(nav.player && song.url==player.current?.url) {
                MenuRow(Glyph.moon,t("Wyłącznik czasowy")) { done { nav.dozing=true } }
                if(player.audio.tunable) MenuRow(Glyph.sliders,t("Korektor")) { done { nav.tuning=true } }
                if(player.audio.stages.isNotEmpty()) MenuRow(Glyph.space,t("Dźwięk przestrzenny")) { done { nav.spacing=true } }
            }
            if(player.owns(song)) MenuRow(Glyph.trash,t("Usuń z biblioteki"),Tone.accentSoft) { done { player.remove(song) } }
            else MenuRow(Glyph.plus,t("Dodaj do biblioteki"),Tone.accentSoft) { done { player.add(listOf(song)) } }
        }
    }
}

@Composable
private fun BoxScope.CoverMenu(player:Player,nav:Nav) = Sheet(nav.dressing,{nav.dressing=null}) { name ->
    val list=player.playlists.firstOrNull { it.name==name } ?: return@Sheet
    fun choose(cover:String) { player.dress(name,cover); nav.dressing=null }
    Text(t("Okładka playlisty"),Modifier.padding(horizontal=22.dp,vertical=12.dp).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=20.sp)
    Column(Modifier.padding(horizontal=20.dp).padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        (0 until PresetCount).chunked(3).forEach { row ->
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                row.forEach { i ->
                    val on=list.cover=="set:$i"
                    val shape=RoundedCornerShape(16.dp)
                    Preset(i,Modifier.weight(1f).aspectRatio(1f).semantics { selected=on; contentDescription=t("Okładka")+" ${i+1}" }.press { choose("set:$i") }
                        .border(if(on) 3.dp else 0.dp,if(on) Color.White else Color.Transparent,shape).padding(if(on) 5.dp else 0.dp).clip(if(on) RoundedCornerShape(12.dp) else shape))
                }
            }
        }
    }
    MenuRow(Glyph.image,t("Wgraj własną"),Tone.accentSoft) { player.audio.pickImage { choose("own:$it") } }
    if(list.urls.isNotEmpty()) MenuRow(Glyph.album,t("Użyj okładki pierwszego utworu")) { choose("") }
}

/** Wybór telewizora lub głośnika w tej samej sieci Wi-Fi. Strona zostaje otwarta, aż połączenie się uda. */
@Composable
private fun BoxScope.OutputPage(player:Player,nav:Nav) {
    val outputs=player.audio.outputs ?: return
    if(nav.casting) DisposableEffect(outputs) { outputs.open(); onDispose { outputs.close() } }
    GlassPage(player,nav,nav.casting,0.dp,{ nav.casting=false }) {
        var wanted by remember { mutableStateOf("") }
        var missed by remember { mutableStateOf(false) }
        var long by remember { mutableStateOf(false) }
        val on=player.output
        LaunchedEffect(Unit) { delay(12000); long=true }
        LaunchedEffect(wanted,on) { if(wanted.isNotEmpty()) { if(on==wanted) wanted="" else { delay(20000); missed=true; wanted="" } } }
        Head(t("Graj na telewizorze"),when {
            wanted.isNotEmpty() -> t("Łączę z:")+" $wanted"
            missed -> t("Nie udało się połączyć. Sprawdź, czy telewizor jest włączony.")
            on.isNotEmpty() -> t("Gra na:")+" $on"
            outputs.devices.isNotEmpty() -> t("Wybierz, gdzie ma grać.")
            long -> t("Nic nie widać. Telefon i telewizor muszą być w tej samej sieci Wi-Fi.")
            else -> t("Szukam telewizorów w tej samej sieci Wi-Fi")
        })
        val song=player.current
        Box(Modifier.arrive(2).fillMaxWidth().padding(vertical=14.dp).heightIn(min=190.dp),contentAlignment=Alignment.Center) {
            AnimatedContent(on.isNotEmpty() && song!=null,transitionSpec={ (scaleIn(spring(.62f,260f),.6f)+fadeIn(tween(240))) togetherWith (scaleOut(tween(180),.8f)+fadeOut(tween(160))) }) { linked ->
                if(!linked || song==null) Waves(Glyph.tv)
                else Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    // Okładka na narysowanym telewizorze pokazuje, dokąd poszła muzyka.
                    Box(Modifier.size(252.dp,148.dp).glass(RoundedCornerShape(20.dp),20.dp,Tone.clear).padding(9.dp).clip(RoundedCornerShape(12.dp))) {
                        Mood(player,song,Modifier.fillMaxSize())
                        Row(Modifier.fillMaxSize().padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                            Cover(player,song,Modifier.size(84.dp).clip(RoundedCornerShape(9.dp)))
                            Column(Modifier.padding(start=12.dp)) {
                                Text(song.name,fontSize=16.sp,lineHeight=20.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(song.artist,Modifier.padding(top=3.dp),fontSize=13.sp,lineHeight=17.sp,color=Color.White.copy(.72f),maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Box(Modifier.padding(top=5.dp).size(76.dp,5.dp).clip(CircleShape).background(Color.White.copy(.28f)))
                }
            }
        }
        Strip(Glyph.phone,t("Ten telefon"),"",if(on.isEmpty() && wanted.isEmpty()) Glyph.check else null) { missed=false; wanted=""; outputs.choose(null) }
        outputs.devices.forEachIndexed { i,device -> key(device.id) {
            Spacer(Modifier.height(12.dp))
            Strip(Glyph.tv,device.name,"",if(on==device.name) Glyph.check else null,turn=4+i,busy=wanted==device.name) { if(on!=device.name) { missed=false; wanted=device.name; outputs.choose(device) } }
        } }
        Text(t("Na telewizorze zagra muzyka z SoundCloud, Audius, Internet Archive i Jamendo. Pliki z telefonu grają tylko tutaj."),Modifier.fillMaxWidth().padding(top=16.dp,start=8.dp,end=8.dp),color=Color.White.copy(.55f),fontSize=13.sp,lineHeight=18.sp,textAlign=TextAlign.Center)
    }
}

@Composable
private fun MenuRow(icon:ImageVector,label:String,tint:Color=Tone.text,action:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=action).padding(horizontal=22.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(22.dp),tint=tint)
        Text(label,Modifier.padding(start=16.dp),color=tint,fontSize=16.sp)
    }
}

@Composable
internal fun NameField(hint:String,done:(String)->Unit) {
    var text by remember { mutableStateOf("") }
    val focus=remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Entry(text,{text=it},hint,Modifier.weight(1f).focusRequester(focus)) { done(text) }
        IconTap(Glyph.check,t("Zapisz"),tint=if(text.isBlank()) Tone.muted else Tone.accentSoft) { done(text) }
    }
}

@Composable
internal fun Entry(value:String,change:(String)->Unit,hint:String,modifier:Modifier=Modifier,secret:Boolean=false,lines:Int=1,submit:()->Unit={}) {
    BasicTextField(value,change,modifier.writing().fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.08f)).padding(horizontal=14.dp,vertical=13.dp).semantics { contentDescription=hint },
        singleLine=lines==1,minLines=lines,maxLines=if(lines==1) 1 else lines+5,
        textStyle=LocalTextStyle.current.copy(color=Tone.text,fontSize=16.sp),cursorBrush=SolidColor(Tone.accent),
        visualTransformation=if(secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions=KeyboardOptions(imeAction=if(lines==1) ImeAction.Done else ImeAction.Default),keyboardActions=KeyboardActions(onDone={submit()}),
        decorationBox={ field -> Box { if(value.isEmpty()) Text(hint,color=Tone.muted,fontSize=16.sp); field() } })
}
