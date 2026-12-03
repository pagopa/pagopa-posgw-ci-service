package it.pagopa.posgw.ci.service.controllers.v1

import it.pagopa.generated.posgw.ci.service.v1.model.PosResponseDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosSessionRequestDto
import it.pagopa.generated.posgw.ci.service.v1.model.PosTerminalStatusDto
import it.pagopa.generated.posgw.ci.service.v1.model.ProblemJsonDto
import it.pagopa.generated.posgw.pspservice.model.PosResponseDto as PspServicePosResponseDto
import it.pagopa.generated.posgw.pspservice.model.PosSessionRequestDto as PspServicePosSessionRequestDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalDto as PspServicePosTerminalDto
import it.pagopa.generated.posgw.pspservice.model.PosTerminalStatusDto as PspServicePosTerminalStatusDto
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates

class ApiModelsHintsConfigTests {

    private val hints =
        RuntimeHints().also { ApiModelsHintsConfig().registerHints(it, javaClass.classLoader) }

    private fun assertRegistered(type: Class<*>) =
        assertTrue(
            RuntimeHintsPredicates.reflection()
                .onType(type)
                .withMemberCategories(
                    MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                    MemberCategory.ACCESS_DECLARED_FIELDS)
                .test(hints),
            "${type.name} not registered")

    @Test
    fun `registers the ci-service models`() {
        listOf(
                PosSessionRequestDto::class.java,
                PosResponseDto::class.java,
                PosTerminalStatusDto::class.java,
                ProblemJsonDto::class.java)
            .forEach(::assertRegistered)
    }

    @Test
    fun `registers the psp-service client models`() {
        listOf(
                PspServicePosSessionRequestDto::class.java,
                PspServicePosResponseDto::class.java,
                PspServicePosTerminalDto::class.java,
                PspServicePosTerminalStatusDto::class.java)
            .forEach(::assertRegistered)
    }
}
