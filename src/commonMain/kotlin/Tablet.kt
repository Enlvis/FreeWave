import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

/** Miejsce zajęte przez panel boczny tabletu. Na telefonie zero. */
internal val LocalRail=staticCompositionLocalOf { 0.dp }
/** Miejsce na własny pasek okna na komputerze. */
internal val LocalBar=staticCompositionLocalOf { 0.dp }
/** Czy w lewym górnym rogu stoją przyciski okna Maca. */
internal val LocalLights=staticCompositionLocalOf { false }
/** Obszar bez wcięć ekranu, pasków systemu i paska okna. */
internal val safeArea:WindowInsets @Composable get()=WindowInsets.safeDrawing.add(WindowInsets(top=LocalBar.current))
/** Ile kafelków mieści się obok siebie. */
internal val LocalColumns=staticCompositionLocalOf { 2 }
internal val railWidth=262.dp
internal val wide:Boolean @Composable get()=LocalRail.current>0.dp

/** Szklany panel z całą nawigacją: zakładki, biblioteka, playlisty i ustawienia. Na komputerze sięga do samej góry, obok paska okna. */
@Composable
internal fun Sidebar(player:Player,nav:Nav,modifier:Modifier) {
    val shape=RoundedCornerShape(30.dp)
    Column(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical+WindowInsetsSides.Start)).padding(start=12.dp,top=12.dp,bottom=12.dp).width(railWidth-22.dp).fillMaxHeight().glass(shape,14.dp).padding(10.dp)) {
        // Mac rysuje w tym rogu trzy przyciski okna.
        if(LocalLights.current) Spacer(Modifier.height(20.dp))
        Row(Modifier.padding(start=8.dp,top=2.dp,bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Glyph.logo,null,Modifier.size(40.dp),tint=Tone.accent)
            Text("FreeWave",Modifier.padding(start=5.dp),fontSize=20.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.6).sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val page=nav.page
            Tab.entries.forEach { tab -> Entry(tab.icon,t(tab.label),nav.tab==tab && page.kind==Kind.Root && !nav.rooming) { nav.choose(tab) } }
            Entry(Glyph.people,nav.room?.code ?: t("Słuchaj razem"),nav.rooming) { nav.rooming=true }
            Caption(t("Biblioteka"))
            fun shelf(kind:Kind) { nav.choose(Tab.Library); nav.open(kind) }
            listOf(Triple(Kind.Songs,t("Utwory"),Glyph.note),Triple(Kind.Liked,t("Ulubione"),Glyph.heart),Triple(Kind.Albums,t("Albumy"),Glyph.album),Triple(Kind.Artists,t("Artyści"),Glyph.artist))
                .forEach { (kind,label,icon) -> Entry(icon,label,page.kind==kind) { shelf(kind) } }
            Caption(t("Playlisty"))
            Entry(Glyph.playlist,t("Wszystkie"),page.kind==Kind.Playlists) { shelf(Kind.Playlists) }
            player.playlists.forEach { list ->
                Entry(null,list.name,page.kind==Kind.List && page.key==list.name,{ PlaylistCover(player,list,it) }) { nav.choose(Tab.Library); nav.open(Kind.List,list.name) }
            }
        }
        Entry(Glyph.gear,t("Ustawienia"),nav.page.kind in listOf(Kind.Settings,Kind.Privacy,Kind.Terms)) { nav.open(Kind.Settings) }
    }
}
@Composable
private fun Caption(text:String)=Text(text,Modifier.padding(start=12.dp,top=18.dp,bottom=5.dp).semantics { heading() },color=Color.White.copy(.6f),fontSize=13.sp,fontWeight=FontWeight.SemiBold)
@Composable
private fun Entry(icon:ImageVector?,label:String,on:Boolean,cover:(@Composable (Modifier)->Unit)?=null,action:()->Unit) {
    val tint=if(on) Tone.accentSoft else Color.White
    Row(Modifier.fillMaxWidth().height(46.dp).semantics { selected=on }.press(action=action).clip(CircleShape).background(Color.White.copy(if(on) .16f else 0f)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
        if(icon!=null) Icon(icon,null,Modifier.size(22.dp),tint=tint) else cover?.invoke(Modifier.padding(start=0.dp).size(26.dp).clip(RoundedCornerShape(7.dp)))
        Text(label,Modifier.padding(start=if(icon!=null) 12.dp else 9.dp),color=tint,fontSize=16.sp,fontWeight=if(on) FontWeight.SemiBold else FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
