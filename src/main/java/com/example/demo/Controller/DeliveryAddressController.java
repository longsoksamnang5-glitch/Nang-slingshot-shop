package com.example.demo.Controller;

import com.example.demo.dto.DeliveryAddressForm;
import com.example.demo.dto.DeliveryAddressView;
import com.example.demo.dto.ReverseGeocodeResponse;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.DeliveryAddressService;
import com.example.demo.service.ReverseGeocodingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/checkout")
public class DeliveryAddressController {

    private final DeliveryAddressService addressService;
    private final ReverseGeocodingService reverseGeocodingService;

    public DeliveryAddressController(DeliveryAddressService addressService,
                                     ReverseGeocodingService reverseGeocodingService) {
        this.addressService = addressService;
        this.reverseGeocodingService = reverseGeocodingService;
    }

    @GetMapping("/addresses")
    public List<DeliveryAddressView> addresses(Principal principal) {
        return addressService.list(principal.getName());
    }

    @PostMapping("/addresses")
    public ResponseEntity<?> saveAddress(@Valid @RequestBody DeliveryAddressForm form,
                                         BindingResult result,
                                         Principal principal) {
        if (result.hasErrors()) {
            String message = result.getFieldErrors().stream()
                    .findFirst()
                    .map(error -> error.getDefaultMessage())
                    .orElse("Invalid address");
            return ResponseEntity.badRequest().body(Map.of("message", message));
        }
        try {
            return ResponseEntity.ok(addressService.save(principal.getName(), form));
        } catch (BusinessException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/addresses/{id}")
    public ResponseEntity<?> deleteAddress(@PathVariable Long id, Principal principal) {
        try {
            addressService.delete(principal.getName(), id);
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (BusinessException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/reverse-geocode")
    public ResponseEntity<?> reverseGeocode(@RequestParam BigDecimal lat,
                                            @RequestParam BigDecimal lon) {
        try {
            ReverseGeocodeResponse response =
                    reverseGeocodingService.reverse(lat, lon);
            return ResponseEntity.ok(response);
        } catch (BusinessException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
