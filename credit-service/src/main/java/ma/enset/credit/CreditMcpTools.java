package ma.enset.credit;

import java.math.BigDecimal;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
public class CreditMcpTools {
    private final CreditService service;
    private final CreditRepository repository;
    public CreditMcpTools(CreditService service, CreditRepository repository) { this.service = service; this.repository = repository; }

    @McpTool(description = "Submit a confirmed credit request for an already linked Telegram account")
    public String submitConfirmedCredit(
            @McpToolParam(description = "Internal bot secret") String botSecret,
            @McpToolParam(description = "Verified Telegram user ID") String telegramId,
            @McpToolParam(description = "Requested amount") BigDecimal amount,
            @McpToolParam(description = "Duration in months") int months) {
        return service.submitTelegram(botSecret, telegramId, amount, months).reference;
    }

    @McpTool(description = "List credit requests belonging to a linked Telegram account")
    public java.util.List<String> listTelegramCredits(
            @McpToolParam(description = "Internal bot secret") String botSecret,
            @McpToolParam(description = "Verified Telegram user ID") String telegramId) {
        service.checkBot(botSecret);
        return repository.findByCustomerSubjectOrderBySubmittedAtDesc(service.subjectForTelegram(botSecret, telegramId))
                .stream().map(r -> r.reference + " : " + r.status).toList();
    }
}
