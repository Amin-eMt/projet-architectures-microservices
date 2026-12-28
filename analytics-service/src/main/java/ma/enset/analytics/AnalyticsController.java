package ma.enset.analytics;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class AnalyticsController {
    private final OperationStreams streams;
    public AnalyticsController(OperationStreams streams) { this.streams = streams; }
    @GetMapping("/analytics/accounts")
    @PreAuthorize("hasRole('CONSEILLER')")
    public Map<String, OperationStreams.Totals> all() { return streams.snapshot(); }
}
