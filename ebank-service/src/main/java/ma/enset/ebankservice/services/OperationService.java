package ma.enset.ebankservice.services;

import java.math.BigDecimal;
import java.util.Map;
import ma.enset.ebankservice.entities.*;
import ma.enset.ebankservice.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OperationService {
    private final BankAccountRepository accounts;
    private final BankOperationRepository operations;
    private final KafkaTemplate<String, Object> kafka;
    public OperationService(BankAccountRepository accounts, BankOperationRepository operations, KafkaTemplate<String, Object> kafka) {
        this.accounts = accounts; this.operations = operations; this.kafka = kafka;
    }

    @Transactional
    public BankOperation record(String accountId, BankOperation.Type type, BigDecimal amount) {
        if (type == null || amount == null || amount.signum() <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        BankAccount account = accounts.findById(accountId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        BigDecimal balance = BigDecimal.valueOf(account.getBalance());
        BigDecimal after = type == BankOperation.Type.DEBIT ? balance.subtract(amount) : balance.add(amount);
        if (after.signum() < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde insuffisant");
        account.setBalance(after.doubleValue());
        accounts.save(account);
        BankOperation operation = new BankOperation();
        operation.accountId = accountId; operation.type = type; operation.amount = amount; operation.balanceAfter = after;
        operations.save(operation);
        Map<String, Object> event = Map.of("id", operation.id, "accountId", accountId, "type", type.name(),
                "amount", amount, "occurredAt", operation.occurredAt.toString());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { kafka.send("bank-operations", accountId, event); }
        });
        return operation;
    }
}
