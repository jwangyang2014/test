package com.intuit.agent.service;

import com.intuit.agent.model.Task;
import com.intuit.agent.model.TaskMessage;
import com.intuit.agent.model.TaskStatus;
import com.intuit.agent.repository.TaskMessageRepository;
import com.intuit.agent.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepository;
    private final TaskMessageRepository taskMessageRepository;

    @Transactional
    public Task createTask(String message, String patientUid) {
        Task task = Task.builder()
                .originalMessage(message)
                .patientUid(patientUid)
                .status(TaskStatus.PENDING)
                .build();
        task = taskRepository.save(task);

        saveMessage(task.getId(), "SYSTEM", "USER", message, true);
        return task;
    }

    @Transactional
    public Task updateStatus(UUID taskId, TaskStatus status) {
        Task task = getTask(taskId);
        task.setStatus(status);
        return taskRepository.save(task);
    }

    @Transactional
    public Task markHumanInLoop(UUID taskId, String question) {
        Task task = getTask(taskId);
        task.setStatus(TaskStatus.HUMAN_IN_LOOP);
        task.setNeedsHuman(true);
        task.setHumanQuestion(question);
        return taskRepository.save(task);
    }

    @Transactional
    public Task complete(UUID taskId, String result, String tag) {
        Task task = getTask(taskId);
        task.setStatus(TaskStatus.COMPLETED);
        task.setResult(result);
        task.setTag(tag);
        task.setNeedsHuman(false);
        return taskRepository.save(task);
    }

    @Transactional
    public void saveMessage(UUID taskId, String agentId, String role, String content, boolean isPrompt) {
        TaskMessage msg = TaskMessage.builder()
                .taskId(taskId)
                .agentId(agentId)
                .role(role)
                .content(content)
                .promptMessage(isPrompt)
                .build();
        taskMessageRepository.save(msg);
    }

    public Task getTask(UUID taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new RuntimeException("Task not found: " + taskId));
    }

    public List<Task> getAllTasks() {
        return taskRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<Task> getTasksByStatus(TaskStatus status) {
        return taskRepository.findByStatusOrderByCreatedAtDesc(status);
    }

    public List<TaskMessage> getTaskMessages(UUID taskId) {
        return taskMessageRepository.findByTaskIdOrderByCreatedAtAsc(taskId);
    }
}
