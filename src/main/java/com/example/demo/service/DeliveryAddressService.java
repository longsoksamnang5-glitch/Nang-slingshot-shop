package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.DeliveryAddress;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.DeliveryAddressRepository;
import com.example.demo.dto.DeliveryAddressForm;
import com.example.demo.dto.DeliveryAddressView;
import com.example.demo.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class DeliveryAddressService {

    private final ApplicationUserRepository userRepository;
    private final DeliveryAddressRepository addressRepository;

    public DeliveryAddressService(ApplicationUserRepository userRepository,
                                  DeliveryAddressRepository addressRepository) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
    }

    @Transactional(readOnly = true)
    public List<DeliveryAddressView> list(String username) {
        Customer customer = currentCustomer(username);
        return addressRepository.findByCustomerIdOrderByUpdatedAtDescIdDesc(customer.getId()).stream()
                .map(a -> new DeliveryAddressView(a.getId(), a.getAddress(), a.getNote(),
                        a.getLatitude(), a.getLongitude()))
                .toList();
    }

    @Transactional
    public DeliveryAddressView save(String username, DeliveryAddressForm form) {
        Customer customer = currentCustomer(username);
        validateCoordinatePair(form.getLatitude(), form.getLongitude());

        DeliveryAddress address = new DeliveryAddress();
        address.setCustomer(customer);
        address.setAddress(form.getAddress().trim());
        address.setNote(blankToNull(form.getNote()));
        address.setLatitude(form.getLatitude());
        address.setLongitude(form.getLongitude());
        address = addressRepository.save(address);
        return new DeliveryAddressView(address.getId(), address.getAddress(), address.getNote(),
                address.getLatitude(), address.getLongitude());
    }

    @Transactional
    public void delete(String username, Long id) {
        Customer customer = currentCustomer(username);
        addressRepository.findByIdAndCustomerId(id, customer.getId())
                .orElseThrow(() -> new BusinessException("Address not found"));
        addressRepository.deleteByIdAndCustomerId(id, customer.getId());
    }

    private Customer currentCustomer(String username) {
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        return user.getCustomer();
    }

    private static void validateCoordinatePair(BigDecimal latitude, BigDecimal longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new BusinessException("Latitude and longitude must be provided together");
        }
        if (latitude != null
                && (latitude.compareTo(new BigDecimal("-90")) < 0
                || latitude.compareTo(new BigDecimal("90")) > 0
                || longitude.compareTo(new BigDecimal("-180")) < 0
                || longitude.compareTo(new BigDecimal("180")) > 0)) {
            throw new BusinessException("Coordinates are outside the valid range");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
