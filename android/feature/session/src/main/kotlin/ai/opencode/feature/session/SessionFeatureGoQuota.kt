package ai.opencode.feature.session

import ai.opencode.core.sharing.SharedKey
import ai.opencode.core.store.Effect
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.cancellable
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.session.SessionFeature.CancelID
import ai.opencode.feature.session.SessionFeature.State
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.model.OpenCodeGoQuota

internal object GoQuotaCache {
    val key = SharedKey.appStorage<Map<String, OpenCodeGoQuota>>("openCodeGoQuotaByServer", emptyMap())
}

sealed interface GoQuotaState {
    data object Loading : GoQuotaState
    data object Unavailable : GoQuotaState
    data object Failed : GoQuotaState
    data class Available(val quota: OpenCodeGoQuota) : GoQuotaState
}

internal val State.goQuota: GoQuotaState
    get() = savedGoQuota.value[server.persistenceID]?.let { GoQuotaState.Available(it) }
        ?: goQuotaResult?.takeIf { it.serverID == server.persistenceID }?.result
        ?: GoQuotaState.Loading

internal fun SessionFeature.reduceGoQuota(state: State, action: Action): Reduced<State, Action>? = when (action) {
    Action.RefreshGoQuota -> {
        val client = openCodeClient
        val server = state.server
        Reduced(
            state.copy(goQuotaResult = null),
            Effect.run<Action> { send ->
                val result = try {
                    // The connected server's default workspace is the account shown in every chat header.
                    client.goQuota(server, null)?.let { GoQuotaState.Available(it) } ?: GoQuotaState.Unavailable
                } catch (error: OpenCodeClientError) {
                    if (error.isUnsupported) GoQuotaState.Unavailable else GoQuotaState.Failed
                }
                send(Action.GoQuotaLoaded(server.persistenceID, result))
            }.cancellable(CancelID.GoQuota, cancelInFlight = true),
        )
    }

    is Action.GoQuotaLoaded -> {
        if (state.server.persistenceID != action.serverID) {
            Reduced(state)
        } else {
            when (val result = action.result) {
                is GoQuotaState.Available -> state.savedGoQuota.update { it + (action.serverID to result.quota) }
                GoQuotaState.Unavailable -> state.savedGoQuota.update { it - action.serverID }
                GoQuotaState.Failed, GoQuotaState.Loading -> Unit
            }
            Reduced(state.copy(goQuotaResult = action))
        }
    }

    else -> null
}
