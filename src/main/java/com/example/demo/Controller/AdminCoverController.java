package com.example.demo.Controller;

import com.example.demo.exception.BusinessException;
import com.example.demo.service.HomeCoverService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/cover")
public class AdminCoverController {

    private final HomeCoverService coverService;

    public AdminCoverController(HomeCoverService coverService) {
        this.coverService = coverService;
    }

    @GetMapping
    public String page(Model model) {
        model.addAttribute("coverImages", coverService.getCoverImages());
        return "admin/cover/index";
    }

    @PostMapping
    public String save(@RequestParam(value = "desktopImage", required = false) MultipartFile desktopImage,
                       @RequestParam(value = "mobileImage", required = false) MultipartFile mobileImage,
                       RedirectAttributes redirectAttributes,
                       Model model) {
        try {
            coverService.save(desktopImage, mobileImage);
            redirectAttributes.addFlashAttribute("successMessage", "Home cover saved.");
            return "redirect:/admin/cover";
        } catch (BusinessException e) {
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("coverImages", coverService.getCoverImages());
            return "admin/cover/index";
        }
    }

    @PostMapping("/reset")
    public String reset(RedirectAttributes redirectAttributes) {
        coverService.reset();
        redirectAttributes.addFlashAttribute("successMessage", "Home cover reset to the default image.");
        return "redirect:/admin/cover";
    }
}
