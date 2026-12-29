import androidx.compose.animation.*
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

/** Okno pokoju: zakładanie, dołączanie, a w środku kod, ludzie i reakcje. */
@Composable
internal fun BoxScope.RoomPopup(player:Player,nav:Nav,rail:Dp) {
    val close={ nav.rooming=false }
    GlassPopup(nav.rooming,close,rail,460.dp) {
        val room=nav.room
        PopupTitle(null,Tone.accent,if(room==null) t("Słuchaj razem") else t("Pokój"),close)
        if(room==null) Door(player,nav) else Inside(player,room,nav)
    }
}

@Composable
private fun Door(player:Player,nav:Nav) {
    var code by remember { mutableStateOf(TextFieldValue()) }
    val ready=validCode(code.text)
    val wrong=code.text.length==9 && !ready
    Text(t("Załóż pokój i podaj kod znajomym. Wszyscy usłyszą to samo w tej samej chwili."),color=Color.White.copy(.76f),fontSize=15.sp,lineHeight=21.sp)
    Text(t("Twoje imię w pokoju"),Modifier.padding(top=18.dp,bottom=7.dp),color=Color.White.copy(.7f),fontSize=13.sp,fontWeight=FontWeight.SemiBold)
    Entry(player.nick,player::rename,t("Słuchacz"))
    Spacer(Modifier.height(16.dp))
    PopupButton(t("Załóż pokój"),true,Modifier.fillMaxWidth()) { enter(player,nav,newCode(),true) }
    Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f),color=Color.White.copy(.16f)); Text(t("albo dołącz"),Modifier.padding(horizontal=12.dp),color=Color.White.copy(.6f),fontSize=13.sp); HorizontalDivider(Modifier.weight(1f),color=Color.White.copy(.16f))
    }
    fun join() { if(ready) enter(player,nav,code.text,false) }
    BasicTextField(code,{ value -> val clean=tidyCode(value.text); code=TextFieldValue(clean,TextRange(clean.length)) },Modifier.writing().fillMaxWidth().semantics { contentDescription=t("Kod pokoju") },singleLine=true,
        textStyle=LocalTextStyle.current.copy(color=Color.White,fontSize=30.sp,fontWeight=FontWeight.Bold,letterSpacing=4.sp,textAlign=TextAlign.Center),cursorBrush=SolidColor(Tone.accent),
        keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Characters,autoCorrectEnabled=false,keyboardType=KeyboardType.Ascii,imeAction=ImeAction.Go),keyboardActions=KeyboardActions(onGo={ join() }),
        decorationBox={ field ->
            Box(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(.26f)).border(1.4.dp,if(ready) Tone.accent else Color.White.copy(.14f),RoundedCornerShape(18.dp)).padding(vertical=15.dp),contentAlignment=Alignment.Center) {
                if(code.text.isEmpty()) Text("4N3E-E5D9",fontSize=30.sp,fontWeight=FontWeight.Bold,letterSpacing=4.sp,color=Color.White.copy(.22f))
                field()
            }
        })
    if(wrong) Text(t("Kod nie ma liter I i O ani cyfr 0 i 1."),Modifier.fillMaxWidth().padding(top=8.dp),color=Tone.accentSoft,fontSize=13.sp,textAlign=TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    PopupButton(t("Dołącz"),ready,Modifier.fillMaxWidth(),ready,::join)
    Text(t("Kod i to, czego słuchacie, są zaszyfrowane. Publiczne przekaźniki Nostr widzą tylko adresy IP."),Modifier.fillMaxWidth().padding(top=14.dp),color=Color.White.copy(.55f),fontSize=12.5.sp,lineHeight=17.sp,textAlign=TextAlign.Center)
}

@Suppress("DEPRECATION")
@Composable
private fun Inside(player:Player,room:Room,nav:Nav) {
    val clip=LocalClipboardManager.current
    val scope=rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if(copied) { delay(1800); copied=false } }
    Column(Modifier.fillMaxWidth().press(label=t("Skopiuj kod")) { clip.setText(AnnotatedString(room.code)); copied=true }.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Tone.accent.copy(.75f),Color(0xFF6B2BE0).copy(.65f)))).padding(vertical=18.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(room.code,fontSize=38.sp,lineHeight=44.sp,fontWeight=FontWeight.Bold,letterSpacing=3.sp,color=Color.White)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Icon(if(copied) Glyph.check else Glyph.copy,null,Modifier.size(15.dp),tint=Color.White.copy(.85f))
            Text(if(copied) t("Skopiowano") else t("Dotknij, aby skopiować"),Modifier.padding(start=6.dp),fontSize=13.sp,color=Color.White.copy(.85f))
        }
    }
    val born=remember(room) { player.now() }
    var late by remember(room) { mutableStateOf(false) }
    LaunchedEffect(room) { delay(12000-(player.now()-born)); late=true }
    val state=when {
        room.links==0 -> if(late) t("Brak połączenia. Sprawdź internet.") else t("Łączę…")
        !room.found -> if(late) t("Nikogo tu nie ma. Sprawdź kod.") else t("Szukam pokoju…")
        room.foreign.isNotEmpty() -> t("Leci plik z urządzenia prowadzącego. Słyszy go tylko on.")
        else -> ""
    }
    if(state.isNotEmpty()) Text(state,Modifier.fillMaxWidth().padding(top=12.dp),color=Color.White.copy(.8f),fontSize=14.sp,lineHeight=19.sp,textAlign=TextAlign.Center)
    Text(personCount(room.people.size),Modifier.padding(top=16.dp,bottom=4.dp,start=4.dp).semantics { heading() },fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Color.White.copy(.7f))
    Column(Modifier.heightIn(max=186.dp).verticalScroll(rememberScrollState())) {
        room.people.forEachIndexed { i,who ->
            Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Brush.linearGradient(accents[(who.id.hashCode() and 0xffff)%accents.size].let { listOf(it,lerp(it,Color.Black,.35f)) })),contentAlignment=Alignment.Center) { Text(who.name.take(1).uppercase(),fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color.White) }
                Text(who.name,Modifier.weight(1f).padding(horizontal=12.dp),fontSize=16.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(who.leads) Text(t("prowadzi"),Modifier.clip(CircleShape).background(Color.White.copy(.16f)).padding(horizontal=11.dp,vertical=4.dp),fontSize=12.sp,fontWeight=FontWeight.SemiBold)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.SpaceBetween) {
        feelings.forEachIndexed { i,(icon,color) -> Box(Modifier.size(52.dp).press(label=t("Reakcja")) { room.react(i) }.clip(CircleShape).background(Color.White.copy(.12f)),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(24.dp),tint=color) } }
    }
    if(room.leading) Row(Modifier.fillMaxWidth().padding(top=10.dp).heightIn(min=48.dp).press { room.share(!room.shared) },verticalAlignment=Alignment.CenterVertically) {
        Text(t("Wszyscy mogą sterować"),Modifier.weight(1f).padding(start=4.dp),fontSize=15.sp)
        Toggle(room.shared)
    }
    Spacer(Modifier.height(12.dp))
    PopupButton(t("Wyjdź z pokoju"),false,Modifier.fillMaxWidth()) { val going=room; nav.leaving=true; nav.rooming=false; scope.launch { going.leave() }.invokeOnCompletion { nav.room=null; nav.leaving=false } }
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
