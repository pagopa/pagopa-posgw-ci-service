package it.pagopa.posgw.ci.service.client

import io.netty.channel.ConnectTimeoutException
import io.netty.handler.timeout.ReadTimeoutException
import it.pagopa.generated.posgw.pspservice.api.PagopaPosGatewayLayerApi
import it.pagopa.generated.posgw.pspservice.model.PosResponseDto
import it.pagopa.generated.posgw.pspservice.model.PosSessionRequestDto
import it.pagopa.posgw.ci.service.exception.PspServiceClientException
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
class PspServiceClient(private val pspServiceApi: PagopaPosGatewayLayerApi) {

    val logger: Logger = LoggerFactory.getLogger(javaClass.name)

    companion object {
        enum class Operation(val path: String) {
            GET_POS_TERMINAL_LIST("/pos/terminals")
        }
    }

    fun getPosTerminalList(
        request: PosSessionRequestDto,
        xCorrelationId: UUID
    ): Mono<PosResponseDto> {
        val organizationFiscalCode = request.creditorInstitution.fiscalCode
        return pspServiceApi
            .getPosTerminalList(xCorrelationId, request)
            .onErrorMap {
                mapPspServiceError(it, Operation.GET_POS_TERMINAL_LIST, organizationFiscalCode)
            }
            .doOnSuccess {
                LogTracingUtils.loggerTracingUtils()
                    .dependency(LogTracingUtils.POS_INTERFACE_POSGTW)
                    .details(
                        mapOf(
                            "path" to Operation.GET_POS_TERMINAL_LIST.path,
                            "organization_fiscal_code" to organizationFiscalCode,
                            "operation" to Operation.GET_POS_TERMINAL_LIST.name,
                            // empty list is a valid answer
                            "terminals_count" to (it?.terminals?.size ?: 0).toString(),
                        ))
                    .success()
                    .logInfo(logger, "POS terminal list retrieved successfully")
            }
            // logged here, not in the ExceptionHandler, to keep correlation_id from the request
            // context
            .doOnError(PspServiceClientException::class.java) {
                logFailure(it, "Failed to retrieve POS terminal list")
            }
    }

    private fun logFailure(e: PspServiceClientException, message: String) =
        LogTracingUtils.loggerTracingUtils()
            .dependency(LogTracingUtils.POS_INTERFACE_POSGTW)
            .details(
                mapOf(
                    "path" to e.path,
                    "http_status_code" to e.httpStatusCode.value().toString(),
                    "organization_fiscal_code" to e.organizationFiscalCode,
                    "operation" to e.operation))
            .failure()
            // OER requires error.type, error.message and error.stack_trace on every failure
            .logWithStackTrace(logger, e.cause ?: e, message)

    /**
     * 4xx (e.g. api key misconfiguration) are internal errors; 5xx and request errors are 502,
     * timeouts 504.
     */
    fun mapPspServiceError(
        t: Throwable,
        operation: Operation,
        organizationFiscalCode: String
    ): PspServiceClientException {
        val (httpStatus, description) =
            when {
                t is WebClientResponseException && t.statusCode.is4xxClientError ->
                    HttpStatus.INTERNAL_SERVER_ERROR to
                        "Error communicating with psp-service for operation $operation with status code from psp-service ${t.statusCode}"
                t is WebClientResponseException ->
                    HttpStatus.BAD_GATEWAY to
                        "Unexpected error while invoking psp-service for operation $operation with status code from psp-service ${t.statusCode}"
                t is WebClientRequestException &&
                    (t.cause is ReadTimeoutException || t.cause is ConnectTimeoutException) ->
                    HttpStatus.GATEWAY_TIMEOUT to
                        "Timeout while invoking psp-service for operation $operation"
                else ->
                    HttpStatus.BAD_GATEWAY to
                        "Unexpected error while invoking psp-service for operation $operation"
            }
        // the original error is kept as cause: the failure log takes error.type/message from it
        return PspServiceClientException(
            description = description,
            httpStatusCode = httpStatus,
            operation = operation.name,
            path = operation.path,
            organizationFiscalCode = organizationFiscalCode,
            cause = t)
    }
}
