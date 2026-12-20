package com.example.demo.service;

import com.example.demo.dto.CartChange;
import com.example.demo.dto.CartView;
import com.example.demo.dto.ShopSettings;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Cart;
import com.example.demo.Entity.CartItem;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Product;
import com.example.demo.enums.Role;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CartRepository;
import com.example.demo.Repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock ProductRepository productRepository;
    @Mock SettingsService settingsService;
    @Mock CartRepository cartRepository;
    @Mock ApplicationUserRepository userRepository;

    CartService cartService;
    MockHttpSession session;

    @BeforeEach
    void setUp() {
        cartService = new CartService(productRepository, settingsService, cartRepository, userRepository);
        session = new MockHttpSession();
    }

    /** Shipping 2.00, free from 50.00. */
    private static ShopSettings settings() {
        return new ShopSettings("Shop", "https://facebook.com/x", "https://t.me/x", "", "", "", "",
                new BigDecimal("2.00"), new BigDecimal("50.00"));
    }

    private Product product(long id, String price, int stock, ProductStatus status) {
        Product p = new Product();
        p.setId(id);
        p.setName("Product " + id);
        p.setSku("SKU-" + id);
        p.setSellingPrice(new BigDecimal(price));
        p.setStockQuantity(stock);
        p.setStatus(status);
        return p;
    }

    @Test
    void addingMoreThanTheStockIsLimitedToTheStock() {
        Product p = product(1L, "10.00", 3, ProductStatus.ACTIVE);
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        CartChange first = cartService.add(session, 1L, 2);
        CartChange second = cartService.add(session, 1L, 5);

        assertFalse(first.limited());
        assertEquals(2, first.quantity());
        assertTrue(second.limited());
        assertEquals(3, second.quantity());
        assertEquals(3, cartService.count(session));
    }

    @Test
    void inactiveProductsCannotBeAdded() {
        Product p = product(1L, "10.00", 5, ProductStatus.INACTIVE);
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));

        assertThrows(BusinessException.class, () -> cartService.add(session, 1L, 1));
        assertEquals(0, cartService.count(session));
    }

    @Test
    void viewRefreshesPricesAndStockAndRemovesUnavailableItems() {
        Product kept = product(1L, "10.00", 5, ProductStatus.ACTIVE);
        Product soldOut = product(2L, "4.00", 5, ProductStatus.ACTIVE);
        when(settingsService.get()).thenReturn(settings());
        when(productRepository.findById(1L)).thenReturn(Optional.of(kept));
        when(productRepository.findById(2L)).thenReturn(Optional.of(soldOut));
        when(productRepository.findAllById(any())).thenReturn(List.of(kept, soldOut));

        cartService.add(session, 1L, 2);
        cartService.add(session, 2L, 1);
        kept.setSellingPrice(new BigDecimal("12.00"));
        kept.setStockQuantity(1);
        soldOut.setStockQuantity(0);

        CartView view = cartService.view(session);

        assertEquals(1, view.lines().size());
        assertEquals(2, view.notices().size());
        assertEquals(1, view.lines().get(0).quantity());
        assertEquals(0, new BigDecimal("12.00").compareTo(view.lines().get(0).unitPrice()));
        assertEquals(0, new BigDecimal("12.00").compareTo(view.subtotal()));
        assertEquals(0, new BigDecimal("2.00").compareTo(view.shippingFee()));
        assertEquals(0, new BigDecimal("14.00").compareTo(view.total()));
        assertEquals(1, cartService.count(session));
    }

    @Test
    void shippingIsFreeAtTheThreshold() {
        Product p = product(1L, "30.00", 5, ProductStatus.ACTIVE);
        when(settingsService.get()).thenReturn(settings());
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));
        when(productRepository.findAllById(any())).thenReturn(List.of(p));

        cartService.add(session, 1L, 2);

        CartView view = cartService.view(session);

        assertEquals(0, view.shippingFee().signum());
        assertNull(view.freeShippingRemaining());
    }

    @Test
    void mergeAddsSessionQuantitiesToDatabaseCartAndLimitsToStock() {
        Customer customer = new Customer();
        customer.setId(10L);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("customer1");
        user.setRole(Role.CUSTOMER);
        user.setCustomer(customer);

        Cart cart = new Cart();
        cart.setCustomer(customer);
        CartItem existing = new CartItem();
        existing.setCart(cart);
        existing.setProduct(product(1L, "10.00", 5, ProductStatus.ACTIVE));
        existing.setQuantity(2);
        cart.getItems().add(existing);

        Product p = product(1L, "10.00", 3, ProductStatus.ACTIVE);
        when(userRepository.findWithCustomerByUsername("customer1")).thenReturn(Optional.of(user));
        when(cartRepository.findByCustomerId(10L)).thenReturn(Optional.of(cart));
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));

        session.setAttribute(CartService.SESSION_KEY,
                new java.util.LinkedHashMap<>(java.util.Map.of(1L, 3)));

        List<String> notices = cartService.mergeSessionCart("customer1", session);

        assertEquals(3, cart.getItems().get(0).getQuantity());
        assertEquals(1, notices.size());
        assertNull(session.getAttribute(CartService.SESSION_KEY));
    }

    @Test
    void mergeRemovesSoldOutItemsAndReturnsANotice() {
        Customer customer = new Customer();
        customer.setId(11L);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("customer1");
        user.setRole(Role.CUSTOMER);
        user.setCustomer(customer);

        Cart cart = new Cart();
        cart.setCustomer(customer);
        Product soldOut = product(2L, "4.00", 0, ProductStatus.ACTIVE);
        when(userRepository.findWithCustomerByUsername("customer1")).thenReturn(Optional.of(user));
        when(cartRepository.findByCustomerId(11L)).thenReturn(Optional.of(cart));
        when(productRepository.findById(2L)).thenReturn(Optional.of(soldOut));
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));
        session.setAttribute(CartService.SESSION_KEY,
                new java.util.LinkedHashMap<>(java.util.Map.of(2L, 1)));

        List<String> notices = cartService.mergeSessionCart("customer1", session);

        assertEquals(1, notices.size());
        assertTrue(notices.get(0).contains("out of stock"));
        assertTrue(cart.getItems().isEmpty());
        assertNull(session.getAttribute(CartService.SESSION_KEY));
    }
}