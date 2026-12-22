package it.pagopa.posgw.ci.service.exception

import org.springframework.http.HttpStatusCode

class TransactionHandlerClientException(
    val description: String,
    val httpStatusCode: HttpStatusCode,
    val operation: String,
    val path: String,
    val organizationFiscalCode: String,
    override val cause: Throwable
) : ApiError(description) {
    override fun toRestException() =
        RestApiException(
            httpStatusCode = httpStatusCode,
            description = description,
            title = "Transaction handler service invocation exception")
}
