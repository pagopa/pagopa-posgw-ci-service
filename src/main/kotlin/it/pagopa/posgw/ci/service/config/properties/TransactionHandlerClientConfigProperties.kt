package it.pagopa.posgw.ci.service.config.properties

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties(prefix = "transaction-handler")
data class TransactionHandlerClientConfigProperties(
    @NotBlank val uri: String,
    @Positive val readTimeout: Int,
    @Positive val connectionTimeout: Int,
    @NotBlank val apiKey: String
)
