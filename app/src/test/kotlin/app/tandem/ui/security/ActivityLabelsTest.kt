// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.security

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityLabelsTest {
    @Test
    fun knownPacketsHaveAPlainLine() {
        assertEquals("Laptop rang this phone", ActivityLabels.describe("kdeconnect.findmyphone.request", false))
        assertEquals("Sent clipboard text", ActivityLabels.describe("kdeconnect.clipboard", true))
    }

    @Test
    fun unknownPacketsFallBackToDirectionAndType() {
        assertEquals("Received foo.bar", ActivityLabels.describe("kdeconnect.foo.bar", false))
        assertEquals("Sent foo", ActivityLabels.describe("kdeconnect.foo", true))
    }
}
