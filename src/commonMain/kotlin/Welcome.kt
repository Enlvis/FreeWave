import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

/** Pierwsze uruchomienie: powitanie, wybór języka i pytanie o gatunki. Do wyboru aplikacja mówi językiem systemu. Z [only] pokazuje samo pytanie o gatunki. */
@Composable
internal fun Welcome(player:Player,first:Int=0,tv:Boolean=false,only:Boolean=false,back:@Composable (Boolean,()->Unit)->Unit={ _,_ -> },done:(String)->Unit) = FreeWaveTheme {
    var step by remember { mutableStateOf(first) }
    var speech by remember { mutableStateOf(player.language.ifEmpty { if(english) "en" else "pl" }) }
    back(only || step>0) { if(only) done(speech) else step-- }
    // Ramka zaznaczenia jest potrzebna tylko temu, kto steruje pilotem albo klawiaturą.
    var keys by remember { mutableStateOf(tv) }
    BoxWithConstraints(Modifier.onPreviewKeyEvent { keys=true; false }.fillMaxSize().background(Tone.base).clipToBounds()) {
        val roomy=maxWidth>=700.dp
        val song=remember { Track("Neon Coast","welcome","Vela","Sól") }
        val glow by animateFloatAsState(if(step==0) 0f else 1f,tween(700))
        val card=if(roomy) minOf(maxHeight*.5f,maxWidth*.27f) else minOf(maxWidth*.58f,maxHeight*.3f)
        val left=if(roomy) maxWidth*.55f else maxWidth*.09f
        val top=if(roomy) maxHeight*.36f else maxHeight*.215f
        Layers(under={
            Mood(player,song,Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(if(roomy) Brush.horizontalGradient(listOf(Tone.base.copy(.9f),Tone.base.copy(.3f)))
                else Brush.verticalGradient(0f to Tone.base.copy(.1f),.42f to Tone.base.copy(.45f),.64f to Tone.base.copy(.92f),1f to Tone.base)))
            // Na dalszych ekranach tło rozjaśnia się od środka, a logo rośnie.
            Canvas(Modifier.fillMaxSize()) { drawRect(Brush.radialGradient(listOf(Tone.accent.copy(.34f*glow),Color.Transparent),Offset(size.width*.5f,size.height*.4f),size.maxDimension*.55f)) }
            Icon(Glyph.logo,null,Modifier.offset(left-card*.7f,top-card*1.15f).requiredSize(card*2.6f).graphicsLayer { alpha=1f-glow },tint=Color.White.copy(.09f))
        }) {
            AnimatedContent(step,transitionSpec={ (fadeIn(tween(420,120))+scaleIn(tween(520),if(targetState>initialState) .92f else 1.06f)) togetherWith (fadeOut(tween(220))+scaleOut(tween(300),if(targetState>initialState) 1.06f else .94f)) }) { shown ->
                val start=remember { FocusRequester() }
                if(tv) LaunchedEffect(Unit) { withFrameNanos { }; runCatching { start.requestFocus() } }
                Box(Modifier.fillMaxSize()) {
                    if(shown==0) Pile(card,left,top)
                    Box(Modifier.fillMaxSize().windowInsetsPadding(safeArea).padding(horizontal=if(roomy) 56.dp else 22.dp,vertical=if(roomy) 36.dp else 22.dp)) {
                        if(shown==0) {
                            Icon(Glyph.logo,"FreeWave",Modifier.offset(x=(-7).dp).size(if(roomy) 64.dp else 52.dp),tint=Tone.accent)
                            Column(Modifier.align(if(roomy) Alignment.CenterStart else Alignment.BottomStart).width(if(roomy) minOf(430.dp,this@BoxWithConstraints.maxWidth*.44f) else 460.dp)) {
                                Text(t("Witaj w FreeWave"),Modifier.semantics { heading() },fontSize=40.sp,lineHeight=45.sp,letterSpacing=(-1.3).sp,fontWeight=FontWeight.Bold,color=Color.White)
                                Text(t("Twoja muzyka i otwarte serwisy w jednym miejscu. Bez reklam."),Modifier.padding(top=10.dp,bottom=26.dp),fontSize=17.sp,lineHeight=24.sp,color=Color.White.copy(.78f))
                                Box((if(roomy) Modifier.widthIn(min=200.dp) else Modifier.fillMaxWidth()).height(54.dp).focusRequester(start).choice(CircleShape,keys) { step=1 }.background(Tone.accent).padding(horizontal=30.dp),contentAlignment=Alignment.Center) {
                                    Text(t("Zaczynamy"),fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                                }
                            }
                        } else if(shown==1) Tongues(roomy,keys,start) { speech=it; english=it=="en"; step=2 }
                        else Liked(player,roomy,keys,start) { done(speech) }
                    }
                }
            }
        }
    }
}

/** Powitanie, które przechodzi z jednego języka w drugi, i dwa szklane przyciski. Dotknięcie od razu wybiera. */
@Composable
private fun Tongues(roomy:Boolean,keys:Boolean,start:FocusRequester,done:(String)->Unit) {
    var chosen by remember { mutableStateOf("") }
    var hello by remember { mutableStateOf(!english) }
    LaunchedEffect(chosen) {
        if(chosen.isNotEmpty()) { hello=chosen=="pl"; delay(650); done(chosen) }
        else while(true) { delay(2600); hello=!hello }
    }
    val gone by animateFloatAsState(if(chosen.isEmpty()) 1f else 0f,tween(260))
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
        AnimatedContent(hello,Modifier.weight(1f).fillMaxWidth(),transitionSpec={
            (fadeIn(tween(600,250))+slideInVertically(tween(850,200)) { it/16 }) togetherWith (fadeOut(tween(260))+slideOutVertically(tween(320)) { -it/16 })
        }) { polish ->
            Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Text(if(polish) "Cześć" else "Hello",fontSize=if(roomy) 132.sp else 92.sp,lineHeight=if(roomy) 140.sp else 100.sp,letterSpacing=if(roomy) (-6).sp else (-4).sp,fontWeight=FontWeight.Bold,
                    style=LocalTextStyle.current.copy(brush=Brush.linearGradient(listOf(Color.White,Color(0xFFFFB3D6),Tone.accent))),maxLines=1)
                Text(if(polish) "Wybierz język" else "Choose your language",Modifier.padding(top=8.dp).semantics { heading() },fontSize=if(roomy) 22.sp else 19.sp,color=Color.White.copy(.75f))
            }
        }
        val buttons:@Composable (Modifier)->Unit={ size ->
            Tongue("Polski",keys,size.focusRequester(start)) { if(chosen.isEmpty()) chosen="pl" }
            Tongue("English",keys,size) { if(chosen.isEmpty()) chosen="en" }
        }
        val fade=Modifier.graphicsLayer { alpha=gone }
        if(roomy) Row(fade.padding(bottom=64.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) { buttons(Modifier.width(230.dp)) }
        else Column(fade.widthIn(max=460.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) { buttons(Modifier.fillMaxWidth()) }
    }
}

/** Gatunki do pytania o gust. Nazwy w drugiej kolumnie to gatunki z Audius. */
internal val moods=listOf(Genre("Pop","Pop"),Genre("Hip-hop","Hip-Hop/Rap"),Genre("Rock","Rock"),Genre("Elektronika","Electronic"),Genre("House","House"),
    Genre("R&B","R&B/Soul"),Genre("Lo-fi","Lo-Fi"),Genre("Techno","Techno"),Genre("Indie","Alternative"),Genre("Jazz","Jazz"),
    Genre("Metal","Metal"),Genre("Ambient","Ambient"),Genre("Klasyka","Classical"))

/** Barwy kul, w kolejności z [moods]: jasna strona i cień. */
private val glows=listOf(0xFFFF7AC0 to 0xFFE0106E,0xFFFFB35C to 0xFFE0521C,0xFFFF7A6B to 0xFFB8142E,0xFF5CE1FF to 0xFF1766E0,0xFFB6F26B to 0xFF1E9A5A,
    0xFFE28CFF to 0xFF7A22D6,0xFFFFD69A to 0xFFB9683A,0xFF8CA0FF to 0xFF3A2BD0,0xFFFFE27A to 0xFFDE8A12,0xFFFFA27A to 0xFF9C2F6B,
    0xFFB9C3D6 to 0xFF4B566E,0xFF8CF5DC to 0xFF127F92,0xFFF4D9FF to 0xFF8F63C9).map { (light,deep) -> Color(light) to Color(deep) }

/** Ikony gatunków w kolejności z [moods]. */
private val marks=listOf(
    Glyph.make("Pop",line="M9.2 10.6L3.4 18.2C3 18.8 3 19.5 3.5 20.1L3.9 20.5C4.5 21 5.2 21 5.8 20.6L13.4 14.8M9.2 10.6L13.4 14.8M9.2 10.6C8.2 8.2 8.7 5.5 10.6 3.9C13 1.9 16.6 2.1 18.8 4.4C21.9 7.4 21.9 11 20.1 13.4C18.5 15.3 15.8 15.8 13.4 14.8",width=1.7f),
    Glyph.make("Hip-hop",line="M5 8.5H19C20.1 8.5 21 9.4 21 10.5V17.5C21 18.6 20.1 19.5 19 19.5H5C3.9 19.5 3 18.6 3 17.5V10.5C3 9.4 3.9 8.5 5 8.5ZM7 8.5V6.5C7 5.4 7.9 4.5 9 4.5H15C16.1 4.5 17 5.4 17 6.5V8.5M10.8 12H13.2M5.3 14.3a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0M14.1 14.3a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0",width=1.7f),
    Glyph.make("Rock",line="M13.8 10.2L20 4M18.2 2.6L21.4 5.8M13.6 9.6C12 8 9.6 8.2 8.8 10C8.3 11.1 7.3 11.2 6.2 11.4C3.4 11.9 2.2 14.8 3.6 17.4C4.2 18.5 5.5 19.8 6.6 20.4C9.2 21.8 12.1 20.6 12.6 17.8C12.8 16.7 12.9 15.7 14 15.2C15.8 14.4 16 12 14.4 10.4ZM7.5 14.8a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0",width=1.7f),
    Glyph.make("Elektronika",line="M6 4V8M6 13V20M12 4V13M12 18V20M18 4V6M18 11V20M3.7 10.5a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0M9.7 15.5a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0M15.7 8.5a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0",width=1.7f),
    Glyph.make("House",line="M12 2V5M4 13a8 8 0 1 0 16 0a8 8 0 1 0 -16 0M4 13H20M5.2 9H18.8M5.2 17H18.8M12 5C9.6 7 8.6 10 8.6 13C8.6 16 9.6 19 12 21M12 5C14.4 7 15.4 10 15.4 13C15.4 16 14.4 19 12 21",width=1.7f),
    Glyph.make("R&B",line="M12 20C7 16.4 3.5 13.2 3.5 9.2C3.5 6.4 5.6 4.5 8 4.5C9.7 4.5 11.2 5.4 12 6.9C12.8 5.4 14.3 4.5 16 4.5C18.4 4.5 20.5 6.4 20.5 9.2C20.5 13.2 17 16.4 12 20Z",width=1.7f),
    Glyph.make("Lo-fi",line="M5 5H19C20.1 5 21 5.9 21 7V17C21 18.1 20.1 19 19 19H5C3.9 19 3 18.1 3 17V7C3 5.9 3.9 5 5 5ZM7 19L8.4 15.5H15.6L17 19M8 8.2M6.3 10.6a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0M13.9 10.6a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0M10.1 10.6H13.9",width=1.7f),
    Glyph.make("Techno",line="M3 10.5V13.5M6.6 7.5V16.5M10.2 3.5V20.5M13.8 8.5V15.5M17.4 5.5V18.5M21 10.5V13.5",width=1.7f),
    Glyph.make("Indie",line="M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M12 12H12.01M6.5 12C6.5 9 9 6.5 12 6.5M17.5 12C17.5 15 15 17.5 12 17.5",width=1.7f),
    Glyph.make("Jazz",line="M4 4.5H6.4C7.6 4.5 8.4 5.2 8.6 6.4L10.4 16.2C10.7 17.8 11.9 18.8 13.3 18.6C14.8 18.4 15.6 17.2 15.5 15.7L15.3 11.5M12.8 11.8L20.8 10.6M20.2 10.7L20 15.6C19.7 19 17.2 21.4 13.8 21.4C10.4 21.4 8 19.4 7.4 16.2L5.8 7.6M11.6 9.2H11.61M12.2 6.4H12.21",width=1.7f),
    Glyph.make("Metal",line="M13.5 2.5L4.5 13.5H11L10 21.5L19.5 10H13Z",width=1.7f),
    Glyph.make("Ambient",line="M20 14.2C18.9 14.8 17.7 15 16.4 15C12.4 15 9.2 11.8 9.2 7.8C9.2 6.2 9.7 4.7 10.5 3.5C6.4 4.2 3.5 7.6 3.5 11.8C3.5 16.6 7.4 20.5 12.2 20.5C15.8 20.5 18.9 18 20 14.2ZM16.5 4V8M14.5 6H18.5",width=1.7f),
    Glyph.make("Klasyka",line="M5 4.5H19C20.1 4.5 21 5.4 21 6.5V17.5C21 18.6 20.1 19.5 19 19.5H5C3.9 19.5 3 18.6 3 17.5V6.5C3 5.4 3.9 4.5 5 4.5ZM9 13V19.5M15 13V19.5M7.6 4.5V13H10.4V4.5M13.6 4.5V13H16.4V4.5",width=1.7f))

/** Pytanie o gust: kolorowe kule ułożone jak plaster miodu. Wybrane rosną i się zapalają. */
@Composable
private fun Liked(player:Player,roomy:Boolean,keys:Boolean,start:FocusRequester,done:()->Unit) {
    val asked=remember { moods.map { it.audius } }
    var liked by remember { mutableStateOf(asked.filter { player.taste.likes(it,player.now()) }.toSet()) }
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(t("Czego lubisz słuchać?"),Modifier.padding(top=if(roomy) 0.dp else 18.dp).semantics { heading() },fontSize=if(roomy) 38.sp else 29.sp,lineHeight=if(roomy) 44.sp else 35.sp,letterSpacing=(-1).sp,fontWeight=FontWeight.Bold,color=Color.White,textAlign=TextAlign.Center)
        Text(t("Wybierz gatunki, a my zaczniemy od nich."),Modifier.padding(top=6.dp),fontSize=16.sp,lineHeight=22.sp,color=Color.White.copy(.75f),textAlign=TextAlign.Center)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical=14.dp),contentAlignment=Alignment.Center) {
            // Rzędy na przemian dłuższe i krótsze, żeby kółka wchodziły między siebie.
            val rows=if(maxWidth>maxHeight) listOf(4,5,4) else listOf(3,2,3,2,3)
            val step=minOf(maxWidth/rows.max(),maxHeight/(rows.size*.88f+.12f),190.dp)
            var next=0
            Column(verticalArrangement=Arrangement.spacedBy(step*-.12f),horizontalAlignment=Alignment.CenterHorizontally) {
                rows.forEach { count ->
                    Row { repeat(count) {
                        val i=next++
                        val genre=moods[i]
                        Bubble(t(genre.label),i,step,genre.audius in liked,keys,if(i==0) Modifier.focusRequester(start) else Modifier) { liked=if(genre.audius in liked) liked-genre.audius else liked+genre.audius }
                    } }
                }
            }
        }
        val fill by animateColorAsState(if(liked.isEmpty()) Color.White.copy(.14f) else Tone.accent,tween(250))
        Box((if(roomy) Modifier.width(260.dp) else Modifier.widthIn(max=460.dp).fillMaxWidth()).height(54.dp).choice(CircleShape,keys) { player.prefer(liked,asked); done() }.background(fill),contentAlignment=Alignment.Center) {
            Text(if(liked.isEmpty()) t("Pomiń") else t("Gotowe"),fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
        }
    }
}

