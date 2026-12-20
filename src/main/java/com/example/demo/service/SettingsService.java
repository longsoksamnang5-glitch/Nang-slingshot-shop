package com.example.demo.service;

import com.example.demo.dto.SettingsForm;
import com.example.demo.dto.ShopSettings;
import com.example.demo.Entity.AppSetting;
import com.example.demo.Repository.AppSettingRepository;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class SettingsService {

    public static final String SHOP_NAME = "shop.name";
    public static final String FACEBOOK_URL = "shop.facebook-url";
    public static final String TELEGRAM_URL = "shop.telegram-url";
    public static final String PHONE = "shop.phone";
    public static final String EMAIL = "shop.email";
    public static final String ADDRESS = "shop.address";
    public static final String PAYMENT_INSTRUCTIONS = "shop.payment-instructions";
    public static final String SHIPPING_FEE = "shop.shipping-fee";
    public static final String FREE_SHIPPING_OVER = "shop.free-shipping-over";

    private final AppSettingRepository repository;
    private final Environment env;
    private final AuditService auditService;

    private volatile ShopSettings cached;

    public SettingsService(AppSettingRepository repository, Environment env, AuditService auditService) {
        this.repository = repository;
        this.env = env;
        this.auditService = auditService;
    }

    /** The current settings. Cheap to call: the result is cached until the next save. */
    public ShopSettings get() {
        ShopSettings current = cached;
        if (current == null) {
            current = load();
            cached = current;
        }
        return current;
    }

    public SettingsForm getForm() {
        ShopSettings s = get();
        SettingsForm form = new SettingsForm();
        form.setShopName(s.name());
        form.setFacebookUrl(s.facebookUrl());
        form.setTelegramUrl(s.telegramUrl());
        form.setPhone(s.phone());
        form.setEmail(s.email());
        form.setAddress(s.address());
        form.setPaymentInstructions(s.paymentInstructions());
        form.setShippingFee(s.shippingFee());
        form.setFreeShippingOver(s.freeShippingOver());
        return form;
    }

    /** All rows are saved together (one transaction) or none of them. */
    public void save(SettingsForm form, String username) {
        List<AppSetting> rows = List.of(
                new AppSetting(SHOP_NAME, clean(form.getShopName())),
                new AppSetting(FACEBOOK_URL, clean(form.getFacebookUrl())),
                new AppSetting(TELEGRAM_URL, clean(form.getTelegramUrl())),
                new AppSetting(PHONE, clean(form.getPhone())),
                new AppSetting(EMAIL, clean(form.getEmail())),
                new AppSetting(ADDRESS, clean(form.getAddress())),
                new AppSetting(PAYMENT_INSTRUCTIONS, clean(form.getPaymentInstructions())),
                new AppSetting(SHIPPING_FEE, money(form.getShippingFee())),
                new AppSetting(FREE_SHIPPING_OVER, money(form.getFreeShippingOver())));
        repository.saveAll(rows);
        cached = null;   // the next call to get() reads the saved values
        auditService.log(username, "SETTINGS_UPDATED", "Settings", null,
                "Shop settings changed (shipping fee " + money(form.getShippingFee()) + ")");
    }

    // ---------------------------------------------------------------- helpers

    private ShopSettings load() {
        Map<String, String> values = new HashMap<>();
        for (AppSetting row : repository.findAll()) {
            values.put(row.getKey(), row.getValue());
        }
        return new ShopSettings(
                text(values, SHOP_NAME, env.getProperty("app.shop.name", "NANG Slingshot Shop")),
                text(values, FACEBOOK_URL, env.getProperty("app.shop.facebook-url", "https://www.facebook.com/")),
                text(values, TELEGRAM_URL, env.getProperty("app.shop.telegram-url", "https://t.me/")),
                text(values, PHONE, env.getProperty("app.shop.phone", "")),
                text(values, EMAIL, env.getProperty("app.shop.email", "")),
                text(values, ADDRESS, env.getProperty("app.shop.address", "")),
                text(values, PAYMENT_INSTRUCTIONS, env.getProperty("app.shop.payment-instructions", "")),
                amount(values, SHIPPING_FEE, env.getProperty("app.shop.shipping-fee", "0")),
                amount(values, FREE_SHIPPING_OVER, env.getProperty("app.shop.free-shipping-over", "0")));
    }

    /** A saved value wins, even when it is empty (the owner cleared it on purpose). */
    private static String text(Map<String, String> values, String key, String fallback) {
        String saved = values.get(key);
        return saved != null ? saved : fallback;
    }

    private static BigDecimal amount(Map<String, String> values, String key, String fallback) {
        BigDecimal parsed = parse(values.get(key));
        if (parsed == null) {
            parsed = parse(fallback);
        }
        return parsed == null ? BigDecimal.ZERO.setScale(2) : parsed.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            BigDecimal number = new BigDecimal(value.trim());
            return number.signum() < 0 ? null : number;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}