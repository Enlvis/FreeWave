import java.io.File

/**
 * Pilnuje, żeby aplikacja zawsze dała się otworzyć. Zostawia znak przy starcie i zdejmuje go, gdy okno już rysuje.
 * Znak z poprzedniego razu oznacza, że okno się nie pokazało, więc od teraz do następnej wersji działa prostszy tryb.
 */
internal class Start(private val folder:File,private val build:String) {
    private val sign=File(folder,"start")
    private val simple=File(folder,"prosty-tryb")
    fun begin():Boolean {
        folder.mkdirs()
        if(sign.exists()) runCatching { simple.writeText(build) }
        runCatching { sign.writeText(build) }
        return runCatching { simple.readText()==build }.getOrDefault(false)
    }
    fun done() { sign.delete() }
    /** Ostatni błąd zostaje w pliku, żeby było z czego szukać przyczyny. */
    fun note(error:Throwable) { runCatching { File(folder,"blad.txt").writeText(error.stackTraceToString()) } }
}
