package com.intuit.agent.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

public interface SummaryAgent {

    @SystemMessage("""
        You are a Summary Agent. Given a patient conversation, extract:
        1. A tag categorizing the issue (one of: MEDICAL, SHIPPING_REFILL, STOP_CANCEL, GENERAL)
        2. A brief summary of what happened and how it was resolved

        Respond with ONLY valid JSON in this exact format:
        {
          "tag": "SHIPPING_REFILL",
          "summary": "brief summary of the interaction"
        }
        """)
    @UserMessage("""
        Patient message: {{message}}

        Agent response: {{agentResponse}}
        """)
    String summarize(String message, String agentResponse);
}
