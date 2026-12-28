package ma.enset.credit;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/credits")
public class CreditController {
    private final CreditService service;
    private final CreditRepository repository;
    public CreditController(CreditService service, CreditRepository repository) { this.service = service; this.repository = repository; }

    public record Submission(@NotNull @DecimalMin("0.01") BigDecimal amount, @Min(1) @Max(360) int months) {}
    public record Decision(@NotNull CreditRequest.Status status, @NotBlank String reason) {}
    public record LinkCode(String code, Instant expiresAt) {}
    public record LinkRequest(String code, String telegramId) {}
    public record Stats(long pending, long accepted, long refused, double averageDecisionHours) {}

    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public CreditRequest submit(@RequestBody @Valid Submission request, @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        return service.submit(jwt.getSubject(), request.amount(), request.months(), CreditRequest.Channel.ANGULAR);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<CreditRequest> mine(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        return repository.findByCustomerSubjectOrderBySubmittedAtDesc(jwt.getSubject());
    }

    @GetMapping("/{reference}")
    @PreAuthorize("hasAnyRole('CLIENT','CONSEILLER')")
    public CreditRequest get(@PathVariable String reference, @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        CreditRequest request = repository.findById(reference).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!jwt.getSubject().equals(request.customerSubject) && !isAdviser(jwt)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return request;
    }

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<CreditRequest> all() { return repository.findAll(); }

    @PatchMapping("/{reference}/decision")
    @PreAuthorize("hasRole('CONSEILLER')")
    public CreditRequest decide(@PathVariable String reference, @RequestBody @Valid Decision decision,
            @org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        return service.decide(reference, decision.status(), decision.reason(), jwt.getSubject());
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('CONSEILLER')")
    public Stats stats(@RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to) {
        var requests = repository.findAll().stream().filter(r -> (from == null || !r.submittedAt.isBefore(from))
                && (to == null || r.submittedAt.isBefore(to))).toList();
        var decided = requests.stream().filter(r -> r.decidedAt != null).toList();
        double average = decided.stream().mapToLong(r -> java.time.Duration.between(r.submittedAt, r.decidedAt).toMinutes()).average().orElse(0) / 60.0;
        return new Stats(requests.stream().filter(r -> r.status == CreditRequest.Status.PENDING).count(),
                requests.stream().filter(r -> r.status == CreditRequest.Status.ACCEPTED).count(),
                requests.stream().filter(r -> r.status == CreditRequest.Status.REFUSED).count(), average);
    }

    @PostMapping("/telegram/link-code")
    @PreAuthorize("hasRole('CLIENT')")
    public LinkCode linkCode(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        return new LinkCode(service.createLinkCode(jwt.getSubject()), Instant.now().plusSeconds(600));
    }

    @PostMapping("/telegram/link")
    public void link(@RequestHeader("X-Bot-Secret") String secret, @RequestBody LinkRequest request) {
        service.linkTelegram(secret, request.code(), request.telegramId());
    }

    private boolean isAdviser(Jwt jwt) {
        Object access = jwt.getClaim("realm_access");
        return access instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> roles && roles.contains("CONSEILLER");
    }
}
