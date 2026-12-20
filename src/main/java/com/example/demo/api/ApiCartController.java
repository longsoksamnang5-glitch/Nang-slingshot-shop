package com.example.demo.api;

import com.example.demo.dto.ApiCartLine;
import com.example.demo.dto.ApiCartRequest;
import com.example.demo.dto.ApiCartResponse;
import com.example.demo.dto.CartView;
import com.example.demo.service.CartService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/cart")
public class ApiCartController {

    private final CartService cartService;

    public ApiCartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public ApiCartResponse get(HttpSession session, Principal principal) {
        return toResponse(cartService.view(session, principal));
    }

    @PostMapping("/items")
    public ApiCartResponse add(@Valid @RequestBody ApiCartRequest request,
                               HttpSession session, Principal principal) {
        cartService.add(session, principal, request.getProductId(), request.getQuantity());
        return toResponse(cartService.view(session, principal));
    }

    @PutMapping("/items/{productId}")
    public ApiCartResponse update(@PathVariable Long productId,
                                  @Valid @RequestBody ApiCartRequest request,
                                  HttpSession session, Principal principal) {
        cartService.setQuantity(session, principal, productId, request.getQuantity());
        return toResponse(cartService.view(session, principal));
    }

    @DeleteMapping("/items/{productId}")
    public ResponseEntity<Void> remove(@PathVariable Long productId,
                                       HttpSession session, Principal principal) {
        cartService.remove(session, principal, productId);
        return ResponseEntity.noContent().build();
    }

    private static ApiCartResponse toResponse(CartView view) {
        List<ApiCartLine> lines = view.lines().stream()
                .map(line -> new ApiCartLine(line.productId(), line.name(), line.sku(),
                        line.imageUrl(), line.unitPrice(), line.quantity(), line.lineTotal()))
                .toList();
        return new ApiCartResponse(lines, view.itemCount(), view.subtotal(),
                view.shippingFee(), view.total(), view.freeShippingRemaining(), view.notices());
    }
}
