package ma.enset.ebankservice.controllers;

import java.math.BigDecimal;
import java.util.List;
import ma.enset.ebankservice.entities.*;
import ma.enset.ebankservice.repository.*;
import ma.enset.ebankservice.services.OperationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class OperationController {
    private final OperationService service;
    private final BankAccountRepository accounts;
    private final BankOperationRepository operations;
    private final StatementRepository statements;
    public OperationController(OperationService service, BankAccountRepository accounts, BankOperationRepository operations, StatementRepository statements) {
        this.service = service; this.accounts = accounts; this.operations = operations; this.statements = statements;
    }
    public record NewOperation(BankOperation.Type type, BigDecimal amount) {}

    @PostMapping("/accounts/{id}/operations")
    @PreAuthorize("hasRole('CONSEILLER')")
    public BankOperation record(@PathVariable String id, @RequestBody NewOperation input) {
        return service.record(id, input.type(), input.amount());
    }

    @GetMapping("/accounts/{id}/operations")
    @PreAuthorize("hasAnyRole('CLIENT','CONSEILLER')")
    public List<BankOperation> operations(@PathVariable String id, @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        verifyOwner(id, jwt); return operations.findByAccountIdOrderByOccurredAtDesc(id);
    }

    @GetMapping("/accounts/{id}/statements")
    @PreAuthorize("hasAnyRole('CLIENT','CONSEILLER')")
    public List<MonthlyStatement> statements(@PathVariable String id, @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        verifyOwner(id, jwt); return statements.findByAccountIdOrderByMonthDesc(id);
    }

    @GetMapping("/accounts/{id}/statements/{month}/operations")
    @PreAuthorize("hasAnyRole('CLIENT','CONSEILLER')")
    public List<BankOperation> statementOperations(@PathVariable String id, @PathVariable String month,
            @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        verifyOwner(id, jwt);
        MonthlyStatement statement = statements.findByAccountIdAndMonth(id, month).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var period = java.time.YearMonth.parse(month);
        var start = period.atDay(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        var end = period.plusMonths(1).atDay(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        return operations.findByAccountIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtAsc(id, start, end)
                .stream().filter(o -> statement.generatedAt == null || !o.occurredAt.isAfter(statement.generatedAt)).toList();
    }

    @GetMapping(value = "/accounts/{id}/statements/{month}", produces = "text/csv")
    @PreAuthorize("hasAnyRole('CLIENT','CONSEILLER')")
    public String download(@PathVariable String id, @PathVariable String month, @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        verifyOwner(id, jwt);
        MonthlyStatement statement = statements.findByAccountIdAndMonth(id, month).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var start = java.time.YearMonth.parse(month).atDay(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        var end = java.time.YearMonth.parse(month).plusMonths(1).atDay(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        StringBuilder csv = new StringBuilder("account,month,opening,closing,debits,credits\n")
                .append(id).append(',').append(month).append(',').append(statement.openingBalance).append(',')
                .append(statement.closingBalance).append(',').append(statement.totalDebits).append(',').append(statement.totalCredits)
                .append("\noperationId,date,type,amount,balanceAfter\n");
        for (BankOperation o : operations.findByAccountIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtAsc(id, start, end)
                .stream().filter(o -> statement.generatedAt == null || !o.occurredAt.isAfter(statement.generatedAt)).toList())
            csv.append(o.id).append(',').append(o.occurredAt).append(',').append(o.type).append(',').append(o.amount).append(',').append(o.balanceAfter).append('\n');
        return csv.toString();
    }

    private void verifyOwner(String id, Jwt jwt) {
        BankAccount account = accounts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Object access = jwt.getClaim("realm_access");
        boolean adviser = access instanceof java.util.Map<?, ?> map && map.get("roles") instanceof java.util.Collection<?> roles && roles.contains("CONSEILLER");
        if (!adviser && !jwt.getSubject().equals(account.getOwnerSubject())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
