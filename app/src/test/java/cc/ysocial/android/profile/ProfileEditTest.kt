package cc.ysocial.android.profile

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import cc.ysocial.android.R
import cc.ysocial.android.profile.edit.displayNameProblem
import cc.ysocial.android.profile.edit.toBannerCrop
import cc.ysocial.android.ui.components.gradientLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileEditTest {

    @Test
    fun displayNames() {
        assertNull(displayNameProblem("Sam O'Neil-Ünal_2"))
        assertNull(displayNameProblem("  Sam  "))
        assertNull(displayNameProblem("さくら"))
        assertEquals(R.string.profile_name_blank, displayNameProblem("   "))
        assertEquals(R.string.profile_name_long, displayNameProblem("a".repeat(33)))
        assertEquals(R.string.profile_name_characters, displayNameProblem("Sam 🎉"))
        assertEquals(R.string.profile_name_letter, displayNameProblem("--__"))
        assertEquals(R.string.profile_name_accents, displayNameProblem("a" + "̖".repeat(4)))
        assertEquals(R.string.profile_name_blocks, displayNameProblem("a█████"))
    }

    @Test
    fun bannerCropStaysInsideTheImage() {
        val crop = Rect(0.5f, 0.1f, 1.0001f, 0.7f).toBannerCrop()
        assertEquals(0.5, crop.x, 1e-6)
        assertTrue(crop.x + crop.width <= 1.0)
        assertEquals(0.6, crop.height, 1e-6)
    }

    @Test
    fun gradientsRunAsInCss() {
        val box = Size(100f, 20f)
        // 90deg: left to right. 180deg: top to bottom.
        val (left, right) = gradientLine(90.0, box)
        assertEquals(0f, left.x, 0.01f)
        assertEquals(100f, right.x, 0.01f)
        assertEquals(10f, right.y, 0.01f)
        val (top, bottom) = gradientLine(180.0, box)
        assertEquals(0f, top.y, 0.01f)
        assertEquals(20f, bottom.y, 0.01f)
    }
}
