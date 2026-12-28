package ma.enset.ebankservice.entities;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"accountId", "statement_month"}))
public class MonthlyStatement {
    @Id @GeneratedValue(strategy = GenerationType.UUID) public String id;
    @Column(nullable = false) public String accountId;
    @Column(name = "statement_month", nullable = false) public String month;
    public BigDecimal openingBalance;
    public BigDecimal closingBalance;
    public BigDecimal totalDebits;
    public BigDecimal totalCredits;
    public int operationCount;
    public Instant generatedAt;
}
