package travel.vola.android.model.firebase

import com.google.firebase.firestore.Exclude
import java.util.UUID

sealed interface FirebaseData {
    data class Trip(
        @Exclude val id: String = "",
        val ownerId: String? = null,
        val name: String? = null,
        val coverImage: String? = null,
        val preferences: TripPreferences? = null,
        val flights: List<Flight> = emptyList(),
        val lodgings: List<Lodging> = emptyList(),
        val places: List<TimedPlace> = emptyList(),
        val restaurants: List<RestaurantReservation> = emptyList(),
        val flexibleSections: List<FlexibleDaySection> = emptyList(),
        val itinerary: Itinerary? = null,
        val suggestedSections: List<FlexibleDaySection> = emptyList(),
    ) : FirebaseData

    data class Flight(
        val id: String = UUID.randomUUID().toString(),
        val segments: List<FlightSegment> = emptyList(),
        val price: Double? = null,
    ) : FirebaseData

    data class FlightSegment(
        val airportFrom: Airport? = null,
        val departure: String = "",
        val airportTo: Airport? = null,
        val arrival: String = "",
        val cityFrom: Place? = null,
        val cityTo: Place? = null,
    ) : FirebaseData

    data class Airport(
        val iata: String? = null,
        val name: String? = null,
        val timezone: String? = null,
        val city: Place? = null,
    )

    data class Lodging(
        val id: String = UUID.randomUUID().toString(),
        val name: String? = null,
        val address: String? = null,
        val latitude: Double = 0.0,
        val longitude: Double = 0.0,
        val city: Place? = null,
        val checkIn: String? = null,
        val checkout: String? = null,
    ) : FirebaseData

    data class Place(
        val id: String = "",
        val name: String = "",
        val address: String = "",
        val latitude: Double = 0.0,
        val longitude: Double = 0.0,
        val timeZone: String = "",
        val coverImage: String? = null,
        val externalId: String = "",
        val source: String = "",
    )

    data class TimedPlace(
        val id: String = "",
        val place: Place = Place(),
        val time: String? = null,
        val hasTime: Boolean = false,
        val endTime: String? = null,
        val hasEndTime: Boolean = false,
        val city: Place? = null,
    )

    data class RestaurantReservation(
        val id: String = "",
        val time: String? = null,
        val place: Place = Place(),
        val city: Place? = null,
    )

    // Written by the backend (travel-node's buildItinerary) whenever the trip
    // changes; the app only reads it. Dates are "YYYY-MM-DD", timestamps ISO
    // offset date-times. Types are strings so a value added later reads as
    // "unknown" instead of failing the whole document.
    data class Itinerary(
        val version: Int = 0,
        val legs: List<ItineraryLeg> = emptyList(),
    )

    data class ItineraryLeg(
        val id: String = "",
        val type: String = "",
        val title: String = "",
        val startDate: String = "",
        val endDate: String = "",
        val thumbnailUrl: String? = null,
        val place: Place? = null,
        val entityRef: EntityRef? = null,
        val days: List<ItineraryDay> = emptyList(),
    )

    data class ItineraryDay(
        val date: String = "",
        val events: List<ItineraryEvent> = emptyList(),
    )

    data class ItineraryEvent(
        val id: String = "",
        val type: String = "",
        val entityRef: EntityRef? = null,
        val timestamp: String? = null,
        val endDate: String? = null,
    )

    data class EntityRef(
        val type: String = "",
        val id: String = "",
        val segmentIndex: Int? = null,
    )

    /** The values of [ItineraryLeg.type]. */
    object LegTypes {
        const val PLACE = "place"
        const val TRANSIT = "transit"
    }

    /** The values of [ItineraryEvent.type]. */
    object EventTypes {
        const val FLIGHT_DEPARTURE = "flightDeparture"
        const val FLIGHT_ARRIVAL = "flightArrival"
        const val LODGING_CHECK_IN = "lodgingCheckIn"
        const val LODGING_CHECK_OUT = "lodgingCheckOut"
        const val TIMED_PLACE = "timedPlace"
        const val RESTAURANT = "restaurant"
        const val FLEXIBLE_SECTION = "flexibleSection"
        const val EMPTY_DAY = "emptyDay"
        const val EMPTY_DATE_RANGE = "emptyDateRange"
        const val SUGGESTED_SECTION = "suggestedSection"
    }

    /** The values of [EntityRef.type]. */
    object EntityTypes {
        const val FLIGHT = "flight"
        const val LODGING = "lodging"
        const val PLACE = "place"
        const val RESTAURANT = "restaurant"
        const val FLEXIBLE_SECTION = "flexibleSection"
        const val SUGGESTED_SECTION = "suggestedSection"
    }

    data class TripPreferences(
        val basicInformation: BasicInformation = BasicInformation(),
        val initialParameters: TripParameters = TripParameters(),
        val questionsAnswers: List<AnsweredQuestion> = emptyList(),
    )

    data class BasicInformation(
        val groupType: GroupType = GroupType.SOLO,
        val travelers: Int = 0,
    )

    enum class GroupType {
        SOLO,
        FAMILY,
        FRIENDS,
        COWORKERS,
        COUPLE,
    }

    data class TripParameters(
        val occasions: List<String> = emptyList(),
        val interests: List<String> = emptyList(),
        val vibe: List<String> = emptyList(),
        val focus: List<String> = emptyList(),
        val mustHave: List<String> = emptyList(),
        val duration: List<String> = emptyList(),
        val anythingElse: String = "",
    )

    data class AnsweredQuestion(
        val question: String = "",
        val answer: String = "",
    )

    data class FlexibleDaySection(
        val id: String = "",
        val name: String = "",
        val date: String = "",
        val city: Place = Place(),
        val categories: List<FlexibleSectionCategory> = emptyList(),
    )

    data class FlexibleSectionCategory(
        val name: String = "",
        val items: List<FlexibleSectionItem> = emptyList(),
    )

    data class FlexibleSectionItem(
        val id: String = "",
        val place: Place = Place(),
        val note: String = "",
    )
}
