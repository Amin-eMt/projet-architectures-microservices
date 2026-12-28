package ma.enset.credit;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CreditService {
    private final CreditRepository credits;
    private final TelegramLinkRepository links;
    private final String botSecret;
    private final SecureRandom random = new SecureRandom();

    public CreditService(CreditRepository credits, TelegramLinkRepository links,
                         @Value("${credit.bot-secret}") String botSecret) {
        this.credits = credits; this.links = links; this.botSecret = botSecret;
    }

    @Transactional
    public CreditRequest submit(String subject, BigDecimal amount, int months, CreditRequest.Channel channel) {
        if (subject == null || subject.isBlank() || amount == null || amount.signum() <= 0 || months < 1 || months > 360) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montant ou durée invalide");
        }
        CreditRequest request = new CreditRequest();
        request.reference = "CR-" + UUID.randomUUID();
        request.customerSubject = subject;
        request.amount = amount;
        request.months = months;
        request.channel = channel;
        return credits.save(request);
    }

    @Transactional
    public String createLinkCode(String subject) {
        TelegramLink link = links.findById(subject).orElseGet(TelegramLink::new);
        link.customerSubject = subject;
        byte[] bytes = new byte[18]; random.nextBytes(bytes);
        link.pendingCode = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        link.codeExpiresAt = Instant.now().plus(Duration.ofMinutes(10));
        links.save(link);
        return link.pendingCode;
    }

    @Transactional
    public void linkTelegram(String secret, String code, String telegramId) {
        checkBot(secret);
        TelegramLink link = links.findByPendingCode(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (link.codeExpiresAt == null || !link.codeExpiresAt.isAfter(Instant.now()) || telegramId == null || telegramId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code expiré ou identifiant invalide");
        }
        links.findByTelegramId(telegramId).ifPresent(existing -> {
            if (!existing.customerSubject.equals(link.customerSubject)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Compte Telegram déjà associé");
        });
        link.telegramId = telegramId;
        link.pendingCode = null;
        link.codeExpiresAt = null;
        links.save(link);
    }

    public String subjectForTelegram(String secret, String telegramId) {
        checkBot(secret);
        return links.findByTelegramId(telegramId)
                .map(link -> link.customerSubject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte Telegram non associé"));
    }

    public CreditRequest submitTelegram(String secret, String telegramId, BigDecimal amount, int months) {
        return submit(subjectForTelegram(secret, telegramId), amount, months, CreditRequest.Channel.TELEGRAM);
    }

    @Transactional
    public CreditRequest decide(String reference, CreditRequest.Status status, String reason, String adviser) {
        if (status == null || status == CreditRequest.Status.PENDING || reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Décision et motif requis");
        }
        CreditRequest request = credits.findById(reference).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (request.status != CreditRequest.Status.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Demande déjà traitée");
        request.status = status; request.reason = reason.trim(); request.decidedBy = adviser; request.decidedAt = Instant.now();
        return credits.save(request);
    }

    public void checkBot(String secret) {
        if (!java.security.MessageDigest.isEqual(botSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                Objects.toString(secret, "").getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}
