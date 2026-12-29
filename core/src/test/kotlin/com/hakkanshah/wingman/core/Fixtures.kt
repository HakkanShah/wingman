package com.hakkanshah.wingman.core

import com.hakkanshah.wingman.core.capture.Bounds
import com.hakkanshah.wingman.core.capture.UiNode
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MessageSource

/** Invented conversations laid out the way each app structures its accessibility tree. No real chats. */
object Fixtures {
    const val WIDTH = 1080

    private fun wa(id: String, text: String? = null, b: Bounds = Bounds(0, 0, 0, 0), cls: String = "android.widget.TextView", children: List<UiNode> = emptyList(), editable: Boolean = false, hint: String? = null, showingHint: Boolean = false) =
        UiNode(cls, "com.whatsapp:id/$id", text, bounds = b, children = children, editable = editable, hint = hint, showingHint = showingHint)

    fun waRow(text: String, outgoing: Boolean, clock: String? = "7:12 PM", sender: String? = null, day: String? = null, top: Int = 400): UiNode {
        val bubble = if (outgoing) Bounds(520, top, 1040, top + 90) else Bounds(40, top, 560, top + 90)
        return UiNode(
            "android.view.ViewGroup", bounds = Bounds(0, top, WIDTH, top + 100),
            children = listOfNotNull(
                day?.let { wa("conversation_row_date_divider", it) },
                sender?.let { wa("name_in_group_tv", it) },
                wa("message_text", text, bubble),
                clock?.let { wa("date", it, Bounds(bubble.right - 120, top + 50, bubble.right, top + 90)) },
                if (outgoing) wa("status", cls = "android.widget.ImageView") else null,
            ),
        )
    }

    fun whatsApp(title: String = "Rohan", subtitle: String = "online", rows: List<UiNode>, draft: String? = null) = UiNode(
        "android.widget.FrameLayout", bounds = Bounds(0, 0, WIDTH, 2400),
        children = listOf(
            wa("conversation_contact_name", title), wa("conversation_contact_status", subtitle),
            UiNode("android.widget.ListView", "android:id/list", bounds = Bounds(0, 250, WIDTH, 2150), children = rows),
            wa("entry", draft ?: "Message", Bounds(120, 2180, 900, 2280), "android.widget.EditText", editable = true, hint = "Message", showingHint = draft == null),
        ),
    )

    fun telegram(title: String = "Asha", subtitle: String = "last seen recently", cells: List<String>, draft: String? = null) = UiNode(
        "android.widget.FrameLayout", bounds = Bounds(0, 0, WIDTH, 2400),
        children = listOf(
            UiNode("android.widget.ImageView", description = "Go back", bounds = Bounds(0, 80, 140, 220)),
            UiNode("android.widget.TextView", text = title, bounds = Bounds(260, 90, 800, 150)),
            UiNode("android.widget.TextView", text = subtitle, bounds = Bounds(260, 155, 800, 205)),
            UiNode(
                "androidx.recyclerview.widget.RecyclerView", bounds = Bounds(0, 230, WIDTH, 2200),
                children = cells.mapIndexed { i, t -> UiNode("android.view.ViewGroup", text = t, bounds = Bounds(0, 300 + i * 120, WIDTH, 400 + i * 120)) },
            ),
            UiNode("android.widget.EditText", text = draft ?: "Message", hint = "Message", showingHint = draft == null, editable = true, bounds = Bounds(130, 2220, 850, 2330)),
        ),
    )

    fun msg(text: String, out: Boolean = false, at: Long = 0, id: Long = 0, exact: Boolean = true, source: MessageSource = MessageSource.SCREEN) =
        ChatMessage(id, text, if (out) Direction.OUTGOING else Direction.INCOMING, timestamp = at, timestampExact = exact, source = source)
}
