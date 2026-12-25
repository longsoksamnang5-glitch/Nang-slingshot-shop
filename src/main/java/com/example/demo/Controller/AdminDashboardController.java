package com.example.demo.Controller;

import com.example.demo.service.DashboardService;
import com.example.demo.service.ReportService;
import com.example.demo.service.OrderFeedbackService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.time.YearMonth;

@Controller
public class AdminDashboardController {

    private final DashboardService dashboardService;
    private final ReportService reportService;
    private final OrderFeedbackService feedbackService;

    public AdminDashboardController(DashboardService dashboardService, ReportService reportService,
                                    OrderFeedbackService feedbackService) {
        this.dashboardService = dashboardService;
        this.reportService = reportService;
        this.feedbackService = feedbackService;
    }

    @GetMapping({"/admin", "/admin/dashboard"})
    public String dashboard(Model model) {
        LocalDate today = LocalDate.now();

        model.addAttribute("stats", dashboardService.getStats());
        model.addAttribute("recentOrders", dashboardService.getRecentOrders());
        model.addAttribute("recentActivities", dashboardService.getRecentActivities());
        model.addAttribute("latestFeedback", feedbackService.latest(5));
        model.addAttribute("today", today);
        model.addAttribute("todayReport", reportService.build(today, today, 0));

        // Daily sales and best sellers: the last 30 days
        model.addAttribute("recentReport", reportService.build(today.minusDays(29), today, 5));
        // Monthly revenue: the last 12 months, including this one
        model.addAttribute("yearReport",
                reportService.build(YearMonth.from(today).minusMonths(11).atDay(1), today, 0));
        return "admin/dashboard";
    }
}