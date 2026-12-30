import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.abs

/** Jedna plansza dużego baneru na Starcie. */
internal class Spot(val title:String,val button:String,val songs:List<Track>,val open:()->Unit)

@Composable
internal fun HomeScreen(player:Player,nav:Nav) {
    val rail=LocalRail.current
    val state=rememberLazyListState()
    val inset=safeArea.asPaddingValues()
    val moved by remember { derivedStateOf { state.firstVisibleItemIndex>0 || state.firstVisibleItemScrollOffset>500 } }
    val solid by animateFloatAsState(if(moved) 1f else 0f)
    val recent=player.resolve(player.recent)
    val liked=player.newest.filter(player::liked)
    val catalog=LocalCatalog.current
    val popular=rememberFetch { catalog.trending() }.value.orEmpty()
    // Polecane odświeżają się codziennie i co kilka nowych sygnałów, a nie przy każdym powrocie na ekran.
    val taste=player.taste
    val mine=rememberFetch(taste.events/6,taste.genres(player.now()).toSet()) { catalog.forYou(player) }.value.orEmpty()
    Layers(under={
        LazyColumn(Modifier.fillMaxSize(),state,contentPadding=PaddingValues(bottom=inset.calculateBottomPadding()+170.dp)) {
            val forYou={
                if(mine.isNotEmpty()) {
                    beside(rail) { Heading(t("Polecane dla Ciebie")) }
                    beside(rail) { Shelf(player,mine,156.dp) { player.play(mine,it,from=t("Miks dla Ciebie")) } }
                }
            }
            if(player.songs.isEmpty()) {
                if(popular.isNotEmpty()) {
                    item(key="hero") { Hero(player,nav,spots(player,nav,recent,liked,popular,mine),inset.calculateTopPadding()) { if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat() else 0f } }
                    forYou()
                    beside(rail) { Heading(t("Popularne na Audius")) { nav.open(Kind.Genre) } }
                    beside(rail) { Shelf(player,popular.take(15),156.dp) { player.play(popular,it,from=t("Popularne, Audius")) } }
                }
                beside(rail) { Box(Modifier.padding(top=if(popular.isEmpty()) inset.calculateTopPadding()+80.dp else 0.dp)) { Welcome(player,nav) } }
                return@LazyColumn
            }
            item(key="hero") {
                Hero(player,nav,spots(player,nav,recent,liked,popular,mine),inset.calculateTopPadding()) { if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat() else 0f }
            }
            forYou()
            val picks=picks(player,nav)
            if(picks.isNotEmpty()) {
                beside(rail) { Heading(t("Z Twojej biblioteki")) }
                beside(rail) { val row=rememberLazyListState(); LazyRow(Modifier.grab(row),row,contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) { items(picks) { PickCard(it) } } }
            }
            if(recent.isNotEmpty()) {
                beside(rail) { Heading(t("Wróć do słuchania")) }
                beside(rail) { Shelf(player,recent,156.dp) { player.play(recent,it,from=t("Ostatnio słuchane")) } }
            }
            if(popular.isNotEmpty()) {
                beside(rail) { Heading(t("Popularne na Audius")) { nav.open(Kind.Genre) } }
                beside(rail) { Shelf(player,popular.take(15),156.dp) { player.play(popular,it,from=t("Popularne, Audius")) } }
            }
            beside(rail) { Heading(t("Ostatnio dodane")) { nav.choose(Tab.Library); nav.open(Kind.Songs) } }
            beside(rail) { Shelf(player,player.newest.take(12),156.dp) { player.play(player.newest,it,from=t("Ostatnio dodane")) } }
            if(liked.isNotEmpty()) {
                beside(rail) { Heading(t("Ulubione")) { nav.choose(Tab.Library); nav.open(Kind.Liked) } }
                beside(rail) { Shelf(player,liked.take(12),156.dp) { player.play(liked,it,from=t("Ulubione")) } }
            }
        }
        Box(Modifier.fillMaxWidth().height(inset.calculateTopPadding()+96.dp).graphicsLayer { alpha=solid }.background(Brush.verticalGradient(.5f to Tone.base.copy(.94f),1f to Color.Transparent)))
    }) {
        if(rail==0.dp) Box(Modifier.fillMaxWidth().padding(top=inset.calculateTopPadding()+10.dp).padding(horizontal=16.dp).height(48.dp)) {
            Icon(Glyph.logo,"FreeWave",Modifier.align(Alignment.CenterStart).size(46.dp),tint=Color.White)
            Row(Modifier.align(Alignment.Center).press(label=t("Szukaj")) { nav.search() }.height(42.dp).glass(CircleShape,6.dp,Tone.clear).padding(start=15.dp,end=19.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Glyph.search,null,Modifier.size(17.dp),tint=Color.White)
                Text(t("Szukaj"),Modifier.padding(start=8.dp),fontSize=16.sp,fontWeight=FontWeight.Medium,color=Color.White)
            }
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).press(action={ nav.open(Kind.Settings) }).glass(CircleShape,6.dp,Tone.clear),contentAlignment=Alignment.Center) {
                Icon(Glyph.gear,t("Ustawienia"),Modifier.size(22.dp),tint=Color.White)
            }
        }
    }
}

