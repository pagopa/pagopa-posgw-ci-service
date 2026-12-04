package it.pagopa.posgw.ci.service.controllers.v1

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import it.pagopa.posgw.ci.service.client.PspServiceClient
import it.pagopa.posgw.ci.service.exceptionhandler.ExceptionHandler
import it.pagopa.posgw.ci.service.utils.MdcCapturingAppender
import java.net.InetSocketAddress
import java.net.URI
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.reactive.server.WebTestClient

/** Full context: checks the request-scoped OER attributes on the psp-service I/O logs. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(locations = ["classpath:application.test.properties"])
class CiControllerLoggingTest {

    @Value("\${local.server.port}") var port: Int = 0
    @Value("\${psp-service.uri}") lateinit var pspServiceUri: String

    private val correlationId: UUID = UUID.randomUUID()

    private fun webTestClient() =
        WebTestClient.bindToServer().baseUrl("http://localhost:$port").build()

    private fun <T> withPspServiceServer(handler: (HttpExchange) -> Unit, block: () -> T): T {
        val server =
            HttpServer.create(InetSocketAddress("localhost", URI.create(pspServiceUri).port), 0)
        server.createContext("/", handler)
        server.start()
        try {
            return block()
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    /** Returns the events of PspServiceClient and of ExceptionHandler. */
    private fun callAndCaptureLogs(expectedStatus: Int) =
        MdcCapturingAppender.attachTo(PspServiceClient::class.java.name).use { client ->
            MdcCapturingAppender.attachTo(ExceptionHandler::class.java.name).use { handler ->
                webTestClient()
                    .post()
                    .uri("/pos/terminals")
                    .header("x-correlation-id", correlationId.toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(
                        """{"psp":{"id":"PSP_001","broker":"INT_123","channel":"CANALE_POS"},"creditorInstitution":{"fiscalCode":"80001230456"}}""")
                    .exchange()
                    .expectStatus()
                    .isEqualTo(expectedStatus)
                client.events.toList() to handler.events.toList()
            }
        }

    @Test
    fun `Should log the psp-service success with correlation id and event action`() {
        val (clientEvents, handlerEvents) =
            withPspServiceServer({ respond(it, 200, """{"terminals":[]}""") }) {
                callAndCaptureLogs(200)
            }

        val event = clientEvents.single()
        assertEquals("success", event.mdc["event_outcome"])
        assertEquals(correlationId.toString(), event.mdc["correlation_id"])
        assertEquals("POST /pos/terminals", event.mdc["event_action"])
        assertTrue(handlerEvents.isEmpty())
    }

    @Test
    fun `Should log the psp-service failure once in the handler with correlation id and event action`() {
        val (clientEvents, handlerEvents) =
            withPspServiceServer({ respond(it, 503, "{}") }) { callAndCaptureLogs(502) }

        val event = handlerEvents.single()
        assertEquals("failure", event.mdc["event_outcome"])
        assertEquals(correlationId.toString(), event.mdc["correlation_id"])
        assertEquals("POST /pos/terminals", event.mdc["event_action"])
        assertTrue(clientEvents.isEmpty())
    }
}
