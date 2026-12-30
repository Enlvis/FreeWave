import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

/** Margines od krawędzi, bo część telewizorów przycina obraz. */
private val edge=44.dp

/** Element obsługiwany pilotem. Zaznaczony rośnie i dostaje białą ramkę, żeby było go widać z kanapy. */
@Composable
private fun Modifier.remote(shape:Shape,label:String?=null,grow:Float=1.07f,focused:(()->Unit)?=null,action:()->Unit):Modifier {
    var on by remember { mutableStateOf(false) }
    val size by animateFloatAsState(if(on) grow else 1f,spring(.7f,480f))
    val touch=remember { MutableInteractionSource() }
    return this.zIndex(if(on) 1f else 0f)
        .graphicsLayer { scaleX=size; scaleY=size; shadowElevation=if(on) 22.dp.toPx() else 0f; this.shape=shape }
        .clip(shape)
        .border(if(on) 3.dp else 0.dp,if(on) Color.White else Color.Transparent,shape)
        .onFocusChanged { on=it.isFocused; if(on) focused?.invoke() }
        .clickable(touch,null,onClickLabel=label,role=Role.Button,onClick=action)
}

/** Przycisk, który po zaznaczeniu odwraca kolory. */
@Composable
private fun TvButton(label:String,icon:ImageVector?,modifier:Modifier=Modifier,strong:Boolean=false,on:Boolean=false,action:()->Unit) {
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(when { focused -> Color.White; strong || on -> Tone.accent; else -> Color.White.copy(.13f) })
    val tint=if(focused) Tone.base else Color.White
    val size by animateFloatAsState(if(focused) 1.06f else 1f,spring(.7f,480f))
    Row(modifier.height(42.dp).graphicsLayer { scaleX=size; scaleY=size }.clip(CircleShape).background(fill).onFocusChanged { focused=it.isFocused }
        .clickable(remember { MutableInteractionSource() },null,role=Role.Button,onClick=action).semantics { if(on) selected=true }.padding(horizontal=if(label.isEmpty()) 11.dp else 20.dp),verticalAlignment=Alignment.CenterVertically) {
        if(icon!=null) Icon(icon,null,Modifier.size(20.dp),tint=tint)
        if(label.isNotEmpty()) Text(label,Modifier.padding(start=if(icon!=null) 8.dp else 0.dp),color=tint,fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}
@Composable
private fun TvIcon(icon:ImageVector,label:String,size:Dp=46.dp,on:Boolean=false,modifier:Modifier=Modifier,action:()->Unit) {
    var focused by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if(focused) 1.12f else 1f,spring(.6f,500f))
    Box(modifier.size(size).graphicsLayer { scaleX=grow; scaleY=grow }.clip(CircleShape).background(when { focused -> Color.White; on -> Color.White.copy(.28f); else -> Color.Transparent })
        .onFocusChanged { focused=it.isFocused }.clickable(remember { MutableInteractionSource() },null,role=Role.Button,onClick=action).semantics { selected=on },contentAlignment=Alignment.Center) {
        Icon(icon,label,Modifier.size(size*.52f),tint=if(focused) Tone.base else if(on) Tone.accentSoft else Color.White)
    }
}

/** Wersja na telewizor: układ poziomy i sterowanie samym pilotem. */
@Composable
internal fun TvShell(player:Player,nav:Nav) = FreeWaveTheme {
    val web=LocalWeb.current
    val cloud=LocalCloud.current
    val catalog=remember(web,cloud) { Catalog(web,cloud ?: Cloud(web)) }
    // Tło całego ekranu bierze kolory z zaznaczonego utworu.
    var lit by remember { mutableStateOf<Track?>(null) }
    val keys=Modifier.onPreviewKeyEvent { press ->
        if(press.type!=KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when(press.key) {
            Key.MediaPlayPause,Key.MediaPlay,Key.MediaPause -> player.toggle()
            Key.MediaNext -> player.next()
            Key.MediaPrevious -> player.previous()
            else -> return@onPreviewKeyEvent false
        }
        true
    }
    KeepPlaying(player,catalog)
    CompositionLocalProvider(LocalCatalog provides catalog) {
        Box(Modifier.fillMaxSize().background(Tone.base).then(keys)) {
            if(nav.player && player.current!=null) TvPlayer(player,nav,player.current!!)
            else Layers(under={
                Crossfade(lit ?: player.current,animationSpec=tween(600)) { song -> if(song!=null) Mood(player,song,Modifier.fillMaxSize()) }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Tone.base.copy(.25f),Tone.base.copy(.78f),Tone.base)))) 
                AnimatedContent(Triple(nav.tab,nav.page,nav.depth),transitionSpec={ fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }) { (tab,page) ->
                    when {
                        page.kind==Kind.Settings -> TvAbout(player,nav)
                        page.kind!=Kind.Root -> TvPage(player,page) { lit=it }
                        tab==Tab.Home -> TvHome(player,nav) { lit=it }
                        tab==Tab.Search -> TvSearch(player,nav) { lit=it }
                        else -> TvLibrary(player,nav) { lit=it }
                    }
                }
            }) { TvBar(player,nav) }
        }
    }
}

