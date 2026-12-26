// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.emulation

import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow

/**
 * This state seen through [transform]. Unlike `map().stateIn()` there is no coroutine in between: [StateFlow.value]
 * and every collector see a change as soon as the source has it. [transform] runs on each read, so keep it cheap.
 */
internal fun <T, R> StateFlow<T>.mapState(transform: (T) -> R): StateFlow<R> = MappedStateFlow(this, transform)

@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class MappedStateFlow<T, R>(
    private val source: StateFlow<T>,
    private val transform: (T) -> R
) : StateFlow<R> {
    override val value: R get() = transform(source.value)
    override val replayCache: List<R> get() = listOf(value)

    override suspend fun collect(collector: FlowCollector<R>): Nothing {
        var emitted = false
        var last: R? = null
        source.collect { state ->
            val mapped = transform(state)
            if (!emitted || mapped != last) {
                emitted = true
                last = mapped
                collector.emit(mapped)
            }
        }
    }
}
