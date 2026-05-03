package com.intuit.agent.repository;

import com.intuit.agent.model.HilProcedure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface HilProcedureRepository extends JpaRepository<HilProcedure, UUID> {
    List<HilProcedure> findByActiveBln(boolean activeBln);
    List<HilProcedure> findByReviewed(boolean reviewed);
}
