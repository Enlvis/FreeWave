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
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

internal enum class Tab(val label:String,val icon:ImageVector) { Home("Start",Glyph.home),Library("Biblioteka",Glyph.library),Search("Szukaj",Glyph.search) }
internal enum class Kind { Root,Songs,Liked,Artists,Albums,Playlists,Artist,Album,List,Account,Privacy,Terms }
internal data class Page(val kind:Kind,val key:String="")

/** Gdzie jest użytkownik: zakładka, otwarte strony, odtwarzacz i menu utworu. */
@Stable
internal class Nav {
    var tab by mutableStateOf(Tab.Home)
    private val stacks=mutableStateMapOf<Tab,List<Page>>()
    val page get()=stacks[tab]?.lastOrNull() ?: Page(Kind.Root)
    val depth get()=stacks[tab]?.size ?: 0
    var query by mutableStateOf("")
    var player by mutableStateOf(false)
    var view by mutableStateOf(View.Cover)
    var menu by mutableStateOf<Menu?>(null)
    /** Nazwa playlisty, dla której otwarto wybór okładki. */
    var dressing by mutableStateOf<String?>(null)
    var compact by mutableStateOf(false)
    fun open(kind:Kind,key:String="") { stacks[tab]=stacks[tab].orEmpty()+Page(kind,key); compact=false }
    fun choose(next:Tab) { if(tab==next) stacks[next]=emptyList(); tab=next; compact=false }
    val canGoBack get()=menu!=null || dressing!=null || player || depth>0 || tab!=Tab.Home
    fun back() {
        when {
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
fun App(audio:Audio,store:Store,youtube:((String)->Unit)?=null,back:@Composable (Boolean,()->Unit)->Unit={ _,_ -> }) {
    val player=remember { Player(audio,store) }
    val nav=remember { Nav() }
    LaunchedEffect(player) { while(true) { player.poll(); delay(200) } }
    back(nav.canGoBack,nav::back)
    Shell(player,nav,youtube)
}

@Composable
internal fun Shell(player:Player,nav:Nav,youtube:((String)->Unit)?=null) = FreeWaveTheme {
    val session=remember { SoundCloudSession() }
    val layer=rememberGraphicsLayer()
    val scroll=remember {
        object:NestedScrollConnection {
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset {
                if(available.y<-5f) nav.compact=true else if(available.y>5f) nav.compact=false
                return Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Tone.base)) {
        Box(Modifier.fillMaxSize().drawWithContent {
            layer.record { drawRect(Tone.base); this@drawWithContent.drawContent() }
            drawLayer(layer)
        }.nestedScroll(scroll)) {
            AnimatedContent(Triple(nav.tab,nav.page,nav.depth),transitionSpec={
                if(initialState.first!=targetState.first) fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                else {
                    val way=if(targetState.third>=initialState.third) 1 else -1
                    (slideInHorizontally(tween(300)) { it*way/3 }+fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(300)) { -it*way/5 }+fadeOut(tween(160)))
                }
            }) { (tab,page) ->
                when {
                    page.kind!=Kind.Root -> LibraryPage(player,nav,page,session)
                    tab==Tab.Home -> HomeScreen(player,nav)
                    tab==Tab.Library -> LibraryScreen(player,nav)
                    else -> SearchScreen(player,nav,youtube)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(190.dp).background(Brush.verticalGradient(listOf(Color.Transparent,Tone.base.copy(.92f)))))
        // Tylko pasek nad treścią może ją rozmywać. Panel wewnątrz warstwy rysowałby sam siebie bez końca.
        CompositionLocalProvider(LocalBackdrop provides layer) { BottomBar(player,nav,Modifier.align(Alignment.BottomCenter)) }
        PlayerSheet(player,nav)
        SongMenu(player,nav)
        CoverMenu(player,nav)
    }
}

private fun mix(a:Dp,b:Dp,t:Float)=a+(b-a)*t

/** Pływający pasek. Przy przewijaniu zwija się do ikony, a miniodtwarzacz zjeżdża obok niej. */
@Composable
private fun BottomBar(player:Player,nav:Nav,modifier:Modifier) {
    val song=player.current
    val searching=nav.tab==Tab.Search && nav.depth==0
    val move=spring<Float>(dampingRatio=.86f,stiffness=420f)
    val s by animateFloatAsState(if(searching) 1f else 0f,move)
    val c by animateFloatAsState(if(nav.compact && !searching && song!=null) 1f else 0f,move)
    BoxWithConstraints(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal+WindowInsetsSides.Bottom)).padding(horizontal=16.dp).padding(bottom=8.dp).widthIn(max=560.dp)) {
        val h=60.dp
        val gap=10.dp
        val full=maxWidth
        val wide=full-h-gap
        Box(Modifier.fillMaxWidth().height(if(song!=null) h*2+8.dp else h)) {
            if(song!=null) {
                val inset=(h+gap)*c
                MiniPlayer(player,song,c,Modifier.offset(x=inset,y=(h+8.dp)*c).width(full-inset*2).height(h)) { nav.view=View.Cover; nav.player=true }
            }
            val folded=maxOf(c,s)
            Box(Modifier.align(Alignment.BottomStart).size(mix(wide,h,folded).coerceAtLeast(h),h).glass(CircleShape)) {
                if(folded<.6f) Tabs(nav,Modifier.requiredWidth(wide).fillMaxHeight().graphicsLayer { alpha=(1f-folded*1.8f).coerceIn(0f,1f) })
                if(folded>.4f) {
                    val last=if(searching) Tab.Home else nav.tab.takeIf { it!=Tab.Search } ?: Tab.Library
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha=((folded-.4f)*2f).coerceIn(0f,1f) }.press(label=last.label) { if(searching) nav.choose(Tab.Home) else nav.compact=false },contentAlignment=Alignment.Center) {
                        Icon(last.icon,last.label,Modifier.size(25.dp),tint=if(searching) Tone.text else Tone.accent)
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).size(mix(h,wide,s).coerceAtLeast(h),h).glass(CircleShape)) {
                if(s>.5f) SearchField(nav.query,{nav.query=it},Modifier.fillMaxSize().graphicsLayer { alpha=((s-.5f)*2f).coerceIn(0f,1f) })
                else Box(Modifier.fillMaxSize().press(label="Szukaj") { nav.choose(Tab.Search) },contentAlignment=Alignment.Center) {
                    Icon(Glyph.search,"Szukaj",Modifier.size(25.dp),tint=if(nav.tab==Tab.Search) Tone.accent else Tone.text)
                }
            }
        }
    }
}

@Composable
private fun Tabs(nav:Nav,modifier:Modifier) {
    Row(modifier.padding(4.dp)) {
        listOf(Tab.Home,Tab.Library).forEach { tab ->
            val active=nav.tab==tab
            val fill by animateColorAsState(if(active) Color.White.copy(.13f) else Color.Transparent)
            val tint=if(active) Tone.accentSoft else Tone.text
            Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(fill).semantics { this.selected=active }.press { nav.choose(tab) },
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Icon(tab.icon,null,Modifier.size(23.dp),tint=tint)
                Text(tab.label,Modifier.padding(top=1.dp),color=tint,fontSize=11.sp,lineHeight=13.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
            }
        }
    }
}

@Composable
private fun SearchField(value:String,change:(String)->Unit,modifier:Modifier) {
    val focus=LocalFocusManager.current
    Row(modifier.padding(start=18.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(Glyph.search,null,Modifier.size(21.dp),tint=Tone.muted)
        BasicTextField(value,change,Modifier.weight(1f).padding(horizontal=10.dp).semantics { contentDescription="Szukaj muzyki" },singleLine=true,
            textStyle=LocalTextStyle.current.copy(fontSize=17.sp,color=Tone.text),cursorBrush=SolidColor(Tone.accent),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),
            decorationBox={ field ->
                Box(contentAlignment=Alignment.CenterStart) {
                    if(value.isEmpty()) Text("Utwór, artysta lub link YouTube",color=Tone.muted,fontSize=16.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    field()
                }
            })
        if(value.isNotEmpty()) IconTap(Glyph.close,"Wyczyść",size=18.dp,tint=Tone.muted) { change("") }
    }
}

@Composable
private fun MiniPlayer(player:Player,song:Track,compact:Float,modifier:Modifier,open:()->Unit) {
    val part=if(player.total>0) (player.time/player.total).toFloat().coerceIn(0f,1f) else 0f
    Box(modifier.press(label="Otwórz odtwarzacz",action=open).glass(CircleShape)) {
        Row(Modifier.fillMaxSize().padding(start=9.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Cover(player,song,Modifier.size(42.dp).clip(CircleShape))
            Column(Modifier.weight(1f).padding(start=11.dp,end=4.dp)) {
                Text(song.name,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,fontSize=15.sp,lineHeight=18.sp)
                val under=if(player.failed) "Nie można odtworzyć pliku" else song.artist
                if(under.isNotEmpty()) Text(under,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=13.sp,lineHeight=16.sp,color=if(player.failed) Tone.accentSoft else Tone.muted)
            }
            IconTap(if(player.playing) Glyph.pause else Glyph.play,if(player.playing) "Pauza" else "Odtwórz",size=25.dp,action=player::toggle)
            if(compact<.5f) IconTap(Glyph.forward,"Następny",size=26.dp,action=player::next)
        }
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal=30.dp).height(2.dp)) {
            if(part>0f) {
                drawRoundRect(Color.White.copy(.12f),cornerRadius=CornerRadius(size.height))
                drawRoundRect(Tone.accent,size=Size(size.width*part,size.height),cornerRadius=CornerRadius(size.height))
            }
        }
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
        Column(Modifier.widthIn(max=560.dp).fillMaxWidth().safeDrawingPadding().padding(8.dp).clip(RoundedCornerShape(34.dp)).background(Tone.sheet)
            .pointerInput(Unit) { detectTapGestures { } }.padding(vertical=10.dp).verticalScroll(rememberScrollState())) { content(shown) }
    }
}

@Composable
private fun BoxScope.SongMenu(player:Player,nav:Nav) = Sheet(nav.menu,{nav.menu=null}) { menu ->
    val song=menu.song
    fun done(action:()->Unit) { action(); nav.menu=null }
    var naming by remember(menu) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Cover(player,song,Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f).padding(start=13.dp)) {
            Text(song.name,fontWeight=FontWeight.Bold,fontSize=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(song.artist.ifEmpty { "Nieznany artysta" },color=Tone.muted,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
    HorizontalDivider(Modifier.padding(vertical=6.dp),color=Tone.line)
    if(menu.choosing) {
        if(naming) NameField("Nazwa playlisty") { name -> if(player.create(name)) done { player.put(name.trim(),song) } }
        else MenuRow(Glyph.plus,"Nowa playlista",Tone.accentSoft) { naming=true }
        player.playlists.forEach { list -> MenuRow(Glyph.playlist,list.name) { done { player.put(list.name,song) } } }
    } else {
        val liked=player.liked(song)
        MenuRow(if(liked) Glyph.heartFull else Glyph.heart,if(liked) "Usuń z ulubionych" else "Dodaj do ulubionych") { done { player.like(song) } }
        MenuRow(Glyph.playNext,"Odtwórz jako następny") { done { player.playNext(song) } }
        MenuRow(Glyph.queue,"Dodaj na koniec kolejki") { done { player.enqueue(song) } }
        MenuRow(Glyph.playlist,"Dodaj do playlisty") { nav.menu=menu.copy(choosing=true) }
        if(menu.list!=null) MenuRow(Glyph.close,"Usuń z tej playlisty") { done { player.take(menu.list,song) } }
        MenuRow(Glyph.trash,"Usuń z biblioteki",Tone.accentSoft) { done { player.remove(song) } }
    }
}

@Composable
private fun BoxScope.CoverMenu(player:Player,nav:Nav) = Sheet(nav.dressing,{nav.dressing=null}) { name ->
    val list=player.playlists.firstOrNull { it.name==name } ?: return@Sheet
    fun choose(cover:String) { player.dress(name,cover); nav.dressing=null }
    Text("Okładka playlisty",Modifier.padding(horizontal=22.dp,vertical=12.dp).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=20.sp)
    Column(Modifier.padding(horizontal=20.dp).padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        (0 until PresetCount).chunked(3).forEach { row ->
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                row.forEach { i ->
                    val on=list.cover=="set:$i"
                    val shape=RoundedCornerShape(16.dp)
                    Preset(i,Modifier.weight(1f).aspectRatio(1f).semantics { selected=on; contentDescription="Okładka ${i+1}" }.press { choose("set:$i") }
                        .border(if(on) 3.dp else 0.dp,if(on) Color.White else Color.Transparent,shape).padding(if(on) 5.dp else 0.dp).clip(if(on) RoundedCornerShape(12.dp) else shape))
                }
            }
        }
    }
    MenuRow(Glyph.image,"Wgraj własną",Tone.accentSoft) { player.audio.pickImage { choose("own:$it") } }
    if(list.urls.isNotEmpty()) MenuRow(Glyph.album,"Użyj okładki pierwszego utworu") { choose("") }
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
        IconTap(Glyph.check,"Zapisz",tint=if(text.isBlank()) Tone.muted else Tone.accentSoft) { done(text) }
    }
}

@Composable
internal fun Entry(value:String,change:(String)->Unit,hint:String,modifier:Modifier=Modifier,secret:Boolean=false,lines:Int=1,submit:()->Unit={}) {
    BasicTextField(value,change,modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.08f)).padding(horizontal=14.dp,vertical=13.dp).semantics { contentDescription=hint },
        singleLine=lines==1,minLines=lines,maxLines=if(lines==1) 1 else lines+5,
        textStyle=LocalTextStyle.current.copy(color=Tone.text,fontSize=16.sp),cursorBrush=SolidColor(Tone.accent),
        visualTransformation=if(secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions=KeyboardOptions(imeAction=if(lines==1) ImeAction.Done else ImeAction.Default),keyboardActions=KeyboardActions(onDone={submit()}),
        decorationBox={ field -> Box { if(value.isEmpty()) Text(hint,color=Tone.muted,fontSize=16.sp); field() } })
}
