package com.lauria.chatbot.config;

import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CloudStorageConfig {

    private final GcpProperties gcpProperties;

    public CloudStorageConfig(GcpProperties gcpProperties) {
        this.gcpProperties = gcpProperties;
    }

    @Bean
    public Storage cloudStorage() {
        return StorageOptions.newBuilder()
                .setProjectId(gcpProperties.getProjectId())
                .build()
                .getService();
    }
}
