package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration

import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.matching
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration.wiremock.HmppsAuthApiExtension.Companion.hmppsAuth
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration.wiremock.PersonLocationApiExtension.Companion.personLocation
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration.wiremock.PersonLocationMockServer.ArrivalStub
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration.wiremock.PrisonerSearchApiExtension.Companion.prisonerSearch
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration.wiremock.PrisonerSearchMockServer.RollDetailStub

/**
 * The recent-arrivals screen (MAPA-219). The clock is fixed at 2023-12-05, so the default 3-day window
 * is the 3rd to the 5th of December.
 */
class CsraRecentArrivalsResourceTest : SqsIntegrationTestBase() {

  private val readRole = listOf("ROLE_CSRA_REVIEW__R")
  private val window = listOf("2023-12-05", "2023-12-04", "2023-12-03")

  @BeforeEach
  fun setUp() {
    hmppsAuth.stubGrantToken()
    // On the roll: A0001-A0008. A9999 is NOT on the roll (released). Names, dates of birth and
    // locations all come from here.
    prisonerSearch.stubGetPrisonRollWithDetail(
      "LEI",
      listOf(
        RollDetailStub("A0001", "Daniel", "Havers", "1972-02-03", "RECP"),
        RollDetailStub("A0002", "John", "Smith", "1975-03-18", "A-1-002"),
        RollDetailStub("A0003", "Rhys", "Calder", "1982-10-22", "C-2-005"),
        RollDetailStub("A0004", "Theo", "King", "1990-06-06", "B-1-045"),
        RollDetailStub("A0005", "Owen", "King", "1985-04-01", "D-3-011"),
        RollDetailStub("A0006", "Callum", "Reid", "1988-07-11", "A-2-020"),
        RollDetailStub("A0007", "Gareth", "Wynn", "1979-09-30", "RECP"),
        RollDetailStub("A0008", "Iain", "Hardwick", "1991-01-15", "E-1-001"),
      ),
    )
    personLocation.stubGetArrivals(
      "LEI",
      window,
      listOf(
        ArrivalStub("A0001", "ADMISSION", "2023-12-05T14:03:00"),
        ArrivalStub("A0002", "TRANSFER", "2023-12-04T13:01:00"),
        // Back from court - counts as an arrival in its own right
        ArrivalStub("A0003", "COURT_RETURN", "2023-12-05T12:05:00"),
        // Admitted on the 3rd, then back from court on the 5th: two arrivals on two days
        ArrivalStub("A0004", "ADMISSION", "2023-12-03T10:00:00"),
        ArrivalStub("A0004", "COURT_RETURN", "2023-12-05T09:00:00"),
        // Back from temporary absence
        ArrivalStub("A0005", "TAP_RETURN", "2023-12-05T11:00:00"),
        ArrivalStub("A0006", "TRANSFER", "2023-12-04T08:00:00"),
        // Back at the same prison after a transfer that did not go ahead
        ArrivalStub("A0007", "RETURN", "2023-12-04T07:00:00"),
        ArrivalStub("A0008", "TRANSFER", "2023-12-05T06:00:00"),
        // Not on the roll -> excluded
        ArrivalStub("A9999", "ADMISSION", "2023-12-05T08:00:00"),
      ),
    )
  }

