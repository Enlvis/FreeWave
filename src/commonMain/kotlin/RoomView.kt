import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Reakcje: ikona i kolor. Numer jedzie w wiadomości, więc kolejność musi zostać. */
private val feelings=listOf(Glyph.heartFull to Color(0xFFFF4D9E),Glyph.fire to Color(0xFFFF8A3D),Glyph.star to Color(0xFFFFD257),Glyph.note to Color(0xFF7FA8FF),Glyph.bolt to Color(0xFF6BF0C2))
private fun personCount(n:Int)=if(english) "$n ${if(n==1) "person" else "people"}" else plural(n,"osoba","osoby","osób")
internal fun roomLine(room:Room)=t("Pokój")+" ${room.code}, ${personCount(room.people.size)}"

internal fun enter(player:Player,nav:Nav,code:String,founder:Boolean) {
    if(player.nick.isBlank()) player.rename(t("Słuchacz")+" ${chance(1)[0].toInt().and(255)%90+10}")
    // Zwykła kolejka prowadzącego staje się kolejką pokoju.
    nav.room=Room(player,code,founder,Nostr(player.now))
}

/** Strona pokoju: zakładanie, dołączanie, a w środku kod, ludzie i reakcje. */
@Composable
internal fun BoxScope.RoomPage(player:Player,nav:Nav,rail:Dp)=GlassPage(player,nav,nav.rooming,rail,{ nav.rooming=false }) {
    val room=nav.room
    AnimatedContent(room!=null,transitionSpec={ (fadeIn(tween(260,80))+scaleIn(spring(.8f,300f),.93f)) togetherWith (fadeOut(tween(140))+scaleOut(tween(180),1.05f)) }) { inside ->
        Column { if(!inside || room==null) Door(player,nav) else Inside(player,room,nav) }
    }
}

/** Cała strona ze szklanymi wierszami. Tłem jest rozmyta okładka tego, co gra. */
@Composable
internal fun BoxScope.GlassPage(player:Player,nav:Nav,open:Boolean,rail:Dp,close:()->Unit,content:@Composable ColumnScope.()->Unit) {
    AnimatedVisibility(open,Modifier.fillMaxSize(),enter=slideInHorizontally(spring(.9f,320f)) { it/3 }+fadeIn(tween(200)),exit=slideOutHorizontally(tween(260)) { it/3 }+fadeOut(tween(160))) {
        Layers(under={
            Box(Modifier.fillMaxSize().background(Tone.base).pointerInput(Unit) { detectTapGestures { } })
            val song=player.current
            if(song!=null) Mood(player,song,Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF5A1640),Color(0xFF1B1226),Tone.base))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.35f to Color.Transparent,1f to Tone.base.copy(.8f))))
        }) {
            Column(Modifier.fillMaxSize().padding(start=rail).verticalScroll(rememberScrollState()).windowInsetsPadding(safeArea),horizontalAlignment=Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max=560.dp).fillMaxWidth().padding(horizontal=20.dp).padding(top=10.dp,bottom=if(nav.player) 24.dp else 165.dp)) {
                    GlassTap(Glyph.back,t("Wróć"),close)
                    content()
                }
            }
        }
    }
}

