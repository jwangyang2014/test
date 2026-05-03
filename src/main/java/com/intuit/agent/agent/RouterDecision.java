package com.intuit.agent.agent;

public record RouterDecision(
    String agent,      // "MESSAGE_ANALYZER" or "STOP_CANCEL"
    String reasoning,
    String plan
) {}
