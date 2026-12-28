package ma.enset.credit;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "credit_requests")
public class CreditRequest {
    @Id public String reference;
    @Column(nullable = false) public String customerSubject;
    @Column(nullable = false) public BigDecimal amount;
    @Column(nullable = false) public int months;
    @Enumerated(EnumType.STRING) public Status status = Status.PENDING;
    @Enumerated(EnumType.STRING) public Channel channel;
    public Instant submittedAt = Instant.now();
    public Instant decidedAt;
    public String reason;
    public String decidedBy;
    public enum Status { PENDING, ACCEPTED, REFUSED }
    public enum Channel { ANGULAR, TELEGRAM }
}
