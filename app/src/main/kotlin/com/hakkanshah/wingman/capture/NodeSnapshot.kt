package com.hakkanshah.wingman.capture

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.hakkanshah.wingman.core.capture.Bounds
import com.hakkanshah.wingman.core.capture.UiNode

/** Copies a live accessibility tree into plain data, with hard limits so a huge screen cannot stall it. */
object NodeSnapshot {
    private const val MAX_NODES = 1200
    private const val MAX_DEPTH = 45

    fun of(root: AccessibilityNodeInfo): UiNode {
        var left = MAX_NODES
        val rect = Rect()
        fun copy(node: AccessibilityNodeInfo, depth: Int): UiNode {
            left--
            val children = if (depth >= MAX_DEPTH) emptyList() else buildList {
                for (i in 0 until node.childCount) {
                    if (left <= 0) break
                    node.getChild(i)?.let { add(copy(it, depth + 1)) }
                }
            }
            return shallow(node, rect).copy(children = children)
        }
        return copy(root, 0)
    }

    fun shallow(node: AccessibilityNodeInfo, rect: Rect = Rect()): UiNode {
        node.getBoundsInScreen(rect)
        // Password text is never read, not even to be thrown away later.
        val secret = node.isPassword
        return UiNode(
            className = node.className?.toString().orEmpty(),
            viewId = node.viewIdResourceName,
            text = if (secret) null else node.text?.toString(),
            description = if (secret) null else node.contentDescription?.toString(),
            hint = node.hintText?.toString(),
            bounds = Bounds(rect.left, rect.top, rect.right, rect.bottom),
            editable = node.isEditable,
            password = secret,
            showingHint = node.isShowingHintText,
        )
    }

    fun find(root: AccessibilityNodeInfo, match: (UiNode) -> Boolean): AccessibilityNodeInfo? {
        val queue = ArrayDeque(listOf(root))
        var seen = 0
        while (queue.isNotEmpty() && seen++ < MAX_NODES) {
            val node = queue.removeFirst()
            if (match(shallow(node))) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return null
    }
}
