package com.lauria.chatbot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
        "gcp.project-id=test-project",
        "gcp.location=us-central1",
        "gcp.bucket-name=test-bucket",
        "gcp.excel-filename=test.xlsx",
        "gcp.firestore.collection=test_collection"
})
class IndustrialChatbotApplicationTests {

    @Test
    void contextLoads() {
        // Verifica que el contexto de Spring carga correctamente
    }
}