/** Element listy, który nie wchodzi pod panel boczny. */
private fun LazyListScope.beside(rail:Dp,content:@Composable ()->Unit)=item { Box(Modifier.padding(start=rail)) { content() } }

internal fun spots(player:Player,nav:Nav,recent:List<Track>,liked:List<Track>,popular:List<Track>,mine:List<Track> = emptyList())=buildList {
    if(mine.size>=8) add(Spot(t("Miks dla Ciebie"),t("Odtwórz"),mine) { player.play(mine,from=t("Miks dla Ciebie")) })
    val hits=Spot(t("Popularne w tym tygodniu"),t("Odtwórz"),popular) { player.play(popular,from=t("Popularne, Audius")) }
    if(player.songs.isEmpty()) { add(hits); return@buildList }
    val mix=if(liked.size>=3) liked else player.newest
    add(Spot(if(liked.size>=3) t("Ulubione w nowej kolejności") else t("Cała biblioteka w nowej kolejności"),t("Odtwórz"),mix) { player.play(mix,shuffle=true,from=t("Twój miks")) })
    player.playlists.lastOrNull { player.resolve(it.urls).isNotEmpty() }?.let { list ->
        add(Spot(list.name,t("Otwórz"),player.resolve(list.urls)) { nav.open(Kind.List,list.name) })
    }
    recent.firstOrNull()?.let { last -> add(Spot(last.name,t("Słuchaj dalej"),recent) { player.play(recent,last,from=t("Ostatnio słuchane")) }) }
    if(popular.isNotEmpty()) add(hits)
}

