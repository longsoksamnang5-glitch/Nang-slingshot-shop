package com.example.demo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
@EnableScheduling
public class AuctionConfiguration {

    @Bean
    public Clock auctionClock(@Value("${app.shop.time-zone:Asia/Phnom_Penh}") String timeZone) {
        return Clock.system(ZoneId.of(timeZone));
    }
}
