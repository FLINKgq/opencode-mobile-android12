package ai.opencode.feature.session

import ai.opencode.core.store.Effect
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.cancellable
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.session.SessionFeature.CancelID
import ai.opencode.feature.session.SessionFeature.State
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.model.OpenCodeGoQuota

sealed interface GoQuotaState {
    data object Loading : GoQuotaState
    data object Unavailable : GoQuotaState
    data object Failed : GoQuotaState
    data class Available(val quota: OpenCodeGoQuota) : GoQuotaState
}

internal fun SessionFeature.reduceGoQuota(state: State, action: Action): Reduced<State, Action>? = when (action) {
    Action.RefreshGoQuota -> {
        val client = openCodeClient
        val server = state.server
        val identity = state.taskIdentity
        val directory = state.effectiveDirectory
        val loading = if (state.goQuota is GoQuotaState.Available) state.goQuota else GoQuotaState.Loading
        Reduced(
            state.copy(goQuota = loading),
            Effect.run<Action> { send ->
                val result = try {
                    client.goQuota(server, directory)?.let { GoQuotaState.Available(it) } ?: GoQuotaState.Unavailable
                } catch (error: OpenCodeClientError) {
                    if (error.isUnsupported) GoQuotaState.Unavailable else GoQuotaState.Failed
                }
                send(Action.GoQuotaLoaded(identity, directory, result))
            }.cancellable(CancelID.GoQuota, cancelInFlight = true),
        )
    }

    is Action.GoQuotaLoaded -> {
        if (state.taskIdentity == action.identity && state.effectiveDirectory == action.directory) {
            Reduced(state.copy(goQuota = action.result))
        } else {
            Reduced(state)
        }
    }

    else -> null
}
