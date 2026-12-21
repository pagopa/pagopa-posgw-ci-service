package it.pagopa.posgw.ci.service.client

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.netty.channel.ConnectTimeoutException
import io.netty.handler.timeout.ReadTimeoutException
import it.pagopa.generated.posgw.transactionhandler.v1.api.PagopaPosGatewayLayerApi
import it.pagopa.generated.posgw.transactionhandler.v1.dto.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionRequestDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionResponseDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PspInfoDto
import it.pagopa.posgw.ci.service.client.TransactionHandlerClient.Companion.Operation
import it.pagopa.posgw.ci.service.exception.TransactionHandlerClientException
import it.pagopa.posgw.ci.service.utils.MdcCapturingAppender
import java.net.InetSocketAddress
import java.net.URI
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.test.context.TestPropertySource
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import tools.jackson.databind.json.JsonMapper

@SpringBootTest
@TestPropertySource(locations = ["classpath:application.test.properties"])
class TransactionHandlerClientTest {

    private val transactionHandlerApi: PagopaPosGatewayLayerApi = mock()
    private val transactionHandlerClient = TransactionHandlerClient(transactionHandlerApi)

    @Value("\${transaction-handler.apiKey}") lateinit var apiKey: String
    @Value("\${transaction-handler.uri}") lateinit var transactionHandlerUri: String
    @Autowired lateinit var realTransactionHandlerApi: PagopaPosGatewayLayerApi

    private val correlationId: UUID = UUID.randomUUID()
    private val sessionId: UUID = UUID.randomUUID()

    private val request =
        PosSessionRequestDto(
            psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution = CreditorInstitutionInfoDto(fiscalCode = "80001230456"),
            terminalIds = listOf("POS00001"))

    @Test
    fun `Should create the session successfully`() {
        val response = PosSessionResponseDto(sessionId = sessionId)
        given(transactionHandlerApi.posGatewayPostPaymentSession(correlationId, request))
            .willReturn(Mono.just(response))

        StepVerifier.create(transactionHandlerClient.createSession(request, correlationId))
            .expectNext(response)
            .verifyComplete()
    }

    private fun failsWith(error: Throwable): StepVerifier.FirstStep<PosSessionResponseDto> {
        given(transactionHandlerApi.posGatewayPostPaymentSession(correlationId, request))
            .willReturn(Mono.error(error))
        return StepVerifier.create(transactionHandlerClient.createSession(request, correlationId))
    }

    private fun StepVerifier.FirstStep<PosSessionResponseDto>.expectTransactionHandlerError(
        status: HttpStatus,
        description: String
    ) {
        expectErrorMatches {
                it is TransactionHandlerClientException &&
                    it.toRestException().httpStatusCode == status &&
                    it.toRestException().description == description
            }
            .verify()
    }

    private fun webClientError(status: Int) =
        WebClientResponseException.create(
            status, "transaction-handler error", HttpHeaders.EMPTY, byteArrayOf(), null)

    private fun requestError(cause: Throwable) =
        WebClientRequestException(
            cause, HttpMethod.POST, URI.create(transactionHandlerUri), HttpHeaders.EMPTY)

    @ParameterizedTest
    @ValueSource(ints = [400, 401, 403, 404, 409, 422])
    fun `Should map 4xx to internal server error`(status: Int) {
        failsWith(webClientError(status))
            .expectTransactionHandlerError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Error communicating with transaction-handler for operation ${Operation.POST_SESSION} with status code from transaction-handler ${HttpStatus.valueOf(status)}")
    }

    @ParameterizedTest
    @ValueSource(ints = [500, 502, 503, 504])
    fun `Should map 5xx to bad gateway`(status: Int) {
        failsWith(webClientError(status))
            .expectTransactionHandlerError(
                HttpStatus.BAD_GATEWAY,
                "Unexpected error while invoking transaction-handler for operation ${Operation.POST_SESSION} with status code from transaction-handler ${HttpStatus.valueOf(status)}")
    }

    @Test
    fun `Should map a read timeout to gateway timeout`() {
        failsWith(requestError(ReadTimeoutException.INSTANCE))
            .expectTransactionHandlerError(
                HttpStatus.GATEWAY_TIMEOUT,
                "Timeout while invoking transaction-handler for operation ${Operation.POST_SESSION}")
    }

    @Test
    fun `Should map a connect timeout to gateway timeout`() {
        failsWith(requestError(ConnectTimeoutException("connection timed out")))
            .expectTransactionHandlerError(
                HttpStatus.GATEWAY_TIMEOUT,
                "Timeout while invoking transaction-handler for operation ${Operation.POST_SESSION}")
    }

