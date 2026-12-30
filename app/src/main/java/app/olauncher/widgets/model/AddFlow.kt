package app.olauncher.widgets.model

/** Adding an app widget: allocate an id, maybe ask the user to allow binding, maybe configure, then commit. */
sealed class AddFlowState {
    object Idle : AddFlowState()
    data class Binding(val id: Int, val provider: String, val heightDp: Int, val needsConfigure: Boolean) : AddFlowState()
    data class Configuring(val id: Int, val provider: String, val heightDp: Int) : AddFlowState()
}

sealed class AddFlowEvent {
    data class Allocated(
        val id: Int,
        val provider: String,
        val heightDp: Int,
        val needsConfigure: Boolean,
        val bound: Boolean,
    ) : AddFlowEvent()

    data class BindResult(val ok: Boolean) : AddFlowEvent()
    data class ConfigureResult(val ok: Boolean) : AddFlowEvent()
    object LaunchFailed : AddFlowEvent()

    /** The flow was started by an earlier process and its screen result will never come. */
    object Abandoned : AddFlowEvent()
}

sealed class AddFlowEffect {
    object LaunchBind : AddFlowEffect()
    data class LaunchConfigure(val id: Int) : AddFlowEffect()
    data class Commit(val id: Int, val provider: String, val heightDp: Int) : AddFlowEffect()
    data class Delete(val id: Int) : AddFlowEffect()
}

object AddFlow {

    fun next(state: AddFlowState, event: AddFlowEvent): Pair<AddFlowState, List<AddFlowEffect>> {
        if (event is AddFlowEvent.Allocated) {
            val (next, effects) = start(event)
            val pending = pendingId(state) ?: return next to effects
            return next to listOf(AddFlowEffect.Delete(pending)) + effects
        }
        return when (state) {
            AddFlowState.Idle -> state to emptyList()
            is AddFlowState.Binding -> when (event) {
                is AddFlowEvent.BindResult ->
                    if (!event.ok) AddFlowState.Idle to listOf(AddFlowEffect.Delete(state.id))
                    else if (state.needsConfigure) configure(state.id, state.provider, state.heightDp)
                    else AddFlowState.Idle to listOf(AddFlowEffect.Commit(state.id, state.provider, state.heightDp))
                AddFlowEvent.LaunchFailed, AddFlowEvent.Abandoned -> AddFlowState.Idle to listOf(AddFlowEffect.Delete(state.id))
                else -> state to emptyList()
            }
            is AddFlowState.Configuring -> when (event) {
                is AddFlowEvent.ConfigureResult ->
                    if (event.ok) AddFlowState.Idle to listOf(AddFlowEffect.Commit(state.id, state.provider, state.heightDp))
                    else AddFlowState.Idle to listOf(AddFlowEffect.Delete(state.id))
                AddFlowEvent.LaunchFailed, AddFlowEvent.Abandoned -> AddFlowState.Idle to listOf(AddFlowEffect.Delete(state.id))
                else -> state to emptyList()
            }
        }
    }

    fun pendingId(state: AddFlowState): Int? = when (state) {
        AddFlowState.Idle -> null
        is AddFlowState.Binding -> state.id
        is AddFlowState.Configuring -> state.id
    }

    private fun start(e: AddFlowEvent.Allocated): Pair<AddFlowState, List<AddFlowEffect>> = when {
        !e.bound -> AddFlowState.Binding(e.id, e.provider, e.heightDp, e.needsConfigure) to listOf(AddFlowEffect.LaunchBind)
        e.needsConfigure -> configure(e.id, e.provider, e.heightDp)
        else -> AddFlowState.Idle to listOf(AddFlowEffect.Commit(e.id, e.provider, e.heightDp))
    }

    private fun configure(id: Int, provider: String, heightDp: Int) =
        AddFlowState.Configuring(id, provider, heightDp) to listOf<AddFlowEffect>(AddFlowEffect.LaunchConfigure(id))
}
