package it.pagopa.posgw.ci.service.client

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.netty.channel.ConnectTimeoutException
import io.netty.handler.timeout.ReadTimeoutException
import it.pagopa.generated.posgw.pspservice.api.PagopaPosGatewayLayerApi
import it.pagopa.generated.posgw.pspservice.model.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.pspservice.model.PosResponseDto
import it.pagopa.generated.posgw.pspservice.model.PosSessionRequestDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalStatusDto
import it.pagopa.generated.posgw.pspservice.model.PspInfoDto
import it.pagopa.posgw.ci.service.client.PspServiceClient.Companion.Operation
import it.pagopa.posgw.ci.service.exception.PspServiceClientException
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
class PspServiceClientTest {

    private val pspServiceApi: PagopaPosGatewayLayerApi = mock()
    private val pspServiceClient = PspServiceClient(pspServiceApi)

    @Value("\${psp-service.apiKey}") lateinit var apiKey: String
    @Value("\${psp-service.uri}") lateinit var pspServiceUri: String
    @Autowired lateinit var realPspServiceApi: PagopaPosGatewayLayerApi

    private val correlationId: UUID = UUID.randomUUID()

    private val request =
        PosSessionRequestDto()
            .psp(PspInfoDto().id("PSP_001").broker("INT_123").channel("CANALE_POS"))
            .creditorInstitution(CreditorInstitutionInfoDto().fiscalCode("80001230456"))

    @Test
    fun `Should get the POS terminal list successfully`() {
        val response =
            PosResponseDto()
                .terminals(
                    listOf(
                        PosTerminalDto()
                            .id("POS00001")
                            .description("POS 01")
                            .status(PosTerminalStatusDto.AVAILABLE)))
        given(pspServiceApi.getPosTerminalList(correlationId, request))
            .willReturn(Mono.just(response))

        StepVerifier.create(pspServiceClient.getPosTerminalList(request, correlationId))
            .expectNext(response)
            .verifyComplete()
    }

    private fun failsWith(error: Throwable): StepVerifier.FirstStep<PosResponseDto> {
        given(pspServiceApi.getPosTerminalList(correlationId, request))
            .willReturn(Mono.error(error))
        return StepVerifier.create(pspServiceClient.getPosTerminalList(request, correlationId))
    }

    private fun StepVerifier.FirstStep<PosResponseDto>.expectPspServiceError(
        status: HttpStatus,
        description: String
    ) {
        expectErrorMatches {
                it is PspServiceClientException &&
                    it.toRestException().httpStatusCode == status &&
                    it.toRestException().description == description
            }
            .verify()
    }

    private fun webClientError(status: Int) =
        WebClientResponseException.create(
            status, "psp-service error", HttpHeaders.EMPTY, byteArrayOf(), null)

    private fun requestError(cause: Throwable) =
        WebClientRequestException(
            cause, HttpMethod.POST, URI.create(pspServiceUri), HttpHeaders.EMPTY)

    @ParameterizedTest
    @ValueSource(ints = [400, 401, 403, 404, 409, 422])
    fun `Should map 4xx to internal server error`(status: Int) {
        failsWith(webClientError(status))
            .expectPspServiceError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Error communicating with psp-service for operation ${Operation.GET_POS_TERMINAL_LIST} with status code from psp-service ${HttpStatus.valueOf(status)}")
    }

    @ParameterizedTest
    @ValueSource(ints = [500, 502, 503, 504])
    fun `Should map 5xx to bad gateway`(status: Int) {
        failsWith(webClientError(status))
            .expectPspServiceError(
                HttpStatus.BAD_GATEWAY,
                "Unexpected error while invoking psp-service for operation ${Operation.GET_POS_TERMINAL_LIST} with status code from psp-service ${HttpStatus.valueOf(status)}")
    }

    @Test
    fun `Should map a read timeout to gateway timeout`() {
        failsWith(requestError(ReadTimeoutException.INSTANCE))
            .expectPspServiceError(
                HttpStatus.GATEWAY_TIMEOUT,
                "Timeout while invoking psp-service for operation ${Operation.GET_POS_TERMINAL_LIST}")
    }

    @Test
    fun `Should map a connect timeout to gateway timeout`() {
        failsWith(requestError(ConnectTimeoutException("connection timed out")))
            .expectPspServiceError(
                HttpStatus.GATEWAY_TIMEOUT,
                "Timeout while invoking psp-service for operation ${Operation.GET_POS_TERMINAL_LIST}")
    }

    @Test
    fun `Should map other request errors to bad gateway`() {
        failsWith(requestError(RuntimeException("connection reset")))
            .expectPspServiceError(
                HttpStatus.BAD_GATEWAY,
                "Unexpected error while invoking psp-service for operation ${Operation.GET_POS_TERMINAL_LIST}")
    }

