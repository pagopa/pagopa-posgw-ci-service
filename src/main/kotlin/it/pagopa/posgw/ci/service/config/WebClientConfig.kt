package it.pagopa.posgw.ci.service.config

import io.netty.channel.ChannelOption
import it.pagopa.generated.posgw.pspservice.api.PagopaPosGatewayLayerApi
import it.pagopa.generated.posgw.pspservice.client.ApiClient
import it.pagopa.posgw.ci.service.config.properties.PspServiceClientConfigProperties
import java.time.Duration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.web.reactive.function.client.WebClient
import reactor.netty.http.client.HttpClient

@Configuration
class WebClientConfig {

    @Bean fun pspServiceApi(apiClient: ApiClient) = PagopaPosGatewayLayerApi(apiClient)

    @Bean
    fun pspServiceApiClient(
        builder: WebClient.Builder,
        config: PspServiceClientConfigProperties
    ): ApiClient {
        val httpClient =
            HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, config.connectionTimeout)
                .responseTimeout(Duration.ofMillis(config.readTimeout.toLong()))
                .resolver { it.ndots(1) }

        val webClient =
            builder
                .clientConnector(ReactorClientHttpConnector(httpClient))
                .defaultHeader("Ocp-Apim-Subscription-Key", config.apiKey)
                .build()

        return ApiClient(webClient).setBasePath(config.uri)
    }
}
