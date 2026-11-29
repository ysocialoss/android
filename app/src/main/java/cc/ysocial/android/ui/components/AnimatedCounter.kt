package cc.ysocial.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import java.text.NumberFormat

/**
 * A number whose changed digits roll vertically: up when [count] grows, down when it shrinks.
 * Digits that stay the same don't move (1,239 → 1,240 only rolls the last two).
 * Based on https://www.sinasamaki.com/animated-counter/ (archived: https://web.archive.org/web/20260113084908/https://www.sinasamaki.com/animated-counter/).
 */
@Composable
fun AnimatedCounter(
    count: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    var previous by remember { mutableIntStateOf(count) }
    val countingUp = count >= previous
    SideEffect { previous = count }

    val text = remember(count) { NumberFormat.getIntegerInstance().format(count) }
    Row(modifier = modifier.animateContentSize().clipToBounds()) {
        // Key each character by its place counted from the right, so the ones digit is always
        // compared with the ones digit, even when the number gains or loses a digit.
        text.forEachIndexed { index, char ->
            key(text.length - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        if (countingUp) {
                            slideInVertically { -it } togetherWith slideOutVertically { it }
                        } else {
                            slideInVertically { it } togetherWith slideOutVertically { -it }
                        }
                    },
                    label = "AnimatedCounterDigit",
                ) { digit ->
                    Text(text = digit.toString(), style = style, color = color)
                }
            }
        }
    }
}
