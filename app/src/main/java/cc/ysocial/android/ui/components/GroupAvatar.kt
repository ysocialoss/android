package cc.ysocial.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp

/**
 * A group's picture, like the web: one rounded square split into a grid of the members' avatars
 * ([avatarUrls], the viewer left out). Two people sit side by side, three or four fill a 2×2 grid
 * and larger groups a 3×3 one; empty cells stay black.
 */
@Composable
fun GroupAvatar(avatarUrls: List<String?>, modifier: Modifier = Modifier) {
    val people = avatarUrls.take(9)
    if (people.size <= 1) {
        UserAvatar(people.firstOrNull(), modifier)
        return
    }
    val columns = if (people.size <= 4) 2 else 3
    // Two people split the tile in half; otherwise the grid is square.
    val rows = if (people.size == 2) 1 else columns
    Column(
        modifier = modifier.clip(RoundedCornerShape(30)).background(Color.Black),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        repeat(rows) { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                repeat(columns) { column ->
                    val index = row * columns + column
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        if (index < people.size) UserAvatar(people[index], Modifier.fillMaxSize(), shape = RectangleShape)
                    }
                }
            }
        }
    }
}
