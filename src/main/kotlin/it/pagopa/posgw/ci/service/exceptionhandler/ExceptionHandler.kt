package it.pagopa.posgw.ci.service.exceptionhandler

import it.pagopa.generated.posgw.ci.service.v1.model.ProblemJsonDto
import it.pagopa.posgw.ci.service.exception.ApiError
import it.pagopa.posgw.ci.service.exception.PspServiceClientException
import it.pagopa.posgw.ci.service.exception.RestApiException
import it.pagopa.posgw.ci.service.exception.TerminalsNotFoundException
import it.pagopa.posgw.ci.service.exception.TransactionHandlerClientException
import it.pagopa.posgw.common.utils.LogTracingUtils
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.server.ServerWebInputException
import org.springframework.web.server.UnsupportedMediaTypeStatusException

/**
 * Exception handler used to output a custom message in case an incoming request is invalid or an
 * api encounter an error and throw an RestApiException
 */
@RestControllerAdvice
class ExceptionHandler {

    val logger: Logger = LoggerFactory.getLogger(javaClass.name)

    /** RestApiException exception handler */
    @ExceptionHandler(RestApiException::class)
    fun handleException(e: RestApiException): ResponseEntity<ProblemJsonDto> {
        logFailure(e)
        return toResponse(e)
    }

    /** ApiError exception handler */
    @ExceptionHandler(ApiError::class)
    fun handleException(e: ApiError): ResponseEntity<ProblemJsonDto> {
        logFailure(e)
        return toResponse(e.toRestException())
    }

    /** OER I/O failure log of the psp-service call */
    @ExceptionHandler(PspServiceClientException::class)
    fun handleException(e: PspServiceClientException): ResponseEntity<ProblemJsonDto> {
        LogTracingUtils.loggerTracingUtils()
            .dependency(LogTracingUtils.POS_INTERFACE_POSGTW)
            .details(
                mapOf(
                    "path" to e.path,
                    "http_status_code" to e.httpStatusCode.value().toString(),
                    "organization_fiscal_code" to e.organizationFiscalCode,
                    "operation" to e.operation))
            .failure()
            // error.* from the psp-service error, not from the wrapping exception
            .logWithStackTrace(logger, e.cause, "Failed to invoke psp-service")
        return toResponse(e.toRestException())
    }

    /** OER I/O failure log of the transaction-handler call */
    @ExceptionHandler(TransactionHandlerClientException::class)
    fun handleException(e: TransactionHandlerClientException): ResponseEntity<ProblemJsonDto> {
        LogTracingUtils.loggerTracingUtils()
            .dependency(LogTracingUtils.TRANSACTION_HANDLER_POSGTW_DEPENDENCY)
            .details(
                mapOf(
                    "path" to e.path,
                    "http_status_code" to e.httpStatusCode.value().toString(),
                    "organization_fiscal_code" to e.organizationFiscalCode,
                    "operation" to e.operation))
            .failure()
            // error.* from the transaction-handler error, not from the wrapping exception
            .logWithStackTrace(logger, e.cause, "Failed to invoke transaction-handler")
        return toResponse(e.toRestException())
    }

    /** Fallback for unexpected errors: the exception details are logged but never exposed */
    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ProblemJsonDto> {
        logFailure(e)
        return problem(
            HttpStatus.INTERNAL_SERVER_ERROR.value(),
            HttpStatus.INTERNAL_SERVER_ERROR.reasonPhrase,
            "Unexpected error while processing the request")
    }

    /**
     * Formally invalid input (malformed body, failed validation, missing or mistyped parameters or
     * headers, unsupported content type). The API specification declares 400 for all of them.
     */
    @ExceptionHandler(ServerWebInputException::class, UnsupportedMediaTypeStatusException::class)
    fun handleRequestValidationException(
        e: ResponseStatusException,
    ): ResponseEntity<ProblemJsonDto> {
        LogTracingUtils.loggerTracingUtils()
            .failure()
            .logError(
                logger,
                e,
                "Input request is not valid",
            )
        return problem(
            HttpStatus.BAD_REQUEST.value(),
            HttpStatus.BAD_REQUEST.reasonPhrase,
            "Input request is not valid")
    }

    /** TerminalsNotFoundException exception handler */
    @ExceptionHandler(TerminalsNotFoundException::class)
    fun handleException(e: TerminalsNotFoundException): ResponseEntity<ProblemJsonDto> {
        LogTracingUtils.loggerTracingUtils()
            .failure()
            .dependency(LogTracingUtils.POS_INTERFACE_POSGTW)
            .details(mapOf("psp_id" to e.pspId, "ci_fiscal_code" to e.ciFiscalCode))
            .logError(
                logger,
                e,
                e.description,
            )
        return toResponse(e.toRestException())
    }

    private fun logFailure(e: Exception) {
        LogTracingUtils.loggerTracingUtils()
            .failure()
            .logWithStackTrace(
                logger,
                e,
                "Exception processing request",
            )
    }

    private fun toResponse(e: RestApiException): ResponseEntity<ProblemJsonDto> =
        problem(e.httpStatusCode.value(), e.title, e.description)

    private fun problem(
        status: Int,
        title: String,
        detail: String
    ): ResponseEntity<ProblemJsonDto> =
        ResponseEntity.status(status)
            .body(ProblemJsonDto(title = title, status = status, detail = detail))
}
