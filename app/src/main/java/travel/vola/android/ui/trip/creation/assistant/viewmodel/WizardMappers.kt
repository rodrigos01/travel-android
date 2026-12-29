package travel.vola.android.ui.trip.creation.assistant.viewmodel

import travel.vola.android.model.data.AnsweredQuestion
import travel.vola.android.model.data.GroupType
import travel.vola.android.model.data.TimedPlace
import travel.vola.android.model.data.TripParameters
import travel.vola.android.model.data.WizardAnswer
import travel.vola.android.model.data.WizardBasicInformation
import travel.vola.android.model.data.WizardCity
import travel.vola.android.model.data.WizardItinerary
import travel.vola.android.model.data.WizardOptions
import travel.vola.android.model.data.WizardParameters
import travel.vola.android.model.data.WizardQuestion
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

// Conversions between what the wizard shows and what it exchanges with the backend and the trip.

/** The page with its "next" button enabled when what's on it is complete. */
internal fun UiState.validated(): UiState = when (this) {
    is UiState.BasicInformation -> copy(nextButtonEnabled = asWizardRequest() != null)
    is UiState.InitialParameters -> copy(
        ctaEnabled = optionGroups.all { group -> group.options.any { it.isSelected } },
    )

    is UiState.InitialParametersFollowUp -> copy(
        ctaEnabled = questions.all { question -> question.answers.any { it.isSelected } },
    )

    else -> this
}

/** Null while the basic information is incomplete or inconsistent. */
internal fun UiState.BasicInformation.asWizardRequest(): WizardBasicInformation? {
    if (destinations.isEmpty() || startDate == null || endDate == null || endDate <= startDate) return null
    if (travelers == null || travelers <= 0) return null
    return WizardBasicInformation(
        destinations = destinations,
        startDate = startDate.toLocalDate(),
        endDate = endDate.toLocalDate(),
        fixedDates = fixedDates,
        groupType = groupType.asGroupType(),
        travelers = travelers,
    )
}

internal fun UiState.TravelGroupType.asGroupType() = when (this) {
    UiState.TravelGroupType.SOLO -> GroupType.SOLO
    UiState.TravelGroupType.COUPLE -> GroupType.COUPLE
    UiState.TravelGroupType.FAMILY -> GroupType.FAMILY
    UiState.TravelGroupType.FRIENDS -> GroupType.FRIENDS
    UiState.TravelGroupType.COWORKERS -> GroupType.COWORKERS
}

/** A group per type, with what the trip already had selected listed first. */
internal fun WizardOptions.asOptionGroups(previous: TripParameters?) =
    UiState.OptionGroupType.entries.map { type ->
        val selected = previous?.of(type).orEmpty()
        UiState.OptionGroup(
            type,
            selected.map { UiState.Option(it, isSelected = true) } +
                (of(type) - selected.toSet()).map { UiState.Option(it) },
        )
    }

private fun WizardOptions.of(type: UiState.OptionGroupType) = when (type) {
    UiState.OptionGroupType.OCCASIONS -> occasions
    UiState.OptionGroupType.INTERESTS -> interests
    UiState.OptionGroupType.VIBE -> vibe
    UiState.OptionGroupType.FOCUS -> focus
    UiState.OptionGroupType.DURATION -> duration
    UiState.OptionGroupType.MUST_HAVE -> mustHave
}

private fun TripParameters.of(type: UiState.OptionGroupType) = when (type) {
    UiState.OptionGroupType.OCCASIONS -> occasions
    UiState.OptionGroupType.INTERESTS -> interests
    UiState.OptionGroupType.VIBE -> vibe
    UiState.OptionGroupType.FOCUS -> focus
    UiState.OptionGroupType.DURATION -> duration
    UiState.OptionGroupType.MUST_HAVE -> mustHave
}

private fun UiState.InitialParameters.selected(type: UiState.OptionGroupType) =
    optionGroups.filter { it.type == type }
        .flatMap { it.options }
        .filter { it.isSelected }
        .map { it.option }

internal fun UiState.InitialParameters.asWizardParameters() = WizardParameters(
    occasions = selected(UiState.OptionGroupType.OCCASIONS),
    interests = selected(UiState.OptionGroupType.INTERESTS),
    vibe = selected(UiState.OptionGroupType.VIBE),
    focus = selected(UiState.OptionGroupType.FOCUS),
    duration = selected(UiState.OptionGroupType.DURATION),
    mustHave = selected(UiState.OptionGroupType.MUST_HAVE),
    anythingElse = anythingElse,
)

internal fun WizardParameters.asTripParameters() = TripParameters(
    occasions = occasions,
    interests = interests,
    vibe = vibe,
    focus = focus,
    mustHave = mustHave,
    duration = duration,
    anythingElse = anythingElse,
)

internal fun WizardQuestion.asUiQuestion() = UiState.FollowUpQuestion(
    choices = parameterSelections,
    question = question,
    answers = answers.map { UiState.Option(it) },
)

internal fun UiState.InitialParametersFollowUp.answers() = questions.mapNotNull { question ->
    question.answers.firstOrNull { it.isSelected }
        ?.let { WizardAnswer(question.question, it.option) }
}

internal fun WizardAnswer.asAnsweredQuestion() = AnsweredQuestion(question, answer)

internal fun WizardItinerary.asUiItinerary() = UiState.Itinerary(
    name = name,
    description = description,
    startDate = startDate.asStartOfDay(),
    endDate = endDate.asStartOfDay(),
    cities = cities.map {
        UiState.ItineraryCity(
            name = it.name,
            startDate = it.startDate.asStartOfDay(),
            endDate = it.endDate.asStartOfDay(),
            place = it.place,
        )
    },
    predictedChanges = predictedChanges.map { UiState.Option(it) },
)

internal fun UiState.Itinerary.asWizardItinerary() = WizardItinerary(
    name = name,
    description = description,
    startDate = startDate.toLocalDate(),
    endDate = endDate.toLocalDate(),
    cities = cities.map {
        WizardCity(
            name = it.name,
            searchQuery = it.place?.let { place -> "${place.name}, ${place.address}" } ?: it.name,
            startDate = it.startDate.toLocalDate(),
            endDate = it.endDate.toLocalDate(),
            place = it.place,
        )
    },
    predictedChanges = predictedChanges.map { it.option },
)

/** The trip's places: one stay per city the backend found. */
internal fun UiState.Itinerary.timedPlaces() = cities.mapNotNull { city ->
    city.place?.let { place ->
        TimedPlace(
            id = city.name,
            startDateTime = city.startDate,
            hasStartTime = true,
            endDateTime = city.endDate,
            hasEndTime = true,
            place = place,
            city = place,
        )
    }
}

private fun LocalDate.asStartOfDay(): ZonedDateTime = atStartOfDay(ZoneId.systemDefault())
