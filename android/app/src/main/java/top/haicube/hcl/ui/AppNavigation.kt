package top.haicube.hcl.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Requests that arrive while the launcher is in the background (for example
 * after the game process exits) are delivered through a process-local counter.
 * The launcher UI consumes each new request once.
 */
object AppNavigation {
    private val _homeRequests = MutableStateFlow(0)
    val homeRequests: StateFlow<Int> = _homeRequests

    fun requestHome() {
        _homeRequests.update { it + 1 }
    }
}
