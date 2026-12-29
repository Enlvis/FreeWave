import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap

/** To, co widać na ekranie blokady i w powiadomieniu. [output] to nazwa telewizora, gdy gra na nim, a nie na telefonie. */
class Card(val title:String,val artist:String,val album:String,val art:ImageBitmap?,val playing:Boolean,val loading:Boolean,val time:Double,val total:Double,val output:String)

/** Polecenie spoza aplikacji: z ekranu blokady, powiadomienia albo słuchawek. */
sealed interface Press {
    object Play:Press
    object Pause:Press
    object Toggle:Press
    object Next:Press
    object Previous:Press
    class Seek(val seconds:Double):Press
}
interface Remote {
    var press:(Press)->Unit
    /** Wywoływane kilka razy na sekundę, także gdy aplikacja jest w tle. Brak karty znaczy, że nic nie gra. */
    fun show(card:Card?)
}

/** YouTube nie może grać w tle, więc film nie ma karty na ekranie blokady. */
internal fun card(player:Player):Card? {
    val song=player.current?.takeIf { player.active && !player.video && !player.failed } ?: return null
    return Card(song.name,song.artist,song.album,player.covers[song.url],player.playing,player.loading,player.time,player.total,player.output)
}
internal fun obey(player:Player,press:Press) {
    if(player.video && player.audio.away) return
    when(press) {
        Press.Play -> if(!player.playing) player.toggle()
        Press.Pause -> if(player.playing) player.toggle()
        Press.Toggle -> player.toggle()
        Press.Next -> player.next()
        Press.Previous -> player.previous()
        is Press.Seek -> player.seek(press.seconds)
    }
}
