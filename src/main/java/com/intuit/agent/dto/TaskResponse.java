package com.intuit.agent.dto;

import com.intuit.agent.model.TaskStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class TaskResponse {
    private UUID id;
    private TaskStatus status;
    private String originalMessage;
    private String currentAgent;
    private String tag;
    private String result;
    private String patientUid;
    private boolean needsHuman;
    private String humanQuestion;
    private LocalDateTime createdAt;
}
