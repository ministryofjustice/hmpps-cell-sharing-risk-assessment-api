package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto

import io.swagger.v3.oas.annotations.media.Schema

/**
 * The type of arrival into a prison, for the "recent arrivals" screen and its filter.
 *
 * All four count as arrivals (MAPA-219): a return from court or temporary absence brings someone back onto the
 * wing and so may need a CSRA, even though it resumes a stay they were already in the middle of.
 */
@Schema(description = "The type of arrival into a prison")
enum class CsraArrivalType {
  // Declaration order is the order the filter checkboxes are shown in, because the arrival-type counts
  // are built from `entries`.
  NEW_ADMISSION,
  TRANSFER_IN,
  COURT_RETURN,
  TEMPORARY_ABSENCE_RETURN,
  ;

  companion object {
    /**
     * Maps a Person Location API arrival type to ours. That API works the type out from the person's actual
     * journey, so someone who left one prison for court and arrived at another is a transfer, not a return.
     *
     * Any other type, such as a transfer that came back to the same prison, is shown as a new admission. The
     * person has arrived and may need a CSRA, so they must not be left off the list.
     */
    fun fromPersonLocation(type: String): CsraArrivalType = when (type) {
      "TRANSFER" -> TRANSFER_IN
      "COURT_RETURN" -> COURT_RETURN
      "TAP_RETURN" -> TEMPORARY_ABSENCE_RETURN
      else -> NEW_ADMISSION
    }
  }
}