@Composable
private fun Bubble(name:String,index:Int,step:Dp,on:Boolean,keys:Boolean,modifier:Modifier,action:()->Unit) {
    val touch=remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    val over by touch.collectIsHoveredAsState()
    val grow by animateFloatAsState((if(on) .96f else .84f)*(if(held) .95f else if(over) 1.04f else 1f),spring(.5f,380f))
    val lit by animateFloatAsState(if(on) 1f else 0f,tween(260))
    Box(Modifier.size(step).graphicsLayer { scaleX=grow; scaleY=grow },contentAlignment=Alignment.Center) {
        Box(modifier.fillMaxSize().choice(CircleShape,keys,touch,action).semantics { selected=on },contentAlignment=Alignment.Center) {
            // Zgaszona kula jest ciemna i tylko lekko podbarwiona.
            Canvas(Modifier.fillMaxSize()) {
                val (light,deep)=glows[index%glows.size]
                val night=Color(0xFF17131F)
                drawRect(Brush.radialGradient(listOf(lerp(lerp(night,light,.42f),light,lit),lerp(lerp(night,deep,.38f),deep,lit)),Offset(size.width*.3f,size.height*.2f),size.width*.95f))
                drawRect(Brush.radialGradient(listOf(Color.White.copy(.10f+.22f*lit),Color.Transparent),Offset(size.width*.32f,size.height*.12f),size.width*.5f))
                drawCircle(Color.White.copy(.14f+.2f*lit),size.width/2-.5.dp.toPx(),style=Stroke(1.dp.toPx()))
            }
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Icon(marks[index],null,Modifier.size(step*.33f),tint=Color.White.copy(.8f+.2f*lit))
                Text(name,Modifier.padding(top=step*.03f),fontSize=(step.value*.12f).sp,lineHeight=(step.value*.15f).sp,fontWeight=FontWeight.Bold,color=Color.White.copy(.86f+.14f*lit),maxLines=1)
            }
        }
        if(lit>0f) Box(Modifier.align(Alignment.TopEnd).padding(step*.06f).size(step*.24f).graphicsLayer { scaleX=lit; scaleY=lit }.clip(CircleShape).background(Color.White),contentAlignment=Alignment.Center) {
            Icon(Glyph.check,null,Modifier.size(step*.15f),tint=Color(0xFF17131F))
        }
    }
}

