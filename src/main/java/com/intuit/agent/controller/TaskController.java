package com.intuit.agent.controller;

import com.intuit.agent.dto.*;
import com.intuit.agent.model.*;
import com.intuit.agent.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;
    private final OrchestrationService orchestrationService;
    private final ProcedureService procedureService;

    @PostMapping("/tasks")
    public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody TaskRequest request) {
        Task task = taskService.createTask(request.getMessage(), request.getPatientUid());
        orchestrationService.processTask(task.getId());
        return ResponseEntity.ok(toResponse(task));
    }

    @GetMapping("/tasks")
    public ResponseEntity<List<TaskResponse>> getTasks() {
        return ResponseEntity.ok(
            taskService.getAllTasks().stream().map(this::toResponse).collect(Collectors.toList())
        );
    }

    @GetMapping("/tasks/{id}")
    public ResponseEntity<TaskResponse> getTask(@PathVariable UUID id) {
        return ResponseEntity.ok(toResponse(taskService.getTask(id)));
    }

    @GetMapping("/tasks/{id}/messages")
    public ResponseEntity<List<TaskMessage>> getTaskMessages(@PathVariable UUID id) {
        return ResponseEntity.ok(taskService.getTaskMessages(id));
    }

    @PostMapping("/tasks/{id}/resume")
    public ResponseEntity<TaskResponse> resumeTask(@PathVariable UUID id,
                                                    @Valid @RequestBody HilResumeRequest request) {
        Task task = taskService.getTask(id);
        if (task.getStatus() != TaskStatus.HUMAN_IN_LOOP) {
            return ResponseEntity.badRequest().build();
        }
        orchestrationService.resumeTask(id, request.getHumanResponse());
        return ResponseEntity.ok(toResponse(taskService.getTask(id)));
    }

    @GetMapping("/tasks/status/{status}")
    public ResponseEntity<List<TaskResponse>> getTasksByStatus(@PathVariable TaskStatus status) {
        return ResponseEntity.ok(
            taskService.getTasksByStatus(status).stream().map(this::toResponse).collect(Collectors.toList())
        );
    }

    @GetMapping("/procedures")
    public ResponseEntity<List<HilProcedure>> getProcedures() {
        return ResponseEntity.ok(procedureService.getAllProcedures());
    }

    @PostMapping("/procedures")
    public ResponseEntity<HilProcedure> createProcedure(@Valid @RequestBody ProcedureRequest request) {
        HilProcedure procedure = procedureService.createProcedure(
            request.getName(),
            request.getTriggerConditions(),
            request.getTriggerDescription(),
            request.getEscalationRule(),
            request.getMessageInstruction()
        );
        return ResponseEntity.ok(procedure);
    }

    @PostMapping("/procedures/{id}/review")
    public ResponseEntity<HilProcedure> reviewProcedure(@PathVariable UUID id,
                                                          @RequestParam String reviewedBy) {
        return ResponseEntity.ok(procedureService.reviewProcedure(id, reviewedBy));
    }

    private TaskResponse toResponse(Task task) {
        return TaskResponse.builder()
                .id(task.getId())
                .status(task.getStatus())
                .originalMessage(task.getOriginalMessage())
                .currentAgent(task.getCurrentAgent())
                .tag(task.getTag())
                .result(task.getResult())
                .patientUid(task.getPatientUid())
                .needsHuman(task.isNeedsHuman())
                .humanQuestion(task.getHumanQuestion())
                .createdAt(task.getCreatedAt())
                .build();
    }
}
