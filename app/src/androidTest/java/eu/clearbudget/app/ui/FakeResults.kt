package eu.clearbudget.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import java.io.OutputStream

/** Answers for the camera, the photo picker and the file dialogs, which tests cannot operate. */
class FakeResults(private val answer: (contract: ActivityResultContract<*, *>, input: Any?) -> Any?) : ActivityResultRegistry() {
    override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
        @Suppress("UNCHECKED_CAST")
        dispatchResult(requestCode, answer(contract, input) as O)
    }
}

/** Draws something like a till slip as a JPEG. */
fun writeTillSlip(out: OutputStream) {
    val bitmap = Bitmap.createBitmap(900, 1600, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawColor(Color.rgb(250, 248, 240))
        val paint = Paint().apply { color = Color.DKGRAY; textSize = 64f; isAntiAlias = true }
        listOf("WOCHENMARKT", "", "Äpfel         3,20", "Brot          4,10", "Käse          5,20", "", "Summe        12,50").forEachIndexed { i, line ->
            drawText(line, 90f, 220f + i * 130f, paint)
        }
    }
    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
}