    @Test
    fun `Should map other request errors to bad gateway`() {
        failsWith(requestError(RuntimeException("connection reset")))
            .expectTransactionHandlerError(
                HttpStatus.BAD_GATEWAY,
                "Unexpected error while invoking transaction-handler for operation ${Operation.POST_SESSION}")
    }

    @Test
    fun `Should map non HTTP errors to bad gateway`() {
        failsWith(RuntimeException("Unexpected error"))
            .expectTransactionHandlerError(
                HttpStatus.BAD_GATEWAY,
                "Unexpected error while invoking transaction-handler for operation ${Operation.POST_SESSION}")
    }

    @Test
    fun `Should map a refused connection to bad gateway`() {
        // no server is listening on the configured transaction-handler port
        StepVerifier.create(
                TransactionHandlerClient(realTransactionHandlerApi)
                    .createSession(request, correlationId))
            .expectErrorMatches {
                it is TransactionHandlerClientException &&
                    it.toRestException().httpStatusCode == HttpStatus.BAD_GATEWAY
            }
            .verify()
    }

    private fun <T> withTransactionHandlerServer(
        handler: (HttpExchange) -> Unit,
        block: () -> T
    ): T {
        val port = URI.create(transactionHandlerUri).port
        val server = HttpServer.create(InetSocketAddress("localhost", port), 0)
        server.createContext("/", handler)
        server.start()
        try {
            return block()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `Should send api key and correlation id to transaction-handler`() {
        val receivedApiKey = AtomicReference<String?>()
        val receivedCorrelationId = AtomicReference<String?>()
        val receivedPath = AtomicReference<String?>()
        val receivedMethod = AtomicReference<String?>()

        withTransactionHandlerServer({ exchange ->
            receivedApiKey.set(exchange.requestHeaders.getFirst("Ocp-Apim-Subscription-Key"))
            receivedCorrelationId.set(exchange.requestHeaders.getFirst("x-correlation-id"))
            receivedPath.set(exchange.requestURI.path)
            receivedMethod.set(exchange.requestMethod)
            val body = """{"sessionId":"$sessionId"}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }) {
            StepVerifier.create(
                    TransactionHandlerClient(realTransactionHandlerApi)
                        .createSession(request, correlationId))
                .expectNextMatches { it.sessionId == sessionId }
                .verifyComplete()
        }

        assertEquals(apiKey, receivedApiKey.get())
        assertEquals(correlationId.toString(), receivedCorrelationId.get())
        assertEquals("/pos/sessions", receivedPath.get())
        assertEquals("POST", receivedMethod.get())
    }

    @Test
    fun `Should map a transaction-handler response slower than the read timeout to gateway timeout`() {
        withTransactionHandlerServer({ exchange ->
            // longer than transaction-handler.readTimeout in the test properties
            Thread.sleep(2000)
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }) {
            StepVerifier.create(
                    TransactionHandlerClient(realTransactionHandlerApi)
                        .createSession(request, correlationId))
                .expectErrorMatches {
                    it is TransactionHandlerClientException &&
                        it.toRestException().httpStatusCode == HttpStatus.GATEWAY_TIMEOUT
                }
                .verify()
        }
    }

    private fun ctxDetails(event: MdcCapturingAppender.CapturedEvent) =
        JsonMapper().readValue(event.mdc["ctx_details"], Map::class.java)

    @Test
    fun `Should write the OER I-O success log`() {
        given(transactionHandlerApi.posGatewayPostPaymentSession(correlationId, request))
            .willReturn(Mono.just(PosSessionResponseDto(sessionId = sessionId)))

        val events =
            MdcCapturingAppender.attachTo(TransactionHandlerClient::class.java.name).use {
                transactionHandlerClient.createSession(request, correlationId).block()
                it.events
            }

        val event = events.single()
        assertEquals("INFO", event.level)
        assertEquals("POS session created successfully", event.message)
        assertEquals("success", event.mdc["event_outcome"])
        val details = ctxDetails(event)
        assertEquals("/pos/sessions", details["path"])
        assertEquals("80001230456", details["organization_fiscal_code"])
        assertEquals("POST_SESSION", details["operation"])
        assertEquals(sessionId.toString(), details["session_id"])
    }

    @Test
    fun `Should not log failures, left to the ExceptionHandler`() {
        val events =
            MdcCapturingAppender.attachTo(TransactionHandlerClient::class.java.name).use {
                failsWith(webClientError(503))
                    .expectError(TransactionHandlerClientException::class.java)
                    .verify()
                it.events
            }

        assertTrue(events.isEmpty())
    }
}
