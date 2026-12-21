package it.pagopa.posgw.ci.service.exception

import org.springframework.http.HttpStatus

class TerminalsNotFoundException(
    val description: String,
    val pspId: String,
    val ciFiscalCode: String
) : ApiError(message = description) {
    override fun toRestException() =
        RestApiException(
            httpStatusCode = HttpStatus.NOT_FOUND,
            title = "Terminal list is empty",
            description = description)
}
