import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Foldery komputera dla własnego okna wyboru muzyki. */
class DesktopFiles(private val describe:(List<File>)->List<Track>):Files {
    private val home=File(System.getProperty("user.home"))
    /** Linux ma nazwy folderów w języku systemu, a Windows potrafi przenieść je do OneDrive. */
    private fun known(kind:String,vararg names:String):File? {
        val own=runCatching { File(home,".config/user-dirs.dirs").readLines().firstOrNull { it.startsWith("XDG_${kind}_DIR=") }?.substringAfter('=')?.trim('"')?.replace("\$HOME",home.path)?.let(::File) }.getOrNull()
        val cloud=System.getenv("OneDrive")?.let(::File)
        return (listOf(own)+names.flatMap { name -> listOf(File(home,name),cloud?.let { File(it,name) }) }).firstOrNull { it!=null && it!=home && it.isDirectory }
    }
    override val places get()=buildList<FilePlace> {
        fun put(name:String,folder:File?) { if(folder!=null && none { it.path==folder.path }) add(FilePlace(name,folder.path)) }
        put(t("Muzyka"),known("MUSIC","Music","Muzyka"))
        put(t("Pobrane"),known("DOWNLOAD","Downloads","Pobrane"))
        put(t("Pulpit"),known("DESKTOP","Desktop","Pulpit"))
        put(t("Dokumenty"),known("DOCUMENTS","Documents","Dokumenty"))
        put(t("Mój folder"),home)
        if(windows) File.listRoots().forEach { put(it.path.trimEnd('\\'),it) }
        else for(place in listOf("/Volumes","/media/${home.name}","/run/media/${home.name}")) File(place).listFiles()?.filter { it.isDirectory }?.forEach { put(it.name,it) }
    }
    override suspend fun open(path:String):List<FileItem>? = withContext(Dispatchers.IO) {
        File(path).listFiles()?.filter { !it.isHidden && !it.name.startsWith(".") && (it.isDirectory || it.extension.lowercase() in sounds) }
            ?.sortedWith(compareBy({ !it.isDirectory },{ it.name.lowercase() }))
            ?.map { FileItem(it.name,it.path,it.isDirectory,if(it.isDirectory) "" else "${it.extension.uppercase()}, ${size(it.length())}") }
    }
    private fun size(bytes:Long)="%.1f MB".format(bytes/1048576.0).let { if(english) it.replace(',','.') else it.replace('.',',') }
    override fun above(path:String)=File(path).absoluteFile.parentFile?.let { FilePlace(it.name.ifEmpty { it.path },it.path) }
    override suspend fun read(paths:List<String>)=withContext(Dispatchers.IO) { describe(paths.map(::File)) }
}
