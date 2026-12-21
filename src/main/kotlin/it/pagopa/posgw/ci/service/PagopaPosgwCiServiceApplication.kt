package it.pagopa.posgw.ci.service

import it.pagopa.posgw.ci.service.config.properties.PspServiceClientConfigProperties
import it.pagopa.posgw.ci.service.config.properties.TransactionHandlerClientConfigProperties
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication

@SpringBootApplication
@EnableConfigurationProperties(
    PspServiceClientConfigProperties::class, TransactionHandlerClientConfigProperties::class)
class PagopaPosgwCiServiceApplication

fun main(args: Array<String>) {
    runApplication<PagopaPosgwCiServiceApplication>(*args)
}
