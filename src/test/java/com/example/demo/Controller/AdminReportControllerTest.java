package com.example.demo.Controller;

import com.example.demo.service.DailyReportService;
import com.example.demo.service.ReportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ui.ExtendedModelMap;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminReportControllerTest {

    @Mock
    private ReportService reportService;
    @Mock
    private DailyReportService dailyReportService;

    @Test
    void futureDateIsClampedToToday() {
        AdminReportController controller = new AdminReportController(reportService, dailyReportService);
        ExtendedModelMap model = new ExtendedModelMap();
        LocalDate today = LocalDate.now();

        String view = controller.daily(today.plusDays(1).toString(), model);

        assertEquals("admin/reports/daily", view);
        assertEquals(today, model.get("date"));
        assertNotNull(model.get("warningMessage"));
        verify(dailyReportService).build(today);
    }
}
