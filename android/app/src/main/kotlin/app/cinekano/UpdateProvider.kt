package app.cinekano

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Grants the system installer read-only access to exactly one verified APK. */
class UpdateProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    @Throws(FileNotFoundException::class)
    private fun file(uri: Uri): File {
        if (uri.path != "/native-update.apk" || uri.query != null || uri.fragment != null) {
            throw FileNotFoundException()
        }
        val ctx = context ?: throw FileNotFoundException()
        val file = File(ctx.cacheDir, "native-update.apk")
        if (!file.isFile) throw FileNotFoundException()
        return file
    }

    @Throws(FileNotFoundException::class)
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read only")
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        return try {
            val f = file(uri)
            val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            val cursor = MatrixCursor(cols)
            val values = arrayOfNulls<Any>(cols.size)
            for (i in cols.indices) {
                when (cols[i]) {
                    OpenableColumns.DISPLAY_NAME -> values[i] = f.name
                    OpenableColumns.SIZE -> values[i] = f.length()
                }
            }
            cursor.addRow(values)
            cursor
        } catch (_: FileNotFoundException) {
            null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException()
}
