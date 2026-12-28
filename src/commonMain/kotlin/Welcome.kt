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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

/** Pierwsze uruchomienie: powitanie, a potem wybór języka jednym dotknięciem. Do tego czasu aplikacja mówi językiem systemu. */
@Composable
internal fun Welcome(player:Player,first:Int=0,tv:Boolean=false,back:@Composable (Boolean,()->Unit)->Unit={ _,_ -> },done:(String)->Unit) = FreeWaveTheme {
    var step by remember { mutableStateOf(first) }
    back(step>0) { step=0 }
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
            // Na ekranie języka tło rozjaśnia się od środka, a logo rośnie.
            Canvas(Modifier.fillMaxSize()) { drawRect(Brush.radialGradient(listOf(Tone.accent.copy(.34f*glow),Color.Transparent),Offset(size.width*.5f,size.height*.4f),size.maxDimension*.55f)) }
            Icon(Glyph.logo,null,Modifier.offset(left-card*.7f,top-card*1.15f).requiredSize(card*2.6f).graphicsLayer { alpha=1f-glow },tint=Color.White.copy(.09f))
        }) {
            AnimatedContent(step,transitionSpec={ (fadeIn(tween(420,120))+scaleIn(tween(520),if(targetState==1) .92f else 1.06f)) togetherWith (fadeOut(tween(220))+scaleOut(tween(300),if(targetState==1) 1.06f else .94f)) }) { shown ->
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
                        } else Tongues(roomy,keys,start,done)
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
