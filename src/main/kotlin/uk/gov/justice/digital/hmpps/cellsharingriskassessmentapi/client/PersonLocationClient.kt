package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.client

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.bodyToMono
import reactor.core.publisher.Flux
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Reads arrivals into a prison from the Person Location API. Used to build the "recent arrivals" worklist.
 *
 * The system client needs ROLE_PERSON_LOCATION__PRISON_ARRIVALS_RO. The list cannot be built without the
 * arrivals, so failures are passed on.
 */
@Component
class PersonLocationClient(
  @param:Qualifier("personLocationWebClient") private val webClient: WebClient,
) {
  /**
   * Everyone who arrived at [prisonId] on any of [dates], including returns from court and temporary absence,
   * and people who have since left. The API answers for one day at a time, so the days are requested together.
   */
  fun getArrivals(prisonId: String, dates: List<LocalDate>): List<PersonLocationArrival> = Flux.fromIterable(dates)
    .flatMap({ date -> getArrivalsOn(prisonId, date) }, MAX_CONCURRENT_REQUESTS)
    .collectList()
    .block()
    .orEmpty()
    .flatMap { it.arrivals }

  private fun getArrivalsOn(prisonId: String, date: LocalDate) = webClient
    .get()
    .uri("/integrations/prisons/{prisonId}/arrivals?date={date}", prisonId, date)
    .retrieve()
    .bodyToMono<PersonLocationArrivals>()

  private companion object {
    private const val MAX_CONCURRENT_REQUESTS = 3
  }
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class PersonLocationArrivals(
  val arrivals: List<PersonLocationArrival>,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class PersonLocationArrival(
  val personIdentifier: String,
  /** Text rather than an enum, so that a type added by the API later does not fail the whole list. */
  val type: String,
  val arrivedAt: LocalDateTime,
)
