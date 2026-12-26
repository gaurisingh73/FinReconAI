package com.finrecon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static com.finrecon.Models.*;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:finrecontest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password="
})
class ReconciliationServiceTest {
    @Autowired ReconciliationService service;
    @Autowired JdbcTemplate db;
    @TestConfiguration
    static class TestAi {
        @Bean @Primary AiClient deterministicStub() {
            return new AiClient("http://localhost:8000", org.springframework.web.client.RestClient.builder()) {
                @Override public Report reconcile(ReconciliationInput input) {
                    boolean pass=input.duplicateIds().isEmpty() && input.purchaseOrder()!=null && !input.payments().isEmpty();
                    return new Report(List.of(new Check("TEST","Test reference check",pass,"Test stub for service boundary")),
                        List.of(pass?"await_human_approval":"flag_discrepancies"),pass,pass?0:1);
                }
            };
        }
    }
    private Invoice invoice() {
        return new Invoice("sup-001","inv-1001","po-1001",LocalDate.of(2026,12,1),
            new BigDecimal("50000"),new BigDecimal("18"),new BigDecimal("9000"),new BigDecimal("59000"));
    }
    @BeforeEach void setup() {
        db.update("DELETE FROM audit_events"); db.update("DELETE FROM invoices");
    }
    @Test void approvesOnlyAfterReviewAndPersistsAudit() {
        var created=service.create(invoice(),"manual","manual");
        assertEquals("PENDING_REVIEW",created.status());
        assertEquals("SUP-001",created.invoice().vendorCode());
        assertEquals("APPROVED",service.approve(created.id(),"Verified original").status());
        assertTrue(service.detail(created.id()).audit().stream().anyMatch(a->a.action().equals("APPROVED")));
        assertThrows(ResponseStatusException.class,()->service.edit(created.id(),invoice()));
    }
    @Test void duplicateBlocksApprovalAndCanBeRejected() {
        var first=service.create(invoice(),"manual","manual");
        var duplicate=service.create(invoice(),"manual","manual");
        assertEquals("NEEDS_ATTENTION",duplicate.status());
        assertEquals("NEEDS_ATTENTION",service.approve(first.id(),"Try approval").status());
        assertEquals("REJECTED",service.reject(duplicate.id(),"Duplicate").status());
        assertEquals("APPROVED",service.approve(first.id(),"Verified original").status());
    }
}
