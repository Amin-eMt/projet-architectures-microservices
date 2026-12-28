package ma.enset.ebankservice.repository;

import java.util.*;
import ma.enset.ebankservice.entities.MonthlyStatement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StatementRepository extends JpaRepository<MonthlyStatement, String> {
    Optional<MonthlyStatement> findByAccountIdAndMonth(String accountId, String month);
    List<MonthlyStatement> findByAccountIdOrderByMonthDesc(String accountId);
}
