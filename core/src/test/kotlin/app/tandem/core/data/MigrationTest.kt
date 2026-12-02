// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Opens a version 4 database with a paired device in it and checks that version 5 keeps it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val name = "migration-test.db"
    private var db: TandemDatabase? = null

    @Before
    fun createVersion4() {
        context.deleteDatabase(name)
        val raw = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        listOf(
            "CREATE TABLE `trusted_device` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                "`certDer` BLOB NOT NULL, `certSha256` TEXT NOT NULL, `protocolVersion` INTEGER NOT NULL, " +
                "`pairedAt` INTEGER NOT NULL, `lastSeen` INTEGER NOT NULL, `lastAddress` TEXT, PRIMARY KEY(`id`))",
            "CREATE TABLE `clip` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, " +
                "`deviceId` TEXT, `timestamp` INTEGER NOT NULL)",
            "CREATE TABLE `transfer` (`id` TEXT NOT NULL, `batchId` TEXT NOT NULL, `deviceId` TEXT NOT NULL, " +
                "`outgoing` INTEGER NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `mime` TEXT, " +
                "`totalBytes` INTEGER NOT NULL, `doneBytes` INTEGER NOT NULL, `state` TEXT NOT NULL, " +
                "`contentUri` TEXT, `text` TEXT, `error` TEXT, `createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE `notif_app_rule` (`packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `rule` TEXT NOT NULL, PRIMARY KEY(`packageName`))",
            "INSERT INTO trusted_device VALUES ('dev1', 'Laptop', 'desktop', x'0102', 'abc', 8, 1, 2, '10.0.0.2')",
            "PRAGMA user_version = 4",
        ).forEach(raw::execSQL)
        raw.close()
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(name)
    }

    private fun open(): TandemDatabase =
        Room.databaseBuilder(context, TandemDatabase::class.java, name)
            .allowMainThreadQueries()
            .addMigrations(
                TandemDatabase.MIGRATION_1_2,
                TandemDatabase.MIGRATION_2_3,
                TandemDatabase.MIGRATION_3_4,
                TandemDatabase.MIGRATION_4_5,
            )
            .build()
            .also { db = it }

    @Test
    fun anExistingPairingSurvivesWithNoExpiryAndNoScope() =
        runBlocking {
            val device = open().trustedDevices().all().single()
            assertEquals("dev1", device.id)
            assertNull(device.expiresAt)
            assertNull(device.allowedPlugins)
        }

    @Test
    fun theNewTablesWork() =
        runBlocking {
            val database = open()
            val macroId = database.macros().upsert(MacroEntity(0, null, "Copy", "copy", "[]", 0, 1))
            assertEquals("Copy", database.macros().get(macroId)?.label)

            database.rules().upsert(RuleEntity(0, true, "r", "{}", "[]", "[]", null))
            assertEquals(1, database.rules().enabled().size)

            database.activity().insert(ActivityEntity(0, "dev1", "ping", "kdeconnect.ping", false, 5))
            assertEquals(1, database.activity().observe("dev1", 10).first().size)

            database.sentMedia().upsert(SentMediaEntity("content://a", "dev1", 10, 1))
            assertTrue(database.sentMedia().wasSent("content://a", "dev1", 10))
        }

    @Test
    fun theActivityLogTrimsByAgeAndCount() =
        runBlocking {
            val dao = open().activity()
            (1L..5L).forEach { dao.insert(ActivityEntity(0, "dev1", "ping", "kdeconnect.ping", false, it)) }
            dao.deleteOlderThan(2)
            assertEquals(4, dao.observe("dev1", 10).first().size)
            dao.trimTo(2)
            assertEquals(listOf(5L, 4L), dao.observe("dev1", 10).first().map { it.timestamp })
        }
}
