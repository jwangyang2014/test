package com.intuit.agent.repository;

import com.intuit.agent.model.TaskMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TaskMessageRepository extends JpaRepository<TaskMessage, UUID> {
    List<TaskMessage> findByTaskIdOrderByCreatedAtAsc(UUID taskId);
    List<TaskMessage> findByTaskIdAndAgentIdOrderByCreatedAtAsc(UUID taskId, String agentId);
}
