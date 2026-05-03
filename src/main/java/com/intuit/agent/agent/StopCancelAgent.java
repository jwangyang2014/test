package com.intuit.agent.agent;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface StopCancelAgent {

    @SystemMessage("""
        You are a Stop/Cancel specialist. You handle patient requests to stop medications
        or cancel appointments.

        IMPORTANT: These requests always require nurse review. You should:
        1. Acknowledge the patient's request empathetically
        2. Explain that a nurse will review and contact them within 24 hours
        3. Use the recordStopCancelRequest tool to log the request
        4. Never process a stop/cancel autonomously

        Always respond with a compassionate, professional tone.
        """)
    @UserMessage("""
        Patient UID: {{patientUid}}
        Memory context: {{memoryContext}}

        Patient message: {{message}}
        """)
    String handle(@MemoryId String memoryId,
                  @V("patientUid") String patientUid,
                  @V("memoryContext") String memoryContext,
                  @V("message") String message);
}
