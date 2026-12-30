import java.io.File

/**
 * Pilnuje, żeby aplikacja zawsze dała się otworzyć. Zostawia znak przy starcie i zdejmuje go, gdy okno już rysuje.
 * Dwa znaki pod rząd oznaczają, że okno się nie pokazuje, więc od teraz do następnej wersji działa prostszy tryb.
 * Jeden to za mało: zostaje też po wyłączeniu komputera albo zamknięciu aplikacji tuż po starcie.
 */
internal class Start(private val folder:File,private val build:String,private val mine:Long=ProcessHandle.current().pid(),
    private val alive:(Long)->Boolean={ ProcessHandle.of(it).map(ProcessHandle::isAlive).orElse(false) },private val now:()->Long=System::currentTimeMillis) {
    private val sign=File(folder,"start")
    private val simple=File(folder,"prosty-tryb")
    fun begin():Boolean {
        folder.mkdirs()
        // W znaku są: wersja, liczba nieudanych startów, czas ostatniego i numer jego procesu.
        val old=runCatching { sign.readText().split(' ') }.getOrNull()?.takeIf { it.size==4 && it[0]==build }
        val before=old?.get(1)?.toIntOrNull() ?: 0
        // Drugie kliknięcie, zanim pierwsze okno zdążyło się pokazać, to nie awaria.
        val again=old!=null && now()-(old[2].toLongOrNull() ?: 0) in 0..15000 && alive(old[3].toLongOrNull() ?: 0)
        val failed=if(old==null) 0 else if(again) before else before+1
        if(failed>=2) runCatching { simple.writeText(build) }
        runCatching { sign.writeText("$build $failed ${now()} $mine") }
        return runCatching { simple.readText()==build }.getOrDefault(false)
    }
    fun done() { sign.delete() }
    /** Ostatni błąd zostaje w pliku, żeby było z czego szukać przyczyny. */
    fun note(error:Throwable) { runCatching { File(folder,"blad.txt").writeText(error.stackTraceToString()) } }
}
