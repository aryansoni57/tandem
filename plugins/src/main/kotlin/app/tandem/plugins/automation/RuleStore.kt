// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import app.tandem.core.data.RuleDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Rules in the database. A row that cannot be read is left out. */
@Singleton
class RuleStore
    @Inject
    constructor(
        private val dao: RuleDao,
    ) : RuleSource {
        val rules: Flow<List<Rule>> = dao.observeAll().map { rows -> rows.mapNotNull(RuleCodec::fromEntity) }

        override suspend fun enabled(): List<Rule> = dao.enabled().mapNotNull(RuleCodec::fromEntity)

        override suspend fun markFired(
            id: Long,
            at: Long,
        ) = dao.markFired(id, at)

        /** Saves [rule]. A rule with id 0 is new. Returns its id. */
        suspend fun save(rule: Rule): Long = dao.upsert(RuleCodec.toEntity(rule)).takeIf { it > 0 } ?: rule.id

        suspend fun setEnabled(
            rule: Rule,
            enabled: Boolean,
        ) {
            dao.upsert(RuleCodec.toEntity(rule.copy(enabled = enabled)))
        }

        suspend fun delete(id: Long) = dao.delete(id)
    }
