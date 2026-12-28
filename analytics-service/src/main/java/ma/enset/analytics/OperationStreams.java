package ma.enset.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.springframework.context.annotation.*;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@EnableKafkaStreams
public class OperationStreams {
    public record Totals(long count, BigDecimal debits, BigDecimal credits) {}
    private final Map<String, Totals> current = new ConcurrentHashMap<>();
    private final ObjectMapper json = new ObjectMapper();

    @Bean NewTopic bankOperationsTopic() {
        return TopicBuilder.name("bank-operations").partitions(1).replicas(1).build();
    }

    @Bean
    KStream<String, String> aggregate(StreamsBuilder builder) {
        KStream<String, String> stream = builder.stream("bank-operations", Consumed.with(Serdes.String(), Serdes.String()));
        stream.groupBy((account, event) -> {
            try {
                JsonNode e = json.readTree(event);
                return e.get("accountId").asText() + "|" + YearMonth.parse(e.get("occurredAt").asText().substring(0, 7));
            } catch (Exception ex) { throw new IllegalArgumentException("Invalid operation event", ex); }
        }, Grouped.with(Serdes.String(), Serdes.String()))
        .aggregate(() -> "0|0|0", (key, event, old) -> {
            try {
                String[] values = old.split("\\|");
                JsonNode e = json.readTree(event);
                BigDecimal amount = new BigDecimal(e.get("amount").asText());
                BigDecimal debit = new BigDecimal(values[1]);
                BigDecimal credit = new BigDecimal(values[2]);
                if ("DEBIT".equals(e.get("type").asText())) debit = debit.add(amount);
                else credit = credit.add(amount);
                return (Long.parseLong(values[0]) + 1) + "|" + debit + "|" + credit;
            } catch (Exception ex) { throw new IllegalArgumentException("Invalid operation event", ex); }
        }, Materialized.with(Serdes.String(), Serdes.String()))
        .toStream().foreach((key, value) -> {
            String[] parts = value.split("\\|");
            current.put(key, new Totals(Long.parseLong(parts[0]), new BigDecimal(parts[1]), new BigDecimal(parts[2])));
        });
        return stream;
    }

    public Map<String, Totals> snapshot() { return Map.copyOf(current); }
}
