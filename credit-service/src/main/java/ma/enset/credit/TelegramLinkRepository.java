package ma.enset.credit;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TelegramLinkRepository extends JpaRepository<TelegramLink, String> {
    Optional<TelegramLink> findByPendingCode(String code);
    Optional<TelegramLink> findByTelegramId(String telegramId);
}
