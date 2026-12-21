package it.pagopa.posgw.ci.service.services

import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusCodeDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusDto
import it.pagopa.posgw.ci.service.client.PspServiceClient
import it.pagopa.posgw.ci.service.client.TransactionHandlerClient
import it.pagopa.posgw.ci.service.exception.TerminalsNotFoundException
import it.pagopa.posgw.ci.service.mapper.toCiResponse
import it.pagopa.posgw.ci.service.mapper.toPosSessionRequestTransactionHandlerDto
import it.pagopa.posgw.ci.service.mapper.toPspServiceRequest
import it.pagopa.posgw.common.utils.LogTracingUtils
import java.util.UUID
import kotlin.collections.emptyList
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono

@Service
class PosTerminalsService(
    private val pspServiceClient: PspServiceClient,
    private val transactionHandlerClient: TransactionHandlerClient
) {

    val logger: Logger = LoggerFactory.getLogger(javaClass.name)

    fun getPosTerminalList(
        request: PosSessionRequestDto,
        xCorrelationId: UUID
    ): Mono<PosResponseDto> =
        pspServiceClient.getPosTerminalList(request.toPspServiceRequest(), xCorrelationId).map {
            it.toCiResponse()
        }

    fun initSession(
        posSessionRequestDto: PosSessionRequestDto,
        includeTerminals: Boolean?,
        xCorrelationId: UUID
    ): Mono<PosSessionResponseDto> =
        pspServiceClient
            .getPosTerminalList(posSessionRequestDto.toPspServiceRequest(), xCorrelationId)
            .filter { it.terminals.isNotEmpty() }
            .switchIfEmpty(
                // If the list is empty, 404 error will be returned
                Mono.error(
                    TerminalsNotFoundException(
                        "Terminal list is empty",
                        posSessionRequestDto.psp.id,
                        posSessionRequestDto.creditorInstitution.fiscalCode)))
            .flatMap {
                val terminals = it.terminals
                val terminalsIdsList = terminals.map { terminal -> terminal.id }
                val posRequestTransactionHandler =
                    posSessionRequestDto.toPosSessionRequestTransactionHandlerDto(terminalsIdsList)
                transactionHandlerClient
                    .createSession(posRequestTransactionHandler, xCorrelationId)
                    .map { transactionHandlerResponse ->
                        if (includeTerminals != null && includeTerminals) {
                            PosSessionResponseDto(
                                sessionId = transactionHandlerResponse.sessionId,
                                terminals =
                                    terminals.map { t ->
                                        PosTerminalDto(
                                            id = t.id,
                                            description = t.description,
                                            status = PosTerminalStatusDto.forValue(t.status.value),
                                            statusCode =
                                                t.statusCode?.let { code ->
                                                    PosTerminalStatusCodeDto.forValue(code.value)
                                                })
                                    })
                        } else {
                            // If includeTerminals is false or null, return an empty list of
                            // terminals
                            PosSessionResponseDto(
                                sessionId = transactionHandlerResponse.sessionId,
                                terminals = emptyList())
                        }
                    }
            }
            .doOnNext {
                LogTracingUtils.loggerTracingUtils()
                    .dependency(LogTracingUtils.TRANSACTION_HANDLER_POSGTW_DEPENDENCY)
                    .details(
                        mapOf(
                            "psp_id" to posSessionRequestDto.psp.id,
                            "organization_fiscal_code" to
                                posSessionRequestDto.creditorInstitution.fiscalCode,
                        ))
                    .success()
                    .logInfo(logger, "POS session created successfully")
            }
}