/** Baner ze stosem okładek. Tło bierze kolory z pierwszej z nich, a przy zmianie planszy przenika w następne. */
@Composable
private fun Hero(player:Player,nav:Nav,spots:List<Spot>,top:Dp,scrolled:()->Float) {
    val reel=nav.reel
    val count=spots.size
    val shown by remember(reel,count) { derivedStateOf { reel.current(count) } }
    val rail=LocalRail.current
    // Po wejściu na Start okładki rozkładają się jak wachlarz.
    val fan=remember { Animatable(0f) }
    LaunchedEffect(Unit) { fan.animateTo(1f,spring(.68f,130f)) }
    Box(Modifier.fillMaxWidth().height(top+if(rail>0.dp) 400.dp else 452.dp).clipToBounds().reel(reel,count,nav.player || nav.popup!=null)) {
        // Wszystkie strony są gotowe z góry, bo składanie ich w trakcie ruchu zacinało przewijanie.
        spots.forEachIndexed { number,spot -> key(number) {
            val covers=spot.songs.distinctBy { it.album.ifEmpty { it.url } }.let { (it+spot.songs+player.newest).distinct() }.take(4)
            // Ukryta plansza odjeżdża na bok, żeby nie przejmowała dotyku i nie czytał jej czytnik ekranu.
            BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { val seen=reel.cover(number,count); alpha=seen; if(seen==0f) translationX=size.width*2 }.then(if(number==shown) Modifier else Modifier.clearAndSetSemantics { })) {
                // Na tablecie w poziomie okładki stoją obok tytułu, a w pionie za nim, jak na telefonie.
                val room=maxWidth-rail
                val apart=rail>0.dp && room>700.dp
                val w=minOf(room,560.dp)
                val card=if(apart) 232.dp else w*.47f
                fun left(deep:Int)=if(apart) maxWidth-520.dp+82.dp*deep else rail+w*(.25f+.165f*deep)
                fun drop(deep:Int)=if(apart) 112.dp-30.dp*deep else w*(.45f-.125f*deep)-if(rail>0.dp) 36.dp else 0.dp
                Mood(player,covers.first(),Modifier.fillMaxSize().graphicsLayer { val grow=1f+.08f*abs(reel.away(number,count)).coerceAtMost(1f); scaleX=grow; scaleY=grow })
                Icon(Glyph.logo,null,Modifier.offset(x=if(rail>0.dp) rail-40.dp else -w*.24f,y=top+w*(if(rail>0.dp) -.08f else .09f)).requiredSize(w*1.05f).graphicsLayer { translationY=scrolled()*.45f; translationX=reel.away(number,count).coerceIn(-1f,1f)*size.width*.12f },tint=Color.White.copy(.20f))
                covers.asReversed().forEachIndexed { i,song ->
                    val deep=covers.lastIndex-i
                    val shape=RoundedCornerShape(26.dp)
                    Cover(player,song,Modifier.offset(x=left(deep),y=top+drop(deep)).size(card).graphicsLayer {
                        // Dalsze okładki jadą dalej i dłużej, więc stos rozjeżdża się i składa z powrotem.
                        val away=reel.away(number,count).coerceIn(-1f,1f)
                        val shut=1f-fan.value
                        translationX=away*size.width*(.45f+.22f*deep)-shut*size.width*.3f*deep
                        translationY=scrolled()*(.12f+.1f*deep)+shut*size.height*.22f*deep
                        rotationZ=(-1.2f*deep*deep*.5f-.4f*deep)*fan.value+away*(5f+2f*deep)
                        alpha=(1f-abs(away)*1.35f).coerceIn(0f,1f)
                        val grow=(1f-.12f*shut)*(1f-.1f*abs(away)); scaleX=grow; scaleY=grow
                        shadowElevation=18.dp.toPx(); this.shape=shape; clip=true
                    })
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent,.34f to Color.Transparent,.60f to Tone.base.copy(if(apart) .12f else .62f),.78f to Tone.base.copy(if(apart) .3f else .82f),1f to Tone.base)))
                Column(Modifier.align(Alignment.BottomStart).graphicsLayer { val away=reel.away(number,count).coerceIn(-1f,1f); alpha=(1f-abs(away)*2.1f).coerceIn(0f,1f); translationX=away*90.dp.toPx() }.padding(start=rail+if(apart) 34.dp else 22.dp,end=22.dp,bottom=if(apart) 78.dp else 22.dp)) {
                    Text(spot.title,Modifier.padding(bottom=16.dp).widthIn(max=if(apart) maxOf(room-600.dp,240.dp) else 330.dp).semantics { heading() },fontSize=if(apart) 40.sp else 33.sp,lineHeight=if(apart) 45.sp else 38.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Row(Modifier.press(action=spot.open).height(44.dp).clip(CircleShape).background(Tone.accent).padding(horizontal=22.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(spot.button,fontSize=16.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                    }
                }
            }
        } }
        if(spots.size>1) Row(Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=28.dp).clearAndSetSemantics { }) {
            spots.indices.forEach { i ->
                val wide by animateDpAsState(if(shown==i) 20.dp else 7.dp)
                Box(Modifier.height(32.dp).press { reel.show(i,count) }.padding(horizontal=3.dp),contentAlignment=Alignment.Center) { Box(Modifier.size(wide,7.dp).clip(CircleShape).background(Color.White.copy(if(shown==i) .95f else .4f))) }
            }
        }
    }
}

internal class Pick(val name:String,val info:String,val cover:@Composable (Modifier)->Unit,val open:()->Unit)

internal fun picks(player:Player,nav:Nav)=buildList {
    val lists=player.playlists.asReversed().map { it to player.resolve(it.urls) }.filter { it.second.isNotEmpty() }.take(3)
        .map { (list,songs) -> Pick(list.name,t("Playlista")+", "+songCount(songs.size),{ PlaylistCover(player,list,it) }) { nav.open(Kind.List,list.name) } }
    val albums=player.newest.filter { it.album.isNotEmpty() }.groupBy { it.album }.entries.take(4)
        .map { (name,songs) -> Pick(name,"Album, "+songs.first().artist.ifEmpty { songCount(songs.size) },{ Cover(player,songs.first(),it) }) { nav.open(Kind.Album,name) } }
    val artists=player.newest.filter { it.artist.isNotEmpty() }.groupBy { it.artist }.entries.filter { it.value.size>1 }.take(3)
        .map { (name,songs) -> Pick(name,t("Artysta")+", "+songCount(songs.size),{ Cover(player,songs.last(),it) }) { nav.open(Kind.Artist,name) } }
    for(i in 0..3) { lists.getOrNull(i)?.let(::add); albums.getOrNull(i)?.let(::add); artists.getOrNull(i)?.let(::add) }
}

@Composable
private fun PickCard(pick:Pick) {
    val shape=RoundedCornerShape(24.dp)
    Box(Modifier.size(222.dp,284.dp).press(label=t("Otwórz"),action=pick.open).clip(shape).border(.8.dp,Color.White.copy(.16f),shape)) {
        pick.cover(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent,.8f to Color.Black.copy(.66f),1f to Color.Black.copy(.8f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(pick.name,fontSize=19.sp,lineHeight=24.sp,letterSpacing=(-.4).sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(pick.info,fontSize=14.sp,lineHeight=18.sp,color=Color.White.copy(.8f),maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}
