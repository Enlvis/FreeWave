import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import androidx.compose.ui.unit.dp

internal val accents=listOf(Color(0xFFFF594B),Color(0xFF6689FF),Color(0xFFEC4D91),Color(0xFF47CDC4),Color(0xFFFFA74F),Color(0xFFA988FF))
internal fun seed(song:Track?)=(song?.name?.hashCode() ?: 0).mod(60)
@Composable
internal fun Artwork(index:Int,modifier:Modifier) {
    Canvas(modifier) {
        val w=size.width
        val h=size.height
        val c=accents[index%6]
        val night=Color(0xFF100D24)
        drawRect(Brush.linearGradient(listOf(c,lerp(c,night,.76f))))
        if(index>=60) {
            when(index) {
                60,61,62 -> Unit
                63 -> {
                    drawRect(Color(0xFFCA583D))
                    repeat(9) { i ->
                        drawCircle(if(i%2==0) night else Color(0xFFFFBD59),w*(.59f-.064f*i),Offset(.8f*w,.2f*h))
                    }
                }
                64 -> {
                    drawRect(Color(0xFFB2D054))
                    repeat(16) { i ->
                        val height=h*(.12f+.65f*abs(sin(i*3.47f)))
                        drawRect(night,Offset(w*i/16,h-height),Size(w*.049f,height))
                    }
                }
                65 -> {
                    drawRect(Color(0xFF920922))
                    rotate(-32f) {
                        repeat(12) { i ->
                            drawRect(if(i%3==0) night else Color(0xFFFF5252),Offset((i*.13f-.2f)*w,-h),Size(w*.07f,3*h))
                        }
                    }
                }
                66 -> {
                    drawRect(Color(0xFF205545))
                    repeat(13) { i ->
                        rotate(i*360f/13,Offset(w*.68f,h*.48f)) {
                            drawOval(Color(0xFFFFD988),Offset(.62f*w,-.05f*h),Size(.12f*w,.54f*h))
                        }
                    }
                    drawCircle(Color(0xFFCE5122),.12f*w,Offset(.68f*w,.48f*h))
                }
                else -> {
                    drawRect(Brush.radialGradient(listOf(Color(0xFFFFD1F6),Color(0xFFB393FF),Color(0xFF394693)),Offset(.69f*w,.26f*h),w*.78f))
                    repeat(30) { i ->
                        drawCircle(Color.White.copy(.4f),w*(.14f+i*.014f),Offset(w*.8f,h*.83f),style=Stroke(.8f))
                    }
                }
            }
            if(index>=63) return@Canvas
        }
        when(index%6) {
            0,3 -> {
                drawRect(Brush.verticalGradient(listOf(lerp(night,c,.54f),c,Color(0xFFFFDB93),night)))
                drawCircle(Color(0xFFFFF1C0),w*.22f,Offset(w*.61f,h*.43f))
                repeat(7) { i ->
                    val p=Path()
                    p.moveTo(0f,h)
                    for(j in 0..160) {
                        val x=j/160f
                        val y=.49f+.078f*i+.065f*sin(6*x+i+index)+.03f*cos(17*x+i)+.009f*sin(73*x+i)+.004f*cos(177*x)
                        p.lineTo(x*w,y*h)
                    }
                    p.lineTo(w,h); p.close()
                    drawPath(p,lerp(c,night,.28f+i*.12f))
                }
            }
            1,4 -> {
                drawRect(Brush.radialGradient(listOf(c,night),Offset(.3f*w,.2f*h),w))
                repeat(62) { i ->
                    rotate(i*2.7f+index*11f) {
                        drawOval(lerp(Color.White,c,i/62f).copy(alpha=.78f),Offset(.08f*w,.18f*h),Size(.84f*w,.36f*h),style=Stroke(w*.003f))
                    }
                }
            }
            else -> {
                drawRect(Brush.linearGradient(listOf(night,c,Color(0xFFFFB64A))))
                repeat(9) { i ->
                    val x=(.25f+.065f*i)*w
                    drawCircle(Brush.radialGradient(listOf(Color.White,c,night),Offset(x,.36f*h),w*.45f),w*.29f,Offset(x,(.42f+.18f*sin(i*.6f+index))*h))
                }
            }
        }
    }
}

@Composable
internal fun TransportIcon(mode:Int,modifier:Modifier) {
    Canvas(modifier) {
        val w=size.width
        val h=size.height
        val foreground=if(w < 32.dp.toPx()) Color.Black else Color.White
        if(mode==0) {
            for(x in listOf(.21f,.55f)) drawRoundRect(foreground,Offset(w*x,.15f*h),Size(.24f*w,.7f*h),CornerRadius(w*.055f))
        } else {
            scale(if(mode<0) -1f else 1f,1f) {
                val count=abs(mode)
                repeat(count) { i ->
                    val x=if(count==1) .24f else .08f+i*.42f
                    val path=Path()
                    path.moveTo(x*w,.15f*h)
                    path.lineTo((x+if(count==1) .62f else .43f)*w,.5f*h)
                    path.lineTo(x*w,.85f*h)
                    path.close()
                    drawPath(path,foreground)
                }
            }
        }
    }
}

