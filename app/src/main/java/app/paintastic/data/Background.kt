package app.paintastic.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Brukerens bakgrunnsbilde: en forminsket kopi i appens private mappe, så det virker også når originalen
 * slettes fra galleriet. Kallene leser og skriver filer, så de hører ikke hjemme på hovedtråden.
 */
object Background {
    private const val MAX_SIDE = 2400

    private lateinit var context: Context
    private val file: File get() = File(context.filesDir, "background.jpg")

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    /** Det lagrede bildet, eller null når det ikke er valgt noe (eller filen ikke kan leses). */
    fun load(): Bitmap? = try {
        if (file.exists()) decode(ImageDecoder.createSource(file)) else null
    } catch (e: IOException) {
        null
    }

    /** Kopierer bildet fra galleriet og tar det i bruk. Kaster [IOException] når det ikke kan leses; det gamle beholdes da. */
    fun save(uri: Uri): Bitmap {
        val bitmap = try {
            decode(ImageDecoder.createSource(context.contentResolver, uri))
        } catch (e: SecurityException) {
            throw IOException(e)
        }
        val tmp = File(file.path + ".tmp")
        tmp.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) throw IOException("compress") }
        Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        return bitmap
    }

    fun delete() {
        file.delete()
    }

    /** ImageDecoder snur bildet riktig vei selv, ut fra opplysningene fra kameraet. */
    private fun decode(source: ImageDecoder.Source): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = MAX_SIDE.toFloat() / maxOf(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
    }
}
