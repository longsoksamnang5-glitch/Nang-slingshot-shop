package com.example.demo.Controller;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.view.RedirectView;

@Controller
@RequestMapping({
        "/auctions", "/auctions/**",
        "/my-bids",
        "/auction-winners", "/auction-winners/**",
        "/admin/auctions", "/admin/auctions/**",
        "/admin/auction-winners", "/admin/auction-winners/**",
        "/api/auctions", "/api/auctions/**",
        "/api/auction-winners", "/api/auction-winners/**",
        "/api/admin/auctions", "/api/admin/auctions/**",
        "/api/admin/auction-winners", "/api/admin/auction-winners/**",
        "/api/me/auction-bids", "/api/me/auction-wins"
})
public class LegacyAuctionRedirectController {

    @RequestMapping
    public RedirectView redirectToShop() {
        RedirectView redirect = new RedirectView("/products", true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        return redirect;
    }
}
