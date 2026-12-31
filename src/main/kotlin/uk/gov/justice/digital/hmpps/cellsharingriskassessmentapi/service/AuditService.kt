package uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.microsoft.applicationinsights.TelemetryClient
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import software.amazon.awssdk.services.sqs.model.SendMessageRequest
import uk.gov.justice.digital.hmpps.cellsharingriskassessmentapi.SYSTEM_USERNAME
import uk.gov.justice.hmpps.kotlin.auth.AuthAwareAuthenticationToken
import uk.gov.justice.hmpps.sqs.HmppsQueue
import uk.gov.justice.hmpps.sqs.HmppsQueueService
import java.time.Clock
import java.time.Instant
import kotlin.jvm.java
import kotlin.to

@Service
class AuditService(
  @param:Value($$"${spring.application.name}")
  private val serviceName: String,
  private val hmppsQueueService: HmppsQueueService,
  private val telemetryClient: TelemetryClient,
  private val objectMapper: ObjectMapper,
  private val clock: Clock,
) {
  private val auditQueue by lazy { hmppsQueueService.findByQueueId("audit") as HmppsQueue }
  private val auditSqsClient by lazy { auditQueue.sqsClient }
  private val auditQueueUrl by lazy { auditQueue.queueUrl }

  companion object {
    val log: Logger = LoggerFactory.getLogger(this::class.java)
  }

  fun sendMessage(auditType: AuditType, id: String, details: Any, username: String? = null) {
    val auditEvent = AuditEvent(
      what = auditType.name,
      who = username ?: signedInUsername() ?: SYSTEM_USERNAME,
      service = serviceName,
      details = details.toJson(),
      `when` = Instant.now(clock),
    )
    log.debug("Audit {} ", auditEvent)

    val result =
      auditSqsClient.sendMessage(
        SendMessageRequest.builder()
          .queueUrl(auditQueueUrl)
          .messageBody(auditEvent.toJson())
          .build(),
      ).get()

    telemetryClient.trackEvent(
      auditEvent.what,
      mapOf("messageId" to result.messageId(), "id" to id),
      null,
    )
  }

  /**
   * The signed-in user, or null when there is none. Read from the security context directly because
   * HmppsAuthenticationHolder.username throws when nobody is signed in, which is always the case on the SQS
   * listener thread (merges, readmissions) and at startup (MAPA-454).
   */
  private fun signedInUsername(): String? = (SecurityContextHolder.getContext().authentication as? AuthAwareAuthenticationToken)?.userName

  private fun Any.toJson() = objectMapper.writeValueAsString(this)
}

data class AuditEvent(
  val what: String,
  val `when`: Instant,
  val who: String,
  val service: String,
  val details: String? = null,
)

enum class AuditType {
  CSRA_CREATED,
  CSRA_AMENDED,
  CSRA_CANCELLED,
  CSRA_DELETED,

  /**
   * A NOMIS prisoner-number merge moved a prisoner's CSRA data onto their surviving number. Not a
   * [CSRA_AMENDED]: that value is bound to a [CSRADomainEventType] and so implies a domain event went out
   * with it, whereas every merge is audited but only a merge that changes the current rating is published.
   */
  PRISONER_NUMBER_MERGE,

  /**
   * Some CSRAs were moved from one prisoner to another. Not a
   * [CSRA_AMENDED], similar to PRISONER_NUMBER_MERGE.
   */
  CSRAS_MOVED,

  /**
   * A prisoner's current rating or next review date was recalculated because the review that set it had been
   * rejected at approval in NOMIS (MAPA-526). Not a [CSRA_AMENDED], similar to PRISONER_NUMBER_MERGE.
   */
  CSRA_RATING_RECALCULATED,
}
