import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

/** Elementy strony wjeżdżają po kolei, jeden po drugim. Działa raz, przy pierwszym pokazaniu. */
@Composable
internal fun Modifier.arrive(turn:Int,from:Dp=26.dp):Modifier {
    val at=remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(45L*turn.coerceAtMost(9)); at.animateTo(1f,spring(.78f,260f)) }
    return graphicsLayer { val v=at.value; alpha=v.coerceIn(0f,1f); translationY=(1f-v)*from.toPx(); val s=.94f+.06f*v; scaleX=s; scaleY=s }
}

/** Ikona, która przy zmianie obraca się i przeskakuje sprężyście, zamiast podmienić się w miejscu. */
@Composable
internal fun Morph(icon:ImageVector,label:String?,size:Dp,tint:Color,modifier:Modifier=Modifier) {
    AnimatedContent(icon,modifier,transitionSpec={ (scaleIn(spring(.5f,520f),.35f)+fadeIn(tween(110))) togetherWith (scaleOut(tween(120),.35f)+fadeOut(tween(90))) using SizeTransform(false) },contentAlignment=Alignment.Center) {
        Icon(it,label,Modifier.size(size),tint=tint)
    }
}

/** Kod odkrywa się litera po literze. */
@Composable
internal fun RevealCode(code:String,size:TextUnit) = Row(Modifier.clearAndSetSemantics { contentDescription=code }) {
    code.forEachIndexed { i,letter ->
        val at=remember(code) { Animatable(0f) }
        LaunchedEffect(code) { delay(160L+60L*i); at.animateTo(1f,spring(.55f,420f)) }
        Text("$letter",Modifier.graphicsLayer { val v=at.value; alpha=v.coerceIn(0f,1f); rotationX=(1f-v)*90f; translationY=(1f-v)*14.dp.toPx() },fontSize=size,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)
    }
}

/** Fale rozchodzące się od wspólnego punktu. */
@Composable
internal fun Waves(icon:ImageVector,modifier:Modifier=Modifier) {
    val beat=rememberInfiniteTransition()
    val at by beat.animateFloat(0f,1f,infiniteRepeatable(tween(3600,easing=LinearEasing)))
    Box(modifier.size(190.dp).drawBehind {
        for(i in 0..2) { val p=(at+i/3f)%1f; drawCircle(Color.White.copy(.30f*(1f-p)),46.dp.toPx()+p*48.dp.toPx(),style=Stroke(1.4.dp.toPx())) }
    },contentAlignment=Alignment.Center) {
        Box(Modifier.size(92.dp).glass(CircleShape,16.dp,Tone.clear),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(42.dp),tint=Color.White) }
    }
}
