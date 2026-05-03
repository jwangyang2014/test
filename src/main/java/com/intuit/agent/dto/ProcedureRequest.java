package com.intuit.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ProcedureRequest {
    @NotBlank
    private String name;

    @NotBlank
    private String triggerConditions;

    private String triggerDescription;
    private String escalationRule;

    @NotBlank
    private String messageInstruction;
}
