package com.intuit.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intuit.agent.agent.MessageAnalyzerAgent;
import com.intuit.agent.agent.RouterAgent;
import com.intuit.agent.agent.StopCancelAgent;
import com.intuit.agent.agent.SummaryAgent;
import com.intuit.agent.model.HilProcedure;
import com.intuit.agent.model.Task;
import com.intuit.agent.model.TaskStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrchestrationService {

    private final RouterAgent routerAgent;
    private final MessageAnalyzerAgent messageAnalyzerAgent;
    private final StopCancelAgent stopCancelAgent;
    private final SummaryAgent summaryAgent;
    private final TaskService taskService;
    private final ProcedureService procedureService;
    private final ObjectMapper objectMapper;

    @Async
    public void processTask(UUID taskId) {
        log.info("Processing task: {}", taskId);
        try {
            Task task = taskService.getTask(taskId);
            taskService.updateStatus(taskId, TaskStatus.ROUTING);

            // Step 1: Router classifies intent
            String routerJson = routerAgent.route(task.getOriginalMessage());
            log.debug("Router decision: {}", routerJson);

            taskService.saveMessage(taskId, "ROUTER", "ASSISTANT", routerJson, false);

            String targetAgent = parseAgentFromRouter(routerJson);
            task = taskService.getTask(taskId);
            task.setCurrentAgent(targetAgent);
            taskService.updateStatus(taskId, TaskStatus.IN_PROGRESS);

            // Update currentAgent on the task
            Task updatedTask = taskService.getTask(taskId);
            updatedTask.setCurrentAgent(targetAgent);

            // Step 2: Get cross-bot memory context (messages from other agents)
            String memoryContext = buildMemoryContext(taskId);

            // Step 3: Dispatch to specialist
            String specialistResponse;
            if ("STOP_CANCEL".equals(targetAgent)) {
                specialistResponse = stopCancelAgent.handle(
                        taskId.toString(),
                        task.getPatientUid(),
                        memoryContext,
                        task.getOriginalMessage()
                );
            } else {
                specialistResponse = messageAnalyzerAgent.analyze(
                        taskId.toString(),
                        task.getPatientUid(),
                        memoryContext,
                        task.getOriginalMessage()
                );
            }

            taskService.saveMessage(taskId, targetAgent, "ASSISTANT", specialistResponse, false);

            // Step 4: Check if HITL is needed
            if (specialistResponse.contains("NEEDS_HUMAN:")) {
                String humanQuestion = specialistResponse.replace("NEEDS_HUMAN:", "").trim();

                // Check if a HIL procedure can auto-resolve
                Optional<HilProcedure> procedure = procedureService.findMatchingProcedure(
                        task.getOriginalMessage() + " " + humanQuestion
                );

                if (procedure.isPresent() && procedure.get().isReviewed()) {
                    log.info("HIL procedure matched for task {}: {}", taskId, procedure.get().getId());
                    procedureService.logProcedureMatch(taskId, procedure.get().getId(), "AUTO_RESOLVED");

                    // Auto-resolve using the procedure
                    String autoResponse = procedure.get().getMessageInstruction();
                    taskService.saveMessage(taskId, "PROCEDURE", "ASSISTANT",
                            "Auto-resolved via procedure: " + procedure.get().getName(), false);

                    String summary = summaryAgent.summarize(task.getOriginalMessage(), autoResponse);
                    String[] parts = parseSummary(summary);
                    taskService.complete(taskId, autoResponse, parts[0]);
                } else {
                    // Escalate to human
                    taskService.markHumanInLoop(taskId, humanQuestion);
                }
                return;
            }

            // Step 5: Summary agent tags the result
            String summaryJson = summaryAgent.summarize(task.getOriginalMessage(), specialistResponse);
            taskService.saveMessage(taskId, "SUMMARY", "ASSISTANT", summaryJson, false);

            String[] summaryParts = parseSummary(summaryJson);
            taskService.complete(taskId, specialistResponse, summaryParts[0]);

            log.info("Task {} completed with tag: {}", taskId, summaryParts[0]);

        } catch (Exception e) {
            log.error("Task {} failed: {}", taskId, e.getMessage(), e);
            taskService.updateStatus(taskId, TaskStatus.FAILED);
        }
    }

    @Async
    public void resumeTask(UUID taskId, String humanResponse) {
        log.info("Resuming task {} with human response", taskId);
        try {
            Task task = taskService.getTask(taskId);
            taskService.saveMessage(taskId, "HUMAN", "USER", humanResponse, false);
            taskService.updateStatus(taskId, TaskStatus.IN_PROGRESS);

            // Re-run the specialist with human context
            String memoryContext = buildMemoryContext(taskId);
            String enrichedMessage = task.getOriginalMessage() + "\n\nHuman nurse input: " + humanResponse;

            String specialistResponse = messageAnalyzerAgent.analyze(
                    taskId.toString() + "-resume",
                    task.getPatientUid(),
                    memoryContext,
                    enrichedMessage
            );

            taskService.saveMessage(taskId, "MESSAGE_ANALYZER", "ASSISTANT", specialistResponse, false);

            String summaryJson = summaryAgent.summarize(task.getOriginalMessage(), specialistResponse);
            String[] parts = parseSummary(summaryJson);
            taskService.complete(taskId, specialistResponse, parts[0]);

        } catch (Exception e) {
            log.error("Failed to resume task {}: {}", taskId, e.getMessage(), e);
            taskService.updateStatus(taskId, TaskStatus.FAILED);
        }
    }

    private String buildMemoryContext(UUID taskId) {
        var messages = taskService.getTaskMessages(taskId);
        if (messages.isEmpty()) return "No prior context.";

        StringBuilder sb = new StringBuilder();
        messages.forEach(m -> {
            if (!m.isPromptMessage()) {
                sb.append("[").append(m.getAgentId()).append("] ")
                  .append(m.getRole()).append(": ")
                  .append(m.getContent().substring(0, Math.min(200, m.getContent().length())))
                  .append("\n");
            }
        });
        return sb.toString();
    }

    private String parseAgentFromRouter(String routerJson) {
        try {
            JsonNode node = objectMapper.readTree(routerJson);
            return node.get("agent").asText("MESSAGE_ANALYZER");
        } catch (Exception e) {
            log.warn("Could not parse router JSON, defaulting to MESSAGE_ANALYZER: {}", routerJson);
            return "MESSAGE_ANALYZER";
        }
    }

    private String[] parseSummary(String summaryJson) {
        try {
            JsonNode node = objectMapper.readTree(summaryJson);
            String tag = node.has("tag") ? node.get("tag").asText("GENERAL") : "GENERAL";
            String summary = node.has("summary") ? node.get("summary").asText("") : "";
            return new String[]{tag, summary};
        } catch (Exception e) {
            return new String[]{"GENERAL", ""};
        }
    }
}
