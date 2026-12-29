package travel.vola.android.ui.trip.viewmodel

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import travel.vola.android.model.repository.TripRepository
import java.time.LocalDate

/**
 * The trip's suggested sections. The backend makes and keeps them, and they reach the screen with
 * the rest of the trip; this only asks, and says which days are being waited for. A request that
 * fails leaves things as they were.
 */
class SuggestionsUseCase(
    private val tripId: String,
    private val repository: TripRepository,
    private val logError: (String, Throwable) -> Unit = { message, error -> Log.w(TAG, message, error) },
) {

    private val _generatingDates = MutableStateFlow<Set<LocalDate>>(emptySet())
    val generatingDates = _generatingDates.asStateFlow()

    /** Dates already being waited for are not asked about again. */
    suspend fun generate(dates: List<LocalDate>) {
        val wanted = (dates - generatingDates.value).take(MAX_DATES)
        if (wanted.isEmpty()) return
        _generatingDates.update { it + wanted }
        try {
            attempt("Generating suggestions") { repository.generateSuggestions(tripId, wanted) }
        } finally {
            _generatingDates.update { it - wanted.toSet() }
        }
    }

    suspend fun confirm(sectionId: String) = attempt("Confirming a suggestion") {
        repository.confirmSuggestion(tripId, sectionId)
    }

    suspend fun dismiss(sectionId: String) = attempt("Dismissing a suggestion") {
        repository.dismissSuggestion(tripId, sectionId)
    }

    private suspend fun attempt(what: String, command: suspend () -> Unit) {
        try {
            command()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("$what failed", e)
        }
    }

    private companion object {
        const val TAG = "Suggestions"

        /** The most the backend takes in one request. */
        const val MAX_DATES = 31
    }
}
