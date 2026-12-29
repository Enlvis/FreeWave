import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class FilesTest {
    @Test fun playlistPathsStayOnThisComputer()=runBlocking {
        val folder=kotlin.io.path.createTempDirectory("freewave").toFile()
        File(folder,"Muzyka").mkdirs(); val song=File(folder,"Muzyka/a b.mp3").apply { writeText("x") }.canonicalFile
        val files=DesktopFiles { found -> found.map { Track(it.name,it.path) } }
        for(path in listOf("Muzyka/a b.mp3","Muzyka\\a b.mp3",song.path,song.toURI().toString())) assertEquals(song.path,files.find(folder.path,path)?.url,path)
        for(path in listOf("\\\\obcy\\x.mp3","//obcy/x.mp3","/\\obcy/x.mp3","https://obcy/x.mp3","brak.mp3")) assertNull(files.find(folder.path,path),path)
        folder.deleteRecursively(); Unit
    }
}
