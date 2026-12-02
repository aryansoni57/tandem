// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.macro

import app.tandem.core.data.MacroDao
import app.tandem.core.data.MacroEntity
import app.tandem.core.service.QuickAction
import app.tandem.plugins.mousepad.MousepadSender
import app.tandem.plugins.mpris.MprisController
import app.tandem.plugins.runcommand.RunCommandController
import app.tandem.protocol.body.MprisAction
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Looks up one macro by id. */
fun interface MacroLookup {
    suspend fun get(id: Long): Macro?
}

/** Macros in the database. */
@Singleton
class MacroStore
    @Inject
    constructor(
        private val dao: MacroDao,
    ) : MacroLookup {
        val macros: Flow<List<Macro>> = dao.observeAll().map { rows -> rows.map(::toMacro) }

        override suspend fun get(id: Long): Macro? = dao.get(id)?.let(::toMacro)

        /** Saves [macro]. A macro with id 0 is new. Returns its id. */
        suspend fun save(macro: Macro): Long {
            val existing = if (macro.id == 0L) null else dao.get(macro.id)
            val row =
                MacroEntity(
                    id = macro.id,
                    deviceId = macro.deviceId,
                    label = macro.label,
                    icon = macro.icon,
                    stepsJson = MacroCodec.encode(macro.steps),
                    position = macro.position,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                )
            return dao.upsert(row).takeIf { it > 0 } ?: macro.id
        }

        suspend fun delete(id: Long) = dao.delete(id)

        private fun toMacro(row: MacroEntity) =
            Macro(row.id, row.label, row.icon, MacroCodec.decode(row.stepsJson), row.deviceId, row.position)
    }

/** Sends macro steps through the laptop plugins. */
class LiveMacroActions(
    private val mousepad: MousepadSender,
    private val commands: RunCommandController,
    private val mpris: MprisController,
) : MacroActions {
    override suspend fun keys(step: MacroStep.Keys): Boolean =
        when {
            step.special != null -> mousepad.special(step.special, step.modifiers)
            step.key != null -> mousepad.type(step.key, step.modifiers)
            else -> false
        }

    override suspend fun text(text: String): Boolean = mousepad.type(text)

    override suspend fun command(key: String): Boolean = commands.run(key)

    override suspend fun media(action: MprisAction): Boolean = mpris.action(action)
}

/**
 * Whether a macro may run with nobody to confirm it, from a tile, a widget or a shortcut. A macro
 * with a command that could power off or log out the laptop must be run from the deck, with a confirm.
 */
fun interface MacroSafety {
    fun isDestructive(step: MacroStep.Command): Boolean
}

/** Runs the macro named in the quick action argument. */
class MacroQuickAction(
    private val store: MacroLookup,
    private val runner: MacroRunner,
    private val safety: MacroSafety,
) : QuickAction {
    override suspend fun run(arg: String?): Boolean {
        val macro = arg?.toLongOrNull()?.let { store.get(it) } ?: return false
        if (macro.steps.filterIsInstance<MacroStep.Command>().any(safety::isDestructive)) return false
        return runner.run(macro.steps) == MacroResult.Done
    }
}

@Module
@InstallIn(SingletonComponent::class)
object MacroModule {
    @Provides
    @Singleton
    fun runner(
        mousepad: MousepadSender,
        commands: RunCommandController,
        mpris: MprisController,
    ): MacroRunner =
        MacroRunner(
            LiveMacroActions(mousepad, commands, mpris),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )

    @Provides
    @IntoMap
    @StringKey(MACRO_ACTION)
    fun quickAction(
        store: MacroStore,
        runner: MacroRunner,
        safety: MacroSafety,
    ): QuickAction = MacroQuickAction(store, runner, safety)

    const val MACRO_ACTION = "macro"
}