internal val card=RoundedCornerShape(26.dp)
@Composable
internal fun Head(title:String,under:String) {
    Text(title,Modifier.arrive(0).padding(start=4.dp,top=18.dp).semantics { heading() },fontSize=34.sp,lineHeight=40.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)
    AnimatedContent(under,Modifier.arrive(1).padding(start=4.dp,top=8.dp),transitionSpec={ fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }) { Text(it,color=Color.White.copy(.7f),fontSize=16.sp,lineHeight=21.sp) }
}
/** Szklany wiersz z ikoną, tytułem i opisem. */
@Composable
internal fun Strip(icon:ImageVector,title:String,under:String,end:ImageVector?,label:String?=null,turn:Int=3,name:(@Composable ()->Unit)?=null,busy:Boolean=false,action:()->Unit) {
    Row(Modifier.arrive(turn).fillMaxWidth().press(label=label,action=action).glass(card,8.dp,Tone.clear).padding(horizontal=20.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(25.dp),tint=Color.White)
        Column(Modifier.weight(1f).padding(horizontal=16.dp)) {
            if(name!=null) name() else Text(title,fontSize=17.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold)
            if(under.isNotEmpty()) Text(under,fontSize=14.sp,lineHeight=19.sp,color=Color.White.copy(.68f))
        }
        if(busy) CircularProgressIndicator(Modifier.size(20.dp),color=Color.White,strokeWidth=2.dp) else if(end!=null) Morph(end,null,19.dp,Color.White.copy(.8f))
    }
}
@Composable
private fun Door(player:Player,nav:Nav) {
    var code by remember { mutableStateOf(TextFieldValue()) }
    val ready=validCode(code.text)
    fun join() { if(ready) enter(player,nav,code.text,false) }
    Head(t("Słuchaj razem"),t("Ta sama piosenka u wszystkich, w tej samej chwili."))
    Box(Modifier.arrive(2).fillMaxWidth().padding(top=6.dp),contentAlignment=Alignment.Center) { Waves(Glyph.people) }
    Strip(Glyph.people,t("Załóż pokój"),t("Dostaniesz kod dla znajomych"),Glyph.next) { enter(player,nav,newCode(),true) }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.arrive(4).fillMaxWidth().glass(card,8.dp,Tone.clear).padding(16.dp)) {
        Text(t("Masz kod? Dołącz do pokoju"),Modifier.padding(start=4.dp,bottom=12.dp),fontSize=17.sp,fontWeight=FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            BasicTextField(code,{ value -> val clean=tidyCode(value.text); code=TextFieldValue(clean,TextRange(clean.length)) },Modifier.writing().weight(1f).semantics { contentDescription=t("Kod pokoju") },singleLine=true,
                keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Characters,autoCorrectEnabled=false,keyboardType=KeyboardType.Ascii,imeAction=ImeAction.Go),keyboardActions=KeyboardActions(onGo={ join() }),
                textStyle=LocalTextStyle.current.copy(color=Color.White,fontSize=20.sp,fontWeight=FontWeight.SemiBold,letterSpacing=2.sp),cursorBrush=SolidColor(Tone.accent),
                decorationBox={ field -> Box(Modifier.height(50.dp).clip(CircleShape).background(Color.Black.copy(.24f)).padding(horizontal=18.dp),contentAlignment=Alignment.CenterStart) {
                    if(code.text.isEmpty()) Text("4N3E-E5D9",color=Color.White.copy(.35f),fontSize=20.sp,fontWeight=FontWeight.SemiBold,letterSpacing=2.sp)
                    field()
                } })
            Spacer(Modifier.width(10.dp))
            PopupButton(t("Dołącz"),true,Modifier.height(50.dp),ready,::join)
        }
        if(code.text.length==9 && !ready) Text(t("Kod nie ma liter I i O ani cyfr 0 i 1."),Modifier.padding(top=10.dp,start=4.dp),color=Tone.accentSoft,fontSize=14.sp)
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.arrive(5).fillMaxWidth().glass(card,8.dp,Tone.clear).padding(horizontal=20.dp).heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(t("Twoje imię"),fontSize=17.sp,fontWeight=FontWeight.SemiBold)
        BasicTextField(player.nick,player::rename,Modifier.writing().weight(1f).padding(start=16.dp).semantics { contentDescription=t("Twoje imię w pokoju") },singleLine=true,
            textStyle=LocalTextStyle.current.copy(color=Color.White.copy(.8f),fontSize=17.sp,textAlign=TextAlign.End),cursorBrush=SolidColor(Tone.accent),
            decorationBox={ field -> Box(contentAlignment=Alignment.CenterEnd) { if(player.nick.isEmpty()) Text(t("Słuchacz"),Modifier.fillMaxWidth(),color=Color.White.copy(.45f),fontSize=17.sp,textAlign=TextAlign.End); field() } })
    }
    Text(t("Kod i to, czego słuchacie, są zaszyfrowane. Publiczne przekaźniki Nostr widzą tylko adresy IP."),Modifier.fillMaxWidth().padding(top=16.dp,start=8.dp,end=8.dp),color=Color.White.copy(.55f),fontSize=13.sp,lineHeight=18.sp,textAlign=TextAlign.Center)
}

