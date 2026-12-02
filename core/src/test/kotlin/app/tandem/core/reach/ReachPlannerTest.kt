// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.reach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReachPlannerTest {
    @Test
    fun numbersAreAccepted() {
        assertEquals("100.64.1.2", ReachPlanner.parseLiteral(" 100.64.1.2 ")?.hostAddress)
        assertNotNull(ReachPlanner.parseLiteral("fd7a:115c:a1e0::1"))
        assertNotNull(ReachPlanner.parseLiteral("[fd7a:115c:a1e0::1]"))
    }

    @Test
    fun namesAndNonsenseAreRefusedWithoutAskingDns() {
        assertNull(ReachPlanner.parseLiteral("laptop.tailnet.ts.net"))
        assertNull(ReachPlanner.parseLiteral("300.1.1.1"))
        assertNull(ReachPlanner.parseLiteral("1.2.3"))
        assertNull(ReachPlanner.parseLiteral(""))
        assertNull(ReachPlanner.parseLiteral("::zz"))
    }

    @Test
    fun addressesThatCannotReachALaptopAreRefused() {
        assertNull(ReachPlanner.parseLiteral("127.0.0.1"))
        assertNull(ReachPlanner.parseLiteral("0.0.0.0"))
        assertNull(ReachPlanner.parseLiteral("224.0.0.1"))
        assertNull(ReachPlanner.parseLiteral("::1"))
    }

    @Test
    fun theTypedAddressesComeFirstWithoutRepeats() {
        val plan = ReachPlanner.plan(listOf("100.64.1.2", "bad"), listOf("100.64.1.2", null, "10.0.0.5"))
        assertEquals(listOf("100.64.1.2", "10.0.0.5"), plan.map { it.hostAddress })
    }
}

class ReachBackoffTest {
    @Test
    fun waitsGrowThenStayAtTheLastStep() {
        val backoff = ReachBackoff(listOf(1, 2, 3))
        assertEquals(listOf(1L, 2L, 3L, 3L, 3L), List(5) { backoff.next() })
    }

    @Test
    fun resetStartsOver() {
        val backoff = ReachBackoff(listOf(1, 2, 3))
        backoff.next()
        backoff.next()
        backoff.reset()
        assertEquals(1L, backoff.next())
    }
}
