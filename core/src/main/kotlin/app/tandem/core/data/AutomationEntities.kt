// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A macro: an ordered list of steps ([stepsJson]) that run on a desktop. A null [deviceId] means any connected desktop. */
@Entity(tableName = "macro")
data class MacroEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String?,
    val label: String,
    val icon: String,
    val stepsJson: String,
    val position: Int,
    val createdAt: Long,
)

/** An automation rule. The trigger, conditions and actions are JSON owned by the automation engine. */
@Entity(tableName = "automation_rule")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val enabled: Boolean,
    val name: String,
    val triggerJson: String,
    val conditionsJson: String,
    val actionsJson: String,
    val lastFiredAt: Long?,
)

/** One packet handled for a device. Metadata only: the body is never stored. */
@Entity(tableName = "activity", indices = [Index("timestamp"), Index("deviceId")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val pluginId: String,
    val packetType: String,
    val outgoing: Boolean,
    val timestamp: Long,
)

/** A media file already sent to a device, so it is not sent twice. */
@Entity(tableName = "sent_media", primaryKeys = ["uri", "deviceId"])
data class SentMediaEntity(
    val uri: String,
    val deviceId: String,
    val size: Long,
    val sentAt: Long,
)

@Dao
interface MacroDao {
    @Query("SELECT * FROM macro ORDER BY position, id")
    fun observeAll(): Flow<List<MacroEntity>>

    @Query("SELECT * FROM macro WHERE id = :id")
    suspend fun get(id: Long): MacroEntity?

    @Upsert
    suspend fun upsert(entity: MacroEntity): Long

    @Query("DELETE FROM macro WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM automation_rule ORDER BY id")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM automation_rule WHERE enabled = 1")
    suspend fun enabled(): List<RuleEntity>

    @Upsert
    suspend fun upsert(entity: RuleEntity): Long

    @Query("UPDATE automation_rule SET lastFiredAt = :at WHERE id = :id")
    suspend fun markFired(
        id: Long,
        at: Long,
    )

    @Query("DELETE FROM automation_rule WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ActivityDao {
    @Insert
    suspend fun insert(entity: ActivityEntity)

    @Query("SELECT * FROM activity WHERE deviceId = :deviceId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observe(
        deviceId: String,
        limit: Int,
    ): Flow<List<ActivityEntity>>

    /** Removes rows older than [before]. */
    @Query("DELETE FROM activity WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long)

    /** Keeps only the newest [keep] rows. */
    @Query(
        "DELETE FROM activity WHERE id NOT IN " +
            "(SELECT id FROM activity ORDER BY timestamp DESC, id DESC LIMIT :keep)",
    )
    suspend fun trimTo(keep: Int)

    @Query("DELETE FROM activity WHERE deviceId = :deviceId")
    suspend fun clear(deviceId: String)
}

@Dao
interface SentMediaDao {
    @Query("SELECT EXISTS(SELECT 1 FROM sent_media WHERE uri = :uri AND deviceId = :deviceId AND size = :size)")
    suspend fun wasSent(
        uri: String,
        deviceId: String,
        size: Long,
    ): Boolean

    @Upsert
    suspend fun upsert(entity: SentMediaEntity)

    @Query("DELETE FROM sent_media WHERE sentAt < :before")
    suspend fun deleteOlderThan(before: Long)
}
