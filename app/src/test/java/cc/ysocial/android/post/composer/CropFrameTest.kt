package cc.ysocial.android.post.composer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropFrameTest {
    private val view = Size(1000f, 1000f)
    private val image = Size(400f, 200f)

    private fun same(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, 0.1f)
        assertEquals(expected.top, actual.top, 0.1f)
        assertEquals(expected.right, actual.right, 0.1f)
        assertEquals(expected.bottom, actual.bottom, 0.1f)
    }

    @Test
    fun startsWithTheWholeImageOrItsMiddle() {
        same(Rect(0f, 0f, 400f, 200f), CropFrame.start(image, view, 2f).region)
        same(Rect(100f, 0f, 300f, 200f), CropFrame.start(image, view, 1f).region)
    }

    @Test
    fun theImageAlwaysCoversTheFrame() {
        val square = CropFrame.start(image, view, 1f)
        same(Rect(0f, 0f, 200f, 200f), square.pan(Offset(99_999f, 50f)).region)
        same(Rect(200f, 0f, 400f, 200f), square.pan(Offset(-99_999f, 50f)).region)
        assertEquals(1f, square.zoomBy(0.1f).zoom, 0.001f)
        assertEquals(MAX_CROP_ZOOM, square.zoomBy(99f).zoom, 0.001f)
    }

    @Test
    fun zoomingKeepsThePointUnderTheFingers() {
        val crop = CropFrame.start(image, view, 2f).zoomBy(2f, Offset(0f, 250f))
        same(Rect(0f, 0f, 200f, 100f), crop.region)
    }

    @Test
    fun aDraggedCornerKeepsWhatsInTheFrame() {
        val dragged = CropFrame.start(image, view, 2f).dragCorner(right = true, bottom = true, to = Offset(500f, 500f), smallest = 50f)
        same(Rect(0f, 0f, 200f, 100f), dragged.region)
        val settled = dragged.settled()
        same(Rect(0f, 0f, 200f, 100f), settled.region)
        assertEquals(1000f, settled.frame.width, 0.1f)
        // Not past the other corner.
        assertTrue(dragged.dragCorner(right = true, bottom = true, to = Offset(-500f, -500f), smallest = 50f).frame.width >= 50f)
    }

    @Test
    fun turningAndMirroringKeepTheSamePart() {
        // The left half's top left quarter.
        val crop = CropFrame.start(image, view, 2f).zoomBy(2f, Offset(0f, 250f))
        // Turned left, it's at the bottom left of a 200 by 400 image.
        same(Rect(0f, 200f, 100f, 400f), crop.turnedLeft(0.5f).region)
        same(Rect(200f, 0f, 400f, 100f), crop.flipped().region)
    }
}
