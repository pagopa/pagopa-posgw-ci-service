package it.pagopa.posgw.ci.service

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication class PagopaPosgwCiServiceApplication

fun main(args: Array<String>) {
    runApplication<PagopaPosgwCiServiceApplication>(*args)
}
