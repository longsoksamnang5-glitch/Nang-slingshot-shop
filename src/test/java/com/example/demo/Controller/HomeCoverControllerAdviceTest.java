package com.example.demo.Controller;

import com.example.demo.service.HomeCoverService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HomeCoverControllerAdviceTest {

    private final HomeCoverService coverService = mock(HomeCoverService.class);
    private final HomeCoverControllerAdvice advice = new HomeCoverControllerAdvice(coverService);

    @Test
    void publishesCoverUrlsOnlyForHomeRoutes() {
        HomeCoverService.CoverImages images =
                new HomeCoverService.CoverImages("/uploads/covers/desktop.jpg", "/uploads/covers/mobile.jpg");
        when(coverService.getCoverImages()).thenReturn(images);
        MockHttpServletRequest homeRequest = new MockHttpServletRequest();
        homeRequest.setRequestURI("/");
        ExtendedModelMap homeModel = new ExtendedModelMap();

        advice.addCoverUrlsOnHomePage(homeRequest, homeModel);

        assertEquals(images.desktopUrl(), homeModel.get("coverDesktopUrl"));
        assertEquals(images.mobileUrl(), homeModel.get("coverMobileUrl"));

        MockHttpServletRequest otherRequest = new MockHttpServletRequest();
        otherRequest.setRequestURI("/products");
        ExtendedModelMap otherModel = new ExtendedModelMap();
        advice.addCoverUrlsOnHomePage(otherRequest, otherModel);

        assertTrue(otherModel.isEmpty());
        verify(coverService, times(1)).getCoverImages();
    }

    @Test
    void recognizesHomeRouteWithAContextPath() {
        when(coverService.getCoverImages()).thenReturn(
                new HomeCoverService.CoverImages("/images/cover.jpg", "/images/cover.jpg"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/shop");
        request.setRequestURI("/shop/home");
        ExtendedModelMap model = new ExtendedModelMap();

        advice.addCoverUrlsOnHomePage(request, model);

        assertNotNull(model.get("coverDesktopUrl"));
        verify(coverService).getCoverImages();
    }
}
