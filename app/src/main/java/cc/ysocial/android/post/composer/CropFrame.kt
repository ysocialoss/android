package cc.ysocial.android.post.composer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max
import kotlin.math.min

/** The most an image can be zoomed in on from filling its frame. */
const val MAX_CROP_ZOOM = 4f

/** A shape to crop to. [ratio] is width by height; null keeps the image's own or lets the viewer drag it. */
enum class CropAspect(val ratio: Float? = null) { Original, Free, Square(1f), Portrait(4f / 5f), Wide(16f / 9f) }

/**
 * Cropping an [image] (its size in pixels): a [frame] on the screen with the image under it,
 * [scale] screen pixels per image pixel around [center]. The image always covers the frame, and
 * what's in the frame is what's kept ([region]). Every change returns a new state.
 */
data class CropFrame(val image: Size, val view: Size, val frame: Rect, val scale: Float, val center: Offset) {

    /** The scale at which the image just covers the frame. */
    val coverScale: Float get() = max(frame.width / image.width, frame.height / image.height)

    val zoom: Float get() = scale / coverScale

    /** The part of the image in the frame, in image pixels. */
    val region: Rect
        get() {
            val left = center.x - image.width * scale / 2
            val top = center.y - image.height * scale / 2
            return Rect(
                ((frame.left - left) / scale).coerceIn(0f, image.width),
                ((frame.top - top) / scale).coerceIn(0f, image.height),
                ((frame.right - left) / scale).coerceIn(0f, image.width),
                ((frame.bottom - top) / scale).coerceIn(0f, image.height),
            )
        }

    fun pan(by: Offset): CropFrame = copy(center = center + by).covering()

    /** Zooms by [factor] around [at], a point on the screen that stays where it is. */
    fun zoomBy(factor: Float, at: Offset = frame.center): CropFrame {
        val cover = coverScale
        val next = (scale * factor).coerceIn(cover, max(cover * MAX_CROP_ZOOM, scale))
        return copy(scale = next, center = at + (center - at) * (next / scale)).covering()
    }

    fun zoomTo(zoom: Float): CropFrame = zoomBy(zoom / this.zoom)

    /** The frame with the proportions [ratio], on the same spot of the image at the same zoom. */
    fun withRatio(ratio: Float): CropFrame = place(view, ratio)

    /** For a screen of another size. */
    fun resized(view: Size): CropFrame = place(view, frame.width / frame.height)

    private fun place(view: Size, ratio: Float): CropFrame {
        val next = fit(view, ratio)
        val placed = copy(view = view, frame = next)
        val nextScale = placed.coverScale * zoom
        return placed.copy(scale = nextScale, center = next.center + (center - frame.center) * (nextScale / scale)).covering()
    }

    /**
     * Drags the corner at ([right], [bottom]) of the frame to [to]. The opposite corner stays, and
     * the frame stays on the image, inside the screen, and at least [smallest] wide and high.
     */
    fun dragCorner(right: Boolean, bottom: Boolean, to: Offset, smallest: Float): CropFrame {
        val shown = Rect(center, 0f).let {
            Rect(
                max(0f, it.left - image.width * scale / 2),
                max(0f, it.top - image.height * scale / 2),
                min(view.width, it.right + image.width * scale / 2),
                min(view.height, it.bottom + image.height * scale / 2),
            )
        }
        val next = Rect(
            left = if (right) frame.left else to.x.coerceIn(shown.left, max(shown.left, frame.right - smallest)),
            top = if (bottom) frame.top else to.y.coerceIn(shown.top, max(shown.top, frame.bottom - smallest)),
            right = if (right) to.x.coerceIn(min(shown.right, frame.left + smallest), shown.right) else frame.right,
            bottom = if (bottom) to.y.coerceIn(min(shown.bottom, frame.top + smallest), shown.bottom) else frame.bottom,
        )
        return copy(frame = next)
    }

    /** After dragging a corner: centres the frame and makes it as big as fits, with the same part of the image in it. */
    fun settled(): CropFrame {
        val next = fit(view, frame.width / frame.height)
        val grow = next.width / frame.width
        return copy(frame = next, scale = scale * grow, center = next.center + (center - frame.center) * grow).covering()
    }

    /** With the image turned a quarter to the left: the same part of it stays in the frame, turned too. */
    fun turnedLeft(ratio: Float): CropFrame {
        val away = (center - frame.center) / scale
        val turned = start(Size(image.height, image.width), view, ratio)
        val nextScale = turned.coverScale * zoom
        return turned.copy(scale = nextScale, center = turned.frame.center + Offset(away.y, -away.x) * nextScale).covering()
    }

    /** With the image mirrored. */
    fun flipped(): CropFrame = copy(center = Offset(2 * frame.center.x - center.x, center.y))

    /** Moves the image, or makes it bigger, until it covers the frame. */
    private fun covering(): CropFrame {
        val scale = max(scale, coverScale)
        val x = max(0f, (image.width * scale - frame.width) / 2)
        val y = max(0f, (image.height * scale - frame.height) / 2)
        return copy(
            scale = scale,
            center = Offset(
                center.x.coerceIn(frame.center.x - x, frame.center.x + x),
                center.y.coerceIn(frame.center.y - y, frame.center.y + y),
            ),
        )
    }

    companion object {
        /** The image filling a frame with the proportions [ratio]. */
        fun start(image: Size, view: Size, ratio: Float): CropFrame {
            val frame = fit(view, ratio)
            val scale = max(frame.width / image.width, frame.height / image.height)
            return CropFrame(image, view, frame, scale, frame.center)
        }

        /** The biggest frame with the proportions [ratio] in the middle of [view]. */
        private fun fit(view: Size, ratio: Float): Rect {
            val width = min(view.width, view.height * ratio)
            val height = width / ratio
            return Rect(Offset((view.width - width) / 2, (view.height - height) / 2), Size(width, height))
        }
    }
}
