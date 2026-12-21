package app.voidfiles.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Text recognition (OCR) for photos, screenshots and scanned PDFs. Runs entirely on the device with the
 * recogniser bundled in the app – nothing is uploaded. Call from a background thread.
 */
object Ocr {
    private const val MAX_IMAGE_BYTES = 40L * 1024 * 1024

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun recognize(bitmap: Bitmap, rotation: Int = 0): String = runCatching {
        Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, rotation)), 30, TimeUnit.SECONDS).text
    }.getOrDefault("")

    /** Text in a photo or screenshot; empty when there is none. */
    fun image(fs: FileSystem, node: Node, maxSide: Int = 2048): String {
        if (node.size > MAX_IMAGE_BYTES) return ""
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        fs.openInput(node).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return ""
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bitmap = fs.openInput(node).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return ""
        val rotation = runCatching {
            fs.openInput(node).use { ExifInterface(it) }.rotationDegrees
        }.getOrDefault(0)
        return try {
            recognize(bitmap, rotation)
        } finally {
            bitmap.recycle()
        }
    }

    /** Text of the first [pages] pages of a scanned PDF (rendered as images, then recognised). */
    fun pdf(file: File, pages: Int = 3): String {
        val sb = StringBuilder()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            val renderer = PdfRenderer(fd)
            try {
                for (i in 0 until minOf(pages, renderer.pageCount)) {
                    val page = renderer.openPage(i)
                    try {
                        val width = 1700
                        val height = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, 4000)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            sb.append(recognize(bitmap)).append('\n')
                        } finally {
                            bitmap.recycle()
                        }
                    } finally {
                        page.close()
                    }
                }
            } finally {
                renderer.close()
            }
        }
        return sb.toString()
    }
}
