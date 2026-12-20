package com.example.demo.Controller;

import com.example.demo.service.HomeCoverService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class HomeCoverControllerAdvice {

    private final HomeCoverService coverService;

    public HomeCoverControllerAdvice(HomeCoverService coverService) {
        this.coverService = coverService;
    }

    @ModelAttribute
    public void addCoverUrlsOnHomePage(HttpServletRequest request, Model model) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.equals("/") && !path.equals("/home")) {
            return;
        }
        HomeCoverService.CoverImages images = coverService.getCoverImages();
        model.addAttribute("coverDesktopUrl", images.desktopUrl());
        model.addAttribute("coverMobileUrl", images.mobileUrl());
    }
}
