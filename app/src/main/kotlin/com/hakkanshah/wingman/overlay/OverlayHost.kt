package com.hakkanshah.wingman.overlay

import android.content.Context
import android.view.View
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.hakkanshah.wingman.capture.ActiveChat
import com.hakkanshah.wingman.capture.InsertResult
import com.hakkanshah.wingman.capture.SendResult
import com.hakkanshah.wingman.core.reply.InsertionTicket

/** What the overlay needs from the accessibility service that owns its windows. */
interface OverlayHost {
    val context: Context

    /** Reads the screen right now instead of trusting the last reading, which can be a moment old. */
    suspend fun current(): ActiveChat?
    suspend fun insert(ticket: InsertionTicket, text: String): InsertResult

    /** Presses the app's own send button once, if [text] is what stands in the box of the right chat. */
    suspend fun send(ticket: InsertionTicket, text: String): SendResult
}

/** Compose expects an activity's owners on the view tree. A window added by a service has to bring its own. */
class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    init {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun install(root: View, compose: ComposeView) {
        for (v in listOf(root, compose)) {
            v.setViewTreeLifecycleOwner(this)
            v.setViewTreeSavedStateRegistryOwner(this)
            v.setViewTreeViewModelStoreOwner(this)
        }
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
