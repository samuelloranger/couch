package cloud.samlo.couch

import cloud.samlo.couch.settings.ShowGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Customize show/rebuild state machine behind #81 and #83: while a group's rows are being
 * built, a rail focus change must not start another show; a godmode flip since the Couch rows
 * were built must be detected so the group can be rebuilt.
 */
class ShowGateTest {
    private enum class G { LOOK, CLOCK, COUCH }

    @Test fun railFocusOnAnotherGroupShowsIt() {
        val gate = ShowGate(G.LOOK)
        assertTrue(gate.shouldShowOnRailFocus(G.CLOCK))
    }

    @Test fun railFocusOnTheOpenGroupDoesNotShowAgain() {
        val gate = ShowGate(G.LOOK)
        assertFalse(gate.shouldShowOnRailFocus(G.LOOK))
    }

    @Test fun railFocusDuringShowIsIgnored() {
        val gate = ShowGate(G.LOOK)
        assertTrue(gate.beginShow(G.CLOCK))
        // The focus fallback lands on the rail's first item while show() clears the list:
        // it must not re-enter show() and stack the other group's rows (#81).
        assertFalse(gate.shouldShowOnRailFocus(G.LOOK))
        assertFalse(gate.beginShow(G.LOOK))
        assertEquals(G.CLOCK, gate.current)
        gate.endShow()
        assertTrue(gate.shouldShowOnRailFocus(G.LOOK))
    }

    @Test fun rebuildingTheOpenGroupIsAllowed() {
        val gate = ShowGate(G.LOOK)
        assertTrue(gate.beginShow(G.CLOCK))
        gate.endShow()
        // rebuild() re-shows the open group after a toggle adds or removes rows.
        assertTrue(gate.beginShow(G.CLOCK))
        assertEquals(G.CLOCK, gate.current)
        gate.endShow()
    }

    @Test fun godmodeFlipSinceBuildIsDetectedBothWays() {
        val gate = ShowGate(G.COUCH)
        gate.noteCouchBuilt(godmode = false)
        assertFalse(gate.godmodeToggled(godmode = false))
        // Unlocked on the Godmode page while Customize sat underneath (#83).
        assertTrue(gate.godmodeToggled(godmode = true))
        gate.noteCouchBuilt(godmode = true)
        assertFalse(gate.godmodeToggled(godmode = true))
        // Hidden again: the row must not linger as a ghost.
        assertTrue(gate.godmodeToggled(godmode = false))
    }
}
