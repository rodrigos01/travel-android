package travel.vola.android.model.repository

import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import travel.vola.android.model.data.WizardAnswer
import travel.vola.android.model.data.WizardBasicInformation
import travel.vola.android.model.data.WizardItineraries
import travel.vola.android.model.data.WizardItinerary
import travel.vola.android.model.data.WizardOptions
import travel.vola.android.model.data.WizardParameters
import travel.vola.android.model.data.WizardQuestion
import travel.vola.android.model.data.WizardStep
import travel.vola.android.model.network.ApiData
import travel.vola.android.model.network.ApiResponse
import travel.vola.android.model.network.awaitModel
import travel.vola.android.model.network.post
import travel.vola.android.model.network.toApiDataModel
import travel.vola.android.model.network.toAppDataModel

class WizardException(message: String) : Exception(message)

/**
 * The trip-creation wizard's AI steps. The backend keeps the conversation: every step returns an
 * interaction id, and the next step sends it back instead of anything the model said before.
 * Calls throw WizardException when the backend can't produce a step.
 */
class WizardRepository {

    suspend fun options(info: WizardBasicInformation): WizardStep<WizardOptions> =
        command<_, ApiResponse.WizardOptions>(
            "/ai/wizard/options",
            ApiData.WizardOptionsRequest(info.toApiDataModel()),
        ).toAppDataModel()

    suspend fun followUp(
        interactionId: String,
        parameters: WizardParameters,
    ): WizardStep<List<WizardQuestion>> = command<_, ApiResponse.WizardFollowUp>(
        "/ai/wizard/follow-up",
        ApiData.WizardFollowUpRequest(interactionId, parameters.toApiDataModel()),
    ).toAppDataModel()

    suspend fun itineraries(
        interactionId: String,
        answers: List<WizardAnswer>,
    ): WizardStep<WizardItineraries> = command<_, ApiResponse.WizardItineraries>(
        "/ai/wizard/itineraries",
        ApiData.WizardItinerariesRequest(
            interactionId,
            answers.map { ApiData.WizardAnswer(it.question, it.answer) },
        ),
    ).toAppDataModel()

    suspend fun refine(
        interactionId: String,
        feedback: String,
        itinerary: WizardItinerary,
    ): WizardStep<WizardItinerary> = command<_, ApiResponse.WizardRefinement>(
        "/ai/wizard/refine",
        ApiData.WizardRefinementRequest(interactionId, feedback, itinerary.toApiDataModel()),
    ).toAppDataModel()

    private suspend inline fun <reified Request, reified Response> command(
        path: String,
        request: Request,
    ): Response = post(path, request) { awaitModel() }.ensureSucceeded().body()

    private suspend fun HttpResponse.ensureSucceeded(): HttpResponse {
        if (!status.isSuccess()) {
            throw WizardException("Request to ${call.request.url.encodedPath} failed with status ${status.value}: ${bodyAsText()}")
        }
        return this
    }
}
