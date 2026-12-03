package com.example.aniprince.data.domain;

/** One cart row as the checkout sees it: which product and how much (hundredths). Never a price. */
public record CartLine(String productId, long quantityHundredths) {
}
