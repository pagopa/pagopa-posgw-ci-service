package it.pagopa.posgw.ci.service.controllers.v1

import it.pagopa.generated.posgw.ci.service.v1.model.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusDto
import it.pagopa.generated.posgw.ci.service.v1.model.PspInfoDto
import it.pagopa.posgw.ci.service.client.PspServiceClient.Companion.Operation
import it.pagopa.posgw.ci.service.exception.PspServiceClientException
import it.pagopa.posgw.ci.service.exceptionhandler.ExceptionHandler
import it.pagopa.posgw.ci.service.services.PosTerminalsService
import java.util.UUID
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.reactive.server.WebTestClient
import reactor.core.publisher.Mono

class CiControllerTest {

    private val posTerminalsService: PosTerminalsService = mock()
    private val webTestClient =
        WebTestClient.bindToController(CiController(posTerminalsService))
            .controllerAdvice(ExceptionHandler())
            .build()

    private val correlationId: UUID = UUID.randomUUID()

    private val request =
        PosSessionRequestDto(
            psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution = CreditorInstitutionInfoDto(fiscalCode = "80001230456"))

    private fun getPosTerminalList(body: Any = request) =
        webTestClient
            .post()
            .uri("/pos/terminals")
            .header("x-correlation-id", correlationId.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(body)
            .exchange()

    @Test
    fun `Should return the POS terminal list`() {
        val response =
            PosResponseDto(
                terminals =
                    listOf(
                        PosTerminalDto(
                            id = "POS00001",
                            description = "POS 01",
                            status = PosTerminalStatusDto.AVAILABLE)))
        given(posTerminalsService.getPosTerminalList(request, correlationId))
            .willReturn(Mono.just(response))

        getPosTerminalList()
            .expectStatus()
            .isOk
            .expectBody(PosResponseDto::class.java)
            .isEqualTo(response)
    }

    @Test
    fun `Should return 200 with an empty list when no POS terminal is available`() {
        given(posTerminalsService.getPosTerminalList(request, correlationId))
            .willReturn(Mono.just(PosResponseDto(terminals = emptyList())))

        getPosTerminalList().expectStatus().isOk.expectBody().json("""{"terminals":[]}""")
    }

    @ParameterizedTest
    @ValueSource(ints = [500, 502, 504])
    fun `Should return the status mapped from psp-service errors`(status: Int) {
        given(posTerminalsService.getPosTerminalList(request, correlationId))
            .willReturn(
                Mono.error(
                    PspServiceClientException(
                        description = "psp-service error",
                        httpStatusCode = HttpStatus.valueOf(status),
                        operation = Operation.GET_POS_TERMINAL_LIST.name,
                        path = Operation.GET_POS_TERMINAL_LIST.path,
                        organizationFiscalCode = "80001230456",
                        cause = RuntimeException("psp-service error"))))

        getPosTerminalList()
            .expectStatus()
            .isEqualTo(status)
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo(status)
            .jsonPath("$.detail")
            .isEqualTo("psp-service error")
    }

    @Test
    fun `Should return 400 when the request body is invalid`() {
        getPosTerminalList(mapOf("psp" to request.psp)).expectStatus().isBadRequest
    }

    @Test
    fun `Should return 400 when the creditor institution fiscal code is too short`() {
        getPosTerminalList(
                request.copy(
                    creditorInstitution = CreditorInstitutionInfoDto(fiscalCode = "8000123")))
            .expectStatus()
            .isBadRequest
    }

    @Test
    fun `Should return 400 when the correlation id is missing`() {
        webTestClient
            .post()
            .uri("/pos/terminals")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus()
            .isBadRequest
    }
}
