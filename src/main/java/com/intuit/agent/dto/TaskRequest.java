package com.intuit.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TaskRequest {
    @NotBlank
    private String message;

    private String patientUid = "patient-001";
}