  @Test
  fun `returns 401 without a token`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
      .exchange()
      .expectStatus().isUnauthorized
  }

  @Test
  fun `returns 403 with the wrong role`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
      .headers(setAuthorisation(roles = listOf("ROLE_SOMETHING_ELSE")))
      .exchange()
      .expectStatus().isForbidden
  }

  @Test
  fun `groups arrivals into a section per day, most recent day first`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=3")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(8)
      .jsonPath("$.fromDate").isEqualTo("2023-12-03")
      .jsonPath("$.toDate").isEqualTo("2023-12-05")
      .jsonPath("$.days.length()").isEqualTo(3)
      .jsonPath("$.days[0].date").isEqualTo("2023-12-05")
      .jsonPath("$.days[1].date").isEqualTo("2023-12-04")
      .jsonPath("$.days[2].date").isEqualTo("2023-12-03")
      // within a day, latest arrival first
      .jsonPath("$.days[0].arrivals.length()").isEqualTo(5)
      .jsonPath("$.days[0].arrivals[0].prisonerNumber").isEqualTo("A0001")
      .jsonPath("$.days[0].arrivals[1].prisonerNumber").isEqualTo("A0003")
      .jsonPath("$.days[0].arrivals[2].prisonerNumber").isEqualTo("A0005")
      .jsonPath("$.days[0].arrivals[3].prisonerNumber").isEqualTo("A0004")
      .jsonPath("$.days[0].arrivals[4].prisonerNumber").isEqualTo("A0008")
      .jsonPath("$.days[1].arrivals.length()").isEqualTo(3)
      .jsonPath("$.days[1].arrivals[0].prisonerNumber").isEqualTo("A0002")
      .jsonPath("$.days[2].arrivals.length()").isEqualTo(0)
  }

  @Test
  fun `takes the name, date of birth and current location from the roll`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=3")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.days[0].arrivals[0].prisonerNumber").isEqualTo("A0001")
      .jsonPath("$.days[0].arrivals[0].firstName").isEqualTo("Daniel")
      .jsonPath("$.days[0].arrivals[0].lastName").isEqualTo("Havers")
      .jsonPath("$.days[0].arrivals[0].dateOfBirth").isEqualTo("1972-02-03")
      .jsonPath("$.days[0].arrivals[0].arrivedAt").isEqualTo("2023-12-05T14:03:00")
      .jsonPath("$.days[0].arrivals[0].location").isEqualTo("RECP")
      // an earlier-day entry (not today's list) still takes the prisoner's current location from the roll
      .jsonPath("$.days[1].arrivals[0].prisonerNumber").isEqualTo("A0002")
      .jsonPath("$.days[1].arrivals[0].location").isEqualTo("A-1-002")
  }

  @Test
  fun `maps every arrival type`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=3")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.days[0].arrivals[0].arrivalType").isEqualTo("NEW_ADMISSION")
      .jsonPath("$.days[0].arrivals[1].arrivalType").isEqualTo("COURT_RETURN")
      .jsonPath("$.days[0].arrivals[2].arrivalType").isEqualTo("TEMPORARY_ABSENCE_RETURN")
      .jsonPath("$.days[0].arrivals[4].arrivalType").isEqualTo("TRANSFER_IN")
      .jsonPath("$.days[1].arrivals[0].prisonerNumber").isEqualTo("A0002")
      .jsonPath("$.days[1].arrivals[0].arrivalType").isEqualTo("TRANSFER_IN")
      .jsonPath("$.days[1].arrivals[1].prisonerNumber").isEqualTo("A0006")
      .jsonPath("$.days[1].arrivals[1].arrivalType").isEqualTo("TRANSFER_IN")
      // any other return is kept, as a new admission
      .jsonPath("$.days[1].arrivals[2].prisonerNumber").isEqualTo("A0007")
      .jsonPath("$.days[1].arrivals[2].arrivalType").isEqualTo("NEW_ADMISSION")
      .jsonPath("$.arrivalTypeCounts.NEW_ADMISSION").isEqualTo(2)
      .jsonPath("$.arrivalTypeCounts.TRANSFER_IN").isEqualTo(3)
      .jsonPath("$.arrivalTypeCounts.COURT_RETURN").isEqualTo(2)
      .jsonPath("$.arrivalTypeCounts.TEMPORARY_ABSENCE_RETURN").isEqualTo(1)
      .jsonPath("$.arrivalTypeCounts.length()").isEqualTo(4)
  }

  @Test
  fun `shows a prisoner only on their most recent arrival day`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=3")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      // admitted on the 3rd and back from court on the 5th: only the latest is kept
      .jsonPath("$.days[0].arrivals[3].prisonerNumber").isEqualTo("A0004")
      .jsonPath("$.days[0].arrivals[3].arrivalType").isEqualTo("COURT_RETURN")
      .jsonPath("$.days[0].arrivals[3].arrivedAt").isEqualTo("2023-12-05T09:00:00")
      .jsonPath("$.days[2].arrivals.length()").isEqualTo(0)
  }

  @Test
  fun `shows only the latest arrival when a prisoner arrived twice on the same day`() {
    prisonerSearch.stubGetPrisonRollWithDetail(
      "MDI",
      listOf(RollDetailStub("B0001", "Ade", "Fell", "1981-05-05", "A-1-001")),
    )
    personLocation.stubGetArrivals(
      "MDI",
      window,
      listOf(
        ArrivalStub("B0001", "ADMISSION", "2023-12-05T09:00:00"),
        ArrivalStub("B0001", "COURT_RETURN", "2023-12-05T16:30:00"),
      ),
    )

    webTestClient.get().uri("/csra-review/prison/MDI/recent-arrivals")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(1)
      .jsonPath("$.days[0].arrivals.length()").isEqualTo(1)
      .jsonPath("$.days[0].arrivals[0].arrivedAt").isEqualTo("2023-12-05T16:30:00")
      .jsonPath("$.days[0].arrivals[0].arrivalType").isEqualTo("COURT_RETURN")
  }

  @ParameterizedTest
  @ValueSource(strings = ["COURT_RETURN", "TAP_RETURN"])
  fun `shows the admission when a prisoner was admitted at the moment they returned`(returnType: String) {
    val returned = ArrivalStub("A0001", returnType, "2023-12-05T14:03:00")
    val admitted = ArrivalStub("A0001", "ADMISSION", "2023-12-05T14:03:00")

    listOf(listOf(returned, admitted), listOf(admitted, returned)).forEach { arrivals ->
      personLocation.stubGetArrivals("LEI", window, arrivals)

      webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
        .headers(setAuthorisation(roles = readRole))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.totalResults").isEqualTo(1)
        .jsonPath("$.days[0].arrivals[0].arrivalType").isEqualTo("NEW_ADMISSION")
    }
  }

  @Test
  fun `shows only the latest arrival when a prisoner arrived on different days`() {
    prisonerSearch.stubGetPrisonRollWithDetail(
      "MDI",
      listOf(RollDetailStub("B0002", "Aaron", "Cole", "1984-08-12", "A-1-002")),
    )
    personLocation.stubGetArrivals(
      "MDI",
      window,
      listOf(
        ArrivalStub("B0002", "ADMISSION", "2023-12-04T10:00:00"),
        ArrivalStub("B0002", "COURT_RETURN", "2023-12-05T09:15:00"),
      ),
    )

    webTestClient.get().uri("/csra-review/prison/MDI/recent-arrivals?days=3")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(1)
      .jsonPath("$.days[0].arrivals.length()").isEqualTo(1)
      .jsonPath("$.days[0].arrivals[0].prisonerNumber").isEqualTo("B0002")
      .jsonPath("$.days[0].arrivals[0].arrivedAt").isEqualTo("2023-12-05T09:15:00")
      .jsonPath("$.days[0].arrivals[0].arrivalType").isEqualTo("COURT_RETURN")
      .jsonPath("$.days[1].arrivals.length()").isEqualTo(0)
      .jsonPath("$.days[2].arrivals.length()").isEqualTo(0)
  }

  @Test
  fun `excludes a prisoner who is no longer on the roll`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=3")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.days[*].arrivals[?(@.prisonerNumber == 'A9999')]").doesNotExist()
  }

  @Test
  fun `filters by arrival type while still reporting all counts`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?arrivalTypes=COURT_RETURN")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(2)
      .jsonPath("$.days[0].arrivals.length()").isEqualTo(2)
      .jsonPath("$.days[0].arrivals[0].prisonerNumber").isEqualTo("A0003")
      .jsonPath("$.days[0].arrivals[1].prisonerNumber").isEqualTo("A0004")
      // days with no matching arrivals are still returned, empty
      .jsonPath("$.days.length()").isEqualTo(3)
      .jsonPath("$.days[1].arrivals.length()").isEqualTo(0)
      .jsonPath("$.days[2].arrivals.length()").isEqualTo(0)
      // counts ignore the filter
      .jsonPath("$.arrivalTypeCounts.NEW_ADMISSION").isEqualTo(2)
      .jsonPath("$.arrivalTypeCounts.TRANSFER_IN").isEqualTo(3)
  }

  @Test
  fun `matches any of several arrival types`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?arrivalTypes=COURT_RETURN&arrivalTypes=TEMPORARY_ABSENCE_RETURN")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(3)
  }

  @Test
  fun `reflects the days window`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=1")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.fromDate").isEqualTo("2023-12-05")
      .jsonPath("$.toDate").isEqualTo("2023-12-05")
      .jsonPath("$.days.length()").isEqualTo(1)
      .jsonPath("$.days[0].date").isEqualTo("2023-12-05")
  }

  @Test
  fun `rejects a days window of less than one`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=0")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isBadRequest
  }

  @Test
  fun `rejects a days window of more than seven, as each day is a separate request`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals?days=8")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isBadRequest
  }

  @Test
  fun `keeps an arrival of an unknown type on the list, as a new admission`() {
    personLocation.stubGetArrivals("LEI", window, listOf(ArrivalStub("A0001", "SOMETHING_NEW", "2023-12-05T14:03:00")))

    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(1)
      .jsonPath("$.days[0].arrivals[0].prisonerNumber").isEqualTo("A0001")
      .jsonPath("$.days[0].arrivals[0].arrivalType").isEqualTo("NEW_ADMISSION")
  }

  @Test
  fun `does not count an arrival from outside the window`() {
    personLocation.stubGetArrivals("LEI", window, emptyList())
    personLocation.stubArrivalsResponse(
      "LEI",
      "2023-12-03",
      200,
      """{"arrivals":[{"personIdentifier":"A0001","type":"ADMISSION","arrivedAt":"2023-12-02T23:59:00"}]}""",
    )

    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(0)
      .jsonPath("$.arrivalTypeCounts.NEW_ADMISSION").isEqualTo(0)
  }

  @Test
  fun `asks for each day in the window once`() {
    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk

    window.forEach { date ->
      personLocation.verify(
        1,
        getRequestedFor(urlPathEqualTo("/integrations/prisons/LEI/arrivals"))
          .withQueryParam("date", equalTo(date))
          .withHeader("Authorization", matching("Bearer .+")),
      )
    }
  }

  @Test
  fun `fails rather than showing a partial list when one day cannot be read`() {
    personLocation.stubGetArrivalsError("LEI", "2023-12-04", 503)

    webTestClient.get().uri("/csra-review/prison/LEI/recent-arrivals")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().is5xxServerError
  }

  @Test
  fun `returns every day as an empty section for an establishment with no arrivals`() {
    prisonerSearch.stubGetPrisonRollWithDetail("MDI", emptyList())
    personLocation.stubGetArrivals("MDI", window, emptyList())

    webTestClient.get().uri("/csra-review/prison/MDI/recent-arrivals")
      .headers(setAuthorisation(roles = readRole))
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.totalResults").isEqualTo(0)
      .jsonPath("$.days.length()").isEqualTo(3)
      .jsonPath("$.days[0].arrivals.length()").isEqualTo(0)
      .jsonPath("$.days[1].arrivals.length()").isEqualTo(0)
      .jsonPath("$.days[2].arrivals.length()").isEqualTo(0)
      .jsonPath("$.arrivalTypeCounts.NEW_ADMISSION").isEqualTo(0)
      .jsonPath("$.arrivalTypeCounts.COURT_RETURN").isEqualTo(0)
      .jsonPath("$.arrivalTypeCounts.length()").isEqualTo(4)
  }
}
