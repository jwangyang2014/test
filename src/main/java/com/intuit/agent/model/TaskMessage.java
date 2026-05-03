package com.intuit.agent.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "task_messages", schema = "agent_poc")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaskMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "task_id", nullable = false)
    private UUID taskId;

    @Column(name = "agent_id", nullable = false)
    private String agentId;

    @Column(nullable = false)
    private String role; // USER, ASSISTANT, TOOL

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "is_prompt_message")
    @Builder.Default
    private boolean promptMessage = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
