package cc.ysocial.android.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Getting an image out of the app: into the phone's photos, the clipboard, or another app. */
object ShareFiles {
    /** Saves [image] to the photos, in an album of its own. Android 10 and later; needs no permission. */
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun saveToPhotos(context: Context, image: Bitmap, name: String): Unit = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ysocial")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("No place to save the image.")
        try {
            write(context, image, uri)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (failure: Throwable) {
            resolver.delete(uri, null, null)
            throw failure
        }
    }

    /** Writes [image] to [uri], e.g. a file the user picked. */
    suspend fun write(context: Context, image: Bitmap, uri: Uri): Unit = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri) ?: throw IOException("The file couldn't be opened.")
        out.use { if (!image.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("The image couldn't be written.") }
    }

    suspend fun copy(context: Context, image: Bitmap, name: String) {
        val uri = shared(context, image, name)
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, name, uri))
    }

    suspend fun share(context: Context, image: Bitmap, name: String) {
        val uri = shared(context, image, name)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Lets the system's share sheet show the image too.
        intent.clipData = ClipData.newUri(context.contentResolver, name, uri)
        context.startActivity(Intent.createChooser(intent, null))
    }

    /** [image] as a file other apps can be given; yesterday's are thrown away. */
    private suspend fun shared(context: Context, image: Bitmap, name: String): Uri = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        val old = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        folder.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        val file = File(folder, name)
        file.outputStream().use { if (!image.compress(Bitmap.CompressFormat.PNG, 100, it)) throw IOException("The image couldn't be written.") }
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
}
