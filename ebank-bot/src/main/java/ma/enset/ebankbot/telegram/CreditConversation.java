package ma.enset.ebankbot.telegram;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class CreditConversation {
    private enum Stage { AMOUNT, MONTHS, CONFIRM }
    private static class Draft { Stage stage = Stage.AMOUNT; BigDecimal amount; int months; }
    private final Map<String, Draft> drafts = new ConcurrentHashMap<>();
    private final ToolCallbackProvider tools;
    private final RestClient credit;
    private final ObjectMapper json;
    private final String secret;

    public CreditConversation(ToolCallbackProvider tools, ObjectMapper json,
            @Value("${credit.url:http://localhost:8059}") String url,
            @Value("${credit.bot-secret}") String secret) {
        this.tools = tools; this.json = json; this.credit = RestClient.create(url); this.secret = secret;
    }

    public String handle(String userId, String message) {
        String input = message.trim();
        if (input.startsWith("/lier ")) {
            try {
                credit.post().uri("/credits/telegram/link").header("X-Bot-Secret", secret)
                        .body(Map.of("code", input.substring(6).trim(), "telegramId", userId)).retrieve().toBodilessEntity();
                return "Compte Telegram associé. Envoyez /credit pour déposer une demande.";
            } catch (Exception e) { return "Code invalide ou expiré. Regénérez-le depuis E-Bank."; }
        }
        if (input.equalsIgnoreCase("/statut")) {
            try {
                var tool = java.util.Arrays.stream(tools.getToolCallbacks())
                        .filter(t -> t.getToolDefinition().name().endsWith("listTelegramCredits"))
                        .findFirst().orElseThrow();
                return tool.call(json.writeValueAsString(Map.of("botSecret", secret, "telegramId", userId)));
            } catch (Exception e) { return "Suivi indisponible ou compte Telegram non associé."; }
        }
        if (input.equalsIgnoreCase("/credit")) {
            drafts.put(userId, new Draft());
            return "Quel montant souhaitez-vous emprunter ?";
        }
        if (input.equalsIgnoreCase("/annuler")) {
            drafts.remove(userId); return "Demande annulée. Aucun dépôt effectué.";
        }
        Draft draft = drafts.get(userId);
        if (draft == null) return null;
        try {
            switch (draft.stage) {
                case AMOUNT -> {
                    draft.amount = new BigDecimal(input.replace(',', '.'));
                    if (draft.amount.signum() <= 0) throw new IllegalArgumentException();
                    draft.stage = Stage.MONTHS;
                    return "Sur combien de mois (1 à 360) ?";
                }
                case MONTHS -> {
                    draft.months = Integer.parseInt(input);
                    if (draft.months < 1 || draft.months > 360) throw new IllegalArgumentException();
                    draft.stage = Stage.CONFIRM;
                    return "Récapitulatif : " + draft.amount + " sur " + draft.months + " mois. Répondez CONFIRMER pour déposer, ou /annuler.";
                }
                case CONFIRM -> {
                    if (!input.equals("CONFIRMER")) return "Répondez exactement CONFIRMER ou /annuler. Aucune demande n'a encore été créée.";
                    var tool = java.util.Arrays.stream(tools.getToolCallbacks())
                            .filter(t -> t.getToolDefinition().name().endsWith("submitConfirmedCredit"))
                            .findFirst().orElseThrow(() -> new IllegalStateException("Outil MCP de crédit indisponible"));
                    String result = tool.call(json.writeValueAsString(Map.of("botSecret", secret, "telegramId", userId,
                            "amount", draft.amount, "months", draft.months)));
                    drafts.remove(userId);
                    return "Demande enregistrée. Référence : " + result;
                }
            }
        } catch (IllegalArgumentException e) {
            return draft.stage == Stage.AMOUNT ? "Saisissez un montant positif." : "Saisissez une durée de 1 à 360 mois.";
        } catch (Exception e) {
            return "Service de crédit indisponible. La demande reste à confirmer ; réessayez avec CONFIRMER.";
        }
        return null;
    }
}