@Suppress("DEPRECATION")
@Composable
private fun Inside(player:Player,room:Room,nav:Nav) {
    val clip=LocalClipboardManager.current
    val scope=rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if(copied) { delay(1800); copied=false } }
    val born=remember(room) { player.now() }
    var late by remember(room) { mutableStateOf(false) }
    LaunchedEffect(room) { delay(12000-(player.now()-born)); late=true }
    val state=when {
        room.links==0 -> if(late) t("Brak połączenia. Sprawdź internet.") else t("Łączę…")
        !room.found -> if(late) t("Nikogo tu nie ma. Sprawdź kod.") else t("Szukam pokoju…")
        room.foreign.isNotEmpty() -> t("Leci plik z urządzenia prowadzącego. Słyszy go tylko on.")
        else -> ""
    }
    val song=player.current
    Head(t("Pokój"),state.ifEmpty { if(song==null) t("Włącz utwór, a usłyszą go wszyscy.") else personCount(room.people.size) })
    Column(Modifier.arrive(2).fillMaxWidth().padding(top=22.dp,bottom=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        if(song!=null) {
            Cover(player,song,Modifier.size(168.dp).shadow(24.dp,RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)))
            Text(song.name,Modifier.padding(top=16.dp),fontSize=20.sp,lineHeight=25.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(song.artist.ifEmpty { t("Nieznany artysta") },fontSize=16.sp,lineHeight=21.sp,color=Color.White.copy(.7f),maxLines=1,overflow=TextOverflow.Ellipsis)
        } else Waves(Glyph.note)
    }
    Strip(Glyph.link,room.code,if(copied) t("Skopiowano") else t("Dotknij, aby skopiować"),if(copied) Glyph.check else Glyph.copy,t("Skopiuj kod"),3,{ RevealCode(room.code,21.sp) }) { clip.setText(AnnotatedString(room.code)); copied=true }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.arrive(4).fillMaxWidth().glass(card,8.dp,Tone.clear).padding(vertical=16.dp)) {
        val row=rememberLazyListState()
        LazyRow(Modifier.fillMaxWidth().grab(row),row,contentPadding=PaddingValues(horizontal=14.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items(room.people,key={ it.id }) { who ->
                Column(Modifier.animateItem(tween(260),spring(.7f,320f),tween(200)).arrive(0,0.dp).width(68.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.size(54.dp).then(if(who.leads) Modifier.border(2.dp,Color.White,CircleShape).padding(4.dp) else Modifier).clip(CircleShape).background(Color.White.copy(.18f)),contentAlignment=Alignment.Center) { Text(who.name.trim().take(1).uppercase(),fontSize=19.sp,fontWeight=FontWeight.SemiBold) }
                    Text(who.name,Modifier.padding(top=7.dp),fontSize=13.sp,lineHeight=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(who.leads) Text(t("prowadzi"),fontSize=12.sp,lineHeight=15.sp,color=Color.White.copy(.62f),maxLines=1)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal=18.dp,vertical=12.dp),color=Color.White.copy(.12f))
        Row(Modifier.fillMaxWidth().padding(horizontal=14.dp),horizontalArrangement=Arrangement.SpaceBetween) {
            feelings.forEachIndexed { i,(icon,color) -> Box(Modifier.size(48.dp).press(label=t("Reakcja")) { room.react(i) },contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(26.dp),tint=color) } }
        }
    }
    Spacer(Modifier.height(12.dp))
    if(room.leading) {
        Row(Modifier.arrive(5).fillMaxWidth().press { room.share(!room.shared) }.glass(card,8.dp,Tone.clear).padding(horizontal=20.dp).heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(t("Wszyscy mogą sterować"),Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.SemiBold)
            Toggle(room.shared)
        }
        Spacer(Modifier.height(12.dp))
    }
    Box(Modifier.arrive(6).fillMaxWidth().press { val going=room; nav.leaving=true; nav.rooming=false; scope.launch { going.leave() }.invokeOnCompletion { nav.room=null; nav.leaving=false } }.glass(card,8.dp,Tone.clear).heightIn(min=56.dp),contentAlignment=Alignment.Center) {
        Text(t("Wyjdź z pokoju"),fontSize=17.sp,color=Tone.accentSoft,fontWeight=FontWeight.SemiBold)
    }
}

/** Krótkie komunikaty pokoju i reakcje, które wznoszą się po lewej stronie ekranu. */
@Composable
internal fun BoxScope.RoomSky(room:Room,rail:Dp,top:Dp=10.dp) {
    AnimatedVisibility(room.note.isNotEmpty(),Modifier.align(Alignment.TopCenter).padding(start=rail).windowInsetsPadding(safeArea).padding(top=top),enter=slideInVertically(spring(.8f,400f)) { -it*2 }+fadeIn(),exit=slideOutVertically { -it*2 }+fadeOut()) {
        var text by remember { mutableStateOf(room.note) }
        LaunchedEffect(room.note) { if(room.note.isNotEmpty()) text=room.note }
        Text(text,Modifier.padding(horizontal=20.dp).glass(CircleShape,14.dp,Color(0x9015101F)).padding(horizontal=18.dp,vertical=11.dp),fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
    }
    room.sparks.forEach { spark -> key(spark.key) {
        val rise=remember { Animatable(0f) }
        LaunchedEffect(Unit) { rise.animateTo(1f,tween(2600,easing=LinearOutSlowInEasing)); room.fade(spark) }
        val (icon,color)=feelings[spark.kind]
        val drift=(spark.key and 0xffff).toInt()/65535f
        Column(Modifier.align(Alignment.BottomStart).padding(start=rail+(20+60*drift).dp,bottom=150.dp).graphicsLayer {
            val p=rise.value
            translationY=-p*330.dp.toPx(); translationX=sin(p*7f+drift*6f)*16.dp.toPx()
            alpha=(if(p<.12f) p/.12f else (1f-p)/.45f).coerceIn(0f,1f); val s=.6f+.7f*minOf(p*5f,1f); scaleX=s; scaleY=s
        }.clearAndSetSemantics { },horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(icon,null,Modifier.size(34.dp),tint=color)
            Text(spark.name,fontSize=11.sp,fontWeight=FontWeight.SemiBold,color=Color.White.copy(.85f))
        }
    } }
}
