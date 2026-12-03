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

fun PosSessionRequestDto.toPspServiceRequest(): PspServicePosSessionRequestDto =
    PspServicePosSessionRequestDto()
        .psp(PspServicePspInfoDto().id(psp.id).broker(psp.broker).channel(psp.channel))
        .creditorInstitution(
            PspServiceCreditorInstitutionInfoDto()
                .fiscalCode(creditorInstitution.fiscalCode)
                .logicalOffice(creditorInstitution.logicalOffice)
                .workstation(creditorInstitution.workstation))

fun PspServicePosResponseDto.toCiResponse(): PosResponseDto =
    PosResponseDto(
        terminals =
            terminals.map {
                PosTerminalDto(
                    id = it.id,
                    description = it.description,
                    status = PosTerminalStatusDto.forValue(it.status.value),
                    statusCode =
                        it.statusCode?.let { code ->
                            PosTerminalStatusCodeDto.forValue(code.value)
                        })
            })
