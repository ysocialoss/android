package cc.ysocial.android.post

/** Past this indent replies get a "continue" link instead of more indentation, like the web. */
internal const val MAX_REPLY_LEVEL = 4

/**
 * A thread line running through a row: it belongs to the reply [postId], whose avatar it starts
 * under, [level] steps in. Tapping it collapses that reply's thread.
 */
internal data class ThreadGuide(val level: Int, val postId: String)

/** How a reply joins the one above it. */
internal enum class ReplyPlacement {
    /** A direct reply to the post. */
    Top,

    /** One step in from its parent, joined to the parent's line by an elbow. */
    Indented,

    /** The only reply to a nested one: straight below it, without another step in. */
    Chained,
}

/** One row of the list of replies under a post. */
internal sealed interface ThreadRow {
    val key: String

    /** How far the row is indented. */
    val level: Int

    /** Lines that run through the whole row, on their way to replies further down. */
    val guides: List<ThreadGuide>

    /** The line this row branches off from with an elbow. */
    val elbow: ThreadGuide?

    data class Reply(
        val post: Post,
        override val level: Int,
        override val guides: List<ThreadGuide>,
        override val elbow: ThreadGuide?,
        val placement: ReplyPlacement,
        /** All replies below this one, at any depth. */
        val replies: Int,
        val collapsed: Boolean,
        /** It has replies, but they'd be indented too far: link to its own view instead. */
        val continues: Boolean,
        val first: Boolean,
    ) : ThreadRow {
        override val key get() = "reply:" + post.id

        /** Its own thread line starts here, under the avatar. */
        val showsLine: Boolean get() = replies > 0 && !collapsed && !continues
    }

    /** Stands in for all but the first reply to [parentId]. */
    data class More(
        val parentId: String,
        val count: Int,
        override val level: Int,
        override val guides: List<ThreadGuide>,
        override val elbow: ThreadGuide?,
    ) : ThreadRow {
        override val key get() = "more:$parentId"
    }
}

/**
 * The [replies] under the post [rootId] as rows, each below the one it answers. Threads in
 * [collapsed] are a single row. Nested replies with more than two answers show only the first until
 * they're in [revealed].
 */
internal fun threadRows(
    rootId: String,
    replies: List<Post>,
    collapsed: Set<String>,
    revealed: Set<String>,
): List<ThreadRow> {
    val children = replies.groupBy { it.parentId }
    val below = HashMap<String, Int>()
    fun count(id: String): Int = below.getOrPut(id) { children[id].orEmpty().sumOf { 1 + count(it.id) } }
    val rows = mutableListOf<ThreadRow>()

    fun add(post: Post, level: Int, placement: ReplyPlacement, parentLine: ThreadGuide?, last: Boolean, through: List<ThreadGuide>, first: Boolean) {
        val answers = children[post.id].orEmpty()
        val straight = answers.size == 1 && level > 0
        val childLevel = if (straight) level else level + 1
        val continues = answers.isNotEmpty() && childLevel > MAX_REPLY_LEVEL
        // The parent's line goes on past this reply when more follow it.
        val guides = if (parentLine != null && !last) through + parentLine else through
        val row = ThreadRow.Reply(post, level, guides, parentLine, placement, count(post.id), post.id in collapsed, continues, first)
        rows += row
        if (!row.showsLine) return
        if (straight) {
            add(answers[0], level, ReplyPlacement.Chained, null, true, guides, false)
            return
        }
        val line = ThreadGuide(level, post.id)
        val all = answers.size <= 2 || post.id in revealed
        val shown = if (all) answers else answers.take(1)
        shown.forEachIndexed { index, answer ->
            add(answer, childLevel, ReplyPlacement.Indented, line, all && index == shown.lastIndex, guides, false)
        }
        if (!all) rows += ThreadRow.More(post.id, count(post.id) - 1 - count(answers[0].id), childLevel, guides, line)
    }
    children[rootId].orEmpty().forEachIndexed { index, reply ->
        add(reply, 0, ReplyPlacement.Top, null, true, emptyList(), index == 0)
    }
    return rows
}

/** The replies above [id] in its thread, nearest first: those that have to be open to see it. */
internal fun parentsInThread(id: String, replies: List<Post>): List<String> {
    val byId = replies.associateBy { it.id }
    return generateSequence(byId[id]?.parentId) { byId[it]?.parentId }.filter { it in byId }.toList()
}

/** What's above the post: each earlier post, or null where [hiddenAncestors] are left out. */
internal fun shownAncestors(ancestors: List<Post>, all: Boolean): List<Post?> =
    if (all || ancestors.size <= 4) ancestors else listOf(ancestors.first(), null) + ancestors.takeLast(2)

/** How many earlier posts [shownAncestors] leaves out when it shortens a chain of [total]. */
internal fun hiddenAncestors(total: Int): Int = total - 3
