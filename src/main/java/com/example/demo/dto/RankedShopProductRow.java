package com.example.demo.dto;

import java.math.BigDecimal;

public interface RankedShopProductRow {

    Long getId();
    String getName();
    String getSku();
    Long getCategoryId();
    String getCategoryName();
    String getDescription();
    BigDecimal getPrice();
    Integer getStock();
    Integer getMinStockAlert();
    String getImageUrl();
    Long getPopularUnits();
    Long getAllTimeUnits();
    Boolean getPinned();
}
