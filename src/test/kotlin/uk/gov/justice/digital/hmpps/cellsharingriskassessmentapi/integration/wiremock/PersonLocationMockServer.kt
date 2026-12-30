package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration.wiremock

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import org.junit.jupiter.api.extension.AfterAllCallback
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import java.time.LocalDate

class PersonLocationApiExtension :
  BeforeAllCallback,
  AfterAllCallback,
  BeforeEachCallback {
  companion object {
    @JvmField
    val personLocation = PersonLocationMockServer()
  }

  override fun beforeAll(context: ExtensionContext) {
    personLocation.start()
  }

  override fun beforeEach(context: ExtensionContext) {
    personLocation.resetAll()
  }

  override fun afterAll(context: ExtensionContext) {
    personLocation.stop()
  }
}

class PersonLocationMockServer : WireMockServer(WIREMOCK_PORT) {
  companion object {
    private const val WIREMOCK_PORT = 8093
  }

  data class ArrivalStub(val personIdentifier: String, val type: String, val arrivedAt: String)

  /**
   * Stub GET /integrations/prisons/{prisonCode}/arrivals for each of [dates], sharing [arrivals] out by the day
   * they happened on. A request for any other day has no stub, so the calling test fails.
   */
  fun stubGetArrivals(prisonCode: String, dates: List<String>, arrivals: List<ArrivalStub>) {
    val byDay = arrivals.groupBy { it.arrivedAt.substringBefore('T') }
    require(dates.containsAll(byDay.keys)) { "Every arrival must be on one of the stubbed dates" }
    dates.forEach { date ->
      val body = byDay[date].orEmpty().joinToString(",") {
        """{"personIdentifier":"${it.personIdentifier}","type":"${it.type}","arrivedAt":"${it.arrivedAt}"}"""
      }
      stubArrivalsResponse(prisonCode, date, 200, """{"arrivals":[$body]}""")
    }
  }

  fun stubGetArrivalsError(prisonCode: String, date: String, status: Int) = stubArrivalsResponse(prisonCode, date, status, """{"status":$status}""")

  private fun stubArrivalsResponse(prisonCode: String, date: String, status: Int, body: String) {
    stubFor(
      get(urlPathEqualTo("/integrations/prisons/$prisonCode/arrivals"))
        .withQueryParam("date", equalTo(LocalDate.parse(date).toString()))
        .willReturn(
          aResponse()
            .withHeader("Content-Type", "application/json")
            .withBody(body)
            .withStatus(status),
        ),
    )
  }

  fun stubHealthPing(status: Int) {
    stubFor(
      get("/health/ping").willReturn(
        aResponse()
          .withHeader("Content-Type", "application/json")
          .withBody(if (status == 200) """{"status":"UP"}""" else """{"status":"DOWN"}""")
          .withStatus(status),
      ),
    )
  }
}
