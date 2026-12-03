package it.pagopa.posgw.ci.service.exceptionhandler

import it.pagopa.posgw.ci.service.client.PspServiceClient.Companion.Operation
import it.pagopa.posgw.ci.service.exception.PspServiceClientException
import it.pagopa.posgw.ci.service.exception.RestApiException
import it.pagopa.posgw.ci.service.utils.MdcCapturingAppender
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.server.ServerWebInputException
import org.springframework.web.server.UnsupportedMediaTypeStatusException

class ExceptionHandlerTests {

    private val exceptionHandler = ExceptionHandler()

    private fun pspServiceClientException() =
        PspServiceClientException(
            description = "Test psp-service client exception",
            httpStatusCode = HttpStatus.BAD_GATEWAY,
            operation = Operation.GET_POS_TERMINAL_LIST.name,
            path = Operation.GET_POS_TERMINAL_LIST.path,
            organizationFiscalCode = "80001230456",
            cause = RuntimeException("psp-service error"))

    @Test
    fun `test handle a generic Exception`() {
        val responseEntity = exceptionHandler.handleException(Exception("Test exception"))
        assert(responseEntity.statusCode.is5xxServerError)
        assert(responseEntity.body?.detail == "Unexpected error while processing the request")
    }

    @Test
    fun `test handle a PspServiceClientException`() {
        val responseEntity = exceptionHandler.handleException(pspServiceClientException())
        assert(responseEntity.statusCode == HttpStatus.BAD_GATEWAY)
        assert(responseEntity.body?.detail == "Test psp-service client exception")
        assert(responseEntity.body?.title == "PSP service invocation exception")
    }

    @Test
    fun `test not log a PspServiceClientException already logged by the client`() {
        val events =
            MdcCapturingAppender.attachTo(ExceptionHandler::class.java.name).use {
                exceptionHandler.handleException(pspServiceClientException())
                it.events
            }

        assertTrue(events.isEmpty())
    }

    @Test
    fun `test handle a RestApiException`() {
        val responseEntity =
            exceptionHandler.handleException(
                RestApiException(
                    httpStatusCode = HttpStatus.NOT_FOUND,
                    title = "Not Found",
                    description = "The requested resource was not found"))
        assert(responseEntity.statusCode == HttpStatus.NOT_FOUND)
        assert(responseEntity.body?.detail == "The requested resource was not found")
        assert(responseEntity.body?.title == "Not Found")
    }

    @Test
    fun `test handle invalid input as bad request`() {
        val responseEntity =
            exceptionHandler.handleRequestValidationException(
                ServerWebInputException("Invalid X-Correlation-Id"))
        assert(responseEntity.statusCode == HttpStatus.BAD_REQUEST)
        assert(responseEntity.body?.status == 400)
        assert(responseEntity.body?.title == "Bad Request")
        assert(responseEntity.body?.detail == "Input request is not valid")
    }

    @Test
    fun `test handle unsupported media type as bad request`() {
        val responseEntity =
            exceptionHandler.handleRequestValidationException(
                UnsupportedMediaTypeStatusException(
                    MediaType.TEXT_PLAIN, listOf(MediaType.APPLICATION_JSON)))
        assert(responseEntity.statusCode == HttpStatus.BAD_REQUEST)
    }
}
