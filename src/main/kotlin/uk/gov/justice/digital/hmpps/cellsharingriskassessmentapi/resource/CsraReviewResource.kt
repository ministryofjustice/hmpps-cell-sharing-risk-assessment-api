package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.resource

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraArrivalType
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraAssessmentTypeBucket
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraHighRiskSortField
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraHighRiskType
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraPrisonerSortField
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRatingFilter
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRatingSummary
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraSortDirection
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.service.CsraRatingSummaryService
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.service.CsraReviewService
import uk.gov.justice.hmpps.kotlin.common.ErrorResponse
import java.time.LocalDate
import java.util.UUID

@RestController
@Validated
@RequestMapping("/csra-review", produces = [MediaType.APPLICATION_JSON_VALUE])
@Tag(
  name = "CSRA Review",
  description = "Returns CSRA reviews for prisoners",
)
@PreAuthorize("hasRole('ROLE_CSRA_REVIEW__R')")
class CsraReviewResource(
  private val csraReviewService: CsraReviewService,
  private val csraRatingSummaryService: CsraRatingSummaryService,
) {

  @GetMapping("/{id}")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns CSRA review for this ID",
    description = "Returns a single review with its full detail. For a review migrated from NOMIS this " +
      "includes a legacy block carrying the question/answer set captured at migration, the committee and " +
      "approval data, and the level NOMIS itself displays. The legacy block is absent for a review " +
      "created in DPS, and its presence is how a consumer tells the two apart. Requires role " +
      "ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Returns CSRA Review Information",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Data not found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getCsraReview(
    @Schema(description = "CSRA Review ID", example = "de91dfa7-821f-4552-a427-bf2f32eafeb0", required = true)
    @PathVariable
    id: UUID,
  ) = csraReviewService.getCsraReviewById(
    id = id,
  )
    ?: throw CsraReviewNotFoundException(id.toString())

  @GetMapping("/{id}/detailed-rating")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a detailed CSRA rating for this review ID",
    description = "Returns the selected assessment or review's rating and supporting detail, even when " +
      "it is no longer the prisoner's current rating. The next review date belongs to the selected " +
      "record, and any in-progress block describes only that record. Archived records are not returned. " +
      "Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(responseCode = "200", description = "Returns the detailed CSRA rating"),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Data not found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getDetailedRating(
    @Parameter(description = "CSRA Review ID", example = "de91dfa7-821f-4552-a427-bf2f32eafeb0", required = true)
    @PathVariable
    id: UUID,
  ) = csraReviewService.getDetailedRatingById(id) ?: throw CsraReviewNotFoundException(id.toString())

  @GetMapping("/prisoner/{prisonerNumber}/history")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prisoner's CSRA history",
    description = "A filtered, paginated list of a prisoner's recorded CSRAs (both new-model and legacy " +
      "NOMIS-migrated), plus whole-history summary counts. Returns an empty list and zeroed summary when " +
      "the prisoner has no CSRAs. Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Returns the prisoner's CSRA history",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getCsraHistory(
    @Parameter(description = "The prisoner number", example = "A1234BC", required = true)
    @PathVariable
    prisonerNumber: String,
    @Parameter(description = "Zero-based page number", example = "0")
    @RequestParam(defaultValue = "0")
    page: Int,
    @Parameter(description = "Page size", example = "20")
    @RequestParam(defaultValue = "20")
    size: Int,
    @Parameter(description = "Only include CSRAs recorded on or after this date (inclusive)", example = "2024-01-01")
    @RequestParam(required = false)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    fromDate: LocalDate?,
    @Parameter(description = "Only include CSRAs recorded on or before this date (inclusive)", example = "2025-12-31")
    @RequestParam(required = false)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    toDate: LocalDate?,
    @Parameter(description = "Only include CSRAs recorded at these prisons", example = "LEI")
    @RequestParam(required = false)
    establishments: List<String>?,
    @Parameter(description = "Only include CSRAs matching these exact rating variants")
    @RequestParam(required = false)
    ratings: List<String>?,
  ) = csraReviewService.getCsraHistory(
    prisonerNumber = prisonerNumber,
    page = page,
    size = size,
    fromDate = fromDate,
    toDate = toDate,
    establishments = establishments,
    ratings = ratings?.map { rating ->
      try {
        CsraRatingFilter.valueOf(rating)
      } catch (_: IllegalArgumentException) {
        val validValues = CsraRatingFilter.ordered(CsraRatingFilter.entries).joinToString { it.name }
        throw CsraInvalidRatingFilterException(rating, validValues)
      }
    },
  )

  @GetMapping("/prisoner/{prisonerNumber}/current-rating")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prisoner's current CSRA rating",
    description = "The prisoner's current CSRA rating and its state (no rating / in progress / provisional / " +
      "complete), plus the supporting comments, high-risk risk-to & vulnerability detail, and next review " +
      "date. Returns a NO_RATING result rather than a 404 when the prisoner has no CSRA. Requires role " +
      "ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Returns the prisoner's current CSRA rating",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getCurrentRating(
    @Parameter(description = "The prisoner number", example = "A1234BC", required = true)
    @PathVariable
    prisonerNumber: String,
  ) = csraReviewService.getCurrentRating(prisonerNumber = prisonerNumber)

  @GetMapping("/prisoner/{prisonerNumber}/current-rating-summary")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prisoner's current CSRA rating in brief, for other services",
    description = "The rating, its state and the text to show for it, without comments, risk-to, " +
      "vulnerability or in-progress detail. This is the endpoint other services (for example Prisoner Search " +
      "and cell move) should use for a prisoner's current CSRA. Show ratingShortDescription and " +
      "ratingDescription as given. Returns NO_RATING rather than a 404 when the prisoner has no CSRA. " +
      "Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(responseCode = "200", description = "Returns the prisoner's current CSRA rating in brief"),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getCurrentRatingSummary(
    @Parameter(description = "The prisoner number", example = "A1234BC", required = true)
    @PathVariable
    prisonerNumber: String,
  ): CsraRatingSummary = csraRatingSummaryService.getRatingSummary(prisonerNumber)

  @PostMapping("/prisoners/current-rating-summary", consumes = [MediaType.APPLICATION_JSON_VALUE])
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns the current CSRA rating in brief for a list of prisoners, for other services",
    description = "The same as current-rating-summary for each prisoner number given, in one call, in the order " +
      "given (duplicates removed). Prisoners with no CSRA are returned as NO_RATING. At most " +
      "${CsraRatingSummaryService.MAX_PRISONERS} prisoner numbers per call. Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(responseCode = "200", description = "Returns the current CSRA rating in brief for each prisoner"),
      ApiResponse(
        responseCode = "400",
        description = "More than ${CsraRatingSummaryService.MAX_PRISONERS} prisoner numbers were given",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getCurrentRatingSummaries(
    @RequestBody
    @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "The prisoner numbers", required = true)
    prisonerNumbers: List<String>,
  ): List<CsraRatingSummary> = csraRatingSummaryService.getRatingSummaries(prisonerNumbers)

  @GetMapping("/prison/{prisonId}/rating-summary")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns CSRA rating counts for a prison's current roll",
    description = "The counts behind the CSRA homepage tiles: prisoners with no rating, high risk, and " +
      "standard risk, across everyone currently in the prison (roll from prisoner-search). Each " +
      "prisoner is counted by their current rating (their latest review). Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Returns the prison's CSRA rating counts",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getPrisonRatingSummary(
    @Parameter(description = "The prison id", example = "LEI", required = true)
    @PathVariable
    prisonId: String,
  ) = csraReviewService.getPrisonRatingSummary(prisonId = prisonId)

  @GetMapping("/prison/{prisonId}/prisoners")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prison's current prisoners with their CSRA rating",
    description = "The 'CSRA ratings for all prisoners' list: a paged, filterable, sortable table of " +
      "everyone currently in the prison (roll from prisoner-search) with their current CSRA rating " +
      "(their latest review). Prisoners with no CSRA record, or whose latest review has no saved rating, " +
      "appear with a null rating (No rating). Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Returns the page of prisoners",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getPrisonPrisoners(
    @Parameter(description = "The prison id", example = "LEI", required = true)
    @PathVariable
    prisonId: String,
    @Parameter(description = "Zero-based page number", example = "0")
    @RequestParam(defaultValue = "0")
    page: Int,
    @Parameter(description = "Page size", example = "25")
    @RequestParam(defaultValue = "25")
    size: Int,
    @Parameter(description = "Column to sort by")
    @RequestParam(defaultValue = "NAME")
    sort: CsraPrisonerSortField,
    @Parameter(description = "Sort direction")
    @RequestParam(defaultValue = "ASC")
    direction: CsraSortDirection,
    @Parameter(description = "Only include prisoners with these current ratings (NO_RATING matches prisoners with no rating)")
    @RequestParam(required = false)
    ratings: List<CsraRatingFilter>?,
    @Parameter(description = "Only include prisoners whose current rating came from these assessment types")
    @RequestParam(required = false)
    assessmentTypes: List<CsraAssessmentTypeBucket>?,
    @Parameter(description = "Only include prisoners assessed on or after this date (inclusive)", example = "2026-01-01")
    @RequestParam(required = false)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    fromDate: LocalDate?,
    @Parameter(description = "Only include prisoners assessed on or before this date (inclusive)", example = "2026-12-31")
    @RequestParam(required = false)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    toDate: LocalDate?,
  ) = csraReviewService.getPrisonPrisoners(
    prisonId = prisonId,
    ratings = ratings,
    assessmentTypes = assessmentTypes,
    fromDate = fromDate,
    toDate = toDate,
    sort = sort,
    direction = direction,
    page = page,
    size = size,
  )

  @GetMapping("/prison/{prisonId}/high-risk-due-for-review")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prison's high risk prisoners due for a cell sharing risk review",
    description = "Everyone currently in the prison whose current CSRA rating is high-risk (High, " +
      "High – general, High – general (interim), or High – specific) and who has a scheduled next review " +
      "date. Each row carries the review due date, the rating type, and whether the current rating came " +
      "from an assessment or a review (for the 'Last assessed'/'Last reviewed' line). Overdue is derived " +
      "on the client from the due date. Not paginated. The response also lists the rating types present " +
      "across the establishment for the dynamic filter. Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(
        responseCode = "200",
        description = "Returns the high risk prisoners due for review",
      ),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getHighRiskDueForReview(
    @Parameter(description = "The prison id", example = "LEI", required = true)
    @PathVariable
    prisonId: String,
    @Parameter(description = "Only include prisoners with these high-risk rating types")
    @RequestParam(required = false)
    ratingTypes: List<CsraHighRiskType>?,
    @Parameter(description = "Only include reviews due on or after this date (inclusive)", example = "2026-01-01")
    @RequestParam(required = false)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    reviewDateFrom: LocalDate?,
    @Parameter(description = "Only include reviews due on or before this date (inclusive)", example = "2026-12-31")
    @RequestParam(required = false)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    reviewDateTo: LocalDate?,
    @Parameter(description = "Column to sort by")
    @RequestParam(defaultValue = "REVIEW_DUE_BY")
    sort: CsraHighRiskSortField,
    @Parameter(description = "Sort direction")
    @RequestParam(defaultValue = "ASC")
    direction: CsraSortDirection,
  ) = csraReviewService.getHighRiskDueForReview(
    prisonId = prisonId,
    ratingTypes = ratingTypes,
    reviewDateFrom = reviewDateFrom,
    reviewDateTo = reviewDateTo,
    sort = sort,
    direction = direction,
  )

  @GetMapping("/prison/{prisonId}/assessments-in-progress")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prison's in-progress CSRA initial assessments",
    description = "The 'assessments in progress' worklist, split into assessments started with no rating " +
      "entered yet and assessments with a provisional rating awaiting a final rating. Requires role " +
      "ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(responseCode = "200", description = "Returns the in-progress assessments"),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getAssessmentsInProgress(
    @Parameter(description = "The prison id", example = "LEI", required = true)
    @PathVariable
    prisonId: String,
  ) = csraReviewService.getAssessmentsInProgress(prisonId = prisonId)

  @GetMapping("/prison/{prisonId}/reviews-in-progress")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns a prison's in-progress CSRA reviews",
    description = "The 'reviews in progress' worklist: prisoners with a cell sharing risk review started " +
      "but not yet completed. Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(responseCode = "200", description = "Returns the in-progress reviews"),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getReviewsInProgress(
    @Parameter(description = "The prison id", example = "LEI", required = true)
    @PathVariable
    prisonId: String,
  ) = csraReviewService.getReviewsInProgress(prisonId = prisonId)

  @GetMapping("/prison/{prisonId}/recent-arrivals")
  @ResponseStatus(HttpStatus.OK)
  @Operation(
    summary = "Returns prisoners who recently arrived at a prison",
    description = "Prisoners who arrived at the prison in the last N days (default 3) and are still in the " +
      "establishment, grouped into a section per calendar day, most recent day first. Every day in the " +
      "window is returned even when nobody arrived on it. Admissions, transfers in and returns from court " +
      "or temporary absence all count as arrivals. Arrivals come from the Person Location API; anyone no " +
      "longer in the establishment is excluded via the prisoner-search roll, which also supplies each " +
      "prisoner's name and current location. One row per prisoner across the window (their latest " +
      "arrival). Requires role ROLE_CSRA_REVIEW__R",
    responses = [
      ApiResponse(responseCode = "200", description = "Returns the recent arrivals"),
      ApiResponse(
        responseCode = "401",
        description = "Unauthorized to access this endpoint",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
      ApiResponse(
        responseCode = "403",
        description = "Missing required role. Requires the ROLE_CSRA_REVIEW__R role",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorResponse::class))],
      ),
    ],
  )
  fun getRecentArrivals(
    @Parameter(description = "The prison id", example = "LEI", required = true)
    @PathVariable
    prisonId: String,
    @Parameter(description = "The number of days back to include (inclusive of today). At most 7", example = "3")
    @RequestParam(defaultValue = "3")
    @Min(1)
    @Max(7)
    days: Int,
    @Parameter(
      description = "Only include these arrival types. Omit for all arrivals; multiple types match any " +
        "of them. The per-type counts are unaffected by this filter",
    )
    @RequestParam(required = false)
    arrivalTypes: List<CsraArrivalType>?,
  ) = csraReviewService.getRecentArrivals(prisonId = prisonId, days = days, arrivalTypes = arrivalTypes)
}
