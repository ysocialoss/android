package cc.ysocial.android.activity

import cc.ysocial.shared.contract.NotificationKind
import cc.ysocial.shared.contract.NotificationsPage
import cc.ysocial.shared.contract.SocialNotification
import cc.ysocial.shared.contract.User
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeNotificationsTest {

    /** Number [n] came in at minute [n]. */
    private fun item(n: Int, read: Boolean = false) = SocialNotification(
        id = "$n",
        kind = NotificationKind.Reply,
        actor = User(id = "u", handle = "kit", displayName = "Kit", avatarUrl = null),
        createdAt = "2026-12-14T09:%02d:00.000Z".format(n),
        readAt = if (read) "2026-12-14T10:00:00.000Z" else null,
    )

    private fun ids(merged: MergedNotifications) = merged.items.map { it.id }

    @Test
    fun putsNewOnesOnTopAndKeepsOlderPages() {
        val merged = mergeHead(listOf(item(4), item(3), item(2), item(1)), "after1", NotificationsPage(listOf(item(5), item(4), item(3)), nextCursor = "after3"))
        assertEquals(listOf("5", "4", "3", "2", "1"), ids(merged))
        assertEquals("after1", merged.nextCursor)
    }

    @Test
    fun dropsWithdrawnOnes() {
        val merged = mergeHead(listOf(item(4), item(3), item(2), item(1)), null, NotificationsPage(listOf(item(4), item(2)), nextCursor = "after2"))
        assertEquals(listOf("4", "2", "1"), ids(merged))
        assertEquals(null, merged.nextCursor)
        // The page is all there is.
        assertEquals(listOf("4"), ids(mergeHead(listOf(item(4), item(3)), null, NotificationsPage(listOf(item(4))))))
    }

    @Test
    fun startsOverWhenThePageDoesNotReachTheKnownOnes() {
        val merged = mergeHead(listOf(item(2), item(1)), "after1", NotificationsPage(listOf(item(9), item(8)), nextCursor = "after8"))
        assertEquals(listOf("9", "8"), ids(merged))
        assertEquals("after8", merged.nextCursor)
    }

    @Test
    fun staysReadWhenThePageWasFetchedBefore() {
        val merged = mergeHead(listOf(item(2, read = true)), null, NotificationsPage(listOf(item(3), item(2))))
        assertEquals(listOf(true, false), merged.items.map { it.readAt == null })
    }
}
