package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.resource

/**
 * Codes that can be used by api clients to uniquely discriminate between error types,
 * instead of relying on non-constant text descriptions of HTTP status codes.
 *
 * NB: Once defined, the values must not be changed
 */
enum class ErrorCode(val errorCode: Int) {
  CsraReviewNotFound(101),
  MandatoryHighRiskGeneral(102),
  AssessmentInProgress(103),
  RiskCategoriesInvalid(104),
  MissingAnswerDetail(105),
  NextReviewDateInvalid(106),
  StaleAnswersVersion(107),
  MethodArgumentTypeMismatch(108),
  CsraReviewNotWritable(109),
  PrisonNotActive(110),
  InvalidRatingFilter(111),
  CsraAssessmentNotCancellable(112),
  ConcurrentUpdate(113),
  ReviewAnswersIncomplete(114),
  CsraReviewNotCancellable(115),
  CsraReviewAlreadyFinalized(116),
}
