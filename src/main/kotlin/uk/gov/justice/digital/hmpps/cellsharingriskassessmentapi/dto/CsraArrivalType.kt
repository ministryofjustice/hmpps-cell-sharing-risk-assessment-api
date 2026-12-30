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

  /** Back at the same prison from court or temporary absence, rather than newly arrived there. */
  val isReturn: Boolean get() = this == COURT_RETURN || this == TEMPORARY_ABSENCE_RETURN

  companion object {
    /**
     * Maps a Person Location API arrival type to ours. That API works the type out from the person's actual
     * journey, so someone who left one prison for court and arrived at another is a transfer, not a return.
     *
     * `RETURN` is any other return to the same prison, such as after being unlawfully at large. It is shown as a
     * new admission. Null means the type is not one we know.
     */
    fun fromPersonLocation(type: String): CsraArrivalType? = when (type) {
      "ADMISSION", "RETURN" -> NEW_ADMISSION
      "TRANSFER" -> TRANSFER_IN
      "COURT_RETURN" -> COURT_RETURN
      "TAP_RETURN" -> TEMPORARY_ABSENCE_RETURN
      else -> null
    }
  }
}
