package org.thoughtcrime.securesms.grouplair

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Point
import android.os.Parcel
import android.view.ContextThemeWrapper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import network.loki.messenger.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.thoughtcrime.securesms.imageeditor.ImageEditorView
import org.thoughtcrime.securesms.imageeditor.Renderer
import org.thoughtcrime.securesms.imageeditor.RendererContext
import org.thoughtcrime.securesms.imageeditor.model.EditorElement
import org.thoughtcrime.securesms.imageeditor.model.EditorModel

/** The preview before sending showed only a square: the top and bottom of a tall photo were painted over. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoPreviewTest {
    /** A red photo of 100 x 200. */
    private class TallPhoto : Renderer {
        override fun render(rendererContext: RendererContext) {
            rendererContext.canvas.drawColor(Color.RED)
            rendererContext.rendererReady.onReady(this, Matrix().apply { preScale(0.5f, 1f) }, Point(100, 200))
        }
        override fun hitTest(x: Float, y: Float) = true
        override fun describeContents() = 0
        override fun writeToParcel(dest: Parcel, flags: Int) = Unit
    }

    private fun draw(width: Int, height: Int): Bitmap {
        val view = ImageEditorView(ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_Session_DayNight))
        view.setModel(EditorModel().apply { addElement(EditorElement(TallPhoto())) })
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        repeat(2) { view.draw(Canvas(bitmap)) } // the photo is ready after the first time
        return bitmap
    }

    @Test fun tallPhotoIsShownFromTopToBottom() {
        val b = draw(400, 800)
        for (y in listOf(20, 100, 400, 700, 780)) assertEquals("y=$y", Color.RED, b.getPixel(200, y))
    }

    @Test fun outsideThePhotoIsTheBackgroundAndNotBlack() {
        val b = draw(800, 800) // photo is 400 wide in the middle
        assertEquals(Color.RED, b.getPixel(400, 400))
        assertNotEquals(Color.RED, b.getPixel(50, 400))
        assertNotEquals(Color.BLACK, b.getPixel(50, 400))
    }
}
