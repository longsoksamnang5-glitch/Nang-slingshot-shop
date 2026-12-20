package com.example.demo.service;

import com.example.demo.dto.CartChange;
import com.example.demo.dto.CartLine;
import com.example.demo.dto.CartView;
import com.example.demo.dto.OrderLine;
import com.example.demo.dto.ShopSettings;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Cart;
import com.example.demo.Entity.CartItem;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.enums.ProductStatus;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CartRepository;
import com.example.demo.Repository.ProductRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.WebUtils;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CartService {

    public static final String SESSION_KEY = "shop.cart";
    public static final String MERGE_NOTICES_KEY = "shop.cart.mergeNotices";
    private static final int MAX_QUANTITY_PER_PRODUCT = 100;

    private final ProductRepository productRepository;
    private final SettingsService settingsService;
    private final CartRepository cartRepository;
    private final ApplicationUserRepository userRepository;

    @Autowired
    public CartService(ProductRepository productRepository, SettingsService settingsService,
                       CartRepository cartRepository, ApplicationUserRepository userRepository) {
        this.productRepository = productRepository;
        this.settingsService = settingsService;
        this.cartRepository = cartRepository;
        this.userRepository = userRepository;
    }

    /** Compatibility constructor for existing session-cart unit tests. */
    public CartService(ProductRepository productRepository, SettingsService settingsService) {
        this.productRepository = productRepository;
        this.settingsService = settingsService;
        this.cartRepository = null;
        this.userRepository = null;
    }

    // ---------------------------------------------------------------- count

    public int count(HttpSession session) {
        if (session == null) {
            return 0;
        }
        synchronized (WebUtils.getSessionMutex(session)) {
            if (!(session.getAttribute(SESSION_KEY) instanceof Map<?, ?> map)) {
                return 0;
            }
            int total = 0;
            for (Object quantity : map.values()) {
                if (quantity instanceof Integer i) {
                    total += i;
                }
            }
            return total;
        }
    }

    @Transactional(readOnly = true)
    public int count(HttpSession session, Principal principal) {
        if (principal != null) {
            Customer customer = customerForShopUser(principal.getName());
            if (customer != null) {
                return cartRepository.findByCustomerId(customer.getId())
                        .map(cart -> cart.getItems().stream().mapToInt(CartItem::getQuantity).sum())
                        .orElse(0);
            }
        }
        return count(session);
    }

    // ---------------------------------------------------------------- change

    @Transactional
    public CartChange add(HttpSession session, Long productId, int quantity) {
        Product product = availableProduct(productId, quantity);
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Long, Integer> cart = cart(session);
            int wanted = cart.getOrDefault(productId, 0) + Math.min(quantity, MAX_QUANTITY_PER_PRODUCT);
            int allowed = Math.min(Math.min(wanted, MAX_QUANTITY_PER_PRODUCT), product.getStockQuantity());
            cart.put(productId, allowed);
            return new CartChange(product.getName(), allowed, allowed < wanted);
        }
    }

    @Transactional
    public CartChange add(HttpSession session, Principal principal, Long productId, int quantity) {
        if (principal == null) {
            return add(session, productId, quantity);
        }
        Product product = availableProduct(productId, quantity);
        Customer customer = customerForShopUser(principal.getName());
        if (customer == null) {
            return add(session, productId, quantity);
        }
        Cart cart = getOrCreateCart(customer);
        CartItem item = cart.findItem(productId);
        int existing = item == null ? 0 : item.getQuantity();
        int wanted = existing + Math.min(quantity, MAX_QUANTITY_PER_PRODUCT);
        int allowed = Math.min(Math.min(wanted, MAX_QUANTITY_PER_PRODUCT), product.getStockQuantity());

        if (item == null) {
            item = new CartItem();
            item.setCart(cart);
            item.setProduct(product);
            cart.getItems().add(item);
        }
        item.setQuantity(allowed);
        cart.touch();
        cartRepository.save(cart);
        return new CartChange(product.getName(), allowed, allowed < wanted);
    }

    @Transactional
    public CartChange setQuantity(HttpSession session, Long productId, int quantity) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Long, Integer> cart = cart(session);
            if (!cart.containsKey(productId)) {
                throw new BusinessException("That item is not in your cart");
            }
            Product product;
            try {
                product = availableProduct(productId, 1);
            } catch (BusinessException e) {
                cart.remove(productId);
                throw e;
            }
            if (product.getStockQuantity() <= 0) {
                cart.remove(productId);
                throw new BusinessException("\"" + product.getName() + "\" is out of stock and was removed");
            }
            int wanted = Math.max(quantity, 1);
            int allowed = Math.min(Math.min(wanted, MAX_QUANTITY_PER_PRODUCT), product.getStockQuantity());
            cart.put(productId, allowed);
            return new CartChange(product.getName(), allowed, allowed < wanted);
        }
    }

    @Transactional
    public CartChange setQuantity(HttpSession session, Principal principal, Long productId, int quantity) {
        if (principal == null) {
            return setQuantity(session, productId, quantity);
        }
        Customer customer = customerForShopUser(principal.getName());
        if (customer == null) {
            return setQuantity(session, productId, quantity);
        }
        Cart cart = cartRepository.findByCustomerId(customer.getId())
                .orElseThrow(() -> new BusinessException("That item is not in your cart"));
        CartItem item = cart.findItem(productId);
        if (item == null) {
            throw new BusinessException("That item is not in your cart");
        }
        Product product;
        try {
            product = availableProduct(productId, 1);
        } catch (BusinessException e) {
            cart.getItems().remove(item);
            cartRepository.save(cart);
            throw e;
        }
        if (product.getStockQuantity() <= 0) {
            cart.getItems().remove(item);
            cartRepository.save(cart);
            throw new BusinessException("\"" + product.getName() + "\" is out of stock and was removed");
        }
        int wanted = Math.max(quantity, 1);
        int allowed = Math.min(Math.min(wanted, MAX_QUANTITY_PER_PRODUCT), product.getStockQuantity());
        item.setQuantity(allowed);
        cart.touch();
        cartRepository.save(cart);
        return new CartChange(product.getName(), allowed, allowed < wanted);
    }

    @Transactional
    public void remove(HttpSession session, Long productId) {
        synchronized (WebUtils.getSessionMutex(session)) {
            cart(session).remove(productId);
        }
    }

    @Transactional
    public void remove(HttpSession session, Principal principal, Long productId) {
        if (principal == null) {
            remove(session, productId);
            return;
        }
        Customer customer = customerForShopUser(principal.getName());
        if (customer == null) {
            remove(session, productId);
            return;
        }
        cartRepository.findByCustomerId(customer.getId()).ifPresent(cart -> {
            CartItem item = cart.findItem(productId);
            if (item != null) {
                cart.getItems().remove(item);
                cart.touch();
                cartRepository.save(cart);
            }
        });
    }

    @Transactional
    public void clear(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            cart(session).clear();
        }
    }

    @Transactional
    public void clear(HttpSession session, Principal principal) {
        if (principal == null) {
            clear(session);
            return;
        }
        Customer customer = customerForShopUser(principal.getName());
        if (customer == null) {
            clear(session);
            return;
        }
        cartRepository.findByCustomerId(customer.getId()).ifPresent(cart -> {
            cart.getItems().clear();
            cart.touch();
            cartRepository.save(cart);
        });
    }

    // ---------------------------------------------------------------- merge

    @Transactional
    public List<String> mergeSessionCart(String username, HttpSession session) {
        if (session == null) {
            return List.of();
        }
        Map<Long, Integer> sessionCart;
        synchronized (WebUtils.getSessionMutex(session)) {
            if (!(session.getAttribute(SESSION_KEY) instanceof Map<?, ?> raw)) {
                return List.of();
            }
            sessionCart = new LinkedHashMap<>();
            raw.forEach((key, value) -> {
                if (key instanceof Long id && value instanceof Integer quantity) {
                    sessionCart.put(id, quantity);
                }
            });
        }
        if (sessionCart.isEmpty()) {
            return List.of();
        }

        Customer customer = customerOf(username);
        Cart cart = getOrCreateCart(customer);
        List<String> notices = new ArrayList<>();

        for (Map.Entry<Long, Integer> entry : sessionCart.entrySet()) {
            Product product = productRepository.findById(entry.getKey()).orElse(null);
            if (product == null || product.getStatus() != ProductStatus.ACTIVE) {
                notices.add("An item in your cart is no longer available and was removed.");
                continue;
            }
            if (product.getStockQuantity() <= 0) {
                notices.add("\"" + product.getName() + "\" is out of stock and was removed from your cart.");
                continue;
            }
            CartItem item = cart.findItem(product.getId());
            int existing = item == null ? 0 : item.getQuantity();
            int wanted = existing + Math.max(entry.getValue(), 0);
            int allowed = Math.min(Math.min(wanted, MAX_QUANTITY_PER_PRODUCT), product.getStockQuantity());
            if (allowed < wanted) {
                notices.add("Only " + allowed + " of \"" + product.getName()
                        + "\" in stock. The quantity was reduced.");
            }
            if (item == null) {
                item = new CartItem();
                item.setCart(cart);
                item.setProduct(product);
                cart.getItems().add(item);
            }
            item.setQuantity(allowed);
        }
        cart.touch();
        cartRepository.save(cart);
        synchronized (WebUtils.getSessionMutex(session)) {
            session.removeAttribute(SESSION_KEY);
            if (!notices.isEmpty()) {
                session.setAttribute(MERGE_NOTICES_KEY, notices);
            }
        }
        return notices;
    }

    // ---------------------------------------------------------------- view

    @Transactional(readOnly = true)
    public CartView view(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<Long, Integer> cart = cart(session);
            return buildView(cart, null);
        }
    }

    @Transactional
    public CartView view(HttpSession session, Principal principal) {
        if (principal == null) {
            return view(session);
        }
        Customer customer = customerForShopUser(principal.getName());
        if (customer == null) {
            return view(session);
        }
        Cart cart = cartRepository.findByCustomerId(customer.getId()).orElse(null);
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        if (cart != null) {
            for (CartItem item : cart.getItems()) {
                quantities.put(item.getProduct().getId(), item.getQuantity());
            }
        }

        CartView view = buildView(quantities, cart);
        if (session != null) {
            synchronized (WebUtils.getSessionMutex(session)) {
                Object value = session.getAttribute(MERGE_NOTICES_KEY);
                if (value instanceof List<?> list && !list.isEmpty()) {
                    List<String> mergeNotices = list.stream()
                            .filter(String.class::isInstance)
                            .map(String.class::cast)
                            .toList();
                    if (!mergeNotices.isEmpty()) {
                        view = new CartView(view.lines(), view.itemCount(), view.subtotal(),
                                view.shippingFee(), view.total(), view.freeShippingRemaining(),
                                mergeNotices);
                    }
                    session.removeAttribute(MERGE_NOTICES_KEY);
                }
            }
        }
        return view;
    }

    public List<OrderLine> toOrderLines(CartView view) {
        return view.lines().stream()
                .map(line -> new OrderLine(line.productId(), line.quantity()))
                .toList();
    }

    // ---------------------------------------------------------------- helpers

    private CartView buildView(Map<Long, Integer> quantities, Cart databaseCart) {
        ShopSettings settings = settingsService.get();
        BigDecimal shippingFee = settings.shippingFee();
        BigDecimal freeShippingOver = settings.freeShippingOver();

        Map<Long, Product> products = productRepository.findAllById(quantities.keySet()).stream()
                .collect(Collectors.toMap(Product::getId, product -> product));
        List<String> notices = new ArrayList<>();
        List<CartLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int itemCount = 0;

        Iterator<Map.Entry<Long, Integer>> iterator = quantities.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Integer> entry = iterator.next();
            Product product = products.get(entry.getKey());
            if (product == null || product.getStatus() != ProductStatus.ACTIVE) {
                notices.add("An item in your cart is no longer available and was removed.");
                removeDatabaseItem(databaseCart, entry.getKey());
                iterator.remove();
                continue;
            }
            if (product.getStockQuantity() <= 0) {
                notices.add("\"" + product.getName() + "\" is out of stock and was removed from your cart.");
                removeDatabaseItem(databaseCart, entry.getKey());
                iterator.remove();
                continue;
            }

            int quantity = entry.getValue();
            if (quantity > product.getStockQuantity()) {
                quantity = product.getStockQuantity();
                entry.setValue(quantity);
                CartItem item = databaseCart == null ? null : databaseCart.findItem(entry.getKey());
                if (item != null) {
                    item.setQuantity(quantity);
                }
                notices.add("Only " + quantity + " of \"" + product.getName()
                        + "\" in stock. The quantity was reduced.");
            }

            BigDecimal lineTotal = product.getSellingPrice().multiply(BigDecimal.valueOf(quantity));
            lines.add(new CartLine(product.getId(), product.getName(), product.getSku(),
                    mainImageUrl(product), product.getSellingPrice(), quantity, lineTotal));
            subtotal = subtotal.add(lineTotal);
            itemCount += quantity;
        }

        if (databaseCart != null && !notices.isEmpty()) {
            databaseCart.touch();
            cartRepository.save(databaseCart);
        }

        boolean hasFreeShipping = freeShippingOver.signum() > 0
                && subtotal.compareTo(freeShippingOver) >= 0;
        BigDecimal fee = lines.isEmpty() || hasFreeShipping ? BigDecimal.ZERO : shippingFee;
        BigDecimal remaining = !lines.isEmpty() && freeShippingOver.signum() > 0 && !hasFreeShipping
                ? freeShippingOver.subtract(subtotal) : null;

        return new CartView(List.copyOf(lines), itemCount, subtotal, fee,
                subtotal.add(fee), remaining, List.copyOf(notices));
    }

    private void removeDatabaseItem(Cart cart, Long productId) {
        if (cart == null) {
            return;
        }
        CartItem item = cart.findItem(productId);
        if (item != null) {
            cart.getItems().remove(item);
        }
    }

    private Customer customerOf(String username) {
        if (cartRepository == null || userRepository == null) {
            throw new BusinessException("Database cart is not configured");
        }
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        return user.getCustomer();
    }

    private Customer customerForShopUser(String username) {
        if (cartRepository == null || userRepository == null) {
            return null;
        }
        ApplicationUser user = userRepository.findWithCustomerByUsername(username).orElse(null);
        if (user == null || user.getCustomer() == null) {
            return null;
        }
        if (user.getRole() != null && user.getRole() != Role.CUSTOMER) {
            return null;
        }
        return user.getCustomer();
    }

    private Cart getOrCreateCart(Customer customer) {
        return cartRepository.findByCustomerId(customer.getId()).orElseGet(() -> {
            Cart cart = new Cart();
            cart.setCustomer(customer);
            return cart;
        });
    }

    private Product availableProduct(Long productId, int quantity) {
        if (productId == null) {
            throw new BusinessException("Product not found");
        }
        if (quantity < 1) {
            throw new BusinessException("Quantity must be at least 1");
        }
        Product product = productRepository.findById(productId)
                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException("This product is not available"));
        if (product.getStockQuantity() <= 0) {
            throw new BusinessException("\"" + product.getName() + "\" is out of stock");
        }
        return product;
    }

    @SuppressWarnings("unchecked")
    private static LinkedHashMap<Long, Integer> cart(HttpSession session) {
        if (session.getAttribute(SESSION_KEY) instanceof LinkedHashMap<?, ?> map) {
            return (LinkedHashMap<Long, Integer>) map;
        }
        LinkedHashMap<Long, Integer> fresh = new LinkedHashMap<>();
        session.setAttribute(SESSION_KEY, fresh);
        return fresh;
    }

    private static String mainImageUrl(Product product) {
        return product.getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed())
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);
    }
}
