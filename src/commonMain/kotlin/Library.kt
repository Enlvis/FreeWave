import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private val side=20.dp

/** Ekran z dużym tytułem, który przy przewijaniu zmienia się w mały nagłówek na górze. */
@Composable
internal fun Screen(title:String,back:(()->Unit)?=null,large:Boolean=true,actions:@Composable RowScope.()->Unit={},content:LazyListScope.()->Unit) {
    val state=rememberLazyListState()
    val moved by remember { derivedStateOf { state.firstVisibleItemIndex>0 || state.firstVisibleItemScrollOffset>110 } }
    val shown by animateFloatAsState(if(moved) 1f else 0f)
    val top=safeArea.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal)
    Layers(under={
        LazyColumn(Modifier.fillMaxSize(),state,contentPadding=safeArea.asPaddingValues().let { inset ->
            PaddingValues(top=inset.calculateTopPadding()+if(back!=null) 60.dp else 14.dp,bottom=inset.calculateBottomPadding()+160.dp) }) {
            if(large) item(key="title") {
                Row(Modifier.fillMaxWidth().padding(start=side,end=side,bottom=10.dp).heightIn(min=46.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(title,Modifier.weight(1f).semantics { heading() },fontSize=34.sp,lineHeight=40.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
            }
            content()
        }
        Box(Modifier.fillMaxWidth().graphicsLayer { alpha=shown }.background(Brush.verticalGradient(listOf(Tone.base,Tone.base.copy(.85f),Color.Transparent))).windowInsetsPadding(top).height(76.dp),contentAlignment=Alignment.TopCenter) {
            Text(title,Modifier.padding(top=18.dp,start=80.dp,end=80.dp).clearAndSetSemantics { },fontWeight=FontWeight.SemiBold,fontSize=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(top).padding(horizontal=16.dp,vertical=8.dp).padding(top=if(back==null) 7.dp else 0.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            if(back!=null) GlassTap(Glyph.back,t("Wróć"),back)
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
internal fun Shelf(player:Player,songs:List<Track>,size:Dp,open:(Track)->Unit) {
    val row=rememberLazyListState()
    LazyRow(Modifier.grab(row),row,contentPadding=PaddingValues(horizontal=side),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        items(songs,key={it.url}) { song ->
            Column(Modifier.width(size).press { open(song) }) {
                Cover(player,song,Modifier.size(size).clip(RoundedCornerShape(14.dp)))
                Names(player,song)
            }
        }
    }
}

@Composable
private fun Names(player:Player,song:Track) {
    Text(song.name,Modifier.padding(top=8.dp),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=15.sp,lineHeight=19.sp,fontWeight=FontWeight.Medium,color=if(player.current?.url==song.url) Tone.accentSoft else Tone.text)
    if(song.artist.isNotEmpty()) Text(song.artist,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp,color=Tone.muted)
}

@Composable
internal fun Heading(label:String,more:(()->Unit)?=null) {
    val row=Modifier.fillMaxWidth().then(if(more!=null) Modifier.press(label=t("Pokaż wszystko"),action=more) else Modifier).padding(start=side,end=side,top=24.dp,bottom=12.dp)
    Row(row,verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.semantics { heading() },fontSize=22.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.5).sp)
        if(more!=null) Icon(Glyph.next,null,Modifier.padding(start=3.dp).size(20.dp),tint=Tone.muted)
    }
}

@Composable
internal fun Welcome(player:Player,nav:Nav) {
    Column(Modifier.fillMaxWidth().padding(horizontal=36.dp).padding(top=70.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(Glyph.logo,null,Modifier.size(150.dp),tint=Color.Unspecified)
        Text(t("Twoja muzyka, bez reklam"),Modifier.padding(top=10.dp),fontWeight=FontWeight.Bold,fontSize=24.sp,letterSpacing=(-.6).sp,textAlign=TextAlign.Center)
        Text(t("Dodaj pliki z urządzenia. Tytuły, artystów i okładki FreeWave odczyta sam."),Modifier.padding(top=8.dp,bottom=24.dp),color=Tone.muted,textAlign=TextAlign.Center,lineHeight=22.sp)
        Pill(t("Dodaj muzykę"),Glyph.plus,true) { addMusic(player,nav) }
    }
}

@Composable
internal fun Pill(label:String,icon:ImageVector?,strong:Boolean,modifier:Modifier=Modifier,enabled:Boolean=true,action:()->Unit) {
    Row(modifier.heightIn(min=50.dp).alpha(if(enabled) 1f else .45f).press(enabled,action=action).clip(CircleShape).background(if(strong) Tone.accent else Color.White.copy(.11f)).padding(horizontal=24.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
        val tint=if(strong) Color.White else Tone.accentSoft
        if(icon!=null) Icon(icon,null,Modifier.padding(end=8.dp).size(20.dp),tint=tint)
        Text(label,color=tint,fontWeight=FontWeight.SemiBold,fontSize=16.sp,maxLines=1)
    }
}

@Composable
internal fun LibraryScreen(player:Player,nav:Nav) {
    val columns=LocalColumns.current
    val wide=wide
    Screen(t("Biblioteka"),actions={ GlassTap(Glyph.plus,t("Dodaj muzykę")) { addMusic(player,nav) }; if(!wide) GlassTap(Glyph.gear,t("Ustawienia")) { nav.open(Kind.Settings) } }) {
        // Na tablecie te same skróty stoją już w panelu bocznym.
        if(!wide) item {
            Column {
                Line(Glyph.people,if(nav.room==null) t("Słuchaj razem") else t("Pokój")+" ${nav.room?.code}",nav.room?.people?.size ?: 0) { nav.rooming=true }
                Line(Glyph.playlist,t("Playlisty"),player.playlists.size) { nav.open(Kind.Playlists) }
                Line(Glyph.artist,t("Artyści"),player.songs.mapNotNull { it.artist.ifEmpty { null } }.distinct().size) { nav.open(Kind.Artists) }
                Line(Glyph.album,t("Albumy"),player.songs.mapNotNull { it.album.ifEmpty { null } }.distinct().size) { nav.open(Kind.Albums) }
                Line(Glyph.note,t("Utwory"),player.songs.size) { nav.open(Kind.Songs) }
                Line(Glyph.heart,t("Ulubione"),player.likes.size) { nav.open(Kind.Liked) }
            }
        }
        if(player.songs.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(horizontal=36.dp).padding(top=54.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(t("Tu pojawi się Twoja muzyka"),fontWeight=FontWeight.Bold,fontSize=20.sp)
                Text(t("Zacznij od dodania plików z urządzenia."),Modifier.padding(top=6.dp,bottom=20.dp),color=Tone.muted,textAlign=TextAlign.Center)
                Pill(t("Dodaj muzykę"),Glyph.plus,true) { addMusic(player,nav) }
            }
        } else {
            item { Heading(t("Ostatnio dodane")) }
            tiles(player.newest,columns) { song ->
                Column(Modifier.press { player.play(player.newest,song,from=t("Biblioteka")) }) {
                    Cover(player,song,Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)))
                    Names(player,song)
                }
            }
        }
    }
}

private fun <T> LazyListScope.tiles(all:List<T>,columns:Int,tile:@Composable (T)->Unit) {
    items(all.chunked(columns)) { pair ->
        Row(Modifier.padding(horizontal=side).padding(bottom=18.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            pair.forEach { Box(Modifier.weight(1f)) { tile(it) } }
            repeat(columns-pair.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Line(icon:ImageVector,label:String,count:Int,action:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=action).padding(horizontal=side).height(54.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(25.dp),tint=Tone.accentSoft)
        Text(label,Modifier.weight(1f).padding(start=15.dp),fontSize=19.sp)
        if(count>0) Text("$count",color=Tone.muted,fontSize=16.sp)
        Icon(Glyph.next,null,Modifier.padding(start=4.dp).size(18.dp),tint=Tone.muted)
    }
    HorizontalDivider(Modifier.padding(start=60.dp),thickness=.7.dp,color=Tone.line)
}

@Composable
internal fun SongRow(player:Player,nav:Nav,song:Track,number:Int?=null,list:String?=null,open:()->Unit) {
    val active=player.current?.url==song.url
    Row(Modifier.fillMaxWidth().second(song.url to list) { nav.menu=Menu(song,list) }.clickable(role=Role.Button,onClick=open).padding(start=side,end=8.dp).heightIn(min=62.dp),verticalAlignment=Alignment.CenterVertically) {
        if(number!=null) Text("$number",Modifier.width(30.dp),color=if(active) Tone.accentSoft else Tone.muted,fontSize=16.sp)
        else Cover(player,song,Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f).padding(start=if(number!=null) 0.dp else 13.dp,end=6.dp)) {
            Text(song.name,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=16.sp,lineHeight=20.sp,color=if(active) Tone.accentSoft else Tone.text)
            val under=listOf(song.artist,sourceOf(song.url)?.label.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
            if(under.isNotEmpty() && number==null) Text(under,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp,color=Tone.muted)
        }
        if(player.liked(song)) Icon(Glyph.heartFull,t("Ulubiony"),Modifier.size(14.dp),tint=Tone.accent)
        IconTap(Glyph.more,t("Więcej opcji"),size=21.dp,tint=Tone.muted) { nav.menu=Menu(song,list) }
    }
    HorizontalDivider(Modifier.padding(start=if(number!=null) 50.dp else 81.dp),thickness=.7.dp,color=Tone.line)
}

@Composable
private fun PlayButtons(player:Player,songs:List<Track>,from:String) {
    Row(Modifier.widthIn(max=460.dp).fillMaxWidth().padding(horizontal=side).padding(top=6.dp,bottom=14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Pill(t("Odtwórz"),Glyph.play,true,Modifier.weight(1f)) { player.play(songs,from=from) }
        Pill(t("Losowo"),Glyph.shuffle,false,Modifier.weight(1f)) { player.play(songs,shuffle=true,from=from) }
    }
}

@Composable
private fun Empty(title:String,text:String) {
    Column(Modifier.fillMaxWidth().padding(horizontal=36.dp,vertical=70.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(title,fontWeight=FontWeight.Bold,fontSize=20.sp,textAlign=TextAlign.Center)
        Text(text,Modifier.padding(top=6.dp),color=Tone.muted,textAlign=TextAlign.Center,lineHeight=22.sp)
    }
}

@Composable
internal fun LibraryPage(player:Player,nav:Nav,page:Page) {
    val columns=LocalColumns.current
    when(page.kind) {
        Kind.Songs -> SongList(player,nav,t("Utwory"),player.newest,t("Brak utworów"),t("Dodaj muzykę przyciskiem plus w Bibliotece."))
        Kind.Liked -> SongList(player,nav,t("Ulubione"),player.newest.filter(player::liked),t("Brak ulubionych"),t("Dotknij serca w odtwarzaczu, a utwór pojawi się tutaj."))
        Kind.Artists -> {
            val all=player.songs.filter { it.artist.isNotEmpty() }.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() }
            Screen(t("Artyści"),nav.upIf(wide)) {
                if(all.isEmpty()) item { Empty(t("Brak artystów"),t("Pojawią się, gdy dodasz pliki z zapisanym wykonawcą.")) }
                items(all,key={it.first}) { (name,songs) -> GroupRow({ Cover(player,songs.first(),it) },name,songCount(songs.size),CircleShape) { nav.open(Kind.Artist,name) } }
            }
        }
        Kind.Albums -> {
            val all=player.songs.filter { it.album.isNotEmpty() }.groupBy { it.album }.toList().sortedBy { it.first.lowercase() }
            Screen(t("Albumy"),nav.upIf(wide)) {
                if(all.isEmpty()) item { Empty(t("Brak albumów"),t("Pojawią się, gdy dodasz pliki z zapisaną nazwą albumu.")) }
                tiles(all,columns) { (name,songs) ->
                    Column(Modifier.press { nav.open(Kind.Album,name) }) {
                        Cover(player,songs.first(),Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)))
                        Text(name,Modifier.padding(top=8.dp),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=15.sp,fontWeight=FontWeight.Medium)
                        Text(artists(songs),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp,color=Tone.muted)
                    }
                }
            }
        }
        Kind.Artist -> SongList(player,nav,page.key,player.newest.filter { it.artist==page.key },t("Brak utworów"),t("Ten artysta nie ma już utworów w bibliotece."))
        Kind.Album -> Collection(player,nav,page.key,player.songs.filter { it.album==page.key },null)
        Kind.List -> Collection(player,nav,page.key,player.resolve(player.playlists.firstOrNull { it.name==page.key }?.urls.orEmpty()),page.key)
        Kind.Playlists -> Playlists(player,nav)
        Kind.Settings -> Screen(t("Ustawienia"),nav.upIf(wide)) { item { Settings(player,nav) } }
        Kind.Genre -> GenrePage(player,nav,page.key)
        Kind.Online -> OnlinePage(player,nav,page.key)
        Kind.Privacy -> Reading(t("Polityka prywatności"),PrivacyText,nav::back)
        Kind.Terms -> Reading(t("Regulamin"),TermsText,nav::back)
        Kind.Root -> Unit
    }
}
internal fun artists(songs:List<Track>)=songs.map { it.artist }.filter { it.isNotEmpty() }.distinct().let { if(it.size>2) t("Różni artyści") else it.joinToString(", ") }

@Composable
private fun SongList(player:Player,nav:Nav,title:String,songs:List<Track>,empty:String,hint:String) {
    Screen(title,nav.upIf(wide)) {
        if(songs.isEmpty()) { item { Empty(empty,hint) }; return@Screen }
        item { PlayButtons(player,songs,title) }
        items(songs,key={it.url}) { song -> SongRow(player,nav,song) { player.play(songs,song,from=title) } }
        item { Text(songCount(songs.size),Modifier.padding(horizontal=side,vertical=18.dp),color=Tone.muted,fontSize=14.sp) }
    }
}

@Composable
internal fun GroupRow(cover:@Composable (Modifier)->Unit,name:String,info:String,shape:Shape,action:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=action).padding(horizontal=side,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
        cover(Modifier.size(56.dp).clip(shape))
        Column(Modifier.weight(1f).padding(horizontal=14.dp)) {
            Text(name,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=17.sp)
            Text(info,color=Tone.muted,fontSize=14.sp)
        }
        Icon(Glyph.next,null,Modifier.size(18.dp),tint=Tone.muted)
    }
}

@Composable
private fun Playlists(player:Player,nav:Nav) {
    var naming by remember { mutableStateOf(false) }
    Screen(t("Playlisty"),nav.upIf(wide),actions={ GlassTap(Glyph.bring,t("Import playlisty")) { nav.popup="import" }; GlassTap(if(naming) Glyph.close else Glyph.plus,if(naming) t("Anuluj") else t("Nowa playlista")) { naming=!naming } }) {
        if(naming) item { NameField(t("Nazwa playlisty")) { if(player.create(it)) naming=false } }
        if(player.playlists.isEmpty() && !naming) item { Empty(t("Brak playlist"),t("Utwórz pierwszą przyciskiem plus u góry.")) }
        items(player.playlists,key={it.name}) { list ->
            val songs=player.resolve(list.urls)
            GroupRow({ PlaylistCover(player,list,it) },list.name,songCount(songs.size),RoundedCornerShape(10.dp)) { nav.open(Kind.List,list.name) }
        }
    }
}

/** Strona albumu lub playlisty z dużą okładką. */
@Composable
private fun Collection(player:Player,nav:Nav,title:String,songs:List<Track>,list:String?,note:String="") {
    var asking by remember { mutableStateOf(false) }
    val wide=wide
    Screen(title,nav.upIf(wide),large=false,actions={ if(list!=null) { GlassTap(Glyph.image,t("Zmień okładkę")) { nav.dressing=list }; GlassTap(Glyph.trash,t("Usuń playlistę")) { asking=true } } }) {
        val own=player.playlists.firstOrNull { it.name==list }
        val by=if(list!=null) t("Playlista") else artists(songs)
        if(wide) item {
            Row(Modifier.fillMaxWidth().padding(horizontal=side).padding(top=6.dp,bottom=20.dp),verticalAlignment=Alignment.Bottom) {
                val art=Modifier.size(224.dp).shadow(26.dp,RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
                if(own!=null) PlaylistCover(player,own,art) else if(songs.isNotEmpty()) Cover(player,songs.first(),art)
                Column(Modifier.weight(1f).padding(start=10.dp)) {
                    Text(title,Modifier.padding(horizontal=side).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=34.sp,lineHeight=40.sp,letterSpacing=(-1).sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(listOf(by,songCount(songs.size)).filter { it.isNotEmpty() }.joinToString(", "),Modifier.padding(horizontal=side).padding(top=3.dp,bottom=12.dp),color=Tone.muted,fontSize=17.sp)
                    if(songs.isNotEmpty()) PlayButtons(player,songs,title)
                }
            }
        } else item {
            Column(Modifier.fillMaxWidth().padding(horizontal=side),horizontalAlignment=Alignment.CenterHorizontally) {
                val art=Modifier.widthIn(max=250.dp).fillMaxWidth(.66f).aspectRatio(1f).shadow(26.dp,RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                if(own!=null) PlaylistCover(player,own,art) else if(songs.isNotEmpty()) Cover(player,songs.first(),art)
                Text(title,Modifier.padding(top=18.dp).semantics { heading() },fontWeight=FontWeight.Bold,fontSize=24.sp,lineHeight=29.sp,letterSpacing=(-.6).sp,textAlign=TextAlign.Center)
                if(by.isNotEmpty()) Text(by,Modifier.padding(top=2.dp,bottom=12.dp),color=Tone.accentSoft,fontSize=18.sp,textAlign=TextAlign.Center)
            }
        }
        if(asking) item {
            Column(Modifier.padding(horizontal=side,vertical=8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Tone.raised).padding(18.dp)) {
                Text(t("Usunąć tę playlistę? Utwory zostaną w bibliotece."),lineHeight=22.sp)
                Row(Modifier.padding(top=14.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Pill(t("Usuń"),null,true) { nav.back(); player.delete(title) }
                    Pill(t("Anuluj"),null,false) { asking=false }
                }
            }
        }
        if(songs.isEmpty()) { item { Empty(t("Pusta playlista"),t("Dodaj utwory z menu z trzema kropkami przy tytule.")) }; return@Screen }
        if(!wide) item { PlayButtons(player,songs,title) }
        itemsIndexed(songs,key={_,s->s.url}) { i,song -> SongRow(player,nav,song,if(list==null) i+1 else null,list) { player.play(songs,song,from=title) } }
        item { Text(songCount(songs.size)+note,Modifier.padding(horizontal=side,vertical=18.dp),color=Tone.muted,fontSize=14.sp) }
    }
}

/** Popularne utwory z Audius, wszystkie albo z jednego gatunku. */
@Composable
private fun GenrePage(player:Player,nav:Nav,key:String) {
    val catalog=LocalCatalog.current
    val genre=genres.firstOrNull { it.label==key }
    val title=t(genre?.label ?: t("Popularne"))
    val found=rememberFetch(key) { catalog.trending(genre?.audius.orEmpty()) }
    val songs=found.value.orEmpty()
    Screen(title,nav.upIf(wide)) {
        if(songs.isEmpty()) { item { Waiting(found,t("Nic tu teraz nie ma")) }; return@Screen }
        item { Text(t("Najczęściej słuchane w tym tygodniu na Audius"),Modifier.padding(horizontal=side).padding(bottom=12.dp),color=Tone.muted,fontSize=15.sp) }
        item { PlayButtons(player,songs,"$title, Audius") }
        items(songs,key={it.url}) { song -> SongRow(player,nav,song) { player.play(songs,song,from="$title, Audius") } }
    }
}

@Composable
private fun OnlinePage(player:Player,nav:Nav,id:String) {
    val catalog=LocalCatalog.current
    val found=rememberFetch(id) { catalog.album(id,player.jamendo) }
    val album=found.value
    if(album!=null && album.second.isNotEmpty()) Collection(player,nav,album.first.title,album.second,null,(if(english) " from " else " z ")+album.first.source.label)
    else Screen("Album",nav.upIf(wide)) { item { Waiting(found,t("Tego albumu nie da się teraz odtworzyć."),album!=null) } }
}

/** Kółko, błąd z ponowieniem albo informacja, że nic nie ma. */
@Composable
internal fun Waiting(fetch:Fetch<*>,empty:String,done:Boolean=!fetch.busy) {
    Column(Modifier.fillMaxWidth().padding(horizontal=36.dp,vertical=54.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        when {
            fetch.failed -> {
                Text(t("Nie udało się pobrać"),fontWeight=FontWeight.Bold,fontSize=20.sp)
                Text(t("Sprawdź internet i spróbuj jeszcze raz."),Modifier.padding(top=6.dp,bottom=18.dp),color=Tone.muted,textAlign=TextAlign.Center)
                Pill(t("Spróbuj ponownie"),null,false) { fetch.attempt++ }
            }
            done -> Text(empty,color=Tone.muted)
            else -> CircularProgressIndicator(color=Tone.accentSoft,strokeWidth=3.dp)
        }
    }
}
