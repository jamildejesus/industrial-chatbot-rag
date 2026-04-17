package com.lauria.chatbot.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestResponse {

    private int totalRecords;
    private int successfulRecords;
    private int failedRecords;
    private String status;
    private Instant timestamp;
}
