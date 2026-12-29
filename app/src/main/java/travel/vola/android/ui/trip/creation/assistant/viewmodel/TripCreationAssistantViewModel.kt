package travel.vola.android.ui.trip.creation.assistant.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import travel.vola.android.common.ui.components.SearchResult
import travel.vola.android.di.factoryDependencies
import travel.vola.android.extensions.viewModelFactory
import travel.vola.android.extensions.zonedDateTime
import travel.vola.android.model.data.BasicInformation
import travel.vola.android.model.data.TripPreferences
import travel.vola.android.model.data.WizardAnswer
import travel.vola.android.model.data.WizardBasicInformation
import travel.vola.android.model.data.WizardParameters
import travel.vola.android.model.repository.GeographyAutoCompleteRepository
import travel.vola.android.model.repository.TripRepository
import travel.vola.android.model.repository.WizardRepository
import travel.vola.android.ui.home.HomeScreenDestination
import travel.vola.android.ui.trip.creation.assistant.composable.TripCreationAssistantDestination
import travel.vola.android.ui.trip.eventlist.composable.TripDetailsDestination
import java.time.ZonedDateTime

class TripCreationAssistantViewModel(
    private val navController: NavController,
    private val repository: WizardRepository,
    private val destinationAutoCompleteRepository: GeographyAutoCompleteRepository,
    private val tripRepository: TripRepository,
    private val tripId: String?,
    destinations: List<String>,
    startDate: String?,
    endDate: String?,
    private val logError: (String, Throwable) -> Unit = { message, error -> Log.w(TAG, message, error) },
) : ViewModel() {

    /**
     * One screen of the wizard. [request] is what was sent to the backend to produce it and
     * [interactionId] is the backend's answer, which the next page's request continues from.
     */
    private data class Page(
        val content: UiState,
        val request: Any? = null,
        val interactionId: String? = null,
    )

    /**
     * The pages generated so far and which one is showing. Pages ahead of it are kept, so that
     * going back and forward without changing anything doesn't generate them again.
     */
    private data class Wizard(
        val pages: List<Page>,
        val index: Int = 0,
        val generating: Boolean = false,
        // Set when generating failed: tries the same thing again.
        val retry: (() -> Unit)? = null,
    ) {
        val page get() = pages[index]

        val visible: UiState
            get() = when {
                generating -> UiState.Generating
                retry != null -> UiState.Error
                else -> page.content
            }

        fun replace(page: Page) = Wizard(pages.toMutableList().also { it[index] = page }, index)

        fun push(page: Page) = Wizard(pages.take(index + 1) + page, index + 1)

        inline fun <reified T : UiState> contentOfType(): T? =
            pages.take(index + 1).map { it.content }.filterIsInstance<T>().lastOrNull()
    }

    private val isNewTrip = tripId == null

    private val wizard = MutableStateFlow(
        Wizard(
            listOf(
                Page(
                    UiState.BasicInformation(
                        destinations = destinations,
                        startDate = startDate?.let { zonedDateTime(it) },
                        endDate = endDate?.let { zonedDateTime(it) },
                        fixedDates = startDate != null && endDate != null,
                        skipEnabled = isNewTrip,
                    ).validated(),
                ),
            ),
        ),
    )

    val uiState = wizard.map { it.visible }
        .stateIn(viewModelScope, SharingStarted.Eagerly, wizard.value.visible)

    private var generation: Job? = null

    // ---- Basic information ----

    fun onDestinationSearchTextChanged(query: CharSequence) {
        viewModelScope.launch {
            val results = destinationAutoCompleteRepository.autocomplete(query.toString())
            if (results.isEmpty()) return@launch
            edit<UiState.BasicInformation> { state ->
                state.copy(destinationSearchResults = results.map { SearchResult(it.name, it.address) })
            }
        }
    }

    fun onDestinationSearchResultSelected(index: Int) = edit<UiState.BasicInformation> { state ->
        val selected = state.destinationSearchResults[index]
        val name = listOf(selected.title, selected.subtitle).filter { it.isNotBlank() }.joinToString(", ")
        state.copy(destinations = state.destinations + name, destinationSearchResults = emptyList())
    }

    fun onDestinationClearTapped(index: Int) = edit<UiState.BasicInformation> { state ->
        state.copy(destinations = state.destinations.filterIndexed { i, _ -> i != index })
    }

    fun onFixedDatesSet(fixedDates: Boolean) = edit<UiState.BasicInformation> {
        it.copy(fixedDates = fixedDates)
    }

    fun onStartDateSet(date: ZonedDateTime) = edit<UiState.BasicInformation> {
        it.copy(startDate = date, endDate = it.endDate ?: date.plusDays(7))
    }

    fun onEndDateSet(date: ZonedDateTime) = edit<UiState.BasicInformation> {
        it.copy(endDate = date)
    }

    fun onGroupTypeSet(groupType: UiState.TravelGroupType) = edit<UiState.BasicInformation> {
        val fixedTravelers = when (groupType) {
            UiState.TravelGroupType.SOLO -> 1
            UiState.TravelGroupType.COUPLE -> 2
            else -> null
        }
        it.copy(
            groupType = groupType,
            travelers = fixedTravelers ?: it.travelers,
            travelersChangeEnabled = fixedTravelers == null,
        )
    }

    fun onTravelersSet(travelers: Int?) = edit<UiState.BasicInformation> {
        it.copy(travelers = travelers)
    }

    fun onBasicInformationNextTapped() {
        val request = current<UiState.BasicInformation>()?.asWizardRequest() ?: return
        advance(request) { optionsPage(request) }
    }

    // ---- Initial parameters ----

    fun onInitialParameterOptionTapped(index: Int, optionGroupType: UiState.OptionGroupType) =
        editOptions(optionGroupType) { options ->
            options.mapIndexed { i, option ->
                if (i == index) option.copy(isSelected = !option.isSelected) else option
            }
        }

    fun onInitialParametersOptionAdded(optionGroupType: UiState.OptionGroupType, option: String) =
        editOptions(optionGroupType) { it + UiState.Option(option, isSelected = true) }

    fun onInitialParametersAnythingElseUpdated(value: String) = edit<UiState.InitialParameters> {
        it.copy(anythingElse = value)
    }

    fun onInitialParametersNextTapped() {
        val request = current<UiState.InitialParameters>()?.asWizardParameters() ?: return
        val previousId = wizard.value.page.interactionId ?: return
        advance(request) { followUpPage(previousId, request) }
    }

    // ---- Follow-up questions ----

    fun onFollowUpQuestionOptionTapped(index: Int, question: UiState.FollowUpQuestion) =
        editAnswers(question) { answers ->
            answers.mapIndexed { i, answer -> answer.copy(isSelected = i == index) }
        }

    fun onFollowUpQuestionCustomAnswerAdded(answer: String, question: UiState.FollowUpQuestion) =
        editAnswers(question) { answers ->
            answers.map { it.copy(isSelected = false) } + UiState.Option(answer, isSelected = true)
        }

    fun onFollowUpQuestionsNextTapped() {
        val answers = current<UiState.InitialParametersFollowUp>()?.answers() ?: return
        if (isNewTrip) {
            val previousId = wizard.value.page.interactionId ?: return
            advance(answers) { itinerariesPage(previousId, answers) }
        } else {
            viewModelScope.launch { updateTrip() }
        }
    }

    // ---- Itineraries ----

    fun onItinerarySelected(itinerary: UiState.Itinerary?) = edit<UiState.HighLevelItineraryOptions> {
        it.copy(selected = itinerary)
    }

    /** Refines the selected itinerary. Should that fail, it stays as it was. */
    fun onConfirmationOptionSelected(option: String) {
        val content = current<UiState.HighLevelItineraryOptions>() ?: return
        val selected = content.selected ?: return
        val previousId = wizard.value.page.interactionId ?: return
        generate(retry = null) {
            val step = repository.refine(previousId, option, selected.asWizardItinerary())
            val refined = step.value.asUiItinerary()
            val itineraries = content.itineraries.map { if (it == selected) refined else it }
            wizard.update {
                it.replace(
                    it.page.copy(
                        content = content.copy(itineraries = itineraries, selected = refined),
                        interactionId = step.interactionId,
                    ),
                )
            }
        }
    }

    fun onCreateTripTapped(itinerary: UiState.Itinerary) {
        val preferences = tripPreferences() ?: return
        viewModelScope.launch {
            val id = tripRepository.addTrip(itinerary.name, itinerary.timedPlaces(), preferences)
            navController.navigate(TripDetailsDestination.getRoute(id)) {
                popUpTo(HomeScreenDestination.ROUTE)
            }
        }
    }

    // ---- Navigation ----

    fun onSkipTapped() {
        viewModelScope.launch {
            val id = tripId ?: tripRepository.addTrip()
            navController.navigate(TripDetailsDestination.getRoute(id))
        }
    }

    fun onRetryTapped() {
        wizard.value.retry?.invoke()
    }

    fun onNavigateBack() {
        val state = wizard.value
        when {
            state.generating || state.retry != null -> {
                generation?.cancel()
                wizard.value = state.copy(generating = false, retry = null)
            }

            state.index > 0 -> wizard.value = state.copy(index = state.index - 1)

            else -> {
                setResult(TripCreationAssistantDestination.FinishedStatus.CANCELLED)
                navController.popBackStack()
            }
        }
    }

    // ---- Generating pages ----

    private suspend fun optionsPage(request: WizardBasicInformation): Page {
        val previous = tripId?.let { tripRepository.findTripById(it).firstOrNull() }
            ?.preferences?.initialParameters
        val step = repository.options(request)
        val content = UiState.InitialParameters(
            optionGroups = step.value.asOptionGroups(previous),
            ctaType = ctaType,
            skipEnabled = isNewTrip,
        )
        return Page(content.validated(), interactionId = step.interactionId)
    }

    /** With nothing to ask, the wizard moves straight on to what would follow the questions. */
    private suspend fun followUpPage(previousId: String, request: WizardParameters): Page {
        val step = repository.followUp(previousId, request)
        return when {
            step.value.isNotEmpty() -> Page(
                UiState.InitialParametersFollowUp(
                    questions = step.value.map { it.asUiQuestion() },
                    ctaType = ctaType,
                    skipEnabled = isNewTrip,
                ),
                interactionId = step.interactionId,
            )

            isNewTrip -> itinerariesPage(step.interactionId, emptyList())

            else -> {
                updateTrip()
                Page(UiState.Generating)
            }
        }
    }

    private suspend fun itinerariesPage(previousId: String, request: List<WizardAnswer>): Page {
        val step = repository.itineraries(previousId, request)
        val content = UiState.HighLevelItineraryOptions(
            itineraries = step.value.itineraries.map { it.asUiItinerary() },
            skipEnabled = isNewTrip,
        )
        return Page(content, interactionId = step.interactionId)
    }

    /**
     * Moves to the page answering [request]. The page already ahead is reused if the request is
     * the same as the one that produced it; otherwise [create] generates a new one.
     */
    private fun advance(request: Any, create: suspend () -> Page) {
        val state = wizard.value
        if (state.pages.getOrNull(state.index + 1)?.request == request) {
            wizard.value = state.copy(index = state.index + 1)
            return
        }
        generate(retry = { advance(request, create) }) {
            val page = create().copy(request = request)
            wizard.update { it.push(page) }
        }
    }

    /**
     * Shows the loading screen while [block] runs. If it fails, shows the error screen when there
     * is a [retry], and the current page again when there isn't.
     */
    private fun generate(retry: (() -> Unit)?, block: suspend () -> Unit) {
        wizard.update { it.copy(generating = true, retry = null) }
        generation = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logError("Wizard step failed", e)
                wizard.update { it.copy(generating = false, retry = retry) }
            }
        }
    }

    // ---- Editing the current page ----

    private inline fun <reified T : UiState> current(): T? = wizard.value.visible as? T

    private inline fun <reified T : UiState> edit(crossinline change: (T) -> T) {
        wizard.update { state ->
            val content = state.visible as? T ?: return@update state
            state.replace(state.page.copy(content = change(content).validated()))
        }
    }

    private fun editOptions(
        type: UiState.OptionGroupType,
        change: (List<UiState.Option>) -> List<UiState.Option>,
    ) = edit<UiState.InitialParameters> { state ->
        state.copy(
            optionGroups = state.optionGroups.map {
                if (it.type == type) it.copy(options = change(it.options)) else it
            },
        )
    }

    private fun editAnswers(
        question: UiState.FollowUpQuestion,
        change: (List<UiState.Option>) -> List<UiState.Option>,
    ) = edit<UiState.InitialParametersFollowUp> { state ->
        state.copy(
            questions = state.questions.map {
                if (it == question) it.copy(answers = change(it.answers)) else it
            },
        )
    }

    // ---- Saving ----

    private val ctaType get() = if (isNewTrip) UiState.CTAType.NEXT else UiState.CTAType.UPDATE

    /** What the pages up to the current one say about the trip. */
    private fun tripPreferences(): TripPreferences? {
        val state = wizard.value
        val basicInformation = state.contentOfType<UiState.BasicInformation>() ?: return null
        val parameters = state.contentOfType<UiState.InitialParameters>() ?: return null
        return TripPreferences(
            basicInformation = BasicInformation(
                groupType = basicInformation.groupType.asGroupType(),
                travelers = basicInformation.travelers ?: 1,
            ),
            initialParameters = parameters.asWizardParameters().asTripParameters(),
            questionsAnswers = state.contentOfType<UiState.InitialParametersFollowUp>()
                ?.answers().orEmpty()
                .map { it.asAnsweredQuestion() },
        )
    }

    private suspend fun updateTrip() {
        val id = tripId ?: return
        val preferences = tripPreferences() ?: return
        tripRepository.updateTripPreferences(id, preferences)
        setResult(TripCreationAssistantDestination.FinishedStatus.COMPLETED)
        navController.popBackStack()
    }

    private fun setResult(result: TripCreationAssistantDestination.FinishedStatus) {
        navController.previousBackStackEntry?.savedStateHandle?.set(
            TripCreationAssistantDestination.RESULT_KEY_FINISHED_STATUS,
            result,
        )
    }

    private companion object {
        const val TAG = "TripCreationAssistant"
    }

    class Factory(
        private val tripId: String?,
        private val destinations: List<String>,
        private val startDate: String?,
        private val endDate: String?,
    ) : ViewModelProvider.Factory by viewModelFactory(initializer = {
        TripCreationAssistantViewModel(
            factoryDependencies.navController,
            factoryDependencies.wizardRepository,
            GeographyAutoCompleteRepository(),
            factoryDependencies.tripRepository,
            tripId,
            destinations,
            startDate,
            endDate,
        )
    })
}
