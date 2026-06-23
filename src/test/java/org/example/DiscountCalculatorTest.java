package org.example;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DiscountCalculatorTest {

    private final DiscountCalculator calculator = new DiscountCalculator();

    @Nested
    @DisplayName("WEAK — слабкий тест: мутація межі ВИЖИВАЄ")
    class Weak {

        @Test
        @DisplayName("Сума значно більша за поріг — перевіряємо лише 'знижка > 0'")
        void bigAmount_hasSomeDiscount() {
            assertThat(calculator.discountPercent(2000, false)).isGreaterThan(0);
        }
    }

    @Nested
    @DisplayName("STRONG — виправлений тест: мутація межі ГИНЕ")
    class Strong {

        @Test
        @DisplayName("Перевірка рівно на межі 1000 та точне значення знижки")
        void exactBoundary_returnsExactDiscount() {
            assertThat(calculator.discountPercent(1000, false)).isEqualTo(20);
        }

        @Test
        @DisplayName("Інші гілки теж зафіксовані (середня, нульова, бонус члена)")
        void otherBranches_arePinned() {
            assertThat(calculator.discountPercent(500, false)).isEqualTo(10);  // межа 500
            assertThat(calculator.discountPercent(499, false)).isEqualTo(0);   // нижче 500
            assertThat(calculator.discountPercent(1000, true)).isEqualTo(25);  // +5 для члена
        }
    }
}
