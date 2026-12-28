import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

@Composable
internal fun Settings(player:Player,session:SoundCloudSession,genres:()->Unit,open:(Kind)->Unit) {
    var shown by remember { mutableStateOf("") }
    fun flip(name:String) { shown=if(shown==name) "" else name }
    val links=LocalUriHandler.current
    Column(Modifier.widthIn(max=720.dp).fillMaxWidth().padding(horizontal=20.dp)) {
        Group(null) {
            Line(Glyph.globe,Color(0xFF7C4DFF),t("Język"),false) {
                Row(Modifier.clip(CircleShape).background(Color.White.copy(.09f)).padding(3.dp)) {
                    for((code,name) in listOf("pl" to "Polski","en" to "English")) {
                        val on=(code=="en")==english
                        Box(Modifier.height(34.dp).semantics { selected=on }.press { player.speak(code) }.clip(CircleShape).background(if(on) Tone.accent else Color.Transparent).padding(horizontal=15.dp),contentAlignment=Alignment.Center) {
                            Text(name,fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                        }
                    }
                }
            }
        }
        Group(t("Źródła muzyki")) {
            Fold(Glyph.note,Color(0xFFFF5A3C),"Jamendo",if(validKey(player.jamendo)) t("Podłączone") else t("Wyłączone"),shown=="jamendo",{ flip("jamendo") }) {
                Note(t("Muzyka na wolnych licencjach. Załóż darmową aplikację na devportal.jamendo.com i wklej jej Client ID."))
                Entry(player.jamendo,player::key,"Client ID")
                if(player.jamendo.isNotEmpty()) Note(if(validKey(player.jamendo)) t("Zapisany. Wyniki pojawią się w wyszukiwarce.") else t("Client ID to same litery i cyfry."),!validKey(player.jamendo))
            }
            Split()
            Fold(Brand.youtube.icon,Brand.youtube.color,"YouTube",if(validHost(player.host)) t("Wyszukiwanie włączone") else t("Tylko linki"),shown=="youtube",{ flip("youtube") }) {
                Note(t("Adres serwera Invidious włącza wyniki w zakładce Przeglądaj. Linki z YouTube działają bez niego."))
                Entry(player.host,player::server,t("https://adres-serwera"))
                if(player.host.isNotBlank() && !validHost(player.host)) Note(t("Adres musi zaczynać się od https:// i nie może mieć ścieżki."),true)
            }
            Split()
            Fold(Brand.soundCloud.icon,Brand.soundCloud.color,"SoundCloud",session.name ?: t("Tylko linki"),shown=="soundcloud",{ flip("soundcloud") }) { SoundCloudLogin(session) }
        }
        Text(t("Audius i Internet Archive grają od razu, bez konta i klucza."),Modifier.padding(start=16.dp,top=9.dp,end=16.dp),color=Tone.muted,fontSize=13.sp,lineHeight=18.sp)
        Group(t("Polecane")) {
            Line(Glyph.playNext,Tone.accent,t("Graj dalej podobne"),false,action={ player.flow(!player.flowing) }) { Toggle(player.flowing) }
            Split()
            var sure by remember { mutableStateOf(false) }
            Line(Glyph.note,Color(0xFF7B4DFF),t("Ulubione gatunki"),true,action=genres)
            Split()
            Line(Glyph.trash,Color(0xFF5B6B8C),t("Zacznij od nowa"),false,when { sure -> t("Na pewno?"); player.taste.events==0 -> t("Jeszcze się uczę"); else -> "" },{ if(sure) player.forget(); sure=!sure && player.taste.events>0 })
        }
        Text(t("FreeWave uczy się z tego, co kończysz, pomijasz i lubisz. Wszystko zostaje na tym urządzeniu."),Modifier.padding(start=16.dp,top=9.dp,end=16.dp),color=Tone.muted,fontSize=13.sp,lineHeight=18.sp)
        Group(t("Aplikacja")) {
            if(LocalPresence.current!=null) {
                Line(Brand.discord.icon,Brand.discord.color,"Discord",false,action={ player.share(!player.sharing) }) { Toggle(player.sharing) }
                Split()
            }
            LocalUpdates.current?.let { updates ->
                val scope=rememberCoroutineScope()
                var asked by remember { mutableStateOf(false) }
                val part=updates.progress
                Line(Glyph.refresh,Color(0xFF1FA971),t("Aktualizacje"),true,when {
                    part!=null -> t("Pobieram")+" ${(part*100).toInt()}%"
                    updates.release!=null -> t("Zaktualizuj")
                    updates.busy -> t("Sprawdzam…")
                    asked && !updates.reached -> t("Brak połączenia")
                    asked -> t("Masz najnowszą")
                    else -> t("Sprawdź")
                },{ scope.launch { if(updates.release!=null) updates.go() else { updates.check(); asked=true } } })
                Split()
            }
            Line(Glyph.document,Color(0xFF5B6B8C),t("Polityka prywatności"),true,"",{ open(Kind.Privacy) })
            Split()
            Line(Glyph.document,Color(0xFF5B6B8C),t("Regulamin"),true,"",{ open(Kind.Terms) })
            Split()
            Line(Brand.gitHub.icon,Color(0xFF3A3F4B),t("Kod na GitHubie"),true,"",{ runCatching { links.openUri("https://github.com/Enlvis/FreeWave") } })
        }
        Column(Modifier.fillMaxWidth().padding(top=28.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(Glyph.logo,null,Modifier.size(54.dp),tint=Tone.accent)
            Text("FreeWave ${AppVersion.replace("-"," ")}",color=Tone.muted,fontSize=14.sp)
        }
    }
}

@Composable
private fun Group(title:String?,content:@Composable ColumnScope.()->Unit) {
    if(title!=null) Text(title,Modifier.padding(start=16.dp,top=24.dp,bottom=9.dp).semantics { heading() },color=Tone.muted,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Tone.raised),content=content)
}
@Composable
private fun Split()=HorizontalDivider(Modifier.padding(start=62.dp),thickness=.7.dp,color=Tone.line)
@Composable
private fun Note(text:String,wrong:Boolean=false)=Text(text,color=if(wrong) Tone.accentSoft else Tone.muted,fontSize=14.sp,lineHeight=20.sp)

/** Wiersz z kolorową ikoną. [value] stoi po prawej, a [arrow] mówi, że wiersz coś otwiera. */
@Composable
private fun Line(icon:ImageVector,color:Color,title:String,arrow:Boolean,value:String="",action:(()->Unit)?=null,turn:Float=0f,end:@Composable ()->Unit={}) {
    Row(Modifier.fillMaxWidth().then(if(action!=null) Modifier.clickable(role=Role.Button,onClick=action) else Modifier).heightIn(min=58.dp).padding(start=14.dp,end=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(color),contentAlignment=Alignment.Center) { Icon(icon,null,Modifier.size(20.dp),tint=Color.White) }
        Text(title,Modifier.weight(1f).padding(horizontal=14.dp),fontSize=17.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        if(value.isNotEmpty()) Text(value,color=Tone.muted,fontSize=15.sp,maxLines=1)
        end()
        if(arrow) Icon(Glyph.next,null,Modifier.padding(start=4.dp).size(20.dp).rotate(turn),tint=Tone.muted)
    }
}

@Composable
private fun Toggle(on:Boolean) {
    val at by animateDpAsState(if(on) 22.dp else 2.dp)
    val fill by animateColorAsState(if(on) Tone.accent else Color.White.copy(.18f))
    Box(Modifier.size(50.dp,30.dp).semantics { toggleableState=if(on) ToggleableState.On else ToggleableState.Off }.clip(CircleShape).background(fill),contentAlignment=Alignment.CenterStart) {
        Box(Modifier.offset(x=at).size(26.dp).shadow(3.dp,CircleShape).background(Color.White,CircleShape))
    }
}

/** Wiersz, który po dotknięciu rozwija swoje ustawienia. */
@Composable
private fun Fold(icon:ImageVector,color:Color,title:String,value:String,open:Boolean,flip:()->Unit,content:@Composable ColumnScope.()->Unit) {
    val turn by animateFloatAsState(if(open) 90f else 0f)
    Line(icon,color,title,true,value,flip,turn)
    AnimatedVisibility(open) { Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,bottom=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content) }
}
