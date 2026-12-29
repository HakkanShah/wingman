package com.hakkanshah.wingman.core.capture

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = (left + right) / 2
}

/**
 * Immutable copy of the parts of an accessibility node the adapters need. Keeping adapters off
 * AccessibilityNodeInfo lets them run against recorded fixtures in plain JVM tests.
 */
data class UiNode(
    val className: String = "",
    val viewId: String? = null,
    val text: String? = null,
    val description: String? = null,
    val hint: String? = null,
    val bounds: Bounds = Bounds(0, 0, 0, 0),
    val editable: Boolean = false,
    val password: Boolean = false,
    val showingHint: Boolean = false,
    val children: List<UiNode> = emptyList(),
) {
    /** View id without the package prefix, e.g. `message_text`. */
    val shortId: String? get() = viewId?.substringAfter(":id/")

    fun walk(): Sequence<UiNode> = sequence {
        yield(this@UiNode)
        for (child in children) yieldAll(child.walk())
    }

    fun findId(vararg ids: String): UiNode? = walk().firstOrNull { it.shortId in ids }
}