@Composable
private fun BoxScope.TvBar(player:Player,nav:Nav) {
    Row(Modifier.fillMaxWidth().padding(horizontal=edge,vertical=20.dp).height(48.dp).focusGroup(),verticalAlignment=Alignment.CenterVertically) {
        Icon(Glyph.logo,"FreeWave",Modifier.size(46.dp),tint=Tone.accent)
        Spacer(Modifier.weight(1f))
        Row(Modifier.glass(CircleShape,10.dp).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(2.dp)) {
            Tab.entries.forEach { tab -> TvTab(t(tab.label),tab.icon,nav.tab==tab) { nav.choose(tab) } }
            TvTab("",Glyph.gear,nav.page.kind==Kind.Settings) { nav.open(Kind.Settings) }
        }
        Spacer(Modifier.weight(1f))
        val song=player.current
        if(song==null) Spacer(Modifier.width(46.dp))
        else Row(Modifier.width(188.dp).height(48.dp).remote(CircleShape,t("Otwórz odtwarzacz"),1.05f) { nav.player=true }.background(Color.White.copy(.12f)).padding(start=6.dp,end=14.dp),verticalAlignment=Alignment.CenterVertically) {
            Cover(player,song,Modifier.size(36.dp).clip(CircleShape))
            Column(Modifier.weight(1f).padding(start=9.dp)) {
                Text(song.name,fontSize=13.sp,lineHeight=16.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(player.problem.ifEmpty { song.artist },fontSize=11.sp,lineHeight=14.sp,color=Color.White.copy(.72f),maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Icon(if(player.playing) Glyph.loud else Glyph.pause,null,Modifier.size(16.dp),tint=Tone.accentSoft)
        }
    }
}
@Composable
private fun TvTab(label:String,icon:ImageVector,on:Boolean,action:()->Unit) {
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(when { focused -> Color.White; on -> Color.White.copy(.18f); else -> Color.Transparent })
    val tint=when { focused -> Tone.base; on -> Tone.accentSoft; else -> Color.White }
    Row(Modifier.fillMaxHeight().clip(CircleShape).background(fill).onFocusChanged { focused=it.isFocused }.clickable(remember { MutableInteractionSource() },null,role=Role.Tab,onClick=action)
        .semantics { selected=on; if(label.isEmpty()) contentDescription=t("O aplikacji") }.padding(horizontal=if(label.isEmpty()) 12.dp else 17.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(18.dp),tint=tint)
        if(label.isNotEmpty()) Text(label,Modifier.padding(start=7.dp),color=tint,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
    }
}

/** Zaznacza pierwszy element ekranu, żeby pilot działał od razu. */
@Composable
private fun rememberStart(vararg keys:Any?):FocusRequester {
    val start=remember { FocusRequester() }
    LaunchedEffect(*keys) { withFrameNanos { }; runCatching { start.requestFocus() } }
    return start
}

@Composable
private fun TvHome(player:Player,nav:Nav,light:(Track)->Unit) {
    val catalog=LocalCatalog.current
    val popular=rememberFetch { catalog.trending() }
    val songs=popular.value.orEmpty()
    val taste=player.taste
    val mine=rememberFetch(taste.events/6,taste.genres(player.now()).toSet()) { catalog.forYou(player) }.value.orEmpty()
    val recent=player.resolve(player.recent)
    val liked=player.newest.filter(player::liked)
    val start=rememberStart(songs.isEmpty() && player.songs.isEmpty())
    if(songs.isEmpty() && player.songs.isEmpty()) {
        Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            if(popular.failed) {
                Text(t("Brak połączenia z Audius"),fontSize=26.sp,fontWeight=FontWeight.Bold)
                Text(t("Sprawdź internet w telewizorze."),Modifier.padding(top=6.dp,bottom=20.dp),color=Tone.muted)
                TvButton(t("Spróbuj ponownie"),null,Modifier.focusRequester(start),true) { popular.attempt++ }
            } else CircularProgressIndicator(color=Tone.accentSoft)
        }
        return
    }
    val spot=spots(player,nav,recent,liked,songs,mine).first()
    LaunchedEffect(spot.songs.first().url) { light(spot.songs.first()) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(top=92.dp,bottom=40.dp)) {
        item(key="hero") {
            Row(Modifier.fillMaxWidth().height(224.dp).padding(horizontal=edge),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spot.title,Modifier.padding(bottom=18.dp).widthIn(max=440.dp).semantics { heading() },fontSize=40.sp,lineHeight=45.sp,letterSpacing=(-1.2).sp,fontWeight=FontWeight.Bold)
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        TvButton(spot.button,Glyph.play,Modifier.focusRequester(start).onFocusChanged { if(it.isFocused) light(spot.songs.first()) },true) { spot.open(); nav.player=true }
                        TvButton(t("Losowo"),Glyph.shuffle) { player.play(spot.songs,shuffle=true,from=spot.title); nav.player=true }
                        LocalUpdates.current?.let { updates ->
                            val scope=rememberCoroutineScope()
                            if(updates.release!=null) TvButton(updates.progress?.let { t("Pobieram")+" ${(it*100).toInt()}%" } ?: t("Zaktualizuj"),null) { scope.launch { updates.go() } }
                        }
                    }
                }
                Box(Modifier.width(360.dp).fillMaxHeight()) {
                    val pile=(spot.songs.distinctBy { it.album.ifEmpty { it.url } }+spot.songs).distinct().take(4)
                    pile.asReversed().forEachIndexed { i,song ->
                        val deep=pile.lastIndex-i
                        Cover(player,song,Modifier.offset(x=(62*deep).dp,y=(42-16*deep).dp).size(168.dp).graphicsLayer { rotationZ=1.6f*deep; shadowElevation=20.dp.toPx(); shape=RoundedCornerShape(20.dp); clip=true })
                    }
                }
            }
        }
        val picks=picks(player,nav)
        if(mine.isNotEmpty()) item { TvSongs(player,nav,t("Polecane dla Ciebie"),mine,t("Miks dla Ciebie"),light) }
        if(picks.isNotEmpty()) item { TvRow(t("Z Twojej biblioteki"),picks) { TvTile(it.name,it.info,it.cover,open=it.open) } }
        if(recent.isNotEmpty()) item { TvSongs(player,nav,t("Wróć do słuchania"),recent,t("Ostatnio słuchane"),light) }
        if(songs.isNotEmpty()) item { TvSongs(player,nav,t("Popularne na Audius"),songs,t("Popularne, Audius"),light) }
        if(liked.isNotEmpty()) item { TvSongs(player,nav,t("Ulubione"),liked,t("Ulubione"),light) }
    }
}

