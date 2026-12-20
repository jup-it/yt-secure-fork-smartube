package com.liskovsoft.youtubeapi.app.nsigsolver.runtime

import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.ChallengeOutput
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeProvider
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeProviderError
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeProviderResponse
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeRequest
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeResponse
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeType

internal abstract class JsRuntimeChalBaseJCP : JsChallengeProvider() {
    var cacheSection: String = "challenge-solver-trusted-v1"
    override val supportedTypes = listOf(JsChallengeType.N, JsChallengeType.SIG)

    override fun realBulkSolve(requests: List<JsChallengeRequest>): Sequence<JsChallengeProviderResponse> = sequence {
        val grouped: Map<String, List<JsChallengeRequest>> = requests.groupBy { it.input.playerUrl }

        for ((playerUrl, groupedRequests) in grouped) {
            val output = solvePlayer(playerUrl, groupedRequests)

            for ((request, responseData) in groupedRequests.zip(output.responses)) {
                if (responseData.type == "error") {
                    yield(JsChallengeProviderResponse(
                        request, null, JsChallengeProviderError(responseData.error ?: "Unknown solver output error")))
                } else {
                    yield(JsChallengeProviderResponse(
                        request, JsChallengeResponse(request.type, ChallengeOutput(responseData.data))
                    ))
                }
            }
        }
    }

    protected abstract fun solvePlayer(playerUrl: String, requests: List<JsChallengeRequest>): SolverOutput

    protected fun parseOutput(stdout: String): SolverOutput {
        val gson = Gson()
        val output: SolverOutput = try {
            gson.fromJson(stdout, solverOutputType)
        } catch (e: JsonSyntaxException) {
            throw JsChallengeProviderError("Cannot parse solver output", e)
        }

        if (output.type == "error")
            throw JsChallengeProviderError(output.error ?: "Unknown solver output error")

        return output
    }

    /**
     * Of the player's preprocessed one, in the cache
     */
    protected fun getCacheKey(playerUrl: String) = "isolated-v2:$playerUrl"

    /**
     * The challenges, as the solver takes them: each request's type and its challenges
     */
    protected fun toJsonRequests(requests: List<JsChallengeRequest>): List<Map<String, Any>> = requests.map { request ->
        mapOf(
            // TODO: i despise nsig name
            //"type" to if (request.type.value == "n") "nsig" else request.type.value,
            "type" to request.type.value,
            "challenges" to request.input.challenges
        )
    }

}
