package org.example;

public class DiscountCalculator {
    public int discountPercent(int amount, boolean member) {
        int discount;
        if (amount >= 1000) {
            discount = 20;
        } else if (amount >= 500) {
            discount = 10;
        } else {
            discount = 0;
        }

        if (member) {
            discount += 5;
        }
        return discount;
    }
}
