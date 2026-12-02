package it.pagopa.posgw.ci.service.controllers.v1

import it.pagopa.generated.posgw.ci.service.v1.api.PosApi
import it.pagopa.generated.posgw.ci.service.v1.model.AuthorizationCallbackRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PaymentRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PaymentResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.SessionStatusResponseDto
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class CiController : PosApi {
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
    ): ResponseEntity<PosResponseDto> {
        TODO("Not yet implemented")
    }

    override suspend fun ciInitSession(
        xCorrelationId: UUID,
        posSessionRequestDto: PosSessionRequestDto,
        includeTerminals: Boolean?
    ): ResponseEntity<PosSessionResponseDto> {
        TODO("Not yet implemented")
    }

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
