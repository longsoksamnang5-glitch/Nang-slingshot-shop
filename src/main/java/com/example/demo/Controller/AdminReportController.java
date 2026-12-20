package com.example.demo.Controller;

import com.example.demo.dto.QuickRange;
import com.example.demo.service.DailyReportService;
import com.example.demo.service.ReportService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Controller
@RequestMapping("/admin/reports")
public class AdminReportController {

    private static final int MAX_DAYS = 366;

    private final ReportService reportService;
    private final DailyReportService dailyReportService;

    public AdminReportController(ReportService reportService, DailyReportService dailyReportService) {
        this.reportService = reportService;
        this.dailyReportService = dailyReportService;
    }

    @GetMapping
    public String reports(@RequestParam(required = false) String from,
                          @RequestParam(required = false) String to,
                          Model model) {
        LocalDate today = LocalDate.now();

        LocalDate toDate = parseDate(to);
        LocalDate fromDate = parseDate(from);
        if (toDate == null) {
            toDate = today;
        }
        if (fromDate == null) {
            fromDate = toDate.minusDays(29);
        }
        if (fromDate.isAfter(toDate)) {
            LocalDate swap = fromDate;
            fromDate = toDate;
            toDate = swap;
        }
        if (toDate.isAfter(today)) {
            toDate = today;
        }
        if (fromDate.isAfter(toDate)) {
            fromDate = toDate;
        }
        if (ChronoUnit.DAYS.between(fromDate, toDate) > MAX_DAYS - 1) {
            fromDate = toDate.minusDays(MAX_DAYS - 1);
            model.addAttribute("warningMessage", "A report can cover at most " + MAX_DAYS
                    + " days. The start date was moved to " + fromDate + ".");
        }

        YearMonth lastMonth = YearMonth.from(today).minusMonths(1);
        List<QuickRange> ranges = List.of(
                new QuickRange("Today", today, today),
                new QuickRange("Last 7 days", today.minusDays(6), today),
                new QuickRange("Last 30 days", today.minusDays(29), today),
                new QuickRange("This month", today.withDayOfMonth(1), today),
                new QuickRange("Last month", lastMonth.atDay(1), lastMonth.atEndOfMonth()),
                new QuickRange("This year", today.withDayOfYear(1), today));

        model.addAttribute("report", reportService.build(fromDate, toDate, 10));
        model.addAttribute("ranges", ranges);
        return "admin/reports/index";
    }

    @GetMapping("/daily")
    public String daily(@RequestParam(required = false) String date, Model model) {
        LocalDate today = LocalDate.now();
        LocalDate selected = parseDate(date);
        if (selected == null) {
            selected = today;
            if (date != null && !date.isBlank()) {
                model.addAttribute("warningMessage", "Invalid date. Showing today's report.");
            }
        } else if (selected.isAfter(today)) {
            selected = today;
            model.addAttribute("warningMessage", "Future dates are not available. Showing today's report.");
        }

        model.addAttribute("report", dailyReportService.build(selected));
        model.addAttribute("date", selected);
        model.addAttribute("today", today);
        model.addAttribute("previousDate", selected.minusDays(1));
        if (selected.isBefore(today)) {
            model.addAttribute("nextDate", selected.plusDays(1));
        }
        return "admin/reports/daily";
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}