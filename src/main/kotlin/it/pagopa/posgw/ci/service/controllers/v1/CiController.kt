package it.pagopa.posgw.ci.service.controllers.v1

import it.pagopa.generated.posgw.ci.service.v1.api.PosApi
import it.pagopa.generated.posgw.ci.service.v1.model.AuthorizationCallbackRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PaymentRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PaymentResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.SessionStatusResponseDto
import it.pagopa.posgw.ci.service.services.PosTerminalsService
import java.util.UUID
import kotlinx.coroutines.reactive.awaitSingle
import org.slf4j.Logger
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class CiController(private val posTerminalsService: PosTerminalsService) : PosApi {
    override suspend fun ciCreatePosPayment(
        sessionId: UUID,
        xCorrelationId: UUID,
        paymentRequestDto: PaymentRequestDto
    ): ResponseEntity<PaymentResponseDto> {
        TODO("Not yet implemented")
    }

    override suspend fun ciGetPosTerminalList(
        xCorrelationId: UUID,
        posSessionRequestDto: PosSessionRequestDto
    ): ResponseEntity<PosResponseDto> =
        posTerminalsService
            .getPosTerminalList(posSessionRequestDto, xCorrelationId)
            .map { ResponseEntity.ok(it) }
            .awaitSingle()

    override suspend fun ciInitSession(
        xCorrelationId: UUID,
        posSessionRequestDto: PosSessionRequestDto,
        includeTerminals: Boolean?
    ): ResponseEntity<PosSessionResponseDto> =
        posTerminalsService
            .initSession(posSessionRequestDto, includeTerminals, xCorrelationId)
            .map { ResponseEntity.ok(it) }
            .awaitSingle()

    override suspend fun ciNotifyAuthorizationOutcome(
        sessionId: UUID,
        xCorrelationId: UUID,
        authorizationCallbackRequestDto: AuthorizationCallbackRequestDto
    ): ResponseEntity<Unit> {
        TODO("Not yet implemented")
    }

    override suspend fun posGatewayGetPaymentSession(
        sessionId: UUID,
        xCorrelationId: UUID
    ): ResponseEntity<SessionStatusResponseDto> {
        TODO("Not yet implemented")
    }
}
