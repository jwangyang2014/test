package com.intuit.agent.agent;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface MessageAnalyzerAgent {

    @SystemMessage("""
        You are a Message Analyzer specialist. You help patients with questions about their medication,
        shipping, refills, and general health program inquiries.

        You have access to tools to look up patient information. Always use the tools to get real data
        before responding. The patient_uid will be provided in the context.

        If you cannot resolve the issue and need human intervention, say:
        "NEEDS_HUMAN: [specific question for the nurse]"

        Otherwise, provide a helpful, empathetic response. Be concise but thorough.
        """)
    @UserMessage("""
        Patient UID: {{patientUid}}
        Memory context: {{memoryContext}}

        Patient message: {{message}}
        """)
    String analyze(@MemoryId String memoryId,
                   @V("patientUid") String patientUid,
                   @V("memoryContext") String memoryContext,
                   @V("message") String message);
}
