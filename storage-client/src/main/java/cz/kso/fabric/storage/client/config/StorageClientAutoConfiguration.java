package cz.kso.fabric.storage.client.config;

import cz.kso.fabric.storage.client.DirectoryApi;
import cz.kso.fabric.storage.client.FileApi;
import cz.kso.fabric.storage.client.ItemApi;
import cz.kso.fabric.storage.client.StorageApi;
import cz.kso.fabric.storage.client.converters.FileHttpMessageConverter;
import cz.kso.fabric.storage.client.invoker.ApiClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.restclient.autoconfigure.RestClientSsl;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

@AutoConfiguration
@EnableConfigurationProperties(StorageClientProperties.class)
@ConditionalOnProperty(
        prefix = "cz.kso.fabric.storage",
        name = "base-path"
)
public class StorageClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ApiClient storageApiClient(StorageClientProperties properties,
                                      RestClient.Builder builder,
                                      RestClientSsl ssl) {
        var basePath = properties.basePath();
        var restClientBuilder = builder.clone();

        restClientBuilder.configureMessageConverters(
                x -> x.addCustomConverter(new FileHttpMessageConverter()));

        if (properties.username() != null || properties.password() != null) {
            if (properties.username() == null || properties.password() == null) {
                throw new IllegalArgumentException("Both username and password must be configured");
            }

            if (!"https".equalsIgnoreCase(basePath.getScheme())) {
                throw new IllegalArgumentException("Basic authentication requires HTTPS");
            }

            restClientBuilder.defaultHeaders(headers ->
                                                     headers.setBasicAuth(
                                                             properties.username(),
                                                             properties.password()
                                                     )
            );
        }

        if (properties.sslBundle() != null) {
            restClientBuilder.apply(ssl.fromBundle(properties.sslBundle()));
        }

        return new ApiClient(restClientBuilder.build())
                .setBasePath(basePath.toString());
    }

    @Bean
    @ConditionalOnMissingBean
    public FileApi fileApi(ApiClient apiClient) {
        return new FileApi(apiClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public DirectoryApi directoryApi(ApiClient apiClient) {
        return new DirectoryApi(apiClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public ItemApi itemApi(ApiClient apiClient) {
        return new ItemApi(apiClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public StorageApi storageApi(ApiClient apiClient) {
        return new StorageApi(apiClient);
    }
}
