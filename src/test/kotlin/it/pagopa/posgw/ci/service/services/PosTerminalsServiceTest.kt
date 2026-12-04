package it.pagopa.posgw.ci.service.services

import it.pagopa.generated.posgw.ci.service.v1.model.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusCodeDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusDto
import it.pagopa.generated.posgw.ci.service.v1.model.PspInfoDto
import it.pagopa.generated.posgw.pspservice.model.CreditorInstitutionInfoDto as PspServiceCreditorInstitutionInfoDto
import it.pagopa.generated.posgw.pspservice.model.PosResponseDto as PspServicePosResponseDto
import it.pagopa.generated.posgw.pspservice.model.PosSessionRequestDto as PspServicePosSessionRequestDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalDto as PspServicePosTerminalDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalStatusCodeDto as PspServicePosTerminalStatusCodeDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalStatusDto as PspServicePosTerminalStatusDto
import it.pagopa.generated.posgw.pspservice.model.PspInfoDto as PspServicePspInfoDto
import it.pagopa.posgw.ci.service.client.PspServiceClient
import it.pagopa.posgw.ci.service.exception.PspServiceClientException
import java.util.UUID
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.springframework.http.HttpStatus
import reactor.core.publisher.Mono
import reactor.test.StepVerifier

class PosTerminalsServiceTest {

    private val pspServiceClient: PspServiceClient = mock()
    private val service = PosTerminalsService(pspServiceClient)

    private val correlationId: UUID = UUID.randomUUID()

    private val request =
        PosSessionRequestDto(
            psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution =
                CreditorInstitutionInfoDto(
                    fiscalCode = "80001230456", logicalOffice = "OFFICE_01", workstation = "WS_01"))

    private val expectedPspServiceRequest =
        PspServicePosSessionRequestDto()
            .psp(PspServicePspInfoDto().id("PSP_001").broker("INT_123").channel("CANALE_POS"))
            .creditorInstitution(
                PspServiceCreditorInstitutionInfoDto()
                    .fiscalCode("80001230456")
                    .logicalOffice("OFFICE_01")
                    .workstation("WS_01"))

    @Test
    fun `Should map request and response of the POS terminal list`() {
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(
                Mono.just(
                    PspServicePosResponseDto()
                        .terminals(
                            listOf(
                                PspServicePosTerminalDto()
                                    .id("POS00001")
                                    .description("POS 01")
                                    .status(PspServicePosTerminalStatusDto.AVAILABLE),
                                PspServicePosTerminalDto()
                                    .id("POS00002")
                                    .description("POS 02")
                                    .status(PspServicePosTerminalStatusDto.UNAVAILABLE)
                                    .statusCode(PspServicePosTerminalStatusCodeDto.S0002)))))

        StepVerifier.create(service.getPosTerminalList(request, correlationId))
            .expectNext(
                PosResponseDto(
                    terminals =
                        listOf(
                            PosTerminalDto(
                                id = "POS00001",
                                description = "POS 01",
                                status = PosTerminalStatusDto.AVAILABLE),
                            PosTerminalDto(
                                id = "POS00002",
                                description = "POS 02",
                                status = PosTerminalStatusDto.UNAVAILABLE,
                                statusCode = PosTerminalStatusCodeDto.S0002))))
            .verifyComplete()
    }

    @Test
    fun `Should return an empty list when psp-service returns no terminals`() {
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(Mono.just(PspServicePosResponseDto().terminals(emptyList())))

        StepVerifier.create(service.getPosTerminalList(request, correlationId))
            .expectNext(PosResponseDto(terminals = emptyList()))
            .verifyComplete()
    }

    @Test
    fun `Should propagate psp-service client errors`() {
        val error =
            PspServiceClientException(
                description = "psp-service error",
                httpStatusCode = HttpStatus.BAD_GATEWAY,
                operation = PspServiceClient.Companion.Operation.GET_POS_TERMINAL_LIST.name,
                path = PspServiceClient.Companion.Operation.GET_POS_TERMINAL_LIST.path,
                organizationFiscalCode = "80001230456",
                cause = RuntimeException("psp-service error"))
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(Mono.error(error))

        StepVerifier.create(service.getPosTerminalList(request, correlationId))
            .expectErrorMatches { it === error }
            .verify()
    }
}
