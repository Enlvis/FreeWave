package freewave.app

import t
import FileItem
import FilePlace
import Files
import Track
import songCount
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Muzyka, którą zna telefon, ułożona w foldery. Android nie pokazuje aplikacjom całego dysku. */
class PhoneFiles(private val context:Context,private val request:(String,(Boolean)->Unit)->Unit):Files {
    private class Song(val track:Track,val folder:String,val info:String)
    private var songs=emptyList<Song>()
    private val permission=if(Build.VERSION.SDK_INT>=33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    private val allowed get()=context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED
    override fun ask(done:(Boolean)->Unit) { if(!allowed) request(permission,done) }

    override val places get()=listOf(FilePlace(t("Muzyka na telefonie"),""))
    override fun above(path:String)=if(path.isEmpty()) null else places.first()
    override suspend fun open(path:String):List<FileItem>? = withContext(Dispatchers.IO) {
        if(!allowed) return@withContext null
        if(path.isEmpty()) {
            songs=scan()
            if(songs.isEmpty()) emptyList()
            else listOf(FileItem(t("Wszystkie utwory"),all,true,songCount(songs.size)))+songs.groupBy { it.folder }.toSortedMap(String.CASE_INSENSITIVE_ORDER).map { (folder,list) -> FileItem(folder.trimEnd('/').substringAfterLast('/'),folder,true,songCount(list.size)) }
        } else inside(path).map { FileItem(it.track.name,it.track.url,false,it.info) }
    }
    private fun inside(path:String)=if(path==all) songs else songs.filter { it.folder==path }
    override suspend fun read(paths:List<String>)=paths.flatMap { path -> songs.filter { it.track.url==path }.ifEmpty { inside(path) } }.map { it.track }.distinctBy { it.url }

    override suspend fun all()=withContext(Dispatchers.IO) { if(allowed) scan().map { it.track } else emptyList() }

    @Suppress("DEPRECATION")
    private fun scan():List<Song> {
        val audio=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns=arrayOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM,MediaStore.Audio.Media.DATA,MediaStore.Audio.Media.DURATION)
        val found=ArrayList<Song>()
        context.contentResolver.query(audio,columns,"${MediaStore.Audio.Media.IS_MUSIC}!=0",null,"${MediaStore.Audio.Media.TITLE} COLLATE NOCASE")?.use { row ->
            while(row.moveToNext()) {
                fun text(at:Int)=row.getString(at).orEmpty().takeIf { it!="<unknown>" }.orEmpty()
                val file=text(4)
                val seconds=row.getLong(5)/1000
                val length="${seconds/60}:${(seconds%60).toString().padStart(2,'0')}"
                val track=Track(text(1).ifEmpty { file.substringAfterLast('/').substringBeforeLast('.') },ContentUris.withAppendedId(audio,row.getLong(0)).toString(),text(2),text(3))
                found+=Song(track,file.substringBeforeLast('/',"Audio"),listOf(track.artist,length).filter { it.isNotEmpty() }.joinToString(", "))
            }
        }
        return found
    }
    private companion object { const val all="*" }
}
