package com.intuit.agent.service;

import com.intuit.agent.model.HilProcedure;
import com.intuit.agent.model.HilProcedureLedger;
import com.intuit.agent.repository.HilProcedureLedgerRepository;
import com.intuit.agent.repository.HilProcedureRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProcedureService {

    private final HilProcedureRepository procedureRepository;
    private final HilProcedureLedgerRepository ledgerRepository;

    @Transactional
    public HilProcedure createProcedure(String name, String triggerConditions,
                                         String triggerDescription, String escalationRule,
                                         String messageInstruction) {
        HilProcedure procedure = HilProcedure.builder()
                .name(name)
                .triggerConditions(triggerConditions)
                .triggerDescription(triggerDescription)
                .escalationRule(escalationRule)
                .messageInstruction(messageInstruction)
                .activeBln(true)
                .reviewed(false)
                .build();
        return procedureRepository.save(procedure);
    }

    @Transactional
    public HilProcedure reviewProcedure(UUID procedureId, String reviewedBy) {
        HilProcedure procedure = getProcedure(procedureId);
        procedure.setReviewed(true);
        procedure.setReviewedBy(reviewedBy);
        return procedureRepository.save(procedure);
    }

    /**
     * Simple keyword-based matching (production would use pgvector similarity search).
     * Searches for procedures whose trigger conditions keyword-match the patient issue.
     */
    public Optional<HilProcedure> findMatchingProcedure(String patientIssue) {
        List<HilProcedure> activeProcedures = procedureRepository.findByActiveBln(true);

        String issueLower = patientIssue.toLowerCase();
        return activeProcedures.stream()
                .filter(p -> {
                    String triggers = p.getTriggerConditions().toLowerCase();
                    // Simple token overlap matching
                    String[] tokens = triggers.split("[,;\\s]+");
                    for (String token : tokens) {
                        if (token.length() > 3 && issueLower.contains(token)) {
                            return true;
                        }
                    }
                    return false;
                })
                .findFirst();
    }

    @Transactional
    public void logProcedureMatch(UUID taskId, UUID procedureId, String status) {
        // Update procedure stats
        HilProcedure procedure = getProcedure(procedureId);
        procedure.setMatchedCnt(procedure.getMatchedCnt() + 1);
        procedure.setLastMatched(LocalDateTime.now());
        procedureRepository.save(procedure);

        // Write to ledger
        HilProcedureLedger ledger = HilProcedureLedger.builder()
                .taskId(taskId)
                .procedureId(procedureId)
                .status(status)
                .build();
        ledgerRepository.save(ledger);
    }

    public List<HilProcedure> getAllActiveProcedures() {
        return procedureRepository.findByActiveBln(true);
    }

    public List<HilProcedure> getAllProcedures() {
        return procedureRepository.findAll();
    }

    public HilProcedure getProcedure(UUID id) {
        return procedureRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Procedure not found: " + id));
    }
}
