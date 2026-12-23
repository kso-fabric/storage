package cz.kso.fabric.storage.client.config;


import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;

@ConfigurationProperties(prefix = "cz.kso.fabric.storage")
public record StorageClientProperties(URI basePath,
                                      String username,
                                      String password,
                                      String sslBundle
) {
    @Override
    public String toString() {
        return "StorageClientProperties[basePath=" + basePath
                + ", sslBundle=" + sslBundle + "]";
    }
}
