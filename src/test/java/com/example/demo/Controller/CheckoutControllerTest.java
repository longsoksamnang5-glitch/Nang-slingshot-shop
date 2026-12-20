package com.example.demo.Controller;

import com.example.demo.Entity.Product;
import com.example.demo.dto.CheckoutForm;
import com.example.demo.dto.CustomerProfile;
import com.example.demo.dto.ShopSettings;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.enums.ProductStatus;
import com.example.demo.service.CartService;
import com.example.demo.service.CustomerOrderService;
import com.example.demo.service.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CheckoutControllerTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private SettingsService settingsService;

    @Mock
    private CustomerOrderService customerOrderService;

    private MockHttpSession session;
    private CheckoutController controller;

    @BeforeEach
    void setUp() {
        CartService cartService = new CartService(productRepository, settingsService);
        controller = new CheckoutController(cartService, customerOrderService);
        session = new MockHttpSession();

        Product product = new Product();
        product.setId(1L);
        product.setName("Practice Slingshot");
        product.setSku("PRACTICE-01");
        product.setSellingPrice(new BigDecimal("20.00"));
        product.setStockQuantity(5);
        product.setStatus(ProductStatus.ACTIVE);

        when(settingsService.get()).thenReturn(new ShopSettings(
                "Shop", "https://facebook.com/shop", "https://t.me/shop",
                "", "", "", "", new BigDecimal("2.00"), BigDecimal.ZERO));
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(productRepository.findAllById(any())).thenReturn(List.of(product));
        when(customerOrderService.profile("buyer"))
                .thenReturn(new CustomerProfile("Buyer", "123456789", null, "1 Main Street"));

        cartService.add(session, 1L, 1);
    }

    @Test
    void concurrentCheckoutPostsFromOneSessionCreateOnlyOneOrder() throws Exception {
        when(customerOrderService.placeOrder(anyString(), any(CheckoutForm.class), anyList(), any(BigDecimal.class)))
                .thenAnswer(invocation -> {
                    Thread.sleep(100);
                    return "ORD-TEST";
                });

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(() -> submitWhenReleased(ready, start));
            Future<String> second = executor.submit(() -> submitWhenReleased(ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            String firstResult = first.get(5, TimeUnit.SECONDS);
            String secondResult = second.get(5, TimeUnit.SECONDS);
            assertTrue(firstResult.equals("redirect:/my-orders/ORD-TEST")
                    || secondResult.equals("redirect:/my-orders/ORD-TEST"));
            assertTrue(firstResult.equals("redirect:/cart") || secondResult.equals("redirect:/cart"));
            verify(customerOrderService, times(1))
                    .placeOrder(anyString(), any(CheckoutForm.class), anyList(), any(BigDecimal.class));
        } finally {
            executor.shutdownNow();
        }
    }

    private String submitWhenReleased(CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start checkout test");
        }
        CheckoutForm form = new CheckoutForm();
        form.setContactPhone("123456789");
        form.setShippingAddress("1 Main Street");
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(form, "form");
        Principal principal = () -> "buyer";

        return controller.placeOrder(form, result, session, principal,
                new ExtendedModelMap(), new RedirectAttributesModelMap());
    }
}
