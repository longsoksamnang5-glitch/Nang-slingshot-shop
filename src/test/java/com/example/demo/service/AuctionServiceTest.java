package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.AuctionWinnerRepository;
import com.example.demo.Repository.BidRepository;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.AuctionForm;
import com.example.demo.dto.ProductForm;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.ListingType;
import com.example.demo.enums.ProductStatus;
import com.example.demo.enums.Role;
import com.example.demo.enums.SaleMode;
import com.example.demo.exception.AuctionRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuctionServiceTest {

    @Mock private AuctionRepository auctionRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductListingDetailsRepository listingDetailsRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BidRepository bidRepository;
    @Mock private AuctionWinnerRepository winnerRepository;
    @Mock private AuctionHistoryRepository historyRepository;
    @Mock private ApplicationUserRepository userRepository;
    @Mock private ProductService productService;
    @Mock private StockService stockService;
    @Mock private FileStorageService fileStorageService;
    @Mock private AuditService auditService;

    private AuctionService auctionService;

    @BeforeEach
    void setUp() {
        auctionService = new AuctionService(auctionRepository, productRepository,
                listingDetailsRepository, categoryRepository, bidRepository, winnerRepository,
                historyRepository, userRepository, productService, stockService,
                fileStorageService, auditService,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC")));
        when(userRepository.findWithCustomerByUsername("staff")).thenReturn(Optional.of(staffUser()));
    }

    @Test
    void newItemAndAuctionAreCreatedFromOneForm() {
        AuctionForm form = validForm();
        Product product = new Product();
        product.setId(8L);
        product.setName("Used slingshot");
        product.setStatus(ProductStatus.INACTIVE);
        product.setStockQuantity(0);
        ProductListingDetails details = new ProductListingDetails();
        details.setProduct(product);
        details.setSaleMode(SaleMode.AUCTION);
        details.setListingType(ListingType.NEW);
        MockMultipartFile image = new MockMultipartFile(
                "image", "item.png", "image/png", new byte[]{1});
        when(productService.create(any(ProductForm.class), eq(image), eq("staff"))).thenReturn(product);
        when(productRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(product));
        when(listingDetailsRepository.findByProductId(8L)).thenReturn(Optional.of(details));
        when(auctionRepository.findByProductIdAndStatusIn(eq(8L), anyCollection())).thenReturn(List.of());
        when(auctionRepository.save(any(Auction.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> {
            product.setStockQuantity(1);
            return null;
        }).when(stockService).recordAuctionOpeningStock(8L, "staff");

        Auction created = auctionService.createAuctionWithNewItem(form, image, "staff");

        ArgumentCaptor<ProductForm> productForm = ArgumentCaptor.forClass(ProductForm.class);
        verify(productService).create(productForm.capture(), eq(image), eq("staff"));
        assertEquals("Used slingshot", productForm.getValue().getName());
        assertEquals(1L, productForm.getValue().getCategoryId());
        assertEquals(ProductStatus.INACTIVE, productForm.getValue().getStatus());
        assertEquals(new BigDecimal("25.00"), productForm.getValue().getSellingPrice());
        verify(listingDetailsRepository).save(any(ProductListingDetails.class));
        verify(stockService).recordAuctionOpeningStock(8L, "staff");
        assertEquals(AuctionStatus.SCHEDULED, created.getStatus());
    }

    @Test
    void invalidEndTimeIsRejectedBeforeCreatingTheItem() {
        AuctionForm form = validForm();
        form.setEndTime(form.getStartTime());

        assertThrows(AuctionRuleException.class,
                () -> auctionService.createAuctionWithNewItem(form,
                        new MockMultipartFile("image", "item.png", "image/png", new byte[]{1}), "staff"));

        verifyNoInteractions(productService, stockService, listingDetailsRepository);
    }

    @Test
    void auctionWithAnyBidCannotBeDeleted() {
        Auction auction = new Auction();
        auction.setId(9L);
        when(auctionRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(auction));
        when(bidRepository.existsByAuctionId(9L)).thenReturn(true);

        assertThrows(AuctionRuleException.class, () -> auctionService.deleteUnbidAuction(9L, "staff"));

        verify(historyRepository, never()).deleteByAuctionId(9L);
        verify(auctionRepository, never()).delete(auction);
    }

    @Test
    void noBidAuctionCanBeDeletedWithoutDeletingItsProduct() {
        Auction auction = new Auction();
        auction.setId(10L);
        when(auctionRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(auction));
        when(bidRepository.existsByAuctionId(10L)).thenReturn(false);
        when(winnerRepository.existsByAuctionId(10L)).thenReturn(false);

        auctionService.deleteUnbidAuction(10L, "staff");

        verify(historyRepository).deleteByAuctionId(10L);
        verify(auctionRepository).delete(auction);
        verifyNoInteractions(productService, stockService);
    }

    private static AuctionForm validForm() {
        AuctionForm form = new AuctionForm();
        form.setItemName("Used slingshot");
        form.setDescription("A carefully described pre-owned slingshot.");
        form.setCategoryId(1L);
        form.setStartingPrice(new BigDecimal("25.00"));
        form.setMinIncrement(new BigDecimal("1.00"));
        form.setStartTime(LocalDateTime.parse("2026-01-01T01:00:00"));
        form.setEndTime(LocalDateTime.parse("2026-01-01T03:00:00"));
        return form;
    }

    private static ApplicationUser staffUser() {
        ApplicationUser user = new ApplicationUser();
        user.setUsername("staff");
        user.setFullName("Staff User");
        user.setRole(Role.STAFF);
        return user;
    }
}
