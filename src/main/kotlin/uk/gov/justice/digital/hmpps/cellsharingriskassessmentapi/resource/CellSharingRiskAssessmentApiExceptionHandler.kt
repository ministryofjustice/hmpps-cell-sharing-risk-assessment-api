package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.resource

import jakarta.validation.ValidationException
import org.slf4j.LoggerFactory
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.CONFLICT
import org.springframework.http.HttpStatus.FORBIDDEN
import org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR
import org.springframework.http.HttpStatus.NOT_FOUND
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraReviewStatus
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse

@RestControllerAdvice
class CellSharingRiskAssessmentApiExceptionHandler {
  @ExceptionHandler(ValidationException::class)
  fun handleValidationException(e: ValidationException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        userMessage = "Validation failure: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Validation exception: {}", e.message) }

  @ExceptionHandler(HttpMessageNotReadableException::class)
  fun handleHttpMessageNotReadableException(e: HttpMessageNotReadableException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        userMessage = "Validation failure: Couldn't read request body",
        developerMessage = e.message,
      ),
    ).also { log.info("Could not read request body: {}", e.message) }

  @ExceptionHandler(MethodArgumentNotValidException::class)
  fun handleMethodArgumentNotValidException(e: MethodArgumentNotValidException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        userMessage = "Validation failure: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Method argument not valid exception: {}", e.message) }

  @ExceptionHandler(NoResourceFoundException::class)
  fun handleNoResourceFoundException(e: NoResourceFoundException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(NOT_FOUND)
    .body(
      ErrorResponse(
        status = NOT_FOUND,
        userMessage = "No resource found failure: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("No resource found exception: {}", e.message) }

  @ExceptionHandler(AccessDeniedException::class)
  fun handleAccessDeniedException(e: AccessDeniedException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(FORBIDDEN)
    .body(
      ErrorResponse(
        status = FORBIDDEN,
        userMessage = "Forbidden: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.debug("Forbidden (403) returned: {}", e.message) }

  @ExceptionHandler(CsraReviewNotFoundException::class)
  fun handleCsraReviewNotFoundException(e: CsraReviewNotFoundException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(NOT_FOUND)
    .body(
      ErrorResponse(
        status = NOT_FOUND,
        errorCode = ErrorCode.CsraReviewNotFound.name,
        userMessage = "Unexpected error: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.error("Unexpected exception", e) }

  @ExceptionHandler(MandatoryHighRiskGeneralException::class)
  fun handleMandatoryHighRiskGeneralException(e: MandatoryHighRiskGeneralException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        errorCode = ErrorCode.MandatoryHighRiskGeneral.name,
        userMessage = "Validation failure: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Mandatory high risk general violation: {}", e.message) }

  @ExceptionHandler(CsraAssessmentInProgressException::class)
  fun handleCsraAssessmentInProgressException(e: CsraAssessmentInProgressException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.AssessmentInProgress.name,
        userMessage = "Conflict: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Assessment already in progress: {}", e.message) }

  @ExceptionHandler(CsraReviewNotWritableException::class)
  fun handleCsraReviewNotWritableException(e: CsraReviewNotWritableException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.CsraReviewNotWritable.name,
        userMessage = "Conflict: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("CSRA review is no longer writable: {}", e.message) }

  @ExceptionHandler(CsraReviewAlreadyFinalizedException::class)
  fun handleCsraReviewAlreadyFinalizedException(e: CsraReviewAlreadyFinalizedException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.CsraReviewAlreadyFinalized.name,
        userMessage = "Conflict: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("CSRA review already has a final rating: {}", e.message) }

  @ExceptionHandler(CsraAssessmentNotCancellableException::class)
  fun handleCsraAssessmentNotCancellableException(e: CsraAssessmentNotCancellableException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.CsraAssessmentNotCancellable.name,
        userMessage = "Conflict: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("CSRA assessment cannot be cancelled: {}", e.message) }

  @ExceptionHandler(CsraReviewNotCancellableException::class)
  fun handleCsraReviewNotCancellableException(e: CsraReviewNotCancellableException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.CsraReviewNotCancellable.name,
        userMessage = "Conflict: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("CSRA review cannot be cancelled: {}", e.message) }

  @ExceptionHandler(CsraPrisonNotActiveException::class)
  fun handleCsraPrisonNotActiveException(e: CsraPrisonNotActiveException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(FORBIDDEN)
    .body(
      ErrorResponse(
        status = FORBIDDEN,
        errorCode = ErrorCode.PrisonNotActive.name,
        userMessage = "Forbidden: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Write rejected, prison not switched on for CSRA: {}", e.message) }

  @ExceptionHandler(StaleAnswersException::class)
  fun handleStaleAnswersException(e: StaleAnswersException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.StaleAnswersVersion.name,
        userMessage = "Conflict: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Stale answers version: {}", e.message) }

  /**
   * Another request changed the same CSRA review or stage between this request reading it and saving it
   * (MAPA-437): the version check on `csra_review` or `csra_assessment_stage` failed and nothing from this
   * request was saved. The caller should re-read the record and decide again - the other change may have
   * been a cancellation, a movement closing the review, or a rating.
   */
  @ExceptionHandler(OptimisticLockingFailureException::class)
  fun handleOptimisticLockingFailureException(e: OptimisticLockingFailureException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(CONFLICT)
    .body(
      ErrorResponse(
        status = CONFLICT,
        errorCode = ErrorCode.ConcurrentUpdate.name,
        userMessage = "Conflict: The CSRA record was changed by another request at the same time. Reload it and try again",
        developerMessage = e.message,
      ),
    ).also { log.info("Concurrent update rejected: {}", e.message) }

  @ExceptionHandler(CsraInvalidRatingFilterException::class)
  fun handleCsraInvalidRatingFilterException(e: CsraInvalidRatingFilterException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        errorCode = ErrorCode.InvalidRatingFilter.name,
        userMessage = "Bad request: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Invalid rating filter: {}", e.message) }

  @ExceptionHandler(MethodArgumentTypeMismatchException::class)
  fun handleMethodArgumentTypeMismatchException(e: MethodArgumentTypeMismatchException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        errorCode = ErrorCode.MethodArgumentTypeMismatch.name,
        userMessage = "Bad request: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Method argument type mismatch: {}", e.message) }

  // One handler for the whole family: these differ only in their error code and message, so a class each
  // would be thirty lines of copy. New answer-validation rules subclass CsraAnswerValidationException.
  @ExceptionHandler(CsraAnswerValidationException::class)
  fun handleCsraAnswerValidationException(e: CsraAnswerValidationException): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(BAD_REQUEST)
    .body(
      ErrorResponse(
        status = BAD_REQUEST,
        errorCode = e.errorCode.name,
        userMessage = "Validation failure: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.info("Answer validation failure ({}): {}", e.errorCode.name, e.message) }

  @ExceptionHandler(Exception::class)
  fun handleException(e: Exception): ResponseEntity<ErrorResponse> = ResponseEntity
    .status(INTERNAL_SERVER_ERROR)
    .body(
      ErrorResponse(
        status = INTERNAL_SERVER_ERROR,
        userMessage = "Unexpected error: ${e.message}",
        developerMessage = e.message,
      ),
    ).also { log.error("Unexpected exception", e) }

  private companion object {
    private val log = LoggerFactory.getLogger(this::class.java)
  }
}

class CsraReviewNotFoundException(id: String) : Exception("There is no CSRA review found for ID = $id")

class MandatoryHighRiskGeneralException : Exception("The rating must be HIGH_GENERAL when there is evidence of a mandatory high-risk offence")

class CsraAssessmentInProgressException(prisonerNumber: String) : Exception("An assessment is already in progress for prisoner $prisonerNumber")

class CsraAssessmentNotCancellableException(id: String, reason: String) : Exception("CSRA assessment $id $reason and cannot be cancelled")

class CsraReviewNotCancellableException(id: String, reason: String) : Exception("CSRA review $id $reason and cannot be cancelled")

class CsraReviewAlreadyFinalizedException(id: String) : Exception("CSRA review $id already has a final rating and cannot accept an interim rating")

/**
 * A write against a CSRA that a prisoner movement has already closed or archived (R-03), or an initial
 * assessment or review archived by user cancellation.
 *
 * A conflict rather than a 404: the record exists and the caller may legitimately have had it open when
 * the prisoner moved or another user cancelled it. Only CLOSED and ARCHIVED are refused - amending a
 * COMPLETE review is supported.
 */
class CsraReviewNotWritableException(id: String, status: CsraReviewStatus) : Exception("CSRA review $id is $status and can no longer be edited")

/**
 * A user write for a prison the CSRA service is not switched on for in DPS (MAPA-363).
 *
 * A 403 rather than a 409: the identical request from a caller holding the rollout override role
 * succeeds, so this is an authorisation decision about the caller, not a state conflict they could
 * resolve and retry. Spring's own 403 carries no error code, so [ErrorCode.PrisonNotActive] is what lets
 * a client tell "this prison is not switched on" from "the client is missing a role".
 */
class CsraPrisonNotActiveException(prisonId: String) : Exception("CSRA is not switched on for prison $prisonId")

class CsraInvalidRatingFilterException(rating: String, validValues: String) : Exception("Invalid CSRA rating filter '$rating'. Valid values: $validValues")

/** A submitted answer set that is internally inconsistent. Always a 400, carrying [errorCode] to discriminate. */
sealed class CsraAnswerValidationException(val errorCode: ErrorCode, message: String) : Exception(message)

class CsraRiskCategoriesInvalidException(message: String) : CsraAnswerValidationException(ErrorCode.RiskCategoriesInvalid, message)

class CsraMissingAnswerDetailException(questions: Collection<String>) :
  CsraAnswerValidationException(
    ErrorCode.MissingAnswerDetail,
    "Details are required when the answer is yes: ${questions.sorted().joinToString()}",
  )

class CsraNextReviewDateInvalidException(message: String) : CsraAnswerValidationException(ErrorCode.NextReviewDateInvalid, message)

/** A final review rating sent before the review is complete for its type (MAPA-537). */
class CsraReviewAnswersIncompleteException(problems: Collection<String>) :
  CsraAnswerValidationException(
    ErrorCode.ReviewAnswersIncomplete,
    "The review is not ready for a final rating: ${problems.joinToString("; ")}",
  )

class StaleAnswersException(requestVersion: Int, entityVersion: Int) :
  Exception(
    "Request version $requestVersion does not match current version $entityVersion — reload the answers and try again",
  )
