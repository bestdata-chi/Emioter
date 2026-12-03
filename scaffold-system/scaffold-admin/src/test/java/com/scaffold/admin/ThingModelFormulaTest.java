package com.scaffold.admin;

import com.scaffold.common.exception.BusinessException;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ThingModelFormulaTest {
    private final ThingModelFormula formulas = new ThingModelFormula();

    @Test
    void evaluatesBasicComplexAndNestedReferenceFormula() {
        assertThat(formulas.evaluate("a + b * c", values())).isEqualByComparingTo("9");
        assertThat(formulas.evaluate("square(a) + sqrt(c)", values())).isEqualByComparingTo("3");
        assertThat(formulas.evaluate("pow(a, b) + sin(weather.offset)", values()))
                .isEqualByComparingTo("1");
        assertThat(formulas.parse("weather.offset + a").dependencies())
                .containsExactlyInAnyOrder("weather.offset", "a");
    }

    @Test
    void rejectsNumericConstantsAndInvalidFormulas() {
        assertThatThrownBy(() -> formulas.parse("a * 2"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("固定系数");
        assertThatThrownBy(() -> formulas.parse("pow(a, 2)"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("固定系数");
        assertThatThrownBy(() -> formulas.evaluate("a / (b - b)", values()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("除数不能为零");
        assertThatThrownBy(() -> formulas.evaluate("sqrt(-a)", values()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("计算结果无效");
        assertThatThrownBy(() -> formulas.evaluate("a +", values()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("公式不完整");
    }

    private Map<String, BigDecimal> values() {
        return Map.of("a", new BigDecimal("1"), "b", new BigDecimal("2"), "c", new BigDecimal("4"),
                "weather.offset", BigDecimal.ZERO);
    }
}
