package it.pagopa.posgw.ci.service.config

import io.netty.channel.ChannelOption
import it.pagopa.generated.posgw.pspservice.api.PagopaPosGatewayLayerApi as PspServiceApi
import it.pagopa.generated.posgw.transactionhandler.v1.api.PagopaPosGatewayLayerApi as TransactionHandlerApi
import it.pagopa.posgw.ci.service.config.properties.PspServiceClientConfigProperties
import it.pagopa.posgw.ci.service.config.properties.TransactionHandlerClientConfigProperties
import java.time.Duration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.web.reactive.function.client.WebClient
import reactor.netty.http.client.HttpClient

@Configuration
class WebClientConfig {

    @Bean
    fun pspServiceApi(
        builder: WebClient.Builder,
        config: PspServiceClientConfigProperties
    ): PspServiceApi =
        PspServiceApi(
            buildWebClient(
                builder, config.uri, config.apiKey, config.connectionTimeout, config.readTimeout))

    @Bean
    fun transactionHandlerApi(
        builder: WebClient.Builder,
        config: TransactionHandlerClientConfigProperties
    ): TransactionHandlerApi =
        TransactionHandlerApi(
            buildWebClient(
                builder, config.uri, config.apiKey, config.connectionTimeout, config.readTimeout))

    private fun buildWebClient(
        builder: WebClient.Builder,
        uri: String,
        apiKey: String,
        connectionTimeout: Int,
        readTimeout: Int
    ): WebClient {
        val httpClient =
            HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectionTimeout)
                .responseTimeout(Duration.ofMillis(readTimeout.toLong()))
                .resolver { it.ndots(1) }

        return builder
            .clone()
            .clientConnector(ReactorClientHttpConnector(httpClient))
            .baseUrl(uri)
            .defaultHeader("Ocp-Apim-Subscription-Key", apiKey)
            .build()
    }
}
