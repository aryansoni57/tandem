// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.tandem.core.transfer.ShareConverters
import app.tandem.core.transfer.TransferDao
import app.tandem.core.transfer.TransferEntity

@Database(
    entities = [
        TrustedDeviceEntity::class,
        ClipEntity::class,
        TransferEntity::class,
        NotifAppRuleEntity::class,
        MacroEntity::class,
        RuleEntity::class,
        ActivityEntity::class,
        SentMediaEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
@TypeConverters(ShareConverters::class)
abstract class TandemDatabase : RoomDatabase() {
    abstract fun trustedDevices(): TrustedDeviceDao

    abstract fun clips(): ClipDao

    abstract fun transfers(): TransferDao

    abstract fun notifAppRules(): NotifAppRuleDao

    abstract fun macros(): MacroDao

    abstract fun rules(): RuleDao

    abstract fun activity(): ActivityDao

    abstract fun sentMedia(): SentMediaDao

    companion object {
        /** Phase 2 adds the clipboard history table. Trusted devices are kept. */
        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `clip` (`id` INTEGER NOT NULL, `text` TEXT NOT NULL, " +
                            "`deviceId` TEXT, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                }
            }

        /** Phase 4 adds the per-app notification rules. */
        val MIGRATION_3_4: Migration =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `notif_app_rule` (`packageName` TEXT NOT NULL, " +
                            "`appName` TEXT NOT NULL, `category` TEXT NOT NULL, `rule` TEXT NOT NULL, " +
                            "PRIMARY KEY(`packageName`))",
                    )
                }
            }

        /**
         * Adds macros, automation rules, the activity log, sent-media tracking, the guest
         * pairing columns of trusted devices, and the per-app delivery mode of notifications. Existing pairings keep working: both columns are null.
         */
        val MIGRATION_4_5: Migration =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `trusted_device` ADD COLUMN `expiresAt` INTEGER")
                    db.execSQL("ALTER TABLE `trusted_device` ADD COLUMN `allowedPlugins` TEXT")
                    db.execSQL(
                        "ALTER TABLE `notif_app_rule` ADD COLUMN `delivery` TEXT NOT NULL DEFAULT 'DEFAULT'",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `macro` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`deviceId` TEXT, `label` TEXT NOT NULL, `icon` TEXT NOT NULL, " +
                            "`stepsJson` TEXT NOT NULL, `position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `automation_rule` " +
                            "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `enabled` INTEGER NOT NULL, " +
                            "`name` TEXT NOT NULL, `triggerJson` TEXT NOT NULL, " +
                            "`conditionsJson` TEXT NOT NULL, `actionsJson` TEXT NOT NULL, `lastFiredAt` INTEGER)",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `activity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`deviceId` TEXT NOT NULL, `pluginId` TEXT NOT NULL, `packetType` TEXT NOT NULL, " +
                            "`outgoing` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL)",
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_timestamp` ON `activity` (`timestamp`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_deviceId` ON `activity` (`deviceId`)")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `sent_media` (`uri` TEXT NOT NULL, `deviceId` TEXT NOT NULL, " +
                            "`size` INTEGER NOT NULL, `sentAt` INTEGER NOT NULL, PRIMARY KEY(`uri`, `deviceId`))",
                    )
                }
            }

        /** Phase 3 adds the share history table. */
        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `transfer` (`id` TEXT NOT NULL, `batchId` TEXT NOT NULL, " +
                            "`deviceId` TEXT NOT NULL, `outgoing` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                            "`name` TEXT NOT NULL, `mime` TEXT, `totalBytes` INTEGER NOT NULL, " +
                            "`doneBytes` INTEGER NOT NULL, `state` TEXT NOT NULL, `contentUri` TEXT, " +
                            "`text` TEXT, `error` TEXT, `createdAt` INTEGER NOT NULL, " +
                            "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                    )
                }
            }
    }
}