/** Kafelek gatunku w Przeglądaj: jego kolor i duża ikona wychodząca za róg. */
@Composable
internal fun GenreArt(genre:Genre,modifier:Modifier) {
    val index=moods.indexOfFirst { it.audius==genre.audius }.coerceAtLeast(0)
    val (light,deep)=glows[index]
    BoxWithConstraints(modifier.clipToBounds().background(Brush.linearGradient(listOf(light,deep)))) {
        val side=minOf(maxWidth,maxHeight)
        Icon(marks[index],null,Modifier.align(Alignment.TopEnd).offset(side*.10f,side*-.06f).size(side*.78f).graphicsLayer { rotationZ=12f },tint=Color.White.copy(.5f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent,1f to Color.Black.copy(.45f))))
    }
}

@Composable
private fun Tongue(name:String,keys:Boolean,modifier:Modifier,action:()->Unit) {
    val touch=remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    val over by touch.collectIsHoveredAsState()
    val size by animateFloatAsState(if(held) .96f else if(over) 1.03f else 1f,spring(.6f,420f))
    val fill by animateColorAsState(if(held) Tone.accent else Color.Transparent)
    Box(modifier.height(60.dp).graphicsLayer { scaleX=size; scaleY=size }.choice(CircleShape,keys,touch,action).glass(CircleShape,8.dp,Color.White.copy(.10f)).background(fill),contentAlignment=Alignment.Center) {
        Text(name,fontSize=19.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
    }
}

/** Stos okładek, który powoli się unosi. */
@Composable
private fun Pile(card:Dp,left:Dp,top:Dp) {
    val calm=rememberInfiniteTransition()
    val drift by calm.animateFloat(-1f,1f,infiniteRepeatable(tween(4200,easing=FastOutSlowInEasing),RepeatMode.Reverse))
    listOf("Peron 4","Kwiaty","Zorza","Sól").forEachIndexed { i,album ->
        val deep=3-i
        Artwork(seed(album),Modifier.offset(left+card*.2f*deep,top-card*.15f*deep).size(card).graphicsLayer {
            rotationZ=1.8f*deep
            translationY=drift*(3f+2f*deep)*density
            shadowElevation=24.dp.toPx(); shape=RoundedCornerShape(26.dp); clip=true
        })
    }
}

/** Biała ramka pokazuje, co zaznacza pilot albo klawiatura. */
@Composable
private fun Modifier.choice(shape:Shape,keys:Boolean,touch:MutableInteractionSource?=null,action:()->Unit):Modifier {
    var on by remember { mutableStateOf(false) }
    return onFocusChanged { on=it.isFocused && keys }.border(if(on) 3.dp else 0.dp,if(on) Color.White else Color.Transparent,shape).clip(shape)
        .pointerHoverIcon(PointerIcon.Hand).clickable(touch ?: remember { MutableInteractionSource() },null,role=Role.Button,onClick=action)
}
