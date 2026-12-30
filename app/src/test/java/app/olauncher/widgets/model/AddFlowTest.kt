package app.olauncher.widgets.model

import app.olauncher.widgets.model.AddFlowEffect.Commit
import app.olauncher.widgets.model.AddFlowEffect.Delete
import app.olauncher.widgets.model.AddFlowEffect.LaunchBind
import app.olauncher.widgets.model.AddFlowEffect.LaunchConfigure
import app.olauncher.widgets.model.AddFlowEvent.Abandoned
import app.olauncher.widgets.model.AddFlowEvent.Allocated
import app.olauncher.widgets.model.AddFlowEvent.BindResult
import app.olauncher.widgets.model.AddFlowEvent.ConfigureResult
import app.olauncher.widgets.model.AddFlowEvent.LaunchFailed
import app.olauncher.widgets.model.AddFlowState.Binding
import app.olauncher.widgets.model.AddFlowState.Configuring
import app.olauncher.widgets.model.AddFlowState.Idle
import org.junit.Assert.assertEquals
import org.junit.Test

class AddFlowTest {

    private val p = "com.x/.Widget"
    private val binding = Binding(5, p, 120, needsConfigure = true)
    private val bindingNoConfigure = Binding(5, p, 120, needsConfigure = false)
    private val configuring = Configuring(6, p, 120)

    private fun allocated(id: Int = 9, configure: Boolean = false, bound: Boolean = true) =
        Allocated(id, "com.y/.Other", 80, configure, bound)

    @Test
    fun `bound without configure commits and stays idle`() {
        assertEquals(Idle to listOf(Commit(9, "com.y/.Other", 80)), AddFlow.next(Idle, allocated()))
    }

    @Test
    fun `bound with configure launches configure`() {
        assertEquals(
            Configuring(9, "com.y/.Other", 80) to listOf(LaunchConfigure(9)),
            AddFlow.next(Idle, allocated(configure = true)),
        )
    }

    @Test
    fun `not bound launches bind`() {
        assertEquals(
            Binding(9, "com.y/.Other", 80, true) to listOf(LaunchBind),
            AddFlow.next(Idle, allocated(configure = true, bound = false)),
        )
    }

    @Test
    fun `allocated while binding deletes the old id first`() {
        assertEquals(
            Idle to listOf(Delete(5), Commit(9, "com.y/.Other", 80)),
            AddFlow.next(binding, allocated()),
        )
        assertEquals(
            Binding(9, "com.y/.Other", 80, false) to listOf(Delete(5), LaunchBind),
            AddFlow.next(binding, allocated(bound = false)),
        )
    }

    @Test
    fun `allocated while configuring deletes the old id first`() {
        assertEquals(
            Configuring(9, "com.y/.Other", 80) to listOf(Delete(6), LaunchConfigure(9)),
            AddFlow.next(configuring, allocated(configure = true)),
        )
    }

    @Test
    fun `bind ok with configure launches configure`() {
        assertEquals(Configuring(5, p, 120) to listOf(LaunchConfigure(5)), AddFlow.next(binding, BindResult(true)))
    }

    @Test
    fun `bind ok without configure commits`() {
        assertEquals(Idle to listOf(Commit(5, p, 120)), AddFlow.next(bindingNoConfigure, BindResult(true)))
    }

    @Test
    fun `bind refused deletes`() {
        assertEquals(Idle to listOf(Delete(5)), AddFlow.next(binding, BindResult(false)))
    }

    @Test
    fun `configure ok commits`() {
        assertEquals(Idle to listOf(Commit(6, p, 120)), AddFlow.next(configuring, ConfigureResult(true)))
    }

    @Test
    fun `configure cancelled deletes`() {
        assertEquals(Idle to listOf(Delete(6)), AddFlow.next(configuring, ConfigureResult(false)))
    }

    @Test
    fun `launch failed or abandoned deletes`() {
        assertEquals(Idle to listOf(Delete(5)), AddFlow.next(binding, LaunchFailed))
        assertEquals(Idle to listOf(Delete(5)), AddFlow.next(binding, Abandoned))
        assertEquals(Idle to listOf(Delete(6)), AddFlow.next(configuring, LaunchFailed))
        assertEquals(Idle to listOf(Delete(6)), AddFlow.next(configuring, Abandoned))
    }

    @Test
    fun `stray result in idle has no effect`() {
        for (event in listOf(BindResult(true), BindResult(false), ConfigureResult(true), ConfigureResult(false), LaunchFailed, Abandoned)) {
            assertEquals(Idle to emptyList<AddFlowEffect>(), AddFlow.next(Idle, event))
        }
    }

    @Test
    fun `result for the wrong state is ignored`() {
        assertEquals(binding to emptyList<AddFlowEffect>(), AddFlow.next(binding, ConfigureResult(true)))
        assertEquals(configuring to emptyList<AddFlowEffect>(), AddFlow.next(configuring, BindResult(true)))
    }
}
