package travel.vola.android.model.network

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import travel.vola.android.model.data.GroupType
import travel.vola.android.model.data.WizardBasicInformation
import travel.vola.android.model.data.WizardCity
import travel.vola.android.model.data.WizardItinerary
import travel.vola.android.model.data.WizardParameters
import java.time.LocalDate

class WizardParsersTest {

    private val apiItinerary = ApiData.WizardItinerary(
        name = "Portugal",
        description = "d",
        startDate = "2025-06-01",
        endDate = "2025-06-08",
        cities = listOf(
            ApiData.WizardCity("Lisbon", "Lisbon, Portugal", "2025-06-01", "2025-06-04"),
        ),
        predictedChanges = listOf("a", "b", "c"),
    )

    @Test
    fun `basic information is sent with ISO dates and the group type name`() {
        val result = WizardBasicInformation(
            destinations = listOf("Portugal"),
            startDate = LocalDate.of(2025, 6, 1),
            endDate = LocalDate.of(2025, 6, 8),
            fixedDates = true,
            groupType = GroupType.COUPLE,
            travelers = 2,
        ).toApiDataModel()
        assertThat(result).isEqualTo(
            ApiData.WizardBasicInformation("COUPLE", 2, listOf("Portugal"), "2025-06-01", "2025-06-08", true),
        )
    }

    @Test
    fun `parameters keep every group and the free text`() {
        val result = WizardParameters(
            listOf("Vacation"),
            listOf("Food"),
            listOf("Relaxed"),
            listOf("Culture"),
            listOf("Wine"),
            listOf("1 week"),
            "none",
        ).toApiDataModel()
        assertThat(result.mustHave).containsExactly("Wine")
        assertThat(result.anythingElse).isEqualTo("none")
    }

    @Test
    fun `an options response keeps the interaction to continue from`() {
        val step = ApiResponse.WizardOptions(
            "int-1",
            ApiData.WizardOptions(listOf("Vacation"), listOf("Food"), listOf("Relaxed"), listOf("Culture"), listOf("Wine"), listOf("1 week")),
        ).toAppDataModel()
        assertThat(step.interactionId).isEqualTo("int-1")
        assertThat(step.value.mustHave).containsExactly("Wine")
    }

    @Test
    fun `a follow up response maps its questions`() {
        val step = ApiResponse.WizardFollowUp(
            "int-2",
            listOf(ApiData.WizardQuestion(listOf("Food"), "Street food?", listOf("Yes", "No"))),
        ).toAppDataModel()
        assertThat(step.interactionId).isEqualTo("int-2")
        assertThat(step.value.single().answers).containsExactly("Yes", "No")
    }

    @Test
    fun `itineraries parse their dates and leave a city without a place`() {
        val step = ApiResponse.WizardItineraries("int-3", "Logic", listOf(apiItinerary)).toAppDataModel()
        val itinerary = step.value.itineraries.single()
        assertThat(itinerary.startDate).isEqualTo(LocalDate.of(2025, 6, 1))
        assertThat(itinerary.cities.single().endDate).isEqualTo(LocalDate.of(2025, 6, 4))
        assertThat(itinerary.cities.single().place).isNull()
        assertThat(step.value.planningLogic).isEqualTo("Logic")
    }

    @Test
    fun `an itinerary sent for refinement has ISO dates and no places`() {
        val result = WizardItinerary(
            "Portugal",
            "d",
            LocalDate.of(2025, 6, 1),
            LocalDate.of(2025, 6, 8),
            listOf(WizardCity("Lisbon", "Lisbon, Portugal", LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 4), place = null)),
            listOf("a", "b", "c"),
        ).toApiDataModel()
        assertThat(result.startDate).isEqualTo("2025-06-01")
        assertThat(result.cities.single()).isEqualTo(ApiData.WizardCity("Lisbon", "Lisbon, Portugal", "2025-06-01", "2025-06-04"))
    }

    @Test
    fun `a refinement response maps the revised itinerary`() {
        val step = ApiResponse.WizardRefinement("int-4", apiItinerary).toAppDataModel()
        assertThat(step.interactionId).isEqualTo("int-4")
        assertThat(step.value.name).isEqualTo("Portugal")
    }
}
