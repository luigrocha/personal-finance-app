package dev.luigrocha.finance.dashboard;

import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.ASSETS;
import static dev.luigrocha.finance.space.Section.BUDGETS;
import static dev.luigrocha.finance.space.Section.DASHBOARD;
import static dev.luigrocha.finance.space.Section.PAYMENTS;

import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {

    private final DashboardService service;
    private final OverviewService overviewService;
    private final ProjectionService projectionService;

    public DashboardController(DashboardService service, OverviewService overviewService,
                               ProjectionService projectionService) {
        this.service = service;
        this.overviewService = overviewService;
        this.projectionService = projectionService;
    }

    /** @param month {@code yyyy-MM}; defaults to the current month */
    @GetMapping("/month")
    @RequiresPermission(section = {DASHBOARD, BUDGETS, PAYMENTS, ASSETS}, level = VIEW)
    public MonthSummary month(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                              @RequestParam(defaultValue = "BILLING") Basis basis) {
        return service.monthSummary(month, basis);
    }

    @GetMapping("/trend")
    @RequiresPermission(section = DASHBOARD, level = VIEW)
    public List<TrendPoint> trend(@RequestParam(defaultValue = "12") int months,
                                  @RequestParam(defaultValue = "BILLING") Basis basis) {
        return service.trend(months, basis);
    }

    /** "A normal month" averaged over the last {@code months} due months (1..24). */
    @GetMapping("/overview")
    @RequiresPermission(section = {DASHBOARD, ASSETS}, level = VIEW)
    public Overview overview(@RequestParam(defaultValue = "4") int months) {
        return overviewService.overview(months);
    }

    /** Expected liquid balance day by day for the next {@code days} days (7..365). */
    @GetMapping("/projection")
    @RequiresPermission(section = {DASHBOARD, PAYMENTS}, level = VIEW)
    public Projection projection(@RequestParam(defaultValue = "90") int days) {
        return projectionService.project(days);
    }
}
