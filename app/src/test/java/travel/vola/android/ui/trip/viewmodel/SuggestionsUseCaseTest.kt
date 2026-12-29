package travel.vola.android.ui.trip.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import travel.vola.android.model.repository.TripCommandException
import travel.vola.android.model.repository.TripRepository
import java.time.LocalDate

class SuggestionsUseCaseTest {

    private val day = LocalDate.of(2024, 5, 12)
    private val errors = mutableListOf<Throwable>()

    private fun subject(repository: TripRepository) =
        SuggestionsUseCase("trip", repository) { _, error -> errors += error }

    @Test
    fun `dates are waited for until the backend answers, and asked for once`() = runTest {
        val answer = CompletableDeferred<Unit>()
        val repository = mock<TripRepository> {
            onBlocking { generateSuggestions(any(), any()) } doSuspendableAnswer { answer.await() }
        }
        val subject = subject(repository)

        val request = launch(UnconfinedTestDispatcher(testScheduler)) { subject.generate(listOf(day)) }
        subject.generate(listOf(day))

        assertThat(subject.generatingDates.value).containsExactly(day)
        answer.complete(Unit)
        request.join()
        assertThat(subject.generatingDates.value).isEmpty()
        verify(repository, times(1)).generateSuggestions("trip", listOf(day))
    }

    @Test
    fun `no more dates are asked for than the backend takes`() = runTest {
        val repository = mock<TripRepository>()
        val dates = (0L until 40).map { day.plusDays(it) }

        subject(repository).generate(dates)

        verify(repository).generateSuggestions("trip", dates.take(31))
    }

    @Test
    fun `a failure stops the waiting and is logged`() = runTest {
        val repository = mock<TripRepository> {
            onBlocking { generateSuggestions(any(), any()) } doAnswer { throw TripCommandException("nope") }
        }
        val subject = subject(repository)

        subject.generate(listOf(day))

        assertThat(subject.generatingDates.value).isEmpty()
        assertThat(errors).hasSize(1)
    }
}
