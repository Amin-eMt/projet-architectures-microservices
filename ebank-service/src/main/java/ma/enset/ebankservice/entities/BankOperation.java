package ma.enset.ebankservice.entities;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(indexes = @Index(columnList = "accountId,occurredAt"))
public class BankOperation {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    @Column(nullable = false) public String accountId;
    @Enumerated(EnumType.STRING) public Type type;
    @Column(nullable = false, precision = 19, scale = 2) public BigDecimal amount;
    @Column(nullable = false, precision = 19, scale = 2) public BigDecimal balanceAfter;
    public Instant occurredAt = Instant.now();
    public enum Type { DEBIT, CREDIT }
}
