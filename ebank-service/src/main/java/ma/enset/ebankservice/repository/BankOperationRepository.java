package ma.enset.ebankservice.repository;

import java.time.Instant;
import java.util.List;
import ma.enset.ebankservice.entities.BankOperation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankOperationRepository extends JpaRepository<BankOperation, String> {
    List<BankOperation> findByAccountIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtAsc(
            String accountId, Instant from, Instant to);
    List<BankOperation> findByAccountIdOrderByOccurredAtDesc(String accountId);
}
