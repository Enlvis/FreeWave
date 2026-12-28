import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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

/** Jedna plansza dużego baneru na Starcie. */
private class Spot(val label:String,val title:String,val button:String,val songs:List<Track>,val open:()->Unit)

@Composable
internal fun HomeScreen(player:Player,nav:Nav) {
    val state=rememberLazyListState()
    val inset=WindowInsets.safeDrawing.asPaddingValues()
    val moved by remember { derivedStateOf { state.firstVisibleItemIndex>0 || state.firstVisibleItemScrollOffset>500 } }
    val solid by animateFloatAsState(if(moved) 1f else 0f)
    val recent=player.resolve(player.recent)
    val liked=player.newest.filter(player::liked)
    val catalog=LocalCatalog.current
    val popular=rememberFetch { catalog.trending() }.value.orEmpty()
    Layers(under={
        LazyColumn(Modifier.fillMaxSize(),state,contentPadding=PaddingValues(bottom=inset.calculateBottomPadding()+170.dp)) {
            if(player.songs.isEmpty()) {
                if(popular.isNotEmpty()) {
                    item(key="hero") { Hero(player,spots(player,nav,recent,liked,popular),inset.calculateTopPadding()) { if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat() else 0f } }
                    item { Heading("Popularne na Audius") { nav.open(Kind.Genre) } }
                    item { Shelf(player,popular.take(15),156.dp) { player.play(popular,it,from="Popularne, Audius") } }
                }
                item { Box(Modifier.padding(top=if(popular.isEmpty()) inset.calculateTopPadding()+80.dp else 0.dp)) { Welcome(player) } }
                return@LazyColumn
            }
            item(key="hero") {
                Hero(player,spots(player,nav,recent,liked,popular),inset.calculateTopPadding()) { if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat() else 0f }
            }
            val picks=picks(player,nav)
            if(picks.isNotEmpty()) {
                item { Heading("Wybrane dla Ciebie") }
                item { LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) { items(picks) { PickCard(it) } } }
            }
            if(recent.isNotEmpty()) {
                item { Heading("Wróć do słuchania") }
                item { Shelf(player,recent,156.dp) { player.play(recent,it,from="Ostatnio słuchane") } }
            }
            if(popular.isNotEmpty()) {
                item { Heading("Popularne na Audius") { nav.open(Kind.Genre) } }
                item { Shelf(player,popular.take(15),156.dp) { player.play(popular,it,from="Popularne, Audius") } }
            }
            item { Heading("Ostatnio dodane") { nav.choose(Tab.Library); nav.open(Kind.Songs) } }
            item { Shelf(player,player.newest.take(12),156.dp) { player.play(player.newest,it,from="Ostatnio dodane") } }
            if(liked.isNotEmpty()) {
                item { Heading("Ulubione") { nav.choose(Tab.Library); nav.open(Kind.Liked) } }
                item { Shelf(player,liked.take(12),156.dp) { player.play(liked,it,from="Ulubione") } }
            }
        }
        Box(Modifier.fillMaxWidth().height(inset.calculateTopPadding()+96.dp).graphicsLayer { alpha=solid }.background(Brush.verticalGradient(.5f to Tone.base.copy(.94f),1f to Color.Transparent)))
    }) {
        Box(Modifier.fillMaxWidth().padding(top=inset.calculateTopPadding()+10.dp).padding(horizontal=16.dp).height(48.dp)) {
            Icon(Glyph.logo,"FreeWave",Modifier.align(Alignment.CenterStart).size(46.dp),tint=Color.White)
            Row(Modifier.align(Alignment.Center).press(label="Szukaj") { nav.search() }.height(42.dp).glass(CircleShape,6.dp,Tone.clear).padding(start=15.dp,end=19.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Glyph.search,null,Modifier.size(17.dp),tint=Color.White)
                Text("Szukaj",Modifier.padding(start=8.dp),fontSize=16.sp,fontWeight=FontWeight.Medium,color=Color.White)
            }
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).press(action={ nav.open(Kind.Account) }).glass(CircleShape,6.dp,Tone.clear),contentAlignment=Alignment.Center) {
                Icon(Glyph.user,"Konto",Modifier.size(22.dp),tint=Color.White)
            }
        }
    }
}

private fun spots(player:Player,nav:Nav,recent:List<Track>,liked:List<Track>,popular:List<Track>)=buildList {
    val hits=Spot("AUDIUS","Popularne w tym tygodniu","Odtwórz",popular) { player.play(popular,from="Popularne, Audius") }
    if(player.songs.isEmpty()) { add(hits); return@buildList }
    val mix=if(liked.size>=3) liked else player.newest
    add(Spot("",if(liked.size>=3) "Ulubione w nowej kolejności" else "Cała biblioteka w nowej kolejności","Odtwórz",mix) { player.play(mix,shuffle=true,from="Twój miks") })
    player.playlists.lastOrNull { player.resolve(it.urls).isNotEmpty() }?.let { list ->
        add(Spot("PLAYLISTA",list.name,"Otwórz",player.resolve(list.urls)) { nav.open(Kind.List,list.name) })
    }
    recent.firstOrNull()?.let { last -> add(Spot("OSTATNIO SŁUCHANE",last.name,"Słuchaj dalej",recent) { player.play(recent,last,from="Ostatnio słuchane") }) }
    if(popular.isNotEmpty()) add(hits)
}

