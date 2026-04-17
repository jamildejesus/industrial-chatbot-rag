package com.lauria.chatbot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "gcp")
public class GcpProperties {

    private String projectId;
    private String location;
    private String bucketName;
    private String excelFilename;
    private Firestore firestore = new Firestore();

    @Data
    public static class Firestore {
        private String collection;
    }
}
