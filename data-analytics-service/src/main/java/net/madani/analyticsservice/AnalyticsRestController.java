package net.madani.analyticsservice;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AnalyticsRestController {
    private final TotalsReader reader;

    public AnalyticsRestController(TotalsReader reader) {
        this.reader = reader;
    }

    // Chiffres de tous les comptes : reserves au conseiller
    @GetMapping("/analytics/operations")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<Totals> operations(@RequestParam(defaultValue = "DAY") Period period) {
        return reader.read(period);
    }
}
