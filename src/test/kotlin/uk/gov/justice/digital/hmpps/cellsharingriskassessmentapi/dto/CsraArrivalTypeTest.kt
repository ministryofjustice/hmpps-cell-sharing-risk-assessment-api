package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** How the four filter types (MAPA-219) are taken from the Person Location API's arrival types. */
class CsraArrivalTypeTest {

  @ParameterizedTest
  @CsvSource(
    "ADMISSION, NEW_ADMISSION",
    "TRANSFER, TRANSFER_IN",
    "COURT_RETURN, COURT_RETURN",
    "TAP_RETURN, TEMPORARY_ABSENCE_RETURN",
  )
  fun `maps an arrival type`(type: String, expected: CsraArrivalType) {
    assertThat(CsraArrivalType.fromPersonLocation(type)).isEqualTo(expected)
  }

  @ParameterizedTest
  @CsvSource("RETURN", "SOMETHING_NEW")
  fun `any other arrival is kept, as a new admission`(type: String) {
    assertThat(CsraArrivalType.fromPersonLocation(type)).isEqualTo(CsraArrivalType.NEW_ADMISSION)
  }

  @Test
  fun `the declaration order is the order the filter is shown in`() {
    assertThat(CsraArrivalType.entries).containsExactly(
      CsraArrivalType.NEW_ADMISSION,
      CsraArrivalType.TRANSFER_IN,
      CsraArrivalType.COURT_RETURN,
      CsraArrivalType.TEMPORARY_ABSENCE_RETURN,
    )
  }
}
