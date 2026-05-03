package com.intuit.agent.agent;

public record AnalysisResult(
    String response,
    boolean needsHuman,
    String humanQuestion,
    String[] toolsUsed
) {}
