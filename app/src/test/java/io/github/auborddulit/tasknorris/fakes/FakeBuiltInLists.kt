package io.github.auborddulit.tasknorris.fakes

import io.github.auborddulit.tasknorris.domain.BuiltInLists
import io.github.auborddulit.tasknorris.domain.BuiltInStatus
import kotlinx.coroutines.flow.MutableStateFlow

/** Fausse synchro intégrée : un dépôt en mémoire, et le compte de ce qu'on lui demande. */
class FakeBuiltInLists(
    override val repository: FakeTasksRepository = FakeTasksRepository(),
) : BuiltInLists {
    override val status = MutableStateFlow(BuiltInStatus(hasAccounts = false))

    var syncRequests = 0
    var started = 0
    var stopped = 0

    /** Fait échouer la mise en route, comme une base locale illisible. */
    var startFailure: Exception? = null

    override fun syncNow() {
        syncRequests++
    }

    override suspend fun start() {
        startFailure?.let { throw it }
        started++
    }

    override fun stop() {
        stopped++
    }
}
