package dev.luigrocha.finance.dashboard;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    /** @param month {@code yyyy-MM}; defaults to the current month */
    @GetMapping("/month")
    public MonthSummary month(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                              @RequestParam(defaultValue = "BILLING") Basis basis) {
        return service.monthSummary(month, basis);
    }

    @GetMapping("/trend")
    public List<TrendPoint> trend(@RequestParam(defaultValue = "12") int months,
                                  @RequestParam(defaultValue = "BILLING") Basis basis) {
        return service.trend(months, basis);
    }
}
