package travel.vola.android.model.network

import kotlinx.serialization.Serializable

interface ApiResponse {
    @Serializable
    data class AirportAutoComplete(
        val data: List<ApiData.AirportSearchResult>,
    )

    @Serializable
    data class PlaceAutoComplete(
        val results: List<ApiData.SimplePlace>,
    )

    @Serializable
    data class CityAutoComplete(
        val data: List<ApiData.Place>,
    )

    @Serializable
    data class PlaceDetails(
        val place: ApiData.Place,
        val city: ApiData.Place?,
    )

    @Serializable
    data class LodgingSearch(
        val hotels: List<ApiData.LodgingSearchResult>,
    )

    // Each step of the wizard's AI also returns the interaction the next step continues from.
    @Serializable
    data class WizardOptions(
        val interactionId: String,
        val options: ApiData.WizardOptions,
    )

    @Serializable
    data class WizardFollowUp(
        val interactionId: String,
        val questions: List<ApiData.WizardQuestion>,
    )

    @Serializable
    data class WizardItineraries(
        val interactionId: String,
        val planningLogic: String,
        val itineraries: List<ApiData.WizardItinerary>,
    )

    @Serializable
    data class WizardRefinement(
        val interactionId: String,
        val itinerary: ApiData.WizardItinerary,
    )
}

interface ApiData {

    @Serializable
    data class Airport(
        val iata: String,
        val name: String,
        val timezone: String,
        val city: Place,
    )

    @Serializable
    data class AirportSearchResult(
        val iata: String,
        val name: String,
        val location: String,
    )

    @Serializable
    data class Place(
        val id: String,
        val name: String,
        val address: String,
        val latitude: Double,
        val longitude: Double,
        val timezone: String,
        val coverImage: String?,
        val city: Place?,
        val externalId: String,
        val source: String,
    )

    @Serializable
    data class SimplePlace(
        val id: String,
        val name: String,
        val address: String?,
    )

    @Serializable
    data class LodgingSearchResult(
        val id: String,
        val name: String,
        val coverImage: String,
        val address: String,
        val rating: Double,
        val reviewCount: Int,
        val stars: Int,
        val price: Double,
        val totalPrice: Double,
        val latitude: Double,
        val longitude: Double,
    )

    @Serializable
    data class LodgingDetails(
        val id: String,
        val name: String,
        val coverImage: String,
        val address: String,
        val rating: Double,
        val reviewCount: Int,
        val stars: Int,
        val price: Double,
        val totalPrice: Double,
        val latitude: Double,
        val longitude: Double,
        val photos: List<String>,
        val rooms: List<LodgingOffer>,
        val description: String?,
        val reviewsUrl: String,
        val reviewsSource: String,
        val reviews: List<LodgingReview>,
        val city: Place?,
    )

    @Serializable
    data class LodgingOffer(
        val photos: List<String>,
        val name: String,
        val features: LodgingOfferFeatures,
        val price: Double,
        val totalPrice: Double,
        val bookingUrl: String,
        val bookingAgency: String,
    )

    @Serializable
    data class LodgingOfferFeatures(
        val breakfast: Boolean,
        val refundable: Boolean,
        val prePayment: Boolean,
        val allInclusive: Boolean,
    )

    @Serializable
    data class LodgingReview(
        val rating: Double,
        val ratingImageUrl: String,
        val reviewTime: String,
        val travelDate: String,
        val avatarUrl: String?,
        val userName: String,
        val userLocation: String?,
        val title: String,
        val text: String,
    )

    // The wizard's AI endpoints (travel-node's api/ai/). Dates are YYYY-MM-DD.
    @Serializable
    data class WizardBasicInformation(
        val groupType: String,
        val travelers: Int,
        val destinations: List<String>,
        val startDate: String,
        val endDate: String,
        val fixedDates: Boolean,
    )

    @Serializable
    data class WizardOptionsRequest(val basicInformation: WizardBasicInformation)

    @Serializable
    data class WizardOptions(
        val occasions: List<String>,
        val interests: List<String>,
        val vibe: List<String>,
        val focus: List<String>,
        val mustHave: List<String>,
        val duration: List<String>,
    )

    @Serializable
    data class WizardParameters(
        val occasions: List<String>,
        val interests: List<String>,
        val vibe: List<String>,
        val focus: List<String>,
        val mustHave: List<String>,
        val duration: List<String>,
        val anythingElse: String,
    )

    @Serializable
    data class WizardFollowUpRequest(
        val interactionId: String,
        val parameters: WizardParameters,
    )

    @Serializable
    data class WizardQuestion(
        val parameterSelections: List<String>,
        val question: String,
        val answers: List<String>,
    )

    @Serializable
    data class WizardAnswer(val question: String, val answer: String)

    @Serializable
    data class WizardItinerariesRequest(
        val interactionId: String,
        val answers: List<WizardAnswer>,
    )

    @Serializable
    data class WizardCity(
        val name: String,
        val searchQuery: String,
        val startDate: String,
        val endDate: String,
        // Only in responses: the place the backend resolved the city to.
        val place: Place? = null,
    )

    @Serializable
    data class WizardItinerary(
        val name: String,
        val description: String,
        val startDate: String,
        val endDate: String,
        val cities: List<WizardCity>,
        val predictedChanges: List<String>,
    )

    @Serializable
    data class WizardRefinementRequest(
        val interactionId: String,
        val feedback: String,
        val itinerary: WizardItinerary,
    )
}
