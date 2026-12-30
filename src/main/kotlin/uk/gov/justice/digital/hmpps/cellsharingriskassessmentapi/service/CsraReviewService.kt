package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.service

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.client.PersonLocationArrival
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.client.PersonLocationClient
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.client.PrisonRegisterClient
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.client.PrisonRollMember
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.client.PrisonerSearchClient
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraArrivalDay
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraArrivalRow
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraArrivalType
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraAssessmentStartedRow
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraAssessmentTypeBucket
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraAssessmentsInProgress
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraDetailedRating
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraEstablishment
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraHighRiskDueForReview
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraHighRiskReviewRow
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraHighRiskSortField
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraHighRiskType
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraInProgressReview
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraPrisonPrisoner
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraPrisonPrisonerList
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraPrisonRatingSummary
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraPrisonerSortField
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraProvisionalRatingRow
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRatingFilter
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRatingStage
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRatingStatus
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRecentArrivals
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraReviewDetail
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraReviewHistory
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraReviewHistorySummary
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraReviewInProgressRow
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraReviewSummary
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraReviewsInProgress
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraRiskToDetail
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraSortDirection
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.CsraVulnerabilityDetail
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.isHigh
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.CsraLevel
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.resolvedLevel
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.ratingStageFor
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.toAssessmentBucket
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.toDetail
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.toLegacyDetail
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.toLegacyReviewDetail
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.toStageAnswersDto
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraAssessmentStage
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraAssessmentStageEntity
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraClosureReason
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraRatingSetReason
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraResult
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraReviewEntity
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraReviewNomisEntity
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraReviewStatus
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraType
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.nextReviewDateOrNomis
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraAssessmentStageRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraCurrentRatingRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraNextReviewRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraReviewNomisRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraReviewRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraReviewSpecifications
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraSummaryRow
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CsraReviewService(
  private val csraReviewRepository: CsraReviewRepository,
  private val csraReviewNomisRepository: CsraReviewNomisRepository,
  private val csraAssessmentStageRepository: CsraAssessmentStageRepository,
  private val csraNextReviewRepository: CsraNextReviewRepository,
  private val csraCurrentRatingRepository: CsraCurrentRatingRepository,
  private val prisonRegisterClient: PrisonRegisterClient,
  private val prisonerSearchClient: PrisonerSearchClient,
  private val personLocationClient: PersonLocationClient,
  private val clock: Clock,
) {
  /**
   * A single review with its full detail, including the legacy NOMIS question/answer set where the review
   * came from migration. The legacy block is absent for a DPS-created review, which is how a consumer tells
   * the two apart.
   */
  fun getCsraReviewById(id: UUID): CsraReviewDetail? {
    val review = csraReviewRepository.findByIdOrNull(id) ?: return null
    if (review.status == CsraReviewStatus.ARCHIVED) return null
    val nomis = csraReviewNomisRepository.findByCsraReviewId(id)
    // Cached in-process and degrades to the bare id, so this cannot fail the read.
    val prisonName = review.prisonId?.let { prisonRegisterClient.getPrisonNames()[it] ?: it }
    return review.toDetail(nomis, prisonName)
  }

  /**
   * The CSRA rating counts for a prison's current roll (the homepage "CSRA ratings at <prison>" tiles).
   *
   * The roll comes from prisoner-search; each roll member's current rating comes from our own data
   * (their latest review). "No rating" = roll − prisoners with a current high/standard rating, so it
   * counts both prisoners with no CSRA record and those whose latest review has no saved rating.
   */
  fun getPrisonRatingSummary(prisonId: String): CsraPrisonRatingSummary {
    val roll = prisonerSearchClient.getPrisonRoll(prisonId)
    val ratings = currentRatingsFor(roll).values
    val highRisk = ratings.count { it.rating?.isHigh() == true }
    val standardRisk = ratings.count { it.rating == CsraResult.STANDARD }

    return CsraPrisonRatingSummary(
      prisonId = prisonId,
      total = roll.size,
      highRisk = highRisk,
      standardRisk = standardRisk,
      noRating = roll.size - highRisk - standardRisk,
    )
  }

  /** The current-rating projection rows for a set of prisoners, keyed by prisoner number. */
  private fun currentRatingsFor(prisonerNumbers: List<String>) = prisonerNumbers
    .chunked(RATING_COUNT_BATCH_SIZE)
    .flatMap { csraCurrentRatingRepository.findAllByPrisonerNumberIn(it) }
    .associateBy { it.prisonerNumber }

  /**
   * A paged, filtered, sorted list of a prison's current prisoners with their current CSRA rating
   * (the "CSRA ratings for all prisoners" screen). The roll (and names) comes from prisoner-search;
   * each member's current rating is their latest review (same definition as [getPrisonRatingSummary]).
   * Prisoners with no review — or whose latest review has no saved rating — are shown as "No rating".
   *
   * The join, filter, sort and paging are done in memory: names live in prisoner-search and no-rating
   * prisoners have no `csra_review` row, so none of it can be pushed to the database or prisoner-search.
   */
  fun getPrisonPrisoners(
    prisonId: String,
    ratings: List<CsraRatingFilter>?,
    assessmentTypes: List<CsraAssessmentTypeBucket>?,
    fromDate: LocalDate?,
    toDate: LocalDate?,
    sort: CsraPrisonerSortField,
    direction: CsraSortDirection,
    page: Int,
    size: Int,
  ): CsraPrisonPrisonerList {
    val members = prisonerSearchClient.getPrisonRollMembers(prisonId)
    val currentByPrisoner = currentRatingsFor(members.map { it.prisonerNumber })

    val prisoners = members.map { member ->
      val current = currentByPrisoner[member.prisonerNumber]
      CsraPrisonPrisoner(
        prisonerNumber = member.prisonerNumber,
        firstName = member.firstName,
        lastName = member.lastName,
        rating = current?.rating,
        provisional = current?.provisional ?: false,
        ratingStage = current?.ratingStage,
        assessmentType = current?.assessmentType,
        assessedOn = current?.ratingDate,
      )
    }

    val ratingValues = ratings?.map { it.toResult() }?.toSet()
    val filtered = prisoners.filter { p ->
      (ratingValues == null || p.rating in ratingValues) &&
        (assessmentTypes == null || p.assessmentType in assessmentTypes) &&
        (fromDate == null || (p.assessedOn != null && !p.assessedOn.isBefore(fromDate))) &&
        (toDate == null || (p.assessedOn != null && !p.assessedOn.isAfter(toDate)))
    }

    val sorted = filtered.sortedWith(comparatorFor(sort, direction).thenBy { it.prisonerNumber })

    val fromIndex = (page * size).coerceIn(0, sorted.size)
    val toIndex = (fromIndex + size).coerceIn(0, sorted.size)
    return CsraPrisonPrisonerList(
      content = sorted.subList(fromIndex, toIndex),
      page = page,
      size = size,
      totalElements = sorted.size.toLong(),
      totalPages = if (size <= 0) 0 else (sorted.size + size - 1) / size,
    )
  }

  private fun comparatorFor(sort: CsraPrisonerSortField, direction: CsraSortDirection): Comparator<CsraPrisonPrisoner> {
    val base: Comparator<CsraPrisonPrisoner> = when (sort) {
      CsraPrisonerSortField.NAME -> compareBy({ it.lastName?.lowercase() }, { it.firstName?.lowercase() })
      CsraPrisonerSortField.ASSESSMENT_TYPE -> compareBy { it.assessmentType }
      CsraPrisonerSortField.ASSESSED_ON -> compareBy { it.assessedOn }
      CsraPrisonerSortField.RATING -> compareBy { ratingSortOrder(it.rating, it.ratingStage) }
    }
    return if (direction == CsraSortDirection.DESC) base.reversed() else base
  }

  /**
   * The "high risk prisoners due for review" worklist for a prison: everyone currently in the prison
   * whose current rating is high-risk AND who has a scheduled next review date (csra_next_review).
   * Not paginated. Also returns the distinct rating types present (for the dynamic filter checkboxes),
   * computed over the whole establishment's due set (unaffected by the applied filters).
   */
  fun getHighRiskDueForReview(
    prisonId: String,
    ratingTypes: List<CsraHighRiskType>?,
    reviewDateFrom: LocalDate?,
    reviewDateTo: LocalDate?,
    sort: CsraHighRiskSortField,
    direction: CsraSortDirection,
  ): CsraHighRiskDueForReview {
    val numbers = prisonerSearchClient.getPrisonRollMembers(prisonId)
    val currentByPrisoner = currentRatingsFor(numbers.map { it.prisonerNumber })
    val nextReviewDateByPrisoner = numbers.map { it.prisonerNumber }.chunked(RATING_COUNT_BATCH_SIZE)
      .flatMap { csraNextReviewRepository.findAllByPrisonerNumberIn(it) }
      .mapNotNull { entity -> entity.nextReviewDate?.let { entity.prisonerNumber to it } }
      .toMap()

    val dueSet = numbers.mapNotNull { member ->
      val reviewDueBy = nextReviewDateByPrisoner[member.prisonerNumber] ?: return@mapNotNull null
      val current = currentByPrisoner[member.prisonerNumber] ?: return@mapNotNull null
      val rating = current.rating ?: return@mapNotNull null
      if (!rating.isHigh()) return@mapNotNull null
      CsraHighRiskReviewRow(
        prisonerNumber = member.prisonerNumber,
        firstName = member.firstName,
        lastName = member.lastName,
        reviewDueBy = reviewDueBy,
        ratingType = CsraHighRiskType.from(rating, current.ratingStage)!!,
        rating = rating,
        provisional = current.provisional,
        ratingStage = current.ratingStage,
        lastRatingSource = current.assessmentType!!,
        lastRatingDate = current.ratingDate!!,
      )
    }

    val availableRatingTypes = dueSet.map { it.ratingType }.distinct().sorted()

    val filtered = dueSet.filter { r ->
      (ratingTypes == null || r.ratingType in ratingTypes) &&
        (reviewDateFrom == null || !r.reviewDueBy.isBefore(reviewDateFrom)) &&
        (reviewDateTo == null || !r.reviewDueBy.isAfter(reviewDateTo))
    }

    val sorted = filtered.sortedWith(highRiskComparatorFor(sort, direction).thenBy { it.prisonerNumber })

    return CsraHighRiskDueForReview(
      content = sorted,
      totalResults = sorted.size,
      availableRatingTypes = availableRatingTypes,
    )
  }

  private fun highRiskComparatorFor(sort: CsraHighRiskSortField, direction: CsraSortDirection): Comparator<CsraHighRiskReviewRow> {
    val base: Comparator<CsraHighRiskReviewRow> = when (sort) {
      CsraHighRiskSortField.REVIEW_DUE_BY -> compareBy({ it.reviewDueBy }, { it.lastName?.lowercase() }, { it.firstName?.lowercase() })
      CsraHighRiskSortField.NAME -> compareBy({ it.lastName?.lowercase() }, { it.firstName?.lowercase() })
    }
    return if (direction == CsraSortDirection.DESC) base.reversed() else base
  }

  /**
   * A prison's in-progress CSRA initial assessments (the "assessments in progress" worklist), split into
   * those started with no rating yet and those with a provisional rating awaiting a final. Driven by our
   * data (new-model assessments at this prison with no final result), then narrowed to prisoners who are
   * still here: the one prisoner-search lookup resolves names and confirms current establishment.
   */
  fun getAssessmentsInProgress(prisonId: String): CsraAssessmentsInProgress {
    val ours = csraReviewRepository
      .findAllByPrisonIdAndTypeAndFinalResultIsNullAndStatus(prisonId, CsraType.CSRA_INITIAL_ASSESSMENT, CsraReviewStatus.IN_PROGRESS)
    val names = prisonerSearchClient.getPrisonerNames(ours.map { it.prisonerNumber })
    val reviews = ours.stillAt(prisonId, names)
    val provisionalStageByReviewId = csraAssessmentStageRepository
      .findAllByCsraReviewIdInAndStage(reviews.mapNotNull { it.id }, CsraAssessmentStage.PROVISIONAL)
      .associateBy { it.csraReview.id }

    val started = reviews.filter { it.interimResult == null }.map { r ->
      val name = names[r.prisonerNumber]
      CsraAssessmentStartedRow(
        reviewId = r.id!!,
        prisonerNumber = r.prisonerNumber,
        firstName = name?.firstName,
        lastName = name?.lastName,
        startedOn = r.createdAt.toLocalDate(),
        startedBy = r.createdBy,
      )
    }.sortedWith(compareBy({ it.startedOn }, { it.lastName?.lowercase() }, { it.firstName?.lowercase() }))

    val provisional = reviews.filter { it.interimResult != null }.map { r ->
      val name = names[r.prisonerNumber]
      val stage = provisionalStageByReviewId[r.id]
      CsraProvisionalRatingRow(
        reviewId = r.id!!,
        prisonerNumber = r.prisonerNumber,
        firstName = name?.firstName,
        lastName = name?.lastName,
        assessedOn = stage?.completedAt?.toLocalDate() ?: r.interimResultDate ?: r.assessmentDate,
        assessedBy = stage?.completedBy ?: r.createdBy,
        rating = r.interimResult!!,
      )
    }.sortedWith(compareBy({ it.assessedOn }, { it.lastName?.lowercase() }, { it.firstName?.lowercase() }))

    return CsraAssessmentsInProgress(assessmentStarted = started, provisionalRatingEntered = provisional)
  }

  /**
   * A prison's in-progress CSRA reviews (the "reviews in progress" worklist): new-model reviews at this
   * prison with no final result, narrowed to prisoners who are still here. The one prisoner-search lookup
   * resolves names and confirms current establishment.
   */
  fun getReviewsInProgress(prisonId: String): CsraReviewsInProgress {
    val ours = csraReviewRepository
      .findAllByPrisonIdAndTypeAndFinalResultIsNullAndStatus(prisonId, CsraType.CSRA_REVIEW, CsraReviewStatus.IN_PROGRESS)
    val names = prisonerSearchClient.getPrisonerNames(ours.map { it.prisonerNumber })
    val content = ours.stillAt(prisonId, names).map { r ->
      val name = names[r.prisonerNumber]
      CsraReviewInProgressRow(
        reviewId = r.id!!,
        prisonerNumber = r.prisonerNumber,
        firstName = name?.firstName,
        lastName = name?.lastName,
        startedOn = r.createdAt.toLocalDate(),
        startedBy = r.createdBy,
        // Mirrors CsraReviewWriteService.cancel: these rows are already IN_PROGRESS with no final result.
        cancellable = r.interimResult == null,
      )
    }.sortedWith(compareBy({ it.startedOn }, { it.lastName?.lowercase() }, { it.firstName?.lowercase() }))
    return CsraReviewsInProgress(content = content, totalResults = content.size)
  }

  /**
   * Keeps only the reviews whose prisoner is still [prisonId]'s to work on, per prisoner-search: those in
   * the establishment, and those in transit out of it.
   *
   * Our own `prison_id` records where the work was started, and the tidy-up that closes or archives
   * in-progress work only runs on the prisoner's *next admission* (R-01/R-02). Someone released and never
   * readmitted would otherwise sit on the worklist for ever with nothing anyone could do about them, so the
   * released (`OUT`) drop off, as does anyone now at another establishment or missing from the response.
   *
   * In transit (`TRN`) is different (MAPA-514): until the prisoner is admitted at the receiving
   * establishment the sending prison may still edit the CSRA (MAPA-337, "remains editable before
   * admission"), so it has to be able to find it. The review is still IN_PROGRESS and still at this prison,
   * so this prison is the one they are travelling from; the admission then closes or archives it.
   */
  private fun List<CsraReviewEntity>.stillAt(
    prisonId: String,
    members: Map<String, PrisonRollMember>,
  ) = filter { members[it.prisonerNumber]?.prisonId in setOf(prisonId, IN_TRANSIT) }

  /**
   * Prisoners who arrived at [prisonId] in the last [days] days and are still in the establishment (the
   * "recent arrivals" worklist). Arrivals come from the Person Location API; anyone no
   * longer in the establishment (released or moved on) is excluded via the prisoner-search roll.
   *
   * Admissions, transfers in, and returns from court or temporary absence all count as arrivals — see
   * [CsraArrivalType.fromPersonLocation]. One row per prisoner across the whole window: if someone arrived
   * several times, they are shown once at their latest arrival.
   *
   * Every day of the window is returned whether or not anyone arrived on it, because the screen shows an
   * empty state under each date.
   */
  fun getRecentArrivals(prisonId: String, days: Int, arrivalTypes: List<CsraArrivalType>?): CsraRecentArrivals {
    val today = LocalDate.now(clock)
    val fromDate = today.minusDays((days - 1).toLong())
    // Most recent day first, which is the order the sections are shown in.
    val dates = (0L until days).map { today.minusDays(it) }
    // One roll lookup serves three purposes: who is still here, their names, and their current location.
    val roll = prisonerSearchClient.getPrisonRollMembers(prisonId).associateBy { it.prisonerNumber }

    val arrivals = personLocationClient.getArrivals(prisonId, dates)
      .mapNotNull { arrival ->
        // Each request is for one of these days. This keeps the totals in step with the day sections if one
        // ever returned an arrival from another day.
        if (arrival.arrivedAt.toLocalDate() !in dates) return@mapNotNull null
        val member = roll[arrival.personIdentifier] ?: return@mapNotNull null
        CsraArrivalRow(
          prisonerNumber = arrival.personIdentifier,
          firstName = member.firstName,
          lastName = member.lastName,
          dateOfBirth = member.dateOfBirth,
          arrivalType = arrivalTypeOf(arrival),
          arrivedAt = arrival.arrivedAt,
          location = member.cellLocation,
        )
      }
      // One row per prisoner across the window: their latest arrival. Someone admitted on their return, for
      // example from court, is listed twice at the same time; the admission is the one to show.
      .groupBy { it.prisonerNumber }
      .map { (_, rows) -> rows.maxWith(compareBy({ it.arrivedAt }, { !it.arrivalType.isReturn })) }

    val arrivalTypeCounts = CsraArrivalType.entries.associateWith { type -> arrivals.count { it.arrivalType == type } }

    val filtered = arrivals.filter { arrivalTypes == null || it.arrivalType in arrivalTypes }
    val byDay = filtered.groupBy { it.arrivedAt.toLocalDate() }

    // Days come from the window rather than the data, so a day nobody arrived on is still a section.
    val dayList = dates
      .map { date -> CsraArrivalDay(date = date, arrivals = byDay[date].orEmpty().sortedByDescending { it.arrivedAt }) }

    return CsraRecentArrivals(
      days = dayList,
      totalResults = filtered.size,
      arrivalTypeCounts = arrivalTypeCounts,
      fromDate = fromDate,
      toDate = today,
    )
  }

  /**
   * Someone whose arrival type we do not know has still arrived and may need a CSRA, so they are shown as a new
   * admission rather than left off the list.
   */
  private fun arrivalTypeOf(arrival: PersonLocationArrival): CsraArrivalType = CsraArrivalType.fromPersonLocation(arrival.type)
    ?: CsraArrivalType.NEW_ADMISSION.also { log.warn("Unknown arrival type {}, shown as a new admission", arrival.type) }

  /**
   * A prisoner's current CSRA rating, read from the stateful `csra_current_rating` projection (R-06/R-07):
   * the most recently saved rating, which persists across a newly started assessment and is reset to No
   * rating on readmission. When there is no saved rating, an in-progress assessment (if any) is surfaced
   * so the record still reads as "in progress"; otherwise "No rating".
   */
  fun getCurrentRating(prisonerNumber: String): CsraDetailedRating {
    // Looked up once, up front: in-progress work is reported alongside the rating whether or not it is the
    // record that produced it, so the caller can point "Continue"/"Cancel" at something (MAPA-237).
    val inProgress = csraReviewRepository
      .findFirstByPrisonerNumberAndStatusOrderByAssessmentDateDescIdDesc(prisonerNumber, CsraReviewStatus.IN_PROGRESS)

    val current = csraCurrentRatingRepository.findByPrisonerNumber(prisonerNumber)
    // setByReviewId is nullable (it is cleared on a No-rating reset), so it is followed safely rather than
    // asserted — a rating row pointing at nothing falls through to the branches below.
    val ratingReview = current?.takeIf { it.rating != null }
      ?.setByReviewId
      ?.let { csraReviewRepository.findByIdOrNull(it) }
    val nextReviewDate = csraNextReviewRepository.findByPrisonerNumber(prisonerNumber)?.nextReviewDate

    if (ratingReview != null) {
      val status = if (current.provisional) CsraRatingStatus.PROVISIONAL else CsraRatingStatus.COMPLETE
      return buildDetailedRating(prisonerNumber, ratingReview, status, current.setReason, inProgress, prisonRegisterClient.getPrisonNames(), nextReviewDate)
    }

    return if (inProgress != null) {
      buildDetailedRating(prisonerNumber, inProgress, CsraRatingStatus.IN_PROGRESS, current?.setReason, inProgress, prisonRegisterClient.getPrisonNames(), nextReviewDate)
    } else {
      CsraDetailedRating(
        prisonerNumber = prisonerNumber,
        status = CsraRatingStatus.NO_RATING,
        reason = current?.setReason,
        rating = null,
        provisional = false,
        inheritedAfterTransfer = false,
        ratingStage = null,
        provisionalRating = null,
        finalRating = null,
        reviewId = null,
        prisonId = null,
        // No review, so no prison to name; the prison-register lookup is skipped entirely on this path.
        prisonName = null,
        assessmentComment = null,
        provisionalAssessmentComment = null,
        riskTo = emptyList(),
        vulnerabilities = emptyList(),
        provisionalDate = null,
        finalDate = null,
        // Consulted even with no rating: a next review date can outlive the rating that set it.
        nextReviewDate = nextReviewDate,
        startedBy = null,
        startedAt = null,
        type = null,
        assessmentType = null,
        inProgress = null,
      )
    }
  }

  fun getDetailedRatingById(id: UUID): CsraDetailedRating? {
    val review = csraReviewRepository.findByIdOrNull(id) ?: return null
    if (review.status == CsraReviewStatus.ARCHIVED) return null
    val status = when {
      review.finalResult != null -> CsraRatingStatus.COMPLETE
      review.interimResult != null -> CsraRatingStatus.PROVISIONAL
      review.status == CsraReviewStatus.IN_PROGRESS -> CsraRatingStatus.IN_PROGRESS
      else -> CsraRatingStatus.NO_RATING
    }
    return buildDetailedRating(
      prisonerNumber = review.prisonerNumber,
      review = review,
      status = status,
      reason = null, // only relevant for current rating
      inProgress = review.takeIf { it.status == CsraReviewStatus.IN_PROGRESS },
      prisonNames = prisonRegisterClient.getPrisonNames(),
      nextReviewDate = review.nextReviewDateOrNomis { csraReviewNomisRepository.findByCsraReviewId(id) },
    )
  }

  private fun buildDetailedRating(
    prisonerNumber: String,
    review: CsraReviewEntity,
    status: CsraRatingStatus,
    reason: CsraRatingSetReason?,
    inProgress: CsraReviewEntity?,
    prisonNames: Map<String, String>,
    nextReviewDate: LocalDate?,
  ): CsraDetailedRating {
    val stages = csraAssessmentStageRepository.findAllByCsraReviewId(review.id!!)
    val finalStage = stages.firstOrNull { it.stage == CsraAssessmentStage.FINAL }
    // A review's first stage is INTERIM where an assessment's is PROVISIONAL; a given review carries one or
    // the other, never both, so the order these are coalesced in does not matter.
    val provisionalStage = stages.firstOrNull {
      it.stage == CsraAssessmentStage.PROVISIONAL || it.stage == CsraAssessmentStage.INTERIM
    }
    // The stage that produced the rating: the final stage once complete, otherwise the first stage.
    val ratingStage = finalStage ?: provisionalStage
    // Migrated legacy reviews have no stages; their comment lives on the adjacent NOMIS record.
    val nomis = csraReviewNomisRepository.findByCsraReviewId(review.id!!)
    val legacyComment = nomis.takeIf { stages.isEmpty() }
    // Held in a local so the id and its name can never be derived from different reviews.
    val prisonId = ratingStage?.prisonId ?: review.prisonId

    return CsraDetailedRating(
      prisonerNumber = prisonerNumber,
      status = status,
      reason = reason,
      rating = review.finalResult ?: review.interimResult,
      provisionalRating = review.interimResult,
      finalRating = review.finalResult,
      // Derived from the rating itself, not the status argument: an in-progress review carrying an interim
      // rating is provisional, but arrives here with status IN_PROGRESS.
      provisional = review.finalResult == null && review.interimResult != null,
      inheritedAfterTransfer = review.finalResult == null &&
        review.interimResult != null &&
        review.status == CsraReviewStatus.CLOSED &&
        review.closureReason == CsraClosureReason.NOT_COMPLETED_PRISONER_TRANSFER,
      // Narrower than `provisional`: only a new-model review produces an interim rating, so an
      // assessment's Day 1 rating and a migrated NOMIS one still in provisional status read as
      // PROVISIONAL. Named for the DTO field, not the `ratingStage` entity local above.
      ratingStage = ratingStageFor(review.type, review.finalResult, review.interimResult),
      reviewId = review.id,
      prisonId = prisonId,
      prisonName = prisonId?.let { prisonNames[it] ?: it },
      assessmentComment = finalStage?.assessmentComment ?: legacyComment?.let { it.reviewComment ?: it.comment },
      provisionalAssessmentComment = provisionalStage?.assessmentComment,
      riskTo = ratingStage?.riskTo?.map { CsraRiskToDetail(it.category, it.details) }.orEmpty(),
      vulnerabilities = ratingStage?.vulnerabilities?.map { CsraVulnerabilityDetail(it.category, it.details) }.orEmpty(),
      provisionalDate = provisionalStage?.completedAt?.toLocalDate() ?: review.interimResultDate,
      finalDate = finalStage?.completedAt?.toLocalDate() ?: review.finalResultDate,
      provisionalCompletedBy = provisionalStage?.completedBy,
      finalCompletedBy = finalStage?.completedBy,
      provisionalTime = provisionalStage?.completedAt?.toLocalTime(),
      finalTime = finalStage?.completedAt?.toLocalTime(),
      nextReviewDate = nextReviewDate,
      startedBy = review.createdBy,
      startedAt = review.createdAt,
      type = review.type,
      assessmentType = review.type.toAssessmentBucket(),
      inProgress = inProgress?.let {
        CsraInProgressReview(
          reviewId = it.id!!,
          type = it.type,
          assessmentType = it.type.toAssessmentBucket(),
          startedBy = it.createdBy,
          startedAt = it.createdAt,
          prisonId = it.prisonId,
          prisonName = it.prisonId?.let { id -> prisonNames[id] ?: id },
        )
      },
      legacy = nomis?.toLegacyReviewDetail(),
      stages = stages.map { it.toStageAnswersDto() },
    )
  }

  fun getCsraHistory(
    prisonerNumber: String,
    page: Int,
    size: Int,
    fromDate: LocalDate?,
    toDate: LocalDate?,
    establishments: List<String>?,
    ratings: List<CsraRatingFilter>?,
  ): CsraReviewHistory {
    val results = ratings?.mapNotNull { it.toResult() }?.distinct()?.takeIf { it.isNotEmpty() }
    val spec = CsraReviewSpecifications.history(prisonerNumber, fromDate, toDate, establishments, results)
    val pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("assessmentDate"), Sort.Order.desc("id")))

    // The fine-grained rating filters cannot be expressed as a Specification (they depend on the adjacent
    // NOMIS row), so only that path pages in memory. Without them, the database does the paging and sorting.
    val reviews = if (ratings?.isNotEmpty() == true) {
      val matchingReviews = csraReviewRepository.findAll(spec)
      val nomisByReviewId = nomisByReviewId(matchingReviews.mapNotNull { it.id })
      val filteredReviews = matchingReviews
        .filter { review -> ratings.any { it.matchesHistory(review, nomisByReviewId[review.id]) } }
        .sortedWith(compareByDescending<CsraReviewEntity> { it.assessmentDate }.thenByDescending { it.id })
      val fromIndex = pageable.offset.toInt().coerceAtMost(filteredReviews.size)
      val toIndex = (fromIndex + pageable.pageSize).coerceAtMost(filteredReviews.size)
      PageImpl(filteredReviews.subList(fromIndex, toIndex), pageable, filteredReviews.size.toLong())
    } else {
      csraReviewRepository.findAll(spec, pageable)
    }

    val reviewIds = reviews.content.mapNotNull { it.id }
    val stagesByReviewId = stagesByReviewId(reviewIds)
    val nomisByReviewId = nomisByReviewId(reviewIds)
    val prisonNames = prisonRegisterClient.getPrisonNames()
    val content = reviews.content.map { it.toSummary(stagesByReviewId[it.id], nomisByReviewId[it.id], prisonNames) }

    return CsraReviewHistory(
      summary = buildSummary(prisonerNumber),
      content = content,
      page = reviews.number,
      size = reviews.size,
      totalElements = reviews.totalElements,
      totalPages = reviews.totalPages,
    )
  }

  private fun buildSummary(prisonerNumber: String): CsraReviewHistorySummary {
    val rows = csraReviewRepository.findSummaryRows(prisonerNumber)
    val highDates = rows.filter { it.result.isHigh() }.map { it.assessmentDate }
    val dates = rows.map { it.assessmentDate }
    val reviews = csraReviewRepository.findAllByPrisonerNumberAndSupersededAtIsNull(prisonerNumber)
      .filter { it.status != CsraReviewStatus.ARCHIVED }
    val nomisByReviewId = csraReviewNomisRepository.findAllByCsraReviewIdIn(reviews.mapNotNull { it.id })
      .associateBy { it.csraReview.id }

    return CsraReviewHistorySummary(
      totalCsras = rows.size,
      highCount = highDates.size,
      standardCount = rows.size - highDates.size,
      firstAssessmentDate = dates.minOrNull(),
      lastAssessmentDate = dates.maxOrNull(),
      lastHighDate = highDates.maxOrNull(),
      ratings = buildRatings(reviews, nomisByReviewId),
      establishments = buildEstablishments(rows),
    )
  }

  /** Distinct fine-grained ratings across a prisoner's whole history, including legacy NOMIS levels. */
  private fun buildRatings(
    reviews: List<CsraReviewEntity>,
    nomisByReviewId: Map<UUID?, CsraReviewNomisEntity>,
  ): List<CsraRatingFilter> = CsraRatingFilter.ordered(
    reviews.flatMap { review -> ratingFiltersFor(review, nomisByReviewId[review.id]) },
  )

  private fun ratingFiltersFor(review: CsraReviewEntity, nomis: CsraReviewNomisEntity?): List<CsraRatingFilter> {
    val filters = mutableListOf<CsraRatingFilter>()

    review.finalResult?.let { finalResult ->
      filters += when (finalResult) {
        CsraResult.HIGH -> CsraRatingFilter.HIGH
        CsraResult.HIGH_GENERAL -> CsraRatingFilter.HIGH_GENERAL
        CsraResult.HIGH_SPECIFIC -> CsraRatingFilter.HIGH_SPECIFIC
        CsraResult.STANDARD -> if (nomis != null) CsraRatingFilter.STANDARD_LEGACY else CsraRatingFilter.STANDARD
      }
      legacyLevelFilter(nomis)?.let { filters += it }
      return filters
    }

    review.interimResult?.let { interimResult ->
      filters += when (interimResult) {
        CsraResult.HIGH_GENERAL -> if (review.type == CsraType.CSRA_REVIEW) CsraRatingFilter.HIGH_GENERAL_INTERIM else CsraRatingFilter.HIGH_GENERAL_PROVISIONAL
        CsraResult.HIGH_SPECIFIC -> CsraRatingFilter.HIGH_SPECIFIC_PROVISIONAL
        CsraResult.HIGH -> CsraRatingFilter.HIGH
        CsraResult.STANDARD -> if (nomis != null) CsraRatingFilter.STANDARD_LEGACY else CsraRatingFilter.STANDARD
      }
      legacyLevelFilter(nomis)?.let { filters += it }
      return filters
    }

    // An unrated review (e.g. a legacy NOMIS PEND) never appears in the history list, so offers no filter.
    return emptyList()
  }

  private fun legacyLevelFilter(nomis: CsraReviewNomisEntity?): CsraRatingFilter? = when (nomis?.resolvedLevel()) {
    CsraLevel.HI -> CsraRatingFilter.HIGH
    CsraLevel.HI_GEN -> CsraRatingFilter.HIGH_GENERAL
    CsraLevel.HI_SPFC -> CsraRatingFilter.HIGH_SPECIFIC
    CsraLevel.STANDARD -> CsraRatingFilter.STANDARD_LEGACY
    CsraLevel.LOW -> CsraRatingFilter.LOW
    CsraLevel.MED -> CsraRatingFilter.MED
    else -> null
  }

  private fun CsraRatingFilter.matchesHistory(review: CsraReviewEntity, nomis: CsraReviewNomisEntity?): Boolean {
    val stage = review.historyRatingStage(nomis)
    val rating = review.finalResult ?: review.interimResult
    val legacyLevel = nomis?.resolvedLevel()
    return when (this) {
      CsraRatingFilter.STANDARD_LEGACY -> rating == CsraResult.STANDARD && legacyLevel == CsraLevel.STANDARD
      CsraRatingFilter.LOW -> rating == CsraResult.STANDARD && legacyLevel == CsraLevel.LOW
      CsraRatingFilter.MED -> rating == CsraResult.STANDARD && legacyLevel == CsraLevel.MED
      // A NOMIS review has no rating stage, so a High General or High Specific recorded in NOMIS matches on
      // the result alone.
      CsraRatingFilter.HIGH_GENERAL, CsraRatingFilter.HIGH_SPECIFIC ->
        if (nomis != null && review.finalResult != null) rating == toResult() else matches(rating, stage)
      else -> matches(rating, stage)
    }
  }

  private fun CsraReviewEntity.historyRatingStage(nomis: CsraReviewNomisEntity?): CsraRatingStage? = when {
    finalResult != null -> if (nomis != null) null else CsraRatingStage.FINAL
    interimResult == null -> null
    type == CsraType.CSRA_REVIEW -> CsraRatingStage.INTERIM
    else -> CsraRatingStage.PROVISIONAL
  }

  /** The distinct establishments across a prisoner's whole history, name-resolved and name-sorted. */
  private fun buildEstablishments(rows: List<CsraSummaryRow>): List<CsraEstablishment> {
    val prisonIds = rows.mapNotNull { it.prisonId }.distinct()
    if (prisonIds.isEmpty()) return emptyList()
    val names = prisonRegisterClient.getPrisonNames()
    return prisonIds
      .map { CsraEstablishment(prisonId = it, prisonName = names[it] ?: it) }
      .sortedBy { it.prisonName }
  }

  /**
   * The FINAL and PROVISIONAL/INTERIM stage of each review on the page, with their risk selections, in a
   * single query. Legacy rows have no stages and fall back to their NOMIS record.
   */
  private fun stagesByReviewId(reviewIds: List<UUID>): Map<UUID, ReviewStages> {
    if (reviewIds.isEmpty()) return emptyMap()
    val allStages = csraAssessmentStageRepository.findAllByCsraReviewIdInWithRiskSelections(reviewIds)
      .groupBy { it.csraReview.id }
    return reviewIds.associateWith { id ->
      val stages = allStages[id].orEmpty()
      ReviewStages(
        final = stages.firstOrNull { it.stage == CsraAssessmentStage.FINAL },
        // PROVISIONAL (assessment) and INTERIM (review) are the same slot for this purpose; a review
        // carries one or the other, never both, so the order they are coalesced in does not matter.
        provisional = stages.firstOrNull {
          it.stage == CsraAssessmentStage.PROVISIONAL || it.stage == CsraAssessmentStage.INTERIM
        },
      )
    }
  }

  /** The adjacent NOMIS record for each migrated review on the page, in batch. Absent for new-model rows. */
  private fun nomisByReviewId(reviewIds: List<UUID>): Map<UUID?, CsraReviewNomisEntity> {
    if (reviewIds.isEmpty()) return emptyMap()
    return csraReviewNomisRepository.findAllByCsraReviewIdIn(reviewIds).associateBy { it.csraReview.id }
  }

  private fun nomisComment(nomis: CsraReviewNomisEntity?): String? = nomis?.reviewComment ?: nomis?.comment

  private fun CsraReviewEntity.toSummary(
    stages: ReviewStages?,
    nomis: CsraReviewNomisEntity?,
    prisonNames: Map<String, String>,
  ): CsraReviewSummary {
    val finalStage = stages?.final
    val provisionalStage = stages?.provisional
    // The stage that produced the rating shown on the row: the final stage once complete, otherwise the first.
    val ratingStage = finalStage ?: provisionalStage
    val finalRating = finalResult
    val provisionalRating = interimResult
    // Legacy rows have no stages, so their single NOMIS comment belongs to whichever rating the row carries.
    val legacyComment = nomisComment(nomis)
    val finalComment = finalStage?.assessmentComment ?: legacyComment?.takeIf { finalRating != null }
    val provisionalComment = provisionalStage?.assessmentComment
      ?: legacyComment?.takeIf { finalRating == null && provisionalRating != null }
    // Same rule as getCurrentRating so a review shows the same dates on both screens.
    val finalDate = finalStage?.completedAt?.toLocalDate() ?: finalResultDate
    val provisionalDate = provisionalStage?.completedAt?.toLocalDate() ?: interimResultDate

    @Suppress("DEPRECATION")
    return CsraReviewSummary(
      id = id!!,
      type = type,
      assessmentType = type.toAssessmentBucket(),
      rating = finalRating ?: provisionalRating,
      reviewComment = finalComment ?: provisionalComment,
      recordedDate = finalResultDate ?: assessmentDate,
      finalRating = finalRating,
      finalReviewComment = finalComment,
      finalRecordedDate = finalDate,
      finalPrisonId = finalStage?.prisonId,
      finalPrisonName = finalStage?.prisonId?.let { prisonNames[it] ?: it },
      provisionalRating = provisionalRating,
      provisionalReviewComment = provisionalComment,
      provisionalRecordedDate = provisionalRating?.let { provisionalDate ?: assessmentDate },
      provisionalPrisonId = provisionalStage?.prisonId,
      provisionalPrisonName = provisionalStage?.prisonId?.let { prisonNames[it] ?: it },
      interimReviewer = provisionalStage
        ?.takeIf { it.stage == CsraAssessmentStage.INTERIM }
        ?.completedBy,
      closureReason = closureReason,
      riskTo = ratingStage?.riskTo?.map { CsraRiskToDetail(it.category, it.details) }.orEmpty(),
      vulnerabilities = ratingStage?.vulnerabilities?.map { CsraVulnerabilityDetail(it.category, it.details) }.orEmpty(),
      prisonId = prisonId,
      prisonName = prisonId?.let { prisonNames[it] ?: it },
      legacy = nomis?.toLegacyDetail(assessmentDate),
    )
  }

  /** The two stages a review can carry, fetched together so neither is looked up twice. */
  private data class ReviewStages(
    val final: CsraAssessmentStageEntity?,
    val provisional: CsraAssessmentStageEntity?,
  )

  private companion object {
    val log: Logger = LoggerFactory.getLogger(CsraReviewService::class.java)

    /** prisoner-search's `prisonId` for a prisoner between establishments. */
    private const val IN_TRANSIT = "TRN"

    /** Chunk the roll when querying so the `IN (...)` list stays a sane size for large prisons. */
    private const val RATING_COUNT_BATCH_SIZE = 1000

    /**
     * Severity ordering for the RATING sort:
     * No rating < Standard < High < High-specific < High-specific (provisional) < High-specific (interim)
     * < High-general < High-general (provisional) < High-general (interim).
     *
     * An unconfirmed rating sorts above its confirmed equivalent, and a review's interim above an
     * assessment's provisional, because an unconfirmed high is the one most in need of attention.
     */
    private fun ratingSortOrder(rating: CsraResult?, stage: CsraRatingStage?): Int = when (rating) {
      null -> 0
      CsraResult.STANDARD -> 1
      CsraResult.HIGH -> 2
      CsraResult.HIGH_SPECIFIC -> 3 + stageOffset(stage)
      CsraResult.HIGH_GENERAL -> 6 + stageOffset(stage)
    }

    /** How far above its confirmed equivalent an unconfirmed rating sorts. */
    private fun stageOffset(stage: CsraRatingStage?): Int = when (stage) {
      CsraRatingStage.INTERIM -> 2
      CsraRatingStage.PROVISIONAL -> 1
      else -> 0
    }
  }
}
