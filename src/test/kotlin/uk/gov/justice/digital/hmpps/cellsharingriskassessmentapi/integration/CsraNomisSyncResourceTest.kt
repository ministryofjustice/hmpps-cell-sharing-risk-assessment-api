package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.integration

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.expectBody
import org.springframework.web.reactive.function.BodyInserters
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.CsraCommitteeCode
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.CsraLevel
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.CsraMigrationResponse
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.CsraOverrideReasonCode
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.CsraStatus
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.dto.migration.SyncResult
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraResult
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.CsraReviewStatus
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraNextReviewRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraReviewNomisRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.jpa.repository.CsraReviewRepository
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.service.InformationSource
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class CsraNomisSyncResourceTest : SqsIntegrationTestBase() {

  @Autowired
  private lateinit var csraReviewRepository: CsraReviewRepository

  @Autowired
  private lateinit var csraReviewNomisRepository: CsraReviewNomisRepository

  @Autowired
  private lateinit var csraNextReviewRepository: CsraNextReviewRepository

  private val syncRole = listOf("ROLE_PRISONER_CSRA__SYNC__RW")

  // A single review mirroring the producer's payload (extra legacy fields are ignored on bind).
  private fun reviewJson(
    bookingId: Long = 1234567,
    nomisSequence: Int = 1,
    nextReviewDate: String = "2026-05-22",
    assessmentDate: String = "2025-11-22",
  ) = """
    {
      "bookingId": $bookingId,
      "nomisSequence": $nomisSequence,
      "assessmentPrisonId": "LEI",
      "assessmentDate": "$assessmentDate",
      "assessmentType": "CSR",
      "calculatedLevel": "STANDARD",
      "overrideLevel": "STANDARD",
      "overrideReasonCode": "SECURITY",
      "score": 1000,
      "status": "A",
      "committeeCode": "REVIEW",
      "nextReviewDate": "$nextReviewDate",
      "comment": "All good",
      "createdDateTime": "2025-12-06T12:34:56",
      "createdBy": "NQP56Y",
      "reviewLevel": "HI",
      "evaluationDate": "2025-12-08",
      "reviewDetails": [
        { "code": "SEC1", "questions": [ { "code": "Q1", "responses": [ { "code": "R1", "answer": "Yes" } ] } ] }
      ]
    }
  """.trimIndent()

  @Nested
  inner class Migrate {
    @Test
    fun `migrates for a prison CSRA is not switched on for - NOMIS ingest is deliberately not gated`() {
      // No active_agency row: IntegrationTestBase clears the table before every test. NOMIS remains the
      // source of truth during rollout, so migration catch-up must land whatever a prison's state is
      // (MAPA-363). If someone adds rejectIfPrisonNotActive to CsraMigrationSyncService, this fails.
      webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("[${reviewJson(10, 1, "2026-05-01")}]"))
        .exchange()
        .expectStatus().isCreated
    }

    @Test
    fun `persists each review and returns the ids`() {
      val migrated = webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("[${reviewJson(10,1,"2026-05-01")},${reviewJson(10,2,"2026-05-02")},${reviewJson(11,3,"2026-05-03")}]"))
        .exchange()
        .expectStatus().isCreated
        .expectBody<List<CsraMigrationResponse>>()
        .returnResult().responseBody!!

      assertThat(migrated.size).isEqualTo(3)
      assertThat(migrated[0].id).isNotNull()
      assertThat(migrated[0].bookingId).isEqualTo(10)
      assertThat(migrated[0].nomisSequence).isEqualTo(1)

      assertThat(migrated[1].id).isNotNull()
      assertThat(migrated[1].bookingId).isEqualTo(10)
      assertThat(migrated[1].nomisSequence).isEqualTo(2)

      assertThat(migrated[2].id).isNotNull()
      assertThat(migrated[2].bookingId).isEqualTo(11)
      assertThat(migrated[2].nomisSequence).isEqualTo(3)

      // Check data is readable back via the read endpoint
      webTestClient.get().uri("/csra-review/${migrated[0].id}")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.id").isEqualTo(migrated[0].id.toString())
        .jsonPath("$.prisonerNumber").isEqualTo("A1234BC")
        .jsonPath("$.prisonId").isEqualTo("LEI")
        .jsonPath("$.type").isEqualTo("RATING")
        .jsonPath("$.finalResult").isEqualTo("HIGH")
        .jsonPath("$.finalResultDate").isEqualTo("2025-12-08")

      // the prisoner's single next review date comes from their latest review (same assessment date, so
      // the last review migrated wins the tie)
      val nextReview = csraNextReviewRepository.findByPrisonerNumber("A1234BC")!!
      assertThat(nextReview.nextReviewDate).isEqualTo(LocalDate.parse("2026-05-03"))
      assertThat(nextReview.setByReviewId).isEqualTo(migrated[2].id)
      // and each review keeps the date it set
      assertThat(csraReviewRepository.findById(migrated[2].id).orElseThrow().nextReviewDate).isEqualTo(LocalDate.parse("2026-05-03"))

      // the additional NOMIS data, including the Q&A blob, is persisted alongside each core review
      val nomis = csraReviewNomisRepository.findByCsraReviewId(migrated[0].id)!!
      assertThat(nomis.score).isEqualByComparingTo(BigDecimal("1000"))
      assertThat(nomis.status).isEqualTo(CsraStatus.A)
      assertThat(nomis.calculatedLevel).isEqualTo(CsraLevel.STANDARD)
      assertThat(nomis.overrideLevel).isEqualTo(CsraLevel.STANDARD)
      assertThat(nomis.overrideReasonCode).isEqualTo(CsraOverrideReasonCode.SECURITY)
      assertThat(nomis.reviewLevel).isEqualTo(CsraLevel.HI)
      assertThat(nomis.committeeCode).isEqualTo(CsraCommitteeCode.REVIEW)
      assertThat(nomis.comment).isEqualTo("All good")
      assertThat(nomis.reviewDetails).singleElement()
        .satisfies({ section -> assertThat(section.code).isEqualTo("SEC1") })
      assertThat(csraReviewNomisRepository.findByCsraReviewId(migrated[2].id)).isNotNull()
    }

    @Test
    fun `handles reviews that already exist`() {
      val migrated = webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            "[${reviewJson(10, 1, "2026-05-01")},${reviewJson(10, 2, "2026-05-02")},${reviewJson(11, 3, "2026-05-03")}]",
          ),
        )
        .exchange()
        .expectStatus().isCreated
        .expectBody<List<CsraMigrationResponse>>()
        .returnResult().responseBody!!

      assertThat(migrated.size).isEqualTo(3)
      val nomisMigratedFromDb = csraReviewNomisRepository.findAllByCsraReviewIdIn(migrated.map { it.id })

      // re-migrate the same reviews: they are recreated with new ids, and the old ones are deleted
      val remigrated = webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(
          BodyInserters.fromValue(
            "[${reviewJson(10, 1, "2026-05-01")},${reviewJson(10, 2, "2026-05-02")},${reviewJson(11, 3, "2026-05-03")}]",
          ),
        )
        .exchange()
        .expectStatus().isCreated
        .expectBody<List<CsraMigrationResponse>>()
        .returnResult().responseBody!!

      val remigratedFromDb = csraReviewRepository.findAllByPrisonerNumber("A1234BC")
      val nomisRemigratedFromDb = csraReviewNomisRepository.findAllByCsraReviewIdIn(remigratedFromDb.map { it.id!! })
      assertThat(remigratedFromDb.size).isEqualTo(3)
      assertThat(nomisRemigratedFromDb.size).isEqualTo(3)
      assertThat(remigratedFromDb.map { it.id!! }).containsExactlyInAnyOrder(*(remigrated.map { it.id }).toTypedArray())

      assertThat(csraReviewRepository.findByIdOrNull(migrated[0].id)).isNull()
      assertThat(csraReviewRepository.findByIdOrNull(migrated[1].id)).isNull()
      assertThat(csraReviewRepository.findByIdOrNull(migrated[2].id)).isNull()
      assertThat(csraReviewRepository.findByIdOrNull(remigrated[0].id)).isNotNull()
      assertThat(csraReviewRepository.findByIdOrNull(remigrated[1].id)).isNotNull()
      assertThat(csraReviewRepository.findByIdOrNull(remigrated[2].id)).isNotNull()

      assertThat(csraReviewNomisRepository.findByIdOrNull(nomisMigratedFromDb[0].id!!)).isNull()
      assertThat(csraReviewNomisRepository.findByIdOrNull(nomisMigratedFromDb[1].id!!)).isNull()
      assertThat(csraReviewNomisRepository.findByIdOrNull(nomisMigratedFromDb[2].id!!)).isNull()
      assertThat(csraReviewNomisRepository.findByIdOrNull(nomisRemigratedFromDb[0].id!!)).isNotNull()
      assertThat(csraReviewNomisRepository.findByIdOrNull(nomisRemigratedFromDb[1].id!!)).isNotNull()
      assertThat(csraReviewNomisRepository.findByIdOrNull(nomisRemigratedFromDb[2].id!!)).isNotNull()
    }

    @Test
    fun `returns 400 for an invalid enum value`() {
      val badJson = reviewJson().replace("\"assessmentType\": \"CSR\"", "\"assessmentType\": \"NOPE\"")
      webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("[$badJson]"))
        .exchange()
        .expectStatus().isBadRequest
    }

    @Test
    fun `returns 401 without a token`() {
      webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("[${reviewJson()}]"))
        .exchange()
        .expectStatus().isUnauthorized
    }

    @Test
    fun `returns 403 with the wrong role`() {
      webTestClient.post().uri("/nomis-sync/migrate/A1234BC")
        .headers(setAuthorisation(roles = listOf("ROLE_SOMETHING_ELSE")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("[${reviewJson()}]"))
        .exchange()
        .expectStatus().isForbidden
    }
  }

  @Nested
  inner class Sync {
    @Test
    fun `creates a review when no csraReviewId is supplied then updates it when supplied`() {
      val createBody = webTestClient.post().uri("/nomis-sync/sync/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": ${reviewJson()} }"""))
        .exchange()
        .expectStatus().isCreated
        .expectBody()
        .jsonPath("$.created").isEqualTo(true)
        .returnResult().responseBody!!
      val created = objectMapper.readValue(createBody, SyncResult::class.java)

      // sync again with the id -> update (200)
      val updateJson = reviewJson().replace("\"reviewLevel\": \"HI\"", "\"reviewLevel\": \"STANDARD\"")
      webTestClient.post().uri("/nomis-sync/sync/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "csraReviewId": "${created.csraReviewId}", "review": $updateJson }"""))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.created").isEqualTo(false)
        .jsonPath("$.csraReviewId").isEqualTo(created.csraReviewId.toString())

      // the update is persisted: result changed and last-modified populated
      webTestClient.get().uri("/csra-review/${created.csraReviewId}")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.finalResult").isEqualTo("STANDARD")
        .jsonPath("$.lastModifiedBy").isEqualTo("NQP56Y")
        .jsonPath("$.lastModifiedAt").isNotEmpty

      // the adjacent NOMIS record was created on sync-create and refreshed on sync-update
      val nomis = csraReviewNomisRepository.findByCsraReviewId(created.csraReviewId)!!
      assertThat(nomis.reviewLevel).isEqualTo(CsraLevel.STANDARD)
      assertThat(nomis.reviewDetails).singleElement()
        .satisfies({ section -> assertThat(section.code).isEqualTo("SEC1") })
    }

    @Test
    fun `an unapproved NOMIS rating becomes the prisoner's final current rating`() {
      // No approved level — which is true of every NOMIS review, and approval was a governance step in
      // any case. The calculated level is the rating NOMIS shows, and
      // it is settled: there is nothing left to complete, so it is final rather than provisional.
      val pendingJson = reviewJson()
        .replace("\"reviewLevel\": \"HI\",", "")
        .replace("\"calculatedLevel\": \"STANDARD\"", "\"calculatedLevel\": \"HI\"")

      webTestClient.post().uri("/nomis-sync/sync/P1111PP")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": $pendingJson }"""))
        .exchange()
        .expectStatus().isCreated

      webTestClient.get().uri("/csra-review/prisoner/P1111PP/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").isEqualTo("HIGH")
        .jsonPath("$.provisional").isEqualTo(false)
    }

    @Test
    fun `a review NOMIS still holds as provisional becomes a provisional current rating`() {
      val provisionalJson = reviewJson()
        .replace("\"reviewLevel\": \"HI\",", "")
        .replace("\"calculatedLevel\": \"STANDARD\"", "\"calculatedLevel\": \"HI\"")
        .replace("\"status\": \"A\"", "\"status\": \"P\"")

      webTestClient.post().uri("/nomis-sync/sync/P2222PP")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": $provisionalJson }"""))
        .exchange()
        .expectStatus().isCreated

      webTestClient.get().uri("/csra-review/prisoner/P2222PP/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").isEqualTo("HIGH")
        .jsonPath("$.provisional").isEqualTo(true)
    }

    @Test
    fun `a review level is the rating even where the calculated and override levels are higher`() {
      // A review that lowered a high score. NOMIS and prison-api show Standard; a calculated or override
      // level can never beat a review level that is not PEND (MAPA-468).
      val loweredJson = reviewJson()
        .replace("\"calculatedLevel\": \"STANDARD\"", "\"calculatedLevel\": \"HI\"")
        .replace("\"overrideLevel\": \"STANDARD\"", "\"overrideLevel\": \"HI\"")
        .replace("\"reviewLevel\": \"HI\"", "\"reviewLevel\": \"STANDARD\"")

      webTestClient.post().uri("/nomis-sync/sync/L1111LL")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": $loweredJson }"""))
        .exchange()
        .expectStatus().isCreated

      webTestClient.get().uri("/csra-review/prisoner/L1111LL/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").isEqualTo("STANDARD")
    }

    @Test
    fun `with no review level the stronger of the override and calculated levels is the rating`() {
      val overriddenJson = reviewJson()
        .replace("\"reviewLevel\": \"HI\",", "")
        .replace("\"calculatedLevel\": \"STANDARD\"", "\"calculatedLevel\": \"HI\"")

      webTestClient.post().uri("/nomis-sync/sync/L2222LL")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": $overriddenJson }"""))
        .exchange()
        .expectStatus().isCreated

      webTestClient.get().uri("/csra-review/prisoner/L2222LL/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").isEqualTo("HIGH")
    }

    @Test
    fun `only the prisoner's latest review sets the current next review date`() {
      fun sync(nextReviewDate: String, assessmentDate: String) {
        webTestClient.post().uri("/nomis-sync/sync/B2222BB")
          .headers(setAuthorisation(roles = syncRole))
          .contentType(MediaType.APPLICATION_JSON)
          .body(BodyInserters.fromValue("""{ "review": ${reviewJson(nextReviewDate = nextReviewDate, assessmentDate = assessmentDate)} }"""))
          .exchange()
          .expectStatus().isCreated
      }

      // first review sets it
      sync(nextReviewDate = "2026-07-10", assessmentDate = "2026-01-10")
      assertThat(csraNextReviewRepository.findByPrisonerNumber("B2222BB")!!.nextReviewDate)
        .isEqualTo(LocalDate.parse("2026-07-10"))

      // an out-of-order sync of an older review must not overwrite it
      sync(nextReviewDate = "2025-11-01", assessmentDate = "2025-05-01")
      assertThat(csraNextReviewRepository.findByPrisonerNumber("B2222BB")!!.nextReviewDate)
        .isEqualTo(LocalDate.parse("2026-07-10"))

      // a newer review does overwrite it
      sync(nextReviewDate = "2026-09-01", assessmentDate = "2026-03-01")
      assertThat(csraNextReviewRepository.findByPrisonerNumber("B2222BB")!!.nextReviewDate)
        .isEqualTo(LocalDate.parse("2026-09-01"))
    }

    @Test
    fun `returns 404 when updating an unknown csraReviewId`() {
      webTestClient.post().uri("/nomis-sync/sync/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "csraReviewId": "${UUID.randomUUID()}", "review": ${reviewJson()} }"""))
        .exchange()
        .expectStatus().isNotFound
    }

    @Test
    fun `returns 400 when the review is missing`() {
      webTestClient.post().uri("/nomis-sync/sync/A1234BC")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("{}"))
        .exchange()
        .expectStatus().isBadRequest
    }

    @Test
    fun `returns 401 without a token`() {
      webTestClient.post().uri("/nomis-sync/sync/A1234BC")
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": ${reviewJson()} }"""))
        .exchange()
        .expectStatus().isUnauthorized
    }

    @Test
    fun `returns 403 with the wrong role`() {
      webTestClient.post().uri("/nomis-sync/sync/A1234BC")
        .headers(setAuthorisation(roles = listOf("ROLE_SOMETHING_ELSE")))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": ${reviewJson()} }"""))
        .exchange()
        .expectStatus().isForbidden
    }

    @Test
    fun `a High Specific recorded in NOMIS becomes the current rating without risk-to or vulnerability details`() {
      val json = reviewJson().replace("\"reviewLevel\": \"HI\"", "\"reviewLevel\": \"HI_SPFC\"")

      webTestClient.post().uri("/nomis-sync/sync/S1111SS")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": $json }"""))
        .exchange()
        .expectStatus().isCreated

      val review = csraReviewRepository.findAllByPrisonerNumber("S1111SS").single()
      assertThat(review.finalResult).isEqualTo(CsraResult.HIGH_SPECIFIC)
      assertThat(csraReviewNomisRepository.findByCsraReviewId(review.id!!)!!.reviewLevel).isEqualTo(CsraLevel.HI_SPFC)

      webTestClient.get().uri("/csra-review/prisoner/S1111SS/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").isEqualTo("HIGH_SPECIFIC")
        .jsonPath("$.provisional").isEqualTo(false)
    }

    @Test
    fun `a High General override recorded in NOMIS outranks a calculated High`() {
      val json = reviewJson()
        .replace("\"reviewLevel\": \"HI\",", "")
        .replace("\"calculatedLevel\": \"STANDARD\"", "\"calculatedLevel\": \"HI\"")
        .replace("\"overrideLevel\": \"STANDARD\"", "\"overrideLevel\": \"HI_GEN\"")

      webTestClient.post().uri("/nomis-sync/sync/S2222SS")
        .headers(setAuthorisation(roles = syncRole))
        .contentType(MediaType.APPLICATION_JSON)
        .body(BodyInserters.fromValue("""{ "review": $json }"""))
        .exchange()
        .expectStatus().isCreated

      webTestClient.get().uri("/csra-review/prisoner/S2222SS/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").isEqualTo("HIGH_GENERAL")
    }
  }

  @Nested
  inner class Delete {
    private fun migrate(prisonerNumber: String, vararg reviews: String): List<CsraMigrationResponse> = webTestClient.post().uri("/nomis-sync/migrate/$prisonerNumber")
      .headers(setAuthorisation(roles = syncRole))
      .contentType(MediaType.APPLICATION_JSON)
      .body(BodyInserters.fromValue(reviews.joinToString(prefix = "[", postfix = "]")))
      .exchange()
      .expectStatus().isCreated
      .expectBody<List<CsraMigrationResponse>>()
      .returnResult().responseBody!!

    private fun delete(prisonerNumber: String, id: Any, roles: List<String> = syncRole) = webTestClient.delete().uri("/nomis-sync/$prisonerNumber/$id")
      .headers(setAuthorisation(roles = roles))
      .exchange()

    @Test
    fun `deletes the review and its NOMIS data, and recomputes the next review date from the remaining reviews`() {
      val migrated = migrate(
        "A1111DD",
        reviewJson(10, 1, "2026-05-01", assessmentDate = "2025-11-01"),
        reviewJson(10, 2, "2026-05-02", assessmentDate = "2025-11-02"),
      )
      assertThat(csraNextReviewRepository.findByPrisonerNumber("A1111DD")!!.setByReviewId).isEqualTo(migrated[1].id)

      delete("A1111DD", migrated[1].id).expectStatus().isNoContent

      assertThat(csraReviewRepository.findById(migrated[1].id)).isEmpty
      assertThat(csraReviewNomisRepository.findByCsraReviewId(migrated[1].id)).isNull()
      assertThat(csraReviewRepository.findById(migrated[0].id)).isPresent
      val nextReview = csraNextReviewRepository.findByPrisonerNumber("A1111DD")!!
      assertThat(nextReview.setByReviewId).isEqualTo(migrated[0].id)
      assertThat(nextReview.nextReviewDate).isEqualTo(LocalDate.parse("2026-05-01"))
    }

    @Test
    fun `deleting the only review leaves the prisoner with no rating`() {
      val migrated = migrate("A2222DD", reviewJson(20, 1))

      delete("A2222DD", migrated.single().id).expectStatus().isNoContent

      assertThat(csraReviewRepository.findAllByPrisonerNumber("A2222DD")).isEmpty()
      webTestClient.get().uri("/csra-review/prisoner/A2222DD/current-rating")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").doesNotExist()
        .jsonPath("$.status").isEqualTo("NO_RATING")

      webTestClient.get().uri("/csra-review/prisoner/A2222DD/current-rating-summary")
        .headers(setAuthorisation(roles = listOf("ROLE_CSRA_REVIEW__R")))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.rating").doesNotExist()
        .jsonPath("$.status").isEqualTo("NO_RATING")
    }

    @Test
    fun `publishes a deleted domain event for the review, sourced from NOMIS`() {
      val migrated = migrate("A6666DD", reviewJson(60, 1))
      assertThat(getNumberOfMessagesCurrentlyOnQueue()).isZero()

      delete("A6666DD", migrated.single().id).expectStatus().isNoContent

      val event = getDomainEvents(1).single()
      assertThat(event.eventType).isEqualTo("cell.sharing.risk.assessment.deleted")
      assertThat(event.description).isEqualTo("A cell sharing risk assessment has been deleted")
      assertThat(event.additionalInformation!!.id).isEqualTo(migrated.single().id)
      assertThat(event.additionalInformation.nomsNumber).isEqualTo("A6666DD")
      assertThat(event.additionalInformation.source).isEqualTo(InformationSource.NOMIS)
    }

    @Test
    fun `returns 404 when the review does not exist`() {
      delete("A3333DD", UUID.randomUUID()).expectStatus().isNotFound
    }

    @Test
    fun `returns 409 and keeps the review when it is closed`() {
      val migrated = migrate("A4444DD", reviewJson(40, 1))
      val review = csraReviewRepository.findById(migrated.single().id).orElseThrow()
      review.status = CsraReviewStatus.CLOSED
      csraReviewRepository.save(review)

      delete("A4444DD", review.id!!).expectStatus().isEqualTo(409)

      assertThat(csraReviewRepository.findById(review.id!!)).isPresent
    }

    @Test
    fun `returns 400 when the prisoner number does not match the review`() {
      val migrated = migrate("A5555DD", reviewJson(50, 1))

      delete("A6666DD", migrated.single().id).expectStatus().isBadRequest
    }

    @Test
    fun `returns 401 without a token`() {
      webTestClient.delete().uri("/nomis-sync/D5555DD/${UUID.randomUUID()}")
        .exchange()
        .expectStatus().isUnauthorized
    }

    @Test
    fun `returns 403 with the wrong role`() {
      delete("A5555DD", UUID.randomUUID(), listOf("ROLE_SOMETHING_ELSE")).expectStatus().isForbidden
    }
  }
}
