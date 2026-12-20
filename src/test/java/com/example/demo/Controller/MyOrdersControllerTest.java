package com.example.demo.Controller;

import com.example.demo.dto.InvoiceView;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.CustomerOrderService;
import com.example.demo.service.InvoiceService;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MyOrdersControllerTest {

    private final CustomerOrderService customerOrderService = mock(CustomerOrderService.class);
    private final InvoiceService invoiceService = mock(InvoiceService.class);
    private final MyOrdersController controller = new MyOrdersController(customerOrderService, invoiceService);

    @Test
    void customerInvoicePageUsesTheAuthenticatedUsernameAndOrderNumber() {
        Principal principal = () -> "buyer";
        InvoiceView invoice = new InvoiceView(
                "ORD-17", null, "Confirmed", false,
                "Customer", "012345678", null, "Address", null, null,
                "Cash on delivery", "Unpaid", null,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, List.of());
        when(invoiceService.forCustomer("buyer", "ORD-17")).thenReturn(invoice);
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.invoice("ORD-17", principal, model, new RedirectAttributesModelMap());

        assertEquals("print/invoice", view);
        assertSame(invoice, model.getAttribute("invoice"));
        assertEquals("/my-orders/ORD-17", model.getAttribute("backUrl"));
        verify(invoiceService).forCustomer("buyer", "ORD-17");
    }

    @Test
    void inaccessibleInvoiceRedirectsWithoutRenderingInvoiceData() {
        Principal principal = () -> "buyer";
        when(invoiceService.forCustomer("buyer", "ORD-99"))
                .thenThrow(new BusinessException("Order not found"));
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = controller.invoice("ORD-99", principal, model, redirectAttributes);

        assertEquals("redirect:/my-orders", view);
        assertEquals("Order not found", redirectAttributes.getFlashAttributes().get("errorMessage"));
        org.junit.jupiter.api.Assertions.assertNull(model.getAttribute("invoice"));
    }
}
