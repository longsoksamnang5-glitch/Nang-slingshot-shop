package com.example.demo.Controller;

import com.example.demo.Repository.CategoryRepository;
import com.example.demo.dto.SecondHandProductDtos;
import com.example.demo.dto.SecondHandProductForm;
import com.example.demo.dto.SecondHandPhotoView;
import com.example.demo.dto.SecondHandProductRequest;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.SecondHandProductService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/admin/second-hand-products")
public class AdminSecondHandPageController {

    private static final int PAGE_SIZE = 20;

    private final SecondHandProductService productService;
    private final CategoryRepository categoryRepository;

    public AdminSecondHandPageController(SecondHandProductService productService,
                                         CategoryRepository categoryRepository) {
        this.productService = productService;
        this.categoryRepository = categoryRepository;
    }

    @InitBinder("form")
    public void trimFormText(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
        binder.setDisallowedFields("currentImageUrl", "currentStock");
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) ConditionGrade grade,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        Page<SecondHandProductDtos.SecondHandProduct> products =
                productService.search(keyword, grade, page, PAGE_SIZE);
        model.addAttribute("products", products);
        model.addAttribute("keyword", keyword);
        model.addAttribute("grade", grade);
        model.addAttribute("grades", ConditionGrade.values());
        model.addAttribute("pageTitle", "Second-hand products");
        return "admin/second-hand/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        return formView(model, new SecondHandProductForm(), false, null);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") SecondHandProductForm form,
                         BindingResult result,
                         @RequestParam(value = "images", required = false) List<MultipartFile> images,
                         Principal principal, Model model, RedirectAttributes redirectAttributes) {
        if (!result.hasErrors()) {
            try {
                SecondHandProductDtos.SecondHandProduct product =
                        productService.create(toRequest(form), images, principal.getName());
                redirectAttributes.addFlashAttribute("successMessage",
                        "Second-hand product created with its photos. Add its stock through Stock In.");
                return "redirect:/admin/second-hand-products/" + product.productId() + "/edit";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        return formView(model, form, false, null);
    }

    @GetMapping("/{productId}/edit")
    public String editForm(@PathVariable Long productId, Model model,
                           RedirectAttributes redirectAttributes) {
        try {
            model.addAttribute("productId", productId);
            return formView(model, toForm(productId, productService.getAdmin(productId)), true, productId);
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/second-hand-products";
        }
    }

    @PostMapping("/{productId}")
    public String update(@PathVariable Long productId,
                         @Valid @ModelAttribute("form") SecondHandProductForm form,
                         BindingResult result,
                         @RequestParam(value = "images", required = false) List<MultipartFile> images,
                         Principal principal, Model model, RedirectAttributes redirectAttributes) {
        try {
            if (!result.hasErrors()) {
                productService.update(productId, toRequest(form), images, principal.getName());
                redirectAttributes.addFlashAttribute("successMessage", "Second-hand listing updated.");
                return "redirect:/admin/second-hand-products/" + productId + "/edit";
            }
            SecondHandProductDtos.SecondHandProductAdmin current = productService.getAdmin(productId);
            form.setCurrentImageUrl(current.product().imageUrl());
            form.setCurrentStock(current.product().stockQuantity());
        } catch (BusinessException e) {
            result.reject("business", e.getMessage());
        }
        model.addAttribute("productId", productId);
        return formView(model, form, true, productId);
    }

    private String formView(Model model, SecondHandProductForm form, boolean editMode, Long productId) {
        model.addAttribute("form", form);
        model.addAttribute("existingPhotos",
                editMode ? productService.getPhotos(productId) : List.<SecondHandPhotoView>of());
        model.addAttribute("categories", categoryRepository.findAll(Sort.by("name")));
        model.addAttribute("grades", ConditionGrade.values());
        model.addAttribute("statuses", ProductStatus.values());
        model.addAttribute("editMode", editMode);
        model.addAttribute("pageTitle", editMode ? "Edit second-hand product" : "Add second-hand product");
        return "admin/second-hand/form";
    }

    private static SecondHandProductRequest toRequest(SecondHandProductForm form) {
        return new SecondHandProductRequest(
                new SecondHandProductRequest.Product(form.getName(), form.getSku(), form.getCategoryId(),
                        form.getDescription(), form.getSellingPrice(), form.getCostPrice(),
                        form.getMinStockAlert(), form.getStatus()),
                form.getConditionGrade(), form.getConditionNotes(), form.getKnownDefects(),
                form.getIncludedItems(), form.getYearBought(), form.getOriginalPrice(),
                form.getKeepImageIds(), form.getCoverPhoto());
    }

    private SecondHandProductForm toForm(Long productId,
                                         SecondHandProductDtos.SecondHandProductAdmin adminProduct) {
        SecondHandProductDtos.SecondHandProduct product = adminProduct.product();
        SecondHandProductForm form = new SecondHandProductForm();
        form.setName(product.name());
        form.setSku(product.sku());
        form.setCategoryId(product.categoryId());
        form.setDescription(product.description());
        form.setSellingPrice(product.sellingPrice());
        form.setCostPrice(adminProduct.costPrice());
        form.setMinStockAlert(adminProduct.minStockAlert());
        form.setStatus(product.status());
        form.setConditionGrade(product.conditionGrade());
        form.setConditionNotes(product.conditionNotes());
        form.setKnownDefects(product.knownDefects());
        form.setIncludedItems(product.includedItems());
        form.setYearBought(product.yearBought());
        form.setOriginalPrice(product.originalPrice());
        form.setCurrentImageUrl(product.imageUrl());
        form.setCurrentStock(product.stockQuantity());
        List<SecondHandPhotoView> photos = productService.getPhotos(productId);
        form.setKeepImageIds(photos.stream().map(SecondHandPhotoView::id).toList());
        photos.stream().filter(SecondHandPhotoView::cover).findFirst()
                .ifPresent(photo -> form.setCoverPhoto("existing-" + photo.id()));
        return form;
    }
}
