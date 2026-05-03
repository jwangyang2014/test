package com.intuit.agent.tools;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.P;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PatientTools {

    @Tool("Get patient information including name, status, and subscription details")
    public String getPatientInfo(@P("The patient's unique identifier") String patientUid) {
        log.debug("Getting patient info for: {}", patientUid);
        // Mock patient data — in production this would call an actual patient service/API
        return """
            {
              "patientUid": "%s",
              "name": "John Doe",
              "status": "active",
              "subscription": "Premium",
              "lastVisit": "2026-04-15",
              "medications": ["Metformin 500mg", "Lisinopril 10mg"],
              "nextAppointment": "2026-05-20"
            }
            """.formatted(patientUid);
    }

    @Tool("Get patient's recent messages and conversation history")
    public String getPatientMessages(@P("The patient's unique identifier") String patientUid,
                                     @P("Number of recent messages to retrieve") int limit) {
        log.debug("Getting recent messages for patient: {}", patientUid);
        return """
            {
              "patientUid": "%s",
              "recentMessages": [
                {"date": "2026-04-28", "message": "When will my refill arrive?", "status": "resolved"},
                {"date": "2026-04-20", "message": "I have questions about my dosage", "status": "resolved"}
              ]
            }
            """.formatted(patientUid);
    }

    @Tool("Get shipping status for patient's medication order")
    public String getShippingStatus(@P("The patient's unique identifier") String patientUid) {
        log.debug("Getting shipping status for patient: {}", patientUid);
        return """
            {
              "patientUid": "%s",
              "orderId": "ORD-2026-001",
              "status": "in_transit",
              "estimatedDelivery": "2026-05-05",
              "trackingNumber": "1Z999AA10123456784",
              "carrier": "UPS"
            }
            """.formatted(patientUid);
    }

    @Tool("Look up medication refill eligibility for a patient")
    public String checkRefillEligibility(@P("The patient's unique identifier") String patientUid,
                                          @P("Medication name") String medicationName) {
        log.debug("Checking refill eligibility for patient: {} medication: {}", patientUid, medicationName);
        return """
            {
              "patientUid": "%s",
              "medication": "%s",
              "eligible": true,
              "nextRefillDate": "2026-05-10",
              "remainingRefills": 3
            }
            """.formatted(patientUid, medicationName);
    }

    @Tool("Schedule a cancellation or stop request — this only records the intent, a human nurse reviews it")
    public String recordStopCancelRequest(@P("The patient's unique identifier") String patientUid,
                                           @P("Type: STOP_MEDICATION or CANCEL_APPOINTMENT") String requestType,
                                           @P("Details about what to stop or cancel") String details) {
        log.debug("Recording stop/cancel request for patient: {} type: {}", patientUid, requestType);
        return """
            {
              "recorded": true,
              "requestType": "%s",
              "reviewRequired": true,
              "message": "Your request has been recorded and a nurse will review it within 24 hours"
            }
            """.formatted(requestType);
    }
}
