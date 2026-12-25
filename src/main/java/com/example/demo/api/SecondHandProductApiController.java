package com.example.demo.api;

import com.example.demo.dto.SecondHandProductDtos;
import com.example.demo.dto.SecondHandProductRequest;
import com.example.demo.service.SecondHandProductService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/admin/second-hand-products")
public class SecondHandProductApiController {

    private final SecondHandProductService secondHandProductService;

    public SecondHandProductApiController(SecondHandProductService secondHandProductService) {
        this.secondHandProductService = secondHandProductService;
    }

    @GetMapping("/{productId}")
    public SecondHandProductDtos.SecondHandProduct get(@PathVariable Long productId) {
        return secondHandProductService.get(productId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SecondHandProductDtos.SecondHandProduct> create(
            @Valid @RequestPart("product") SecondHandProductRequest request,
            @RequestPart(value = "images", required = false) List<MultipartFile> images,
            @RequestPart(value = "image", required = false) MultipartFile image,
            Principal principal) {
        SecondHandProductDtos.SecondHandProduct created =
                    secondHandProductService.create(request, uploads(images, image), principal.getName());
        return ResponseEntity.created(URI.create(
                "/api/admin/second-hand-products/" + created.productId())).body(created);
    }

    @PutMapping(value = "/{productId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SecondHandProductDtos.SecondHandProduct update(
            @PathVariable Long productId,
            @Valid @RequestPart("product") SecondHandProductRequest request,
            @RequestPart(value = "images", required = false) List<MultipartFile> images,
            @RequestPart(value = "image", required = false) MultipartFile image,
            Principal principal) {
        return secondHandProductService.update(productId, request, uploads(images, image), principal.getName());
    }

    private static List<MultipartFile> uploads(List<MultipartFile> images, MultipartFile legacyImage) {
        List<MultipartFile> uploads = images == null ? new ArrayList<>() : new ArrayList<>(images);
        if (legacyImage != null && !legacyImage.isEmpty()) {
            uploads.add(legacyImage);
        }
        return uploads;
    }
}
