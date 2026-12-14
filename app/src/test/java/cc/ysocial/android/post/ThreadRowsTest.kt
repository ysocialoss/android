package cc.ysocial.android.post

import cc.ysocial.shared.contract.PollOption
import cc.ysocial.shared.contract.PostPoll
import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadRowsTest {

    private fun post(id: String, parent: String?) =
        Post(id = id, author = PostAuthor(id = "u", displayName = "U", handle = "u"), text = id, createdAt = 0, parentId = parent)

    /** The rows as "level:id", with "+n" for a collapsed thread, ">n" for a continue link and "more n". */
    private fun describe(rows: List<ThreadRow>) = rows.map { row ->
        when (row) {
            is ThreadRow.More -> "${row.level}:more ${row.count}"
            is ThreadRow.Reply -> "${row.level}:${row.post.id}" +
                (if (row.collapsed) "+${row.replies}" else "") + (if (row.continues) ">${row.replies}" else "")
        }
    }

    private val replies = listOf(
        post("a", "root"), post("a1", "a"), post("a2", "a"), post("a11", "a1"), post("b", "root"),
        post("b1", "b"), post("b2", "b"), post("b3", "b"), post("b21", "b2"),
    )

    @Test
    fun nestsChainsAndShortens() {
        // a11 is a1's only reply, so it stays straight below; b's later replies wait behind a button.
        assertEquals(
            listOf("0:a", "1:a1", "1:a11", "1:a2", "0:b", "1:b1", "1:more 3"),
            describe(threadRows("root", replies, emptySet(), emptySet())),
        )
        assertEquals(
            listOf("0:a+3", "0:b", "1:b1", "1:b2", "1:b21", "1:b3"),
            describe(threadRows("root", replies, collapsed = setOf("a"), revealed = setOf("b"))),
        )
    }

    @Test
    fun linesRunOnOnlyWhileRepliesFollow() {
        val rows = threadRows("root", replies, emptySet(), emptySet()).associateBy { it.key }
        val line = ThreadGuide(0, "a")
        assertEquals(listOf(line), rows.getValue("reply:a1").guides)
        assertEquals(listOf(line), rows.getValue("reply:a11").guides)
        assertEquals(emptyList<ThreadGuide>(), rows.getValue("reply:a2").guides)
        assertEquals(line, rows.getValue("reply:a2").elbow)
    }

    @Test
    fun tooDeepLinksToItsOwnView() {
        val deep = mutableListOf(post("r0", "root"))
        // Two replies each, so every step indents.
        for (level in 1..6) deep += listOf(post("r$level", "r${level - 1}"), post("s$level", "r${level - 1}"))
        val rows = describe(threadRows("root", deep, emptySet(), emptySet()))
        assertEquals("4:r4>4", rows[4])
        assertEquals(listOf("4:s4", "3:s3", "2:s2", "1:s1"), rows.drop(5))
    }

    @Test
    fun findsWhatHidesAReplyAndShortensLongChains() {
        assertEquals(listOf("a1", "a"), parentsInThread("a11", replies))
        val chain = (1..6).map { post("$it", null) }
        assertEquals(listOf("1", null, "5", "6"), shownAncestors(chain, all = false).map { it?.id })
        assertEquals(3, hiddenAncestors(6))
        assertEquals(4, shownAncestors(chain.take(4), all = false).size)
    }

    @Test
    fun votingMovesTheVote() {
        val poll = PostPoll("?", listOf(PollOption("a", 2), PollOption("b", 1)))
        val voted = poll.withVote(1)
        assertEquals(listOf(2, 2), voted.options.map { it.votes })
        assertEquals(listOf(3, 1), voted.withVote(0).options.map { it.votes })
        assertEquals(voted, voted.withVote(1))
    }
}
