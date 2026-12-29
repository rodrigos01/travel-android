package travel.vola.android.ui.trip.creation.assistant.viewmodel

import androidx.navigation.NavController
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.stub
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import travel.vola.android.extensions.zonedDateTime
import travel.vola.android.model.data.AnsweredQuestion
import travel.vola.android.model.data.Place
import travel.vola.android.model.data.TimedPlace
import travel.vola.android.model.data.TripPreferences
import travel.vola.android.model.data.WizardAnswer
import travel.vola.android.model.data.WizardCity
import travel.vola.android.model.data.WizardItineraries
import travel.vola.android.model.data.WizardItinerary
import travel.vola.android.model.data.WizardOptions
import travel.vola.android.model.data.WizardQuestion
import travel.vola.android.model.data.WizardStep
import travel.vola.android.model.repository.GeographyAutoCompleteRepository
import travel.vola.android.model.repository.TripRepository
import travel.vola.android.model.repository.WizardException
import travel.vola.android.model.repository.WizardRepository
import travel.vola.android.test.UnconfinedDispatcherTestRule
import java.time.LocalDate
import java.util.TimeZone

class TripCreationAssistantViewModelTest {

    @get:Rule
    val rule = UnconfinedDispatcherTestRule()

    private val options = WizardOptions(
        occasions = listOf("Vacation", "Birthday"),
        interests = listOf("Food"),
        vibe = listOf("Relaxed"),
        focus = listOf("Culture"),
        mustHave = listOf("Wine"),
        duration = listOf("1 week"),
    )
    private val question = WizardQuestion(listOf("Food"), "Street food?", listOf("Yes", "No"))
    private val place = Place("p1", "Lisbon", "Portugal", 38.7, -9.1, null, "e1", TimeZone.getTimeZone("Europe/Lisbon"), "google")

