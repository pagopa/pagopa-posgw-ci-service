package it.pagopa.posgw.ci.service.services

import it.pagopa.generated.posgw.ci.service.v1.model.CreditorInstitutionInfoDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionResponseDto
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
import it.pagopa.generated.posgw.transactionhandler.v1.dto.CreditorInstitutionInfoDto as TransactionHandlerCreditorInstitutionInfoDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionRequestDto as TransactionHandlerPosSessionRequestDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionResponseDto as TransactionHandlerPosSessionResponseDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PspInfoDto as TransactionHandlerPspInfoDto
import it.pagopa.posgw.ci.service.client.PspServiceClient
import it.pagopa.posgw.ci.service.client.TransactionHandlerClient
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
    private val transactionHandlerClient: TransactionHandlerClient = mock()
    private val service = PosTerminalsService(pspServiceClient, transactionHandlerClient)

    private val correlationId: UUID = UUID.randomUUID()

    private val request =
        PosSessionRequestDto(
            psp = PspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution =
                CreditorInstitutionInfoDto(
                    fiscalCode = "80001230456", logicalOffice = "OFFICE_01", workstation = "WS_01"))

    private val expectedPspServiceRequest =
        PspServicePosSessionRequestDto(
            psp = PspServicePspInfoDto(id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution =
                PspServiceCreditorInstitutionInfoDto(
                    fiscalCode = "80001230456", logicalOffice = "OFFICE_01", workstation = "WS_01"))

    private val transactionHandlerResponse =
        TransactionHandlerPosSessionResponseDto(
            sessionId = UUID.randomUUID(),
        )

    @Test
    fun `Should map request and response of the POS terminal list`() {
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(
                Mono.just(
                    PspServicePosResponseDto(
                        terminals =
                            listOf(
                                PspServicePosTerminalDto(
                                    id = "POS00001",
                                    description = "POS 01",
                                    status = PspServicePosTerminalStatusDto.AVAILABLE),
                                PspServicePosTerminalDto(
                                    id = "POS00002",
                                    description = "POS 02",
                                    status = PspServicePosTerminalStatusDto.UNAVAILABLE,
                                    statusCode = PspServicePosTerminalStatusCodeDto.S0002)))))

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
            .willReturn(Mono.just(PspServicePosResponseDto(terminals = emptyList())))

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

    private val pspServiceTerminals =
        PspServicePosResponseDto(
            terminals =
                listOf(
                    PspServicePosTerminalDto(
                        id = "POS00001",
                        description = "POS 01",
                        status = PspServicePosTerminalStatusDto.AVAILABLE),
                    PspServicePosTerminalDto(
                        id = "POS00002",
                        description = "POS 02",
                        status = PspServicePosTerminalStatusDto.UNAVAILABLE,
                        statusCode = PspServicePosTerminalStatusCodeDto.S0002)))

    private val expectedTransactionHandlerRequest =
        TransactionHandlerPosSessionRequestDto(
            psp =
                TransactionHandlerPspInfoDto(
                    id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution =
                TransactionHandlerCreditorInstitutionInfoDto(
                    fiscalCode = "80001230456", logicalOffice = "OFFICE_01", workstation = "WS_01"),
            terminalIds = listOf("POS00001", "POS00002"))

    private val expectedTransactionHandlerRequestWithNoTerminals =
        TransactionHandlerPosSessionRequestDto(
            psp =
                TransactionHandlerPspInfoDto(
                    id = "PSP_001", broker = "INT_123", channel = "CANALE_POS"),
            creditorInstitution =
                TransactionHandlerCreditorInstitutionInfoDto(
                    fiscalCode = "80001230456", logicalOffice = "OFFICE_01", workstation = "WS_01"),
            terminalIds = emptyList())

    @Test
    fun `Should create a new session and return the terminal list and sessionId`() {
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(Mono.just(pspServiceTerminals))
        given(
                transactionHandlerClient.createSession(
                    expectedTransactionHandlerRequest, correlationId))
            .willReturn(Mono.just(transactionHandlerResponse))

        StepVerifier.create(service.initSession(request, true, correlationId))
            .expectNext(
                PosSessionResponseDto(
                    sessionId = transactionHandlerResponse.sessionId,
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
    fun `Should create a new session without terminals when includeTerminals is not true`() {
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(Mono.just(pspServiceTerminals))
        given(
                transactionHandlerClient.createSession(
                    expectedTransactionHandlerRequest, correlationId))
            .willReturn(Mono.just(transactionHandlerResponse))

        listOf(false, null).forEach {
            StepVerifier.create(service.initSession(request, it, correlationId))
                .expectNext(
                    PosSessionResponseDto(
                        sessionId = transactionHandlerResponse.sessionId, terminals = emptyList()))
                .verifyComplete()
        }
    }

    @Test
    fun `Should return a response with empty list when psp-service returns no terminals`() {
        given(pspServiceClient.getPosTerminalList(expectedPspServiceRequest, correlationId))
            .willReturn(Mono.just(PspServicePosResponseDto(terminals = emptyList())))

        given(
                transactionHandlerClient.createSession(
                    expectedTransactionHandlerRequestWithNoTerminals, correlationId))
            .willReturn(Mono.just(transactionHandlerResponse))

        StepVerifier.create(service.initSession(request, true, correlationId))
            .expectNext(
                PosSessionResponseDto(
                    sessionId = transactionHandlerResponse.sessionId, terminals = emptyList()))
            .verifyComplete()
    }
}
