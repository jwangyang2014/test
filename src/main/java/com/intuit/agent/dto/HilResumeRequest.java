package com.intuit.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class HilResumeRequest {
    @NotBlank
    private String humanResponse;
}