@Composable
private fun <T> TvRow(title:String,items:List<T>,tile:@Composable (T)->Unit) {
    Column(Modifier.padding(top=12.dp)) {
        Text(title,Modifier.padding(horizontal=edge).semantics { heading() },fontSize=19.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp)
        LazyRow(Modifier.focusGroup(),contentPadding=PaddingValues(horizontal=edge,vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) { items(items) { tile(it) } }
    }
}
@Composable
private fun TvSongs(player:Player,nav:Nav,title:String,songs:List<Track>,from:String,light:(Track)->Unit) = TvRow(title,songs.take(20)) { song ->
    TvTile(song.name,song.artist,{ Cover(player,song,it) },active=player.current?.url==song.url,focused={ light(song) }) { player.play(songs,song,from=from); nav.player=true }
}
@Composable
private fun TvTile(name:String,info:String,cover:@Composable (Modifier)->Unit,width:Dp=136.dp,ratio:Float=1f,active:Boolean=false,focused:(()->Unit)?=null,open:()->Unit) {
    Column(Modifier.width(width)) {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).remote(RoundedCornerShape(14.dp),name,1.08f,focused,open)) { cover(Modifier.fillMaxSize()) }
        Text(name,Modifier.padding(top=11.dp),fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold,color=if(active) Tone.accentSoft else Tone.text,maxLines=1,overflow=TextOverflow.Ellipsis)
        if(info.isNotEmpty()) Text(info,fontSize=12.sp,lineHeight=16.sp,color=Tone.muted,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun TvSearch(player:Player,nav:Nav,light:(Track)->Unit) {
    val catalog=LocalCatalog.current
    val query=nav.query.trim()
    var asked by remember { mutableStateOf(query) }
    LaunchedEffect(query) { if(query!=asked) { kotlinx.coroutines.delay(500); asked=query } }
    val start=rememberStart(Unit)
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(top=92.dp,bottom=40.dp)) {
        item(key="field") {
            Row(Modifier.fillMaxWidth().padding(horizontal=edge),verticalAlignment=Alignment.CenterVertically) {
                Text(t("Przeglądaj"),Modifier.weight(1f).semantics { heading() },fontSize=34.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
                var on by remember { mutableStateOf(false) }
                SearchField(nav,Modifier.width(400.dp).onFocusChanged { on=it.hasFocus }.border(if(on) 3.dp else 0.dp,if(on) Color.White else Color.Transparent,CircleShape),t("Utwór lub artysta"))
            }
        }
        if(asked.length<2) items(genres.indices.chunked(4)) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal=edge).padding(top=18.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                row.forEach { i ->
                    Box(Modifier.weight(1f).aspectRatio(1.35f).then(if(i==0) Modifier.focusRequester(start) else Modifier).remote(RoundedCornerShape(18.dp),t(genres[i].label),1.06f) { nav.open(Kind.Genre,genres[i].label) }) {
                        GenreArt(genres[i],Modifier.fillMaxSize())
                        Text(t(genres[i].label),Modifier.align(Alignment.BottomStart).padding(15.dp),fontSize=18.sp,fontWeight=FontWeight.Bold)
                    }
                }
            }
        } else {
            val mine=player.newest.filter { s -> listOf(s.name,s.artist,s.album).any { it.contains(asked,true) } }
            if(mine.isNotEmpty()) item { TvSongs(player,nav,t("W Twojej bibliotece"),mine,t("Wyniki wyszukiwania"),light) }
            item(key="soundcloud") { TvFound(asked,"SoundCloud",{ catalog.cloud.search(asked) }) { TvSongs(player,nav,"SoundCloud",it,"SoundCloud",light) } }
            item(key="audius") { TvFound(asked,"Audius",{ catalog.audius(asked) }) { TvSongs(player,nav,"Audius",it,"Audius",light) } }
            if(validKey(player.jamendo)) item(key="jamendo") { TvFound(asked,"Jamendo",{ catalog.jamendo(asked,player.jamendo) }) { TvSongs(player,nav,"Jamendo",it,"Jamendo",light) } }
            item(key="soundcloud-albums") { TvFound(asked,albumsFrom(Source.SoundCloud),{ catalog.cloud.albums(asked) }) { TvDiscs(player,nav,Source.SoundCloud,it) } }
            item(key="audius-albums") { TvFound(asked,albumsFrom(Source.Audius),{ catalog.audiusAlbums(asked) }) { TvDiscs(player,nav,Source.Audius,it) } }
            if(validKey(player.jamendo)) item(key="jamendo-albums") { TvFound(asked,albumsFrom(Source.Jamendo),{ catalog.jamendoAlbums(asked,player.jamendo) }) { TvDiscs(player,nav,Source.Jamendo,it) } }
            item(key="archive") { TvFound(asked,"Internet Archive",{ catalog.archive(asked) }) { found ->
                TvRow("Internet Archive",found) { item -> TvTile(item.title,item.artist,{ Picture(player,item.cover,item.title,it) }) { nav.open(Kind.Online,item.key) } }
            } }
        }
    }
}
@Composable
private fun <T> TvFound(query:String,title:String,load:suspend ()->List<T>,show:@Composable (List<T>)->Unit) {
    val found=rememberFetch(title,query,load=load)
    val all=found.value
    if(!all.isNullOrEmpty()) show(all)
    else if(all==null) Row(Modifier.padding(horizontal=edge,vertical=22.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Text(if(found.failed) "$title "+t("nie odpowiada") else title,color=Tone.muted,fontSize=16.sp)
        if(found.failed) TvButton(t("Ponów"),null) { found.attempt++ } else CircularProgressIndicator(Modifier.size(20.dp),color=Tone.accentSoft,strokeWidth=2.dp)
    }
}

private class TvItem(val name:String,val info:String,val cover:@Composable (Modifier)->Unit,val song:Track?,val open:()->Unit)

@Composable
private fun TvLibrary(player:Player,nav:Nav,light:(Track)->Unit) {
    val start=rememberStart(Unit)
    fun songs(list:List<Track>,from:String)=list.map { s -> TvItem(s.name,s.artist,{ Cover(player,s,it) },s) { player.play(list,s,from=from); nav.player=true } }
    fun groups(by:(Track)->String,kind:Kind)=player.newest.filter { by(it).isNotEmpty() }.groupBy(by).toList().sortedBy { it.first.lowercase() }
        .map { (name,list) -> TvItem(name,songCount(list.size),{ Cover(player,list.first(),it) },list.first()) { nav.open(kind,name) } }
    val shelves=listOf(Kind.Songs to t("Utwory"),Kind.Liked to t("Ulubione"),Kind.Playlists to t("Playlisty"),Kind.Albums to t("Albumy"),Kind.Artists to t("Artyści"))
    val all=when(nav.shelf) {
        Kind.Liked -> songs(player.newest.filter(player::liked),t("Ulubione"))
        Kind.Playlists -> player.playlists.map { list -> TvItem(list.name,songCount(player.resolve(list.urls).size),{ PlaylistCover(player,list,it) },null) { nav.open(Kind.List,list.name) } }
        Kind.Albums -> groups({ it.album },Kind.Album)
        Kind.Artists -> groups({ it.artist },Kind.Artist)
        else -> songs(player.newest,t("Biblioteka"))
    }
    LazyVerticalGrid(GridCells.Fixed(6),Modifier.fillMaxSize(),contentPadding=PaddingValues(start=edge,end=edge,top=92.dp,bottom=40.dp),
        horizontalArrangement=Arrangement.spacedBy(16.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        item(span={ GridItemSpan(maxLineSpan) }) {
            Column {
                Text(t("Biblioteka"),Modifier.semantics { heading() },fontSize=34.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
                Row(Modifier.padding(top=12.dp,bottom=4.dp).focusGroup(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    shelves.forEach { (kind,label) -> TvButton(label,null,if(kind==nav.shelf) Modifier.focusRequester(start) else Modifier,on=kind==nav.shelf) { nav.shelf=kind } }
                }
            }
        }
        if(all.isEmpty()) item(span={ GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top=40.dp)) {
                Text(t("Nic tu jeszcze nie ma"),fontSize=22.sp,fontWeight=FontWeight.Bold)
                Text(t("Dodaj serce utworowi z Audius albo wczytaj pliki z telewizora."),Modifier.padding(top=5.dp,bottom=18.dp),color=Tone.muted)
                TvButton(t("Dodaj pliki"),Glyph.plus) { player.audio.pick(player::add) }
            }
        }
        items(all) { item -> TvTile(item.name,item.info,item.cover,130.dp,active=item.song!=null && nav.shelf in listOf(Kind.Songs,Kind.Liked) && item.song.url==player.current?.url,focused={ item.song?.let(light) },open=item.open) }
    }
}

/** Album, playlista, artysta lub gatunek: okładka po lewej, utwory po prawej. */
@Composable
private fun TvPage(player:Player,page:Page,light:(Track)->Unit) {
    val catalog=LocalCatalog.current
    val key=page.key
    val list=player.playlists.firstOrNull { it.name==key }.takeIf { page.kind==Kind.List }
    val fetch=rememberFetch(page) {
        when(page.kind) {
            Kind.Genre -> t(genres.firstOrNull { it.label==key }?.label ?: t("Popularne")) to catalog.trending(genres.firstOrNull { it.label==key }?.audius.orEmpty())
            Kind.Online -> catalog.album(key,player.jamendo).let { it.first.title to it.second }
            else -> key to emptyList()
        }
    }
    val songs=when(page.kind) {
        Kind.List -> player.resolve(list?.urls.orEmpty())
        Kind.Album -> player.songs.filter { it.album==key }
        Kind.Artist -> player.newest.filter { it.artist==key }
        Kind.Songs -> player.newest
        Kind.Liked -> player.newest.filter(player::liked)
        else -> fetch.value?.second.orEmpty()
    }
    val title=when(page.kind) { Kind.Songs -> t("Utwory"); Kind.Liked -> t("Ulubione"); else -> fetch.value?.first ?: key }
    val under=when(page.kind) { Kind.Genre -> t("Najczęściej słuchane na Audius"); Kind.Online -> Source.entries.first { key.startsWith(it.prefix) }.label; Kind.List -> t("Playlista"); Kind.Album -> artists(songs); else -> "" }
    val start=rememberStart(songs.isEmpty())
    if(songs.isEmpty()) {
        Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            when {
                fetch.failed -> { Text(t("Nie udało się pobrać"),Modifier.padding(bottom=18.dp),fontSize=24.sp,fontWeight=FontWeight.Bold); TvButton(t("Spróbuj ponownie"),null,Modifier.focusRequester(start),true) { fetch.attempt++ } }
                fetch.busy -> CircularProgressIndicator(color=Tone.accentSoft)
                else -> Text(t("Nic tu jeszcze nie ma"),fontSize=24.sp,fontWeight=FontWeight.Bold)
            }
        }
        return
    }
    LaunchedEffect(songs.first().url) { light(songs.first()) }
    Row(Modifier.fillMaxSize().padding(start=edge,end=edge-14.dp,top=92.dp)) {
        Column(Modifier.width(248.dp)) {
            val art=Modifier.size(210.dp).shadow(26.dp,RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
            if(list!=null) PlaylistCover(player,list,art) else Cover(player,songs.first(),art)
            Text(title,Modifier.padding(top=18.dp).semantics { heading() },fontSize=26.sp,lineHeight=31.sp,letterSpacing=(-.7).sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(listOf(under,songCount(songs.size)).filter { it.isNotEmpty() }.joinToString("\n"),Modifier.padding(top=4.dp,bottom=16.dp),color=Color.White.copy(.72f),fontSize=14.sp,lineHeight=19.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                TvButton(t("Odtwórz"),Glyph.play,Modifier.focusRequester(start),true) { player.play(songs,from=title) }
                TvButton("",Glyph.shuffle) { player.play(songs,shuffle=true,from=title) }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxHeight().focusGroup(),contentPadding=PaddingValues(start=28.dp,end=14.dp,bottom=40.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            itemsIndexed(songs) { i,song ->
                val active=player.current?.url==song.url
                Row(Modifier.fillMaxWidth().height(58.dp).remote(RoundedCornerShape(16.dp),song.name,1.02f,{ light(song) }) { player.play(songs,song,from=title) }.background(Color.White.copy(if(active) .14f else .05f)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("${i+1}",Modifier.width(30.dp),color=if(active) Tone.accentSoft else Tone.muted,fontSize=14.sp)
                    Cover(player,song,Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f).padding(horizontal=13.dp)) {
                        Text(song.name,fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold,color=if(active) Tone.accentSoft else Tone.text,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(song.artist.isNotEmpty()) Text(song.artist,fontSize=13.sp,lineHeight=17.sp,color=Color.White.copy(.66f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    if(player.liked(song)) Icon(Glyph.heartFull,t("Ulubiony"),Modifier.size(15.dp),tint=Tone.accent)
                }
            }
        }
    }
}

@Composable
private fun TvAbout(player:Player,nav:Nav) {
    val start=rememberStart(Unit)
    val parts=listOf("FreeWave $AppVersion" to t("SoundCloud, Audius i Internet Archive grają od razu, bez konta. Własne pliki i klucz Jamendo dodasz wygodniej w wersji na telefon."))+PrivacyText+TermsText
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=edge,end=edge,top=92.dp,bottom=40.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        item {
            Row(Modifier.padding(horizontal=18.dp).padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                TvButton("Polski",null,if(!english) Modifier.focusRequester(start) else Modifier,on=!english) { player.speak("pl") }
                TvButton("English",null,if(english) Modifier.focusRequester(start) else Modifier,on=english) { player.speak("en") }
            }
        }
        item {
            Column(Modifier.padding(horizontal=18.dp).padding(bottom=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(t("Polecane"),fontSize=18.sp,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    TvButton(t("Graj dalej podobne"),if(player.flowing) Glyph.check else null,on=player.flowing) { player.flow(!player.flowing) }
                    TvButton(t("Ulubione gatunki"),null) { nav.asking=true }
                    var sure by remember { mutableStateOf(false) }
                    TvButton(if(sure) t("Na pewno?") else t("Zacznij od nowa"),null) { if(sure) player.forget(); sure=!sure && player.taste.events>0 }
                }
                Text(t("FreeWave uczy się z tego, co kończysz, pomijasz i lubisz. Wszystko zostaje na tym urządzeniu."),color=Color.White.copy(.74f),fontSize=14.sp)
            }
        }
        if(player.audio.tunable) item {
            Column(Modifier.padding(horizontal=18.dp).padding(bottom=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(t("Korektor"),fontSize=18.sp,fontWeight=FontWeight.Bold)
                (listOf<Tune?>(null)+presets.drop(1)).chunked(5).forEach { row ->
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        row.forEach { preset ->
                            val on=if(preset==null) !player.tuned else player.tuned && player.gains==preset.gains
                            TvButton(if(preset==null) t("Wyłączony") else t(preset.label),if(on) Glyph.check else null,on=on) { if(preset==null) player.tune(false) else player.tune(preset.gains) }
                        }
                    }
                }
            }
        }
        if(player.audio.stages.isNotEmpty()) item {
            Column(Modifier.padding(horizontal=18.dp).padding(bottom=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(t("Dźwięk przestrzenny"),fontSize=18.sp,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    (listOf<Rig?>(null)+player.audio.stages).forEach { stage ->
                        val on=if(stage==null) !player.spacious else player.spacious && player.stage==stage
                        TvButton(t(stage?.label ?: "Wyłączony"),if(on) Glyph.check else null,on=on) { if(stage==null) player.space(false) else player.space(stage) }
                    }
                }
                if(player.spacious) Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    depths.forEachIndexed { i,name -> TvButton(t(name),if(player.depth==i) Glyph.check else null,on=player.depth==i) { player.space(i) } }
                }
                spaceNote(player)?.let { Text(it,color=Color.White.copy(.74f),fontSize=14.sp) }
            }
        }
        items(parts) { (title,text) ->
            var on by remember { mutableStateOf(false) }
            Column(Modifier.widthIn(max=700.dp).onFocusChanged { on=it.isFocused }.focusable().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(if(on) .13f else 0f)).padding(horizontal=18.dp,vertical=13.dp)) {
                Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold)
                Text(text,Modifier.padding(top=4.dp),color=Color.White.copy(.74f),fontSize=14.sp,lineHeight=20.sp)
            }
        }
    }
}

/** Pełny ekran: okładka po lewej, tekst po prawej, sterowanie na szklanej karcie u dołu. */
@Composable
private fun TvPlayer(player:Player,nav:Nav,song:Track) {
    val start=rememberStart(Unit)
    Layers(under={
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val art=maxWidth*.54f
            Spill(player,song,art,Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.BottomStart).width(art*.8f).padding(start=edge+8.dp,bottom=152.dp)) {
                val shade=LocalTextStyle.current.copy(shadow=Shadow(Color.Black.copy(.55f),blurRadius=18f))
                Text(song.name,Modifier.semantics { heading() },style=shade,fontSize=30.sp,lineHeight=35.sp,letterSpacing=(-.8).sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(player.problem.ifEmpty { song.artist.ifEmpty { t("Nieznany artysta") } },style=shade,fontSize=18.sp,lineHeight=23.sp,color=if(player.failed) Tone.accentSoft else Color.White.copy(.88f),maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(maxWidth-art*.96f).padding(end=edge,top=30.dp,bottom=140.dp)) { Lyrics(player,song,true,.42f) }
        }
    }) {
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal=edge,vertical=26.dp).fillMaxWidth().glass(RoundedCornerShape(34.dp),18.dp,Tone.frost).padding(horizontal=26.dp).padding(top=10.dp,bottom=10.dp)) {
            TvProgress(player)
            Row(Modifier.fillMaxWidth().focusGroup(),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    val liked=player.liked(song)
                    TvIcon(if(liked) Glyph.heartFull else Glyph.heart,if(liked) t("Usuń z ulubionych") else t("Dodaj do ulubionych"),on=liked) { player.like(song) }
                    TvIcon(Glyph.moon,t("Wyłącznik czasowy"),on=player.sleepFor!=null,action=player::nap)
                    if(player.sleepFor!=null) Text(sleepName(player),Modifier.align(Alignment.CenterVertically).padding(start=4.dp),fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    TvIcon(Glyph.rewind,t("Poprzedni"),52.dp,action=player::previous)
                    if(player.loading) Box(Modifier.size(58.dp),contentAlignment=Alignment.Center) { CircularProgressIndicator(Modifier.size(30.dp),color=Color.White,strokeWidth=3.dp) }
                    else TvIcon(if(player.playing) Glyph.pause else Glyph.play,if(player.playing) t("Pauza") else t("Odtwórz"),58.dp,modifier=Modifier.focusRequester(start),action=player::toggle)
                    TvIcon(Glyph.forward,t("Następny"),52.dp,action=player::next)
                }
                Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.End)) {
                    TvIcon(Glyph.shuffle,if(player.shuffled) t("Wyłącz losowanie") else t("Losowo"),on=player.shuffled) { player.shuffle() }
                    TvIcon(if(player.loop==Loop.One) Glyph.repeatOne else Glyph.repeat,loopLabel(player),on=player.loop!=Loop.Off,action=player::cycle)
                }
            }
        }
    }
}

@Composable
private fun TvDiscs(player:Player,nav:Nav,source:Source,found:List<Disc>) =
    TvRow(albumsFrom(source),found) { disc -> TvTile(disc.title,disc.artist,{ Picture(player,disc.cover,disc.title,it) }) { nav.open(Kind.Online,disc.key) } }

/** Pasek postępu. Strzałki w lewo i prawo przewijają o 10 sekund. */
@Composable
private fun TvProgress(player:Player) {
    var on by remember { mutableStateOf(false) }
    val total=player.total
    val thick by animateDpAsState(if(on) 11.dp else 6.dp)
    Row(Modifier.fillMaxWidth().height(26.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(clock(player.time),fontSize=13.sp,fontWeight=FontWeight.Medium)
        Box(Modifier.weight(1f).padding(horizontal=14.dp).fillMaxHeight().onFocusChanged { on=it.isFocused }.onKeyEvent {
            val step=when(it.key) { Key.DirectionLeft -> -10.0; Key.DirectionRight -> 10.0; else -> return@onKeyEvent false }
            if(total<=0) return@onKeyEvent false
            if(it.type==KeyEventType.KeyDown) player.seek((player.time+step).coerceIn(0.0,total-1))
            true
        }.focusable().semantics { contentDescription=t("Pozycja utworu") },contentAlignment=Alignment.CenterStart) {
            val part=if(total>0) (player.time/total).toFloat().coerceIn(0f,1f) else 0f
            Box(Modifier.fillMaxWidth().height(thick).clip(CircleShape).background(Color.White.copy(.28f))) {
                Box(Modifier.fillMaxWidth(part).fillMaxHeight().clip(CircleShape).background(if(on) Tone.accentSoft else Color.White))
            }
        }
        Text(if(total>0) "-"+clock(total-player.time) else "0:00",fontSize=13.sp,fontWeight=FontWeight.Medium)
    }
}
