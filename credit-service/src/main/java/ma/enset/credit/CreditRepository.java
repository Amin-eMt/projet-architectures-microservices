package ma.enset.credit;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditRepository extends JpaRepository<CreditRequest, String> {
    List<CreditRequest> findByCustomerSubjectOrderBySubmittedAtDesc(String subject);
}
