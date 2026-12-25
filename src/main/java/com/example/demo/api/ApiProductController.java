package com.example.demo.api;

import com.example.demo.dto.ApiProductRequest;
import com.example.demo.dto.ApiProductResponse;
import com.example.demo.dto.ProductForm;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.service.FileStorageService;
import com.example.demo.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.security.Principal;
import java.util.Comparator;

@RestController
@RequestMapping("/api/products")
public class ApiProductController {

    private final ProductRepository productRepository;
    private final ProductService productService;
    private final FileStorageService fileStorageService;

    public ApiProductController(ProductRepository productRepository,
                                ProductService productService,
                                FileStorageService fileStorageService) {
        this.productRepository = productRepository;
        this.productService = productService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public Page<ApiProductResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return productRepository.searchActiveProducts("", 0L,
                        ProductStatus.ACTIVE, PageRequest.of(Math.max(page, 0), safeSize,
                                Sort.by(Sort.Direction.DESC, "id")))
                .map(this::toResponse);
    }

    @GetMapping("/search")
    public Page<ApiProductResponse> search(@RequestParam String keyword,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return productRepository.searchActiveProducts(keyword.trim(), 0L,
                        ProductStatus.ACTIVE, PageRequest.of(Math.max(page, 0), safeSize,
                                Sort.by(Sort.Direction.DESC, "id")))
                .map(this::toResponse);
    }

    @GetMapping("/{id}")
    public ApiProductResponse get(@PathVariable Long id,
                                  org.springframework.security.core.Authentication authentication) {
        boolean staff = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_STAFF"));
        Product product = staff
                ? productRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Product not found"))
                : productRepository.findByIdAndStatus(id, ProductStatus.ACTIVE)
                        .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return toResponse(product);
    }

    @PostMapping
    public ResponseEntity<ApiProductResponse> create(@Valid @RequestBody ApiProductRequest request,
                                                     Principal principal) {
        Product saved = productService.create(toForm(request), null, principal.getName());
        return ResponseEntity.created(URI.create("/api/products/" + saved.getId()))
                .body(toResponse(saved));
    }

    @PutMapping("/{id}")
    public ApiProductResponse update(@PathVariable Long id,
                                     @Valid @RequestBody ApiProductRequest request,
                                     Principal principal) {
        try {
            productService.update(id, toForm(request), null, principal.getName());
            return toResponse(productRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found")));
        } catch (BusinessException ex) {
            if (ex.getMessage().equals("Product not found")) {
                throw new ResourceNotFoundException("Product not found");
            }
            throw ex;
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Principal principal) {
        try {
            productService.delete(id, principal.getName());
        } catch (BusinessException ex) {
            throw new ResourceNotFoundException("Product not found");
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/image")
    public ApiProductResponse image(@PathVariable Long id,
                                    @RequestParam("file") MultipartFile file,
                                    Principal principal) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        String oldUrl = mainImageUrl(product);
        String newUrl = fileStorageService.storeProductImage(file);
        product.getImages().clear();
        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setImageUrl(newUrl);
        image.setMainImage(true);
        product.getImages().add(image);
        productRepository.save(product);
        fileStorageService.delete(oldUrl);
        return toResponse(product);
    }

    private ProductForm toForm(ApiProductRequest request) {
        ProductForm form = new ProductForm();
        form.setName(request.getName());
        form.setSku(request.getSku());
        form.setCategoryId(request.getCategoryId());
        form.setDescription(request.getDescription());
        form.setSellingPrice(request.getPrice());
        form.setCostPrice(request.getCostPrice());
        form.setMinStockAlert(request.getMinStockAlert());
        form.setStatus(request.getStatus() ? ProductStatus.ACTIVE : ProductStatus.INACTIVE);
        form.setPinned(request.getPinned());
        return form;
    }

    private ApiProductResponse toResponse(Product product) {
        return new ApiProductResponse(product.getId(), product.getName(),
                product.getDescription(), product.getSellingPrice(), product.getStockQuantity(),
                mainImageUrl(product), product.getCategory().getId(),
                product.getCategory().getName(), product.getStatus() == ProductStatus.ACTIVE);
    }

    private static String mainImageUrl(Product product) {
        return product.getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed())
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);
    }
}