    private fun itinerary(name: String) = WizardItinerary(
        name = name,
        description = "d",
        startDate = LocalDate.of(2025, 6, 1),
        endDate = LocalDate.of(2025, 6, 8),
        cities = listOf(
            WizardCity("Lisbon", "Lisbon, Portugal", LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 8), place),
        ),
        predictedChanges = listOf("a", "b", "c"),
    )

    private val wizard: WizardRepository = mock {
        onBlocking { options(any()) } doReturn WizardStep("int-1", options)
        onBlocking { followUp(any(), any()) } doReturn WizardStep("int-2", listOf(question))
        onBlocking { itineraries(any(), any()) } doReturn
            WizardStep("int-3", WizardItineraries("logic", listOf(itinerary("A"), itinerary("B"))))
        onBlocking { refine(any(), any(), any()) } doReturn WizardStep("int-4", itinerary("Refined"))
    }
    private val navController: NavController = mock()
    private val trips: TripRepository = mock {
        on { findTripById(any()) } doReturn flowOf(null)
        onBlocking { addTrip(any(), any(), any()) } doReturn "new-trip"
    }
    private val places: GeographyAutoCompleteRepository = mock()

    private fun TestScope.viewModel(tripId: String? = null): TripCreationAssistantViewModel {
        val viewModel = TripCreationAssistantViewModel(
            navController,
            wizard,
            places,
            trips,
            tripId,
            destinations = listOf("Portugal"),
            startDate = "2025-06-01T00:00:00+02:00",
            endDate = "2025-06-08T00:00:00+02:00",
            logError = { _, _ -> },
        )
        backgroundScope.launch(rule.dispatcher) { viewModel.uiState.collect {} }
        return viewModel
    }

    private inline fun <reified T : UiState> TripCreationAssistantViewModel.state(): T {
        val state = uiState.value
        assertThat(state).isInstanceOf(T::class.java)
        return state as T
    }

    private fun TripCreationAssistantViewModel.selectFirstOfEveryGroup() {
        UiState.OptionGroupType.entries.forEach { onInitialParameterOptionTapped(0, it) }
    }

    private fun TripCreationAssistantViewModel.goToFollowUp() {
        onBasicInformationNextTapped()
        selectFirstOfEveryGroup()
        onInitialParametersNextTapped()
    }

    private fun TripCreationAssistantViewModel.goToItineraries() {
        goToFollowUp()
        onFollowUpQuestionOptionTapped(1, state<UiState.InitialParametersFollowUp>().questions.single())
        onFollowUpQuestionsNextTapped()
    }

    @Test
    fun `prefilled basic information can move on`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        assertThat(subject.state<UiState.BasicInformation>().nextButtonEnabled).isTrue()
    }

    @Test
    fun `next is disabled while the dates are the wrong way round`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.onEndDateSet(zonedDateTime("2025-05-01T00:00:00+02:00"))
        assertThat(subject.state<UiState.BasicInformation>().nextButtonEnabled).isFalse()
    }

    @Test
    fun `parameters can move on once every group has a choice`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.onBasicInformationNextTapped()
        assertThat(subject.state<UiState.InitialParameters>().ctaEnabled).isFalse()
        subject.selectFirstOfEveryGroup()
        assertThat(subject.state<UiState.InitialParameters>().ctaEnabled).isTrue()
    }

    @Test
    fun `each step continues from the interaction of the one before`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.goToItineraries()

        verify(wizard).followUp(eq("int-1"), any())
        verify(wizard).itineraries("int-2", listOf(WizardAnswer("Street food?", "No")))
        assertThat(subject.state<UiState.HighLevelItineraryOptions>().itineraries.map { it.name })
            .containsExactly("A", "B")
    }

    @Test
    fun `without follow-up questions a new trip goes straight to the itineraries`() = runTest(rule.dispatcher) {
        wizard.stub { onBlocking { followUp(any(), any()) } doReturn WizardStep("int-2", emptyList()) }
        val subject = viewModel()
        subject.goToFollowUp()

        verify(wizard).itineraries("int-2", emptyList())
        subject.state<UiState.HighLevelItineraryOptions>()
    }

    @Test
    fun `without follow-up questions an existing trip is updated and closed`() = runTest(rule.dispatcher) {
        wizard.stub { onBlocking { followUp(any(), any()) } doReturn WizardStep("int-2", emptyList()) }
        val subject = viewModel(tripId = "trip-1")
        subject.goToFollowUp()

        val preferences = argumentCaptor<TripPreferences>()
        verify(trips).updateTripPreferences(eq("trip-1"), preferences.capture())
        assertThat(preferences.firstValue.initialParameters.occasions).containsExactly("Vacation")
        verify(navController).popBackStack()
        verify(wizard, never()).itineraries(any(), any())
    }

    @Test
    fun `answering the follow-up of an existing trip updates it`() = runTest(rule.dispatcher) {
        val subject = viewModel(tripId = "trip-1")
        subject.goToItineraries()

        val preferences = argumentCaptor<TripPreferences>()
        verify(trips).updateTripPreferences(eq("trip-1"), preferences.capture())
        assertThat(preferences.firstValue.questionsAnswers)
            .containsExactly(AnsweredQuestion("Street food?", "No"))
        verify(wizard, never()).itineraries(any(), any())
    }

    @Test
    fun `a failed step can be retried`() = runTest(rule.dispatcher) {
        wizard.stub { onBlocking { options(any()) } doAnswer { throw WizardException("nope") } }
        val subject = viewModel()
        subject.onBasicInformationNextTapped()
        subject.state<UiState.Error>()

        wizard.stub { onBlocking { options(any()) } doReturn WizardStep("int-1", options) }
        subject.onRetryTapped()
        subject.state<UiState.InitialParameters>()
    }

    @Test
    fun `going back from an error returns to the page it came from`() = runTest(rule.dispatcher) {
        wizard.stub { onBlocking { options(any()) } doAnswer { throw WizardException("nope") } }
        val subject = viewModel()
        subject.onBasicInformationNextTapped()
        subject.onNavigateBack()
        subject.state<UiState.BasicInformation>()
    }

    @Test
    fun `going back while generating cancels the step`() = runTest(rule.dispatcher) {
        wizard.stub { onBlocking { options(any()) } doSuspendableAnswer { awaitCancellation() } }
        val subject = viewModel()
        subject.onBasicInformationNextTapped()
        subject.state<UiState.Generating>()

        subject.onNavigateBack()
        subject.state<UiState.BasicInformation>()
    }

    @Test
    fun `going forward again without changes keeps the page and its choices`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.onBasicInformationNextTapped()
        subject.selectFirstOfEveryGroup()
        subject.onNavigateBack()
        subject.onBasicInformationNextTapped()

        assertThat(subject.state<UiState.InitialParameters>().ctaEnabled).isTrue()
        verify(wizard, times(1)).options(any())
    }

    @Test
    fun `changing an earlier answer regenerates what followed it`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.goToFollowUp()
        subject.onFollowUpQuestionOptionTapped(0, subject.state<UiState.InitialParametersFollowUp>().questions.single())
        subject.onNavigateBack()
        subject.onInitialParameterOptionTapped(1, UiState.OptionGroupType.OCCASIONS)
        subject.onInitialParametersNextTapped()

        verify(wizard, times(2)).followUp(eq("int-1"), any())
    }

    @Test
    fun `going back from the first page cancels the wizard`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.onNavigateBack()
        verify(navController).popBackStack()
    }

    @Test
    fun `refining replaces the selected itinerary and continues from the result`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.goToItineraries()
        subject.onItinerarySelected(subject.state<UiState.HighLevelItineraryOptions>().itineraries.first())
        subject.onConfirmationOptionSelected("More Porto")
        subject.onConfirmationOptionSelected("Less Porto")

        verify(wizard).refine(eq("int-3"), eq("More Porto"), any())
        verify(wizard).refine(eq("int-4"), eq("Less Porto"), any())
        val state = subject.state<UiState.HighLevelItineraryOptions>()
        assertThat(state.selected?.name).isEqualTo("Refined")
        assertThat(state.itineraries.map { it.name }).containsExactly("Refined", "B")
    }

    @Test
    fun `a failed refinement leaves the itinerary as it was`() = runTest(rule.dispatcher) {
        wizard.stub { onBlocking { refine(any(), any(), any()) } doAnswer { throw WizardException("nope") } }
        val subject = viewModel()
        subject.goToItineraries()
        subject.onItinerarySelected(subject.state<UiState.HighLevelItineraryOptions>().itineraries.first())
        subject.onConfirmationOptionSelected("More Porto")

        assertThat(subject.state<UiState.HighLevelItineraryOptions>().selected?.name).isEqualTo("A")
    }

    @Test
    fun `creating the trip saves its places and preferences`() = runTest(rule.dispatcher) {
        val subject = viewModel()
        subject.goToItineraries()
        subject.onCreateTripTapped(subject.state<UiState.HighLevelItineraryOptions>().itineraries.first())

        val saved = argumentCaptor<List<TimedPlace>>()
        val preferences = argumentCaptor<TripPreferences>()
        verify(trips).addTrip(eq("A"), saved.capture(), preferences.capture())
        assertThat(saved.firstValue.map { it.place }).containsExactly(place)
        assertThat(preferences.firstValue.initialParameters.mustHave).containsExactly("Wine")
        assertThat(preferences.firstValue.questionsAnswers).hasSize(1)
    }
}
