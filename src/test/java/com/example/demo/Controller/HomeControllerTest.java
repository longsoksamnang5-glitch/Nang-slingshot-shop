package com.example.demo.Controller;

import com.example.demo.dto.SecondHandProductDtos;
import com.example.demo.dto.ShopProductView;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;
import com.example.demo.service.SecondHandShopService;
import com.example.demo.service.ShopService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.ui.ExtendedModelMap;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HomeControllerTest {

    @Mock
    private ShopService shopService;

    @Mock
    private SecondHandShopService secondHandShopService;

    @InjectMocks
    private HomeController homeController;

    @Test
    void homeUsesTheFirstFeaturedProductWithAnImageAsTheHero() {
        ShopProductView noImage = product(1L, null);
        ShopProductView withImage = product(2L, "/uploads/products/slingshot.jpg");
        SecondHandProductDtos.SecondHandProduct secondHandProduct = secondHandProduct();
        when(shopService.categories()).thenReturn(List.of());
        when(shopService.featuredProducts()).thenReturn(List.of(noImage, withImage));
        when(shopService.popularProducts()).thenReturn(List.of(withImage));
        when(secondHandShopService.browse(isNull(), isNull(), isNull(), isNull(),
                eq("newest"), eq(0), eq(4))).thenReturn(new PageImpl<>(List.of(secondHandProduct)));
        ExtendedModelMap model = new ExtendedModelMap();

        String view = homeController.home(model);

        assertEquals("shop/home", view);
        assertEquals(List.of(noImage, withImage), model.get("featuredProducts"));
        assertEquals(List.of(withImage), model.get("popularProducts"));
        assertEquals(List.of(secondHandProduct), model.get("featuredSecondHandProducts"));
        assertEquals(withImage, model.get("heroProduct"));
    }

    @Test
    void homeHasNoHeroProductWhenThereAreNoFeaturedImages() {
        when(shopService.categories()).thenReturn(List.of());
        when(shopService.featuredProducts()).thenReturn(List.of(product(1L, null)));
        when(secondHandShopService.browse(isNull(), isNull(), isNull(), isNull(),
                eq("newest"), eq(0), eq(4))).thenReturn(Page.empty());
        ExtendedModelMap model = new ExtendedModelMap();

        homeController.home(model);

        assertNull(model.get("heroProduct"));
    }

    private static ShopProductView product(Long id, String imageUrl) {
        return new ShopProductView(
                id, "Slingshot", "SLING-" + id, 1L, "Slingshots",
                "Product description", BigDecimal.TEN, 5, imageUrl, false, true);
    }

    private static SecondHandProductDtos.SecondHandProduct secondHandProduct() {
        return new SecondHandProductDtos.SecondHandProduct(
                3L, "Used Slingshot", "USED-3", 1L, "Slingshots",
                "Product description", BigDecimal.TEN, 1, ProductStatus.ACTIVE, null, List.of(),
                ConditionGrade.GOOD, null, null, null, null, null);
    }
}
