package com.example.demo.Controller;

import com.example.demo.config.ApiRequestContentFilter;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LegacyAuctionRedirectControllerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new LegacyAuctionRedirectController())
            .addFilters(new ApiRequestContentFilter())
            .build();

    @Test
    void customerAuctionPagesRedirectToShop() throws Exception {
        mockMvc.perform(get("/auctions/42"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/products"));

        mockMvc.perform(get("/my-bids"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/products"));
    }

    @Test
    void retiredApiAndAdminWritesRedirectToShop() throws Exception {
        mockMvc.perform(post("/api/admin/auctions/42/bids/7/void"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/products"));

        mockMvc.perform(get("/admin/auction-winners"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/products"));
    }
}
