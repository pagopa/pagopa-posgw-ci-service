package it.pagopa.posgw.ci.service.services

import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.posgw.ci.service.client.PspServiceClient
import it.pagopa.posgw.ci.service.mapper.toCiResponse
import it.pagopa.posgw.ci.service.mapper.toPspServiceRequest
import java.util.UUID
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono

@Service
class PosTerminalsService(private val pspServiceClient: PspServiceClient) {

    fun getPosTerminalList(
        request: PosSessionRequestDto,
        xCorrelationId: UUID
    ): Mono<PosResponseDto> =
        pspServiceClient.getPosTerminalList(request.toPspServiceRequest(), xCorrelationId).map {
            it.toCiResponse()
        }
}
