package it.pagopa.posgw.ci.service.mapper

import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusCodeDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusDto
import it.pagopa.generated.posgw.pspservice.model.CreditorInstitutionInfoDto as PspServiceCreditorInstitutionInfoDto
import it.pagopa.generated.posgw.pspservice.model.PosResponseDto as PspServicePosResponseDto
import it.pagopa.generated.posgw.pspservice.model.PosSessionRequestDto as PspServicePosSessionRequestDto
import it.pagopa.generated.posgw.pspservice.model.PspInfoDto as PspServicePspInfoDto
import it.pagopa.generated.posgw.transactionhandler.v1.dto.PosSessionRequestDto as PosSessionRequestTransactionHandlerDto

fun PosSessionRequestDto.toPspServiceRequest(): PspServicePosSessionRequestDto {
    val pspInfo =
        PspServicePspInfoDto(id = this.psp.id, broker = this.psp.broker, channel = this.psp.channel)

    val creditorInstitution =
        PspServiceCreditorInstitutionInfoDto(
            fiscalCode = this.creditorInstitution.fiscalCode,
            logicalOffice = this.creditorInstitution.logicalOffice,
            workstation = this.creditorInstitution.workstation)

    return PspServicePosSessionRequestDto(psp = pspInfo, creditorInstitution = creditorInstitution)
}

fun PosSessionRequestDto.toPosSessionRequestTransactionHandlerDto(
    terminalIds: List<String>
): PosSessionRequestTransactionHandlerDto {
    val pspInfo =
        it.pagopa.generated.posgw.transactionhandler.v1.dto.PspInfoDto(
            id = this.psp.id, broker = this.psp.broker, channel = this.psp.channel)

    val creditorInstitution =
        it.pagopa.generated.posgw.transactionhandler.v1.dto.CreditorInstitutionInfoDto(
            fiscalCode = this.creditorInstitution.fiscalCode,
            logicalOffice = this.creditorInstitution.logicalOffice,
            workstation = this.creditorInstitution.workstation)

    return PosSessionRequestTransactionHandlerDto(
        psp = pspInfo, creditorInstitution = creditorInstitution, terminalIds = terminalIds)
}

fun PspServicePosResponseDto.toCiResponse(): PosResponseDto =
    PosResponseDto(terminals = toPosTerminalDto())

fun PspServicePosResponseDto.toPosTerminalDto(): List<PosTerminalDto> = terminals.map {
    PosTerminalDto(
        id = it.id,
        description = it.description,
        status = PosTerminalStatusDto.forValue(it.status.value),
        statusCode =
            it.statusCode?.let { code ->
                PosTerminalStatusCodeDto.forValue(code.value)
            })
}
