package ma.enset.credit;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "telegram_links", uniqueConstraints = @UniqueConstraint(columnNames = "telegramId"))
public class TelegramLink {
    @Id public String customerSubject;
    @Column(unique = true) public String telegramId;
    @Column(unique = true) public String pendingCode;
    public Instant codeExpiresAt;
}