    @Test
    fun `Should map non HTTP errors to bad gateway`() {
        failsWith(RuntimeException("Unexpected error"))
            .expectPspServiceError(
                HttpStatus.BAD_GATEWAY,
                "Unexpected error while invoking psp-service for operation ${Operation.GET_POS_TERMINAL_LIST}")
    }

    @Test
    fun `Should map a refused connection to bad gateway`() {
        // no server is listening on the configured psp-service port
        StepVerifier.create(
                PspServiceClient(realPspServiceApi).getPosTerminalList(request, correlationId))
            .expectErrorMatches {
                it is PspServiceClientException &&
                    it.toRestException().httpStatusCode == HttpStatus.BAD_GATEWAY
            }
            .verify()
    }

    private fun <T> withPspServiceServer(handler: (HttpExchange) -> Unit, block: () -> T): T {
        val port = URI.create(pspServiceUri).port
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
    fun `Should send api key and correlation id to psp-service`() {
        val receivedApiKey = AtomicReference<String?>()
        val receivedCorrelationId = AtomicReference<String?>()
        val receivedPath = AtomicReference<String?>()

        withPspServiceServer({ exchange ->
            receivedApiKey.set(exchange.requestHeaders.getFirst("Ocp-Apim-Subscription-Key"))
            receivedCorrelationId.set(exchange.requestHeaders.getFirst("x-correlation-id"))
            receivedPath.set(exchange.requestURI.path)
            val body =
                """{"terminals":[{"id":"POS00001","description":"POS 01","status":"AVAILABLE"}]}"""
                    .toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }) {
            StepVerifier.create(
                    PspServiceClient(realPspServiceApi).getPosTerminalList(request, correlationId))
                .expectNextMatches { it.terminals.single().id == "POS00001" }
                .verifyComplete()
        }

        assertEquals(apiKey, receivedApiKey.get())
        assertEquals(correlationId.toString(), receivedCorrelationId.get())
        assertEquals("/pos/terminals", receivedPath.get())
    }

    @Test
    fun `Should accept an empty terminal list from psp-service`() {
        withPspServiceServer({ exchange ->
            val body = """{"terminals":[]}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }) {
            StepVerifier.create(
                    PspServiceClient(realPspServiceApi).getPosTerminalList(request, correlationId))
                .expectNextMatches { it.terminals.isEmpty() }
                .verifyComplete()
        }
    }

    @Test
    fun `Should map a psp-service response slower than the read timeout to gateway timeout`() {
        withPspServiceServer({ exchange ->
            // longer than psp-service.readTimeout in the test properties
            Thread.sleep(2000)
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }) {
            StepVerifier.create(
                    PspServiceClient(realPspServiceApi).getPosTerminalList(request, correlationId))
                .expectErrorMatches {
                    it is PspServiceClientException &&
                        it.toRestException().httpStatusCode == HttpStatus.GATEWAY_TIMEOUT
                }
                .verify()
        }
    }

    private fun ctxDetails(event: MdcCapturingAppender.CapturedEvent) =
        JsonMapper().readValue(event.mdc["ctx_details"], Map::class.java)

    @Test
    fun `Should write the OER I-O success log`() {
        given(pspServiceApi.getPosTerminalList(correlationId, request))
            .willReturn(Mono.just(PosResponseDto().terminals(emptyList())))

        val events =
            MdcCapturingAppender.attachTo(PspServiceClient::class.java.name).use {
                pspServiceClient.getPosTerminalList(request, correlationId).block()
                it.events
            }

        val event = events.single()
        assertEquals("INFO", event.level)
        assertEquals("POS terminal list retrieved successfully", event.message)
        assertEquals("success", event.mdc["event_outcome"])
        assertEquals(
            mapOf(
                "dependency" to "pos-interface-posgtw-service",
                "path" to "/pos/terminals",
                "organization_fiscal_code" to "80001230456",
                "operation" to "GET_POS_TERMINAL_LIST",
                "terminals_count" to "0"),
            ctxDetails(event))
    }

    @Test
    fun `Should write a single OER I-O failure log with the psp-service error`() {
        val error = webClientError(503)

        val events =
            MdcCapturingAppender.attachTo(PspServiceClient::class.java.name).use {
                failsWith(error).expectError(PspServiceClientException::class.java).verify()
                it.events
            }

        val event = events.single()
        assertEquals("ERROR", event.level)
        assertEquals("Failed to retrieve POS terminal list", event.message)
        assertEquals("failure", event.mdc["event_outcome"])
        assertEquals(error.javaClass.name, event.mdc["error.type"])
        assertEquals(error.message, event.mdc["error.message"])
        assertTrue(event.mdc["error.stack_trace"].orEmpty().isNotBlank())
        assertEquals(
            mapOf(
                "dependency" to "pos-interface-posgtw-service",
                "path" to "/pos/terminals",
                "http_status_code" to "502",
                "organization_fiscal_code" to "80001230456",
                "operation" to "GET_POS_TERMINAL_LIST"),
            ctxDetails(event))
    }
}
