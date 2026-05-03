package com.intuit.agent.repository;

import com.intuit.agent.model.HilProcedureLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface HilProcedureLedgerRepository extends JpaRepository<HilProcedureLedger, UUID> {
    List<HilProcedureLedger> findByTaskId(UUID taskId);
}
