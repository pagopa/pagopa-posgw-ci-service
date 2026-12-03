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
        enum class Operation {
            GET_POS_TERMINAL_LIST
        }
    }

    fun getPosTerminalList(
        request: PosSessionRequestDto,
        xCorrelationId: UUID
    ): Mono<PosResponseDto> =
        pspServiceApi
            .getPosTerminalList(xCorrelationId, request)
            .onErrorMap { mapPspServiceError(it, Operation.GET_POS_TERMINAL_LIST) }
            .doOnSuccess {
                LogTracingUtils.loggerTracingUtils()
                    .dependency(LogTracingUtils.POS_INTERFACE_POSGTW)
                    .details(
                        mapOf(
                            "organization_fiscal_code" to request.creditorInstitution.fiscalCode,
                            "operation" to Operation.GET_POS_TERMINAL_LIST.name,
                            // empty list is a valid answer
                            "terminals_count" to (it?.terminals?.size ?: 0).toString(),
                        ))
                    .success()
                    .logInfo(logger, "POS terminal list retrieved successfully")
            }

    /**
     * 4xx (e.g. api key misconfiguration) are internal errors; 5xx and request errors are 502, timeouts 504.
     */
    fun mapPspServiceError(t: Throwable, operation: Operation): PspServiceClientException =
        when {
            t is WebClientResponseException && t.statusCode.is4xxClientError ->
                PspServiceClientException(
                    description =
                        "Error communicating with psp-service for operation $operation with status code from psp-service ${t.statusCode}",
                    httpStatusCode = HttpStatus.INTERNAL_SERVER_ERROR,
                    operation = operation.name)
            t is WebClientResponseException ->
                PspServiceClientException(
                    description =
                        "Unexpected error while invoking psp-service for operation $operation with status code from psp-service ${t.statusCode}",
                    httpStatusCode = HttpStatus.BAD_GATEWAY,
                    operation = operation.name)
            t is WebClientRequestException &&
                (t.cause is ReadTimeoutException || t.cause is ConnectTimeoutException) ->
                PspServiceClientException(
                    description = "Timeout while invoking psp-service for operation $operation",
                    httpStatusCode = HttpStatus.GATEWAY_TIMEOUT,
                    operation = operation.name,
                    cause = t)
            else ->
                PspServiceClientException(
                    description =
                        "Unexpected error while invoking psp-service for operation $operation",
                    httpStatusCode = HttpStatus.BAD_GATEWAY,
                    operation = operation.name,
                    cause = t)
        }
}
