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
@Table(name = "hil_procedures", schema = "agent_poc")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HilProcedure {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "trigger_conditions", nullable = false, columnDefinition = "TEXT")
    private String triggerConditions;

    @Column(name = "trigger_description", columnDefinition = "TEXT")
    private String triggerDescription;

    @Column(name = "escalation_rule", columnDefinition = "TEXT")
    private String escalationRule;

    @Column(name = "message_instruction", nullable = false, columnDefinition = "TEXT")
    private String messageInstruction;

    @Column(name = "active_bln")
    @Builder.Default
    private boolean activeBln = true;

    @Builder.Default
    private boolean reviewed = false;

    @Column(name = "reviewed_by")
    private String reviewedBy;

    @Column(name = "matched_cnt")
    @Builder.Default
    private int matchedCnt = 0;

    @Column(name = "last_matched")
    private LocalDateTime lastMatched;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
