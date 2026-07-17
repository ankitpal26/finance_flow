package com.financeflow.tracker.reporting.api;

import org.springframework.security.access.prepost.PreAuthorize;
import com.financeflow.tracker.reporting.api.ReportDtos.CategorySummaryResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.DashboardResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.MonthlyReportResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.WeeklyReportResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.YearlyCalendarResponse;
import com.financeflow.tracker.reporting.application.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final ReportService service;

    public ReportController(ReportService service) { this.service = service; }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        YearMonth current = YearMonth.now();
        return service.dashboard(year == null ? current.getYear() : year,
                month == null ? current.getMonthValue() : month);
    }

    @GetMapping("/weekly")
    public WeeklyReportResponse weekly(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID paymentMethodId) {
        return service.weekly(from, to, categoryId, paymentMethodId);
    }

    @GetMapping("/monthly")
    public MonthlyReportResponse monthly(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        YearMonth current = YearMonth.now();
        return service.monthly(year == null ? current.getYear() : year,
                month == null ? current.getMonthValue() : month);
    }

    @GetMapping("/yearly-calendar")
    public YearlyCalendarResponse calendar(@RequestParam(required = false) Integer year) {
        return service.yearlyCalendar(year == null ? LocalDate.now().getYear() : year);
    }

    @GetMapping("/budget-vs-actual")
    public MonthlyReportResponse budgetVsActual(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        YearMonth current = YearMonth.now();
        return service.monthly(year == null ? current.getYear() : year,
                month == null ? current.getMonthValue() : month);
    }

    @GetMapping("/category-summary")
    public CategorySummaryResponse categories(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.categorySummary(from, to);
    }
}
