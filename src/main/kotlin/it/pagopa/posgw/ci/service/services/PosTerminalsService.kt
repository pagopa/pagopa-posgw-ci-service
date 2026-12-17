package it.pagopa.posgw.ci.service.services

import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionResponseDto
import it.pagopa.posgw.ci.service.client.PspServiceClient
import it.pagopa.posgw.ci.service.exception.TerminalsNotFoundException
import it.pagopa.posgw.ci.service.mapper.toCiResponse
import it.pagopa.posgw.ci.service.mapper.toPosTerminalDto
import it.pagopa.posgw.ci.service.mapper.toPspServiceRequest
import java.util.UUID
import kotlin.collections.emptyList
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono

@Service
class PosTerminalsService(
    private val pspServiceClient: PspServiceClient,
) {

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
        Mono.justOrEmpty(includeTerminals)
            .filter { it }
            .flatMap {
                pspServiceClient
                    .getPosTerminalList(posSessionRequestDto.toPspServiceRequest(), xCorrelationId)
                    .filter { it.toPosTerminalDto().isNotEmpty() }
                    .switchIfEmpty(
                        // If the list is empty, 404 error will be returned
                        Mono.error(
                            TerminalsNotFoundException(
                                "Terminal list is empty",
                                posSessionRequestDto.creditorInstitution.fiscalCode)))
                    .map { posResponse ->
                        posResponse.toPosTerminalDto()
                    }
            }
            .switchIfEmpty(Mono.just(emptyList()))
            // TODO: initSession to transactionHandler to get transactionId
            .map {
                PosSessionResponseDto(
                    sessionId = UUID.randomUUID(), // TODO: change with transactionId from
                    // transactionHandler
                    terminals = it)
            }
}
