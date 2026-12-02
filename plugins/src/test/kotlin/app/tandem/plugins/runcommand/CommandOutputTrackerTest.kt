// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.runcommand

import app.tandem.protocol.body.RunCommandOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandOutputTrackerTest {
    private val flow =
        MutableSharedFlow<DeviceOutput>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var clock = 0L
    private val tracker = CommandOutputTracker(flow, CoroutineScope(Job() + Dispatchers.Unconfined)) { clock }

    private suspend fun emit(output: RunCommandOutput) {
        flow.emit(DeviceOutput("d1", output))
        yield()
    }

    @Test
    fun chunksAndTheFinishMarkerBuildOneRun() =
        runBlocking {
            tracker.expect("uptime")
            emit(RunCommandOutput.Chunk(1, listOf("a", "b"), emptyList()))
            emit(RunCommandOutput.Chunk(1, listOf("c"), listOf("warn")))
            emit(RunCommandOutput.Finished(1, true, 0))
            val run = tracker.runs.value.single()
            assertEquals("uptime", run.commandKey)
            assertEquals("a\nb\nc", run.stdout)
            assertEquals("warn", run.stderr)
            assertTrue(run.finished)
            assertEquals(0, run.exitCode)
        }

    @Test
    fun aRunWithoutARequestHasNoKey() =
        runBlocking {
            emit(RunCommandOutput.Chunk(7, listOf("x"), emptyList()))
            assertNull(tracker.runs.value.single().commandKey)
        }

    @Test
    fun aStaleRequestIsNotMatched() =
        runBlocking {
            tracker.expect("uptime")
            clock = CommandOutputTracker.MATCH_WINDOW_MS + 1
            emit(RunCommandOutput.Chunk(1, listOf("x"), emptyList()))
            assertNull(tracker.runs.value.single().commandKey)
        }

    @Test
    fun theKeyGoesToTheFirstNewRunOnly() =
        runBlocking {
            tracker.expect("uptime")
            emit(RunCommandOutput.Chunk(1, listOf("x"), emptyList()))
            emit(RunCommandOutput.Chunk(2, listOf("y"), emptyList()))
            val byId = tracker.runs.value.associateBy { it.processId }
            assertEquals("uptime", byId.getValue(1).commandKey)
            assertNull(byId.getValue(2).commandKey)
        }

    @Test
    fun theNewestRunIsFirstAndAnUpdatedRunMovesUp() =
        runBlocking {
            emit(RunCommandOutput.Chunk(1, listOf("x"), emptyList()))
            emit(RunCommandOutput.Chunk(2, listOf("y"), emptyList()))
            assertEquals(listOf(2L, 1L), tracker.runs.value.map { it.processId })
            emit(RunCommandOutput.Finished(1, false, 1))
            assertEquals(listOf(1L, 2L), tracker.runs.value.map { it.processId })
            assertEquals(false, tracker.runs.value.first().success)
        }

    @Test
    fun outputPastTheCapIsDroppedAndFlagged() =
        runBlocking {
            val big = "x".repeat(CommandOutputTracker.MAX_CHARS)
            emit(RunCommandOutput.Chunk(1, listOf(big), emptyList()))
            assertFalse(tracker.runs.value.single().truncated)
            emit(RunCommandOutput.Chunk(1, listOf("more"), emptyList()))
            val run = tracker.runs.value.single()
            assertTrue(run.truncated)
            assertEquals(CommandOutputTracker.MAX_CHARS, run.stdout.length)
        }

    @Test
    fun onlyTheNewestRunsAreKept() =
        runBlocking {
            repeat(CommandOutputTracker.MAX_RUNS + 5) {
                emit(RunCommandOutput.Chunk(it.toLong(), listOf("x"), emptyList()))
            }
            assertEquals(CommandOutputTracker.MAX_RUNS, tracker.runs.value.size)
            assertEquals((CommandOutputTracker.MAX_RUNS + 4).toLong(), tracker.runs.value.first().processId)
        }
}