/** Baner ze stosem okładek. Tło bierze kolory z pierwszej z nich. */
@Composable
private fun Hero(player:Player,spots:List<Spot>,top:Dp,scrolled:()->Float) {
    val pager=rememberPagerState { spots.size }
    Box(Modifier.fillMaxWidth().height(top+452.dp).clipToBounds()) {
        HorizontalPager(pager,Modifier.fillMaxSize()) { number ->
            val spot=spots[number]
            val covers=spot.songs.distinctBy { it.album.ifEmpty { it.url } }.let { (it+spot.songs+player.newest).distinct() }.take(4)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w=minOf(maxWidth,560.dp)
                val card=w*.47f
                Mood(player,covers.first(),Modifier.fillMaxSize())
                Icon(Glyph.logo,null,Modifier.offset(x=-w*.24f,y=top+w*.09f).requiredSize(w*1.05f).graphicsLayer { translationY=scrolled()*.45f },tint=Color.White.copy(.20f))
                covers.asReversed().forEachIndexed { i,song ->
                    val deep=covers.lastIndex-i
                    val shape=RoundedCornerShape(26.dp)
                    Cover(player,song,Modifier.offset(x=w*(.25f+.165f*deep),y=top+w*(.45f-.125f*deep)).size(card).graphicsLayer {
                        // Dalsze okładki wolniej jadą z palcem, więc stos ma głębię.
                        val away=(pager.currentPage-number)+pager.currentPageOffsetFraction
                        translationX=-away*size.width*.28f*deep
                        translationY=scrolled()*(.12f+.1f*deep)
                        rotationZ=-1.2f*deep*deep*.5f-.4f*deep
                        shadowElevation=18.dp.toPx(); this.shape=shape; clip=true
                    })
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent,.34f to Color.Transparent,.60f to Tone.base.copy(.62f),.78f to Tone.base.copy(.82f),1f to Tone.base)))
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal=22.dp).padding(bottom=22.dp)) {
                    if(spot.label.isNotEmpty()) Text(spot.label,fontSize=13.sp,letterSpacing=1.1.sp,fontWeight=FontWeight.SemiBold,color=Color(0xFFFF9CC9))
                    Text(spot.title,Modifier.padding(top=6.dp,bottom=16.dp).widthIn(max=330.dp).semantics { heading() },fontSize=33.sp,lineHeight=38.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Row(Modifier.press(action=spot.open).height(44.dp).clip(CircleShape).background(Tone.accent).padding(horizontal=22.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(spot.button,fontSize=16.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                    }
                }
            }
        }
        if(spots.size>1) Row(Modifier.align(Alignment.BottomEnd).padding(end=22.dp,bottom=40.dp).clearAndSetSemantics { },horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            spots.indices.forEach { i ->
                val wide by animateDpAsState(if(pager.currentPage==i) 20.dp else 7.dp)
                Box(Modifier.size(wide,7.dp).clip(CircleShape).background(Color.White.copy(if(pager.currentPage==i) .95f else .4f)))
            }
        }
    }
}

private class Pick(val label:String,val name:String,val info:String,val cover:@Composable (Modifier)->Unit,val open:()->Unit)

private fun picks(player:Player,nav:Nav)=buildList {
    val lists=player.playlists.asReversed().map { it to player.resolve(it.urls) }.filter { it.second.isNotEmpty() }.take(3)
        .map { (list,songs) -> Pick("Playlista",list.name,songCount(songs.size),{ PlaylistCover(player,list,it) }) { nav.open(Kind.List,list.name) } }
    val albums=player.newest.filter { it.album.isNotEmpty() }.groupBy { it.album }.entries.take(4)
        .map { (name,songs) -> Pick("Album",name,songs.first().artist.ifEmpty { songCount(songs.size) },{ Cover(player,songs.first(),it) }) { nav.open(Kind.Album,name) } }
    val artists=player.newest.filter { it.artist.isNotEmpty() }.groupBy { it.artist }.entries.filter { it.value.size>1 }.take(3)
        .map { (name,songs) -> Pick("Artysta",name,songCount(songs.size),{ Cover(player,songs.last(),it) }) { nav.open(Kind.Artist,name) } }
    for(i in 0..3) { lists.getOrNull(i)?.let(::add); albums.getOrNull(i)?.let(::add); artists.getOrNull(i)?.let(::add) }
}

@Composable
private fun PickCard(pick:Pick) {
    val shape=RoundedCornerShape(24.dp)
    Box(Modifier.size(222.dp,284.dp).press(label="Otwórz",action=pick.open).clip(shape).border(.8.dp,Color.White.copy(.16f),shape)) {
        pick.cover(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent,.8f to Color.Black.copy(.66f),1f to Color.Black.copy(.8f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(pick.label,fontSize=13.sp,lineHeight=17.sp,color=Color.White.copy(.8f))
            Text(pick.name,fontSize=19.sp,lineHeight=24.sp,letterSpacing=(-.4).sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(pick.info,fontSize=14.sp,lineHeight=18.sp,color=Color.White.copy(.8f),maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}
