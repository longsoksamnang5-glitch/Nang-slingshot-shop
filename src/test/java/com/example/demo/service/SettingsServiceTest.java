package com.example.demo.service;

import com.example.demo.Repository.AppSettingRepository;
import com.example.demo.dto.SettingsForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SettingsServiceTest {

    @Mock
    private AppSettingRepository repository;

    @Mock
    private Environment environment;

    @Mock
    private AuditService auditService;

    private SettingsService settingsService;

    @BeforeEach
    void setUp() {
        settingsService = new SettingsService(repository, environment, auditService);
    }

    @Test
    void savesShopDetailsShippingFeeAndPaymentInstructionsAsDatabaseSettings() {
        SettingsForm form = new SettingsForm();
        form.setShopName("  NANG Shop  ");
        form.setFacebookUrl("https://facebook.com/nang");
        form.setTelegramUrl("https://t.me/nang");
        form.setPhone("012345678");
        form.setEmail("shop@example.com");
        form.setAddress("Phnom Penh");
        form.setPaymentInstructions("Transfer to the shop account.");
        form.setShippingFee(new BigDecimal("2.5"));
        form.setFreeShippingOver(new BigDecimal("50"));

        settingsService.save(form, "admin");

        verify(repository).saveAll(argThat(rows -> {
            Map<String, String> saved = new HashMap<>();
            rows.forEach(setting -> saved.put(setting.getKey(), setting.getValue()));
            return saved.size() == 9
                    && "NANG Shop".equals(saved.get(SettingsService.SHOP_NAME))
                    && "2.50".equals(saved.get(SettingsService.SHIPPING_FEE))
                    && "Transfer to the shop account.".equals(saved.get(SettingsService.PAYMENT_INSTRUCTIONS));
        }));
        verify(auditService).log("admin", "SETTINGS_UPDATED", "Settings", null,
                "Shop settings changed (shipping fee 2.50)");
    }
}
