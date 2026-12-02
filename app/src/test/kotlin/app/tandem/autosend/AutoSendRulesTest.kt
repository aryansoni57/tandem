// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.autosend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSendRulesTest {
    private val config = AutoSendConfig(enabled = true, folders = setOf(AutoFolder.CAMERA, AutoFolder.SCREENSHOTS))
    private val state = AutoSendState(ssid = "Home", charging = false, connectedDevices = listOf("a", "b"))

    private fun photo(
        n: Int,
        path: String? = "DCIM/Camera/",
        at: Long = 1_000L + n,
    ) = Candidate("content://media/$n", "IMG_$n.jpg", path, at, 100)

    @Test
    fun foldersAreRecognisedByTheirPath() {
        assertEquals(AutoFolder.CAMERA, AutoSendRules.folderOf("DCIM/Camera/"))
        assertEquals(AutoFolder.SCREENSHOTS, AutoSendRules.folderOf("Pictures/Screenshots/"))
        assertEquals(AutoFolder.SCREENSHOTS, AutoSendRules.folderOf("DCIM/Screenshots/"))
        assertNull(AutoSendRules.folderOf("Pictures/Family/"))
        assertNull(AutoSendRules.folderOf(null))
    }

    @Test
    fun nothingGoesWhileOffOrWithoutAFolder() {
        assertNull(AutoSendRules.target(config.copy(enabled = false), state))
        assertNull(AutoSendRules.target(config.copy(folders = emptySet()), state))
    }

    @Test
    fun theGatesDecideWhetherAndWhere() {
        assertEquals("a", AutoSendRules.target(config, state))
        assertEquals("b", AutoSendRules.target(config.copy(deviceId = "b"), state))
        assertNull(AutoSendRules.target(config.copy(deviceId = "gone"), state))
        assertNull(AutoSendRules.target(config.copy(onlyWhileCharging = true), state))
        assertEquals("a", AutoSendRules.target(config.copy(onlyWhileCharging = true), state.copy(charging = true)))
        assertNull(AutoSendRules.target(config.copy(onlyOnSsid = "Work"), state))
        assertEquals("a", AutoSendRules.target(config.copy(onlyOnSsid = "Home"), state))
        assertNull(AutoSendRules.target(config, state.copy(connectedDevices = emptyList())))
    }

    @Test
    fun onlyNewPicturesInChosenFoldersAreSelectedOldestFirst() {
        val list =
            listOf(
                photo(3),
                photo(1),
                photo(2, path = "Pictures/Screenshots/"),
                photo(4, path = "Pictures/Family/"),
                photo(5, at = 10),
            )
        val picked = AutoSendRules.select(list, config, sinceSec = 1_000, nowSec = 1_100, alreadySent = { false })
        assertEquals(listOf(1, 2, 3).map { "content://media/$it" }, picked.map { it.uri })
    }

    @Test
    fun aFolderTheUserDidNotChooseIsSkipped() {
        val only = config.copy(folders = setOf(AutoFolder.SCREENSHOTS))
        val picked = AutoSendRules.select(listOf(photo(1), photo(2, "Pictures/Screenshots/")), only, 0, 1_100) { false }
        assertEquals(listOf("content://media/2"), picked.map { it.uri })
    }

    @Test
    fun picturesSentBeforeAndTooOldOnesAreLeftAlone() {
        val old = photo(1, at = 1_000)
        val fresh = photo(2, at = 1_000 + AutoSendRules.MAX_AGE_SEC + 10)
        val now = 1_000 + AutoSendRules.MAX_AGE_SEC + 20
        val picked = AutoSendRules.select(listOf(old, fresh), config, 0, now, alreadySent = { false })
        assertEquals(listOf(fresh.uri), picked.map { it.uri })
        assertTrue(AutoSendRules.select(listOf(fresh), config, 0, now, alreadySent = { true }).isEmpty())
    }

    @Test
    fun aBurstIsCapped() {
        val burst = (1..50).map { photo(it) }
        assertEquals(AutoSendRules.MAX_PER_SCAN, AutoSendRules.select(burst, config, 0, 1_100) { false }.size)
    }
}
