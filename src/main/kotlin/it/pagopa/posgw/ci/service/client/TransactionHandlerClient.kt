package it.pagopa.posgw.ci.service.client

import io.netty.channel.ConnectTimeoutException
import io.netty.handler.timeout.ReadTimeoutException
import it.pagopa.generated.posgw.transactionhandler.v1.api.PagopaPosGatewayLayerApi
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionRequestDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionResponseDto
import it.pagopa.posgw.ci.service.exception.TransactionHandlerClientException
import it.pagopa.posgw.common.utils.LogTracingUtils
import java.util.UUID
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono

@Component
class TransactionHandlerClient(private val transactionHandlerApi: PagopaPosGatewayLayerApi) {

    val logger: Logger = LoggerFactory.getLogger(javaClass.name)

    companion object {
        enum class Operation(val path: String) {
            POST_SESSION("/pos/sessions")
        }
    }

    fun createSession(
        request: PosSessionRequestDto,
        xCorrelationId: UUID
    ): Mono<PosSessionResponseDto> {
        return transactionHandlerApi
            .posGatewayPostPaymentSession(xCorrelationId, request)
            .onErrorMap {
                mapTransactionHandlerError(
                    it, Operation.POST_SESSION, request.creditorInstitution.fiscalCode)
            }
            .doOnNext {
                LogTracingUtils.loggerTracingUtils()
                    .dependency(LogTracingUtils.TRANSACTION_HANDLER_POSGTW_DEPENDENCY)
                    .details(
                        mapOf(
                            "path" to Operation.POST_SESSION.path,
                            "organization_fiscal_code" to request.creditorInstitution.fiscalCode,
                            "psp_id" to request.psp.id,
                            "operation" to Operation.POST_SESSION.name,
                            "session_id" to it.sessionId.toString(),
                        ))
                    .success()
                    .logInfo(logger, "POS session created successfully")
            }
    }

    /**
     * 4xx (e.g. api key misconfiguration) are internal errors; 5xx and request errors are 502,
     * timeouts 504.
     */
    fun mapTransactionHandlerError(
        t: Throwable,
        operation: Operation,
        organizationFiscalCode: String
    ): TransactionHandlerClientException {
        val (httpStatusCode, description) =
            when {
                t is WebClientResponseException && t.statusCode.is4xxClientError ->
                    HttpStatus.INTERNAL_SERVER_ERROR to
                        "Error communicating with transaction-handler for operation $operation with status code from transaction-handler ${t.statusCode}"
                t is WebClientResponseException ->
                    HttpStatus.BAD_GATEWAY to
                        "Unexpected error while invoking transaction-handler for operation $operation with status code from transaction-handler ${t.statusCode}"
                t is WebClientRequestException &&
                    (t.cause is ReadTimeoutException || t.cause is ConnectTimeoutException) ->
                    HttpStatus.GATEWAY_TIMEOUT to
                        "Timeout while invoking transaction-handler for operation $operation"
                else ->
                    HttpStatus.BAD_GATEWAY to
                        "Unexpected error while invoking transaction-handler for operation $operation"
            }

        return TransactionHandlerClientException(
            description = description,
            httpStatusCode = httpStatusCode,
            operation = operation.name,
            path = operation.path,
            organizationFiscalCode = organizationFiscalCode,
            cause = t)
    }
}
