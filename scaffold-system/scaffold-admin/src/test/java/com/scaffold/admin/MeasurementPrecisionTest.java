package com.scaffold.admin;

import com.scaffold.business.thingmodel.service.MeasurementPrecision;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MeasurementPrecisionTest {
    @Test
    void derivesScaleFromStep() {
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("0.01"))).isEqualTo(2);
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("0.1"))).isEqualTo(1);
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("1"))).isZero();
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("0.001"))).isEqualTo(3);
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("0.05"))).isEqualTo(2);
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("2.5"))).isEqualTo(1);
        assertThat(MeasurementPrecision.scaleOf(new BigDecimal("10"))).isZero();
    }

    @Test
    void fallsBackToTwoDecimalsWithoutStep() {
        assertThat(MeasurementPrecision.scaleOf(null)).isEqualTo(2);
        assertThat(MeasurementPrecision.scaleOf(BigDecimal.ZERO)).isEqualTo(2);
        assertThat(MeasurementPrecision.round(new BigDecimal("24.985"), (BigDecimal) null))
                .isEqualByComparingTo("24.99");
    }

    @Test
    void roundsHalfUpToStepPrecision() {
        assertThat(MeasurementPrecision.round(new BigDecimal("624.0004"), new BigDecimal("0.01")))
                .isEqualByComparingTo("624.00");
        assertThat(MeasurementPrecision.round(new BigDecimal("624.0004"), new BigDecimal("0.1")))
                .isEqualByComparingTo("624.0");
        assertThat(MeasurementPrecision.round(new BigDecimal("24.985"), new BigDecimal("0.01")))
                .isEqualByComparingTo("24.99");
        assertThat(MeasurementPrecision.round(new BigDecimal("17.5"), new BigDecimal("1")))
                .isEqualByComparingTo("18");
        assertThat(MeasurementPrecision.round(new BigDecimal("1.23456"), new BigDecimal("0.001")))
                .isEqualByComparingTo("1.235");
    }

    @Test
    void restoresScaleFromStoredFloatWithoutBinaryNoise() {
        assertThat(MeasurementPrecision.fromValue(12.34f, 2)).isEqualByComparingTo("12.34");
        assertThat(MeasurementPrecision.fromValue(624.0f, 2).toPlainString()).isEqualTo("624.00");
        assertThat(MeasurementPrecision.fromValue(null, 2)).isNull();
    }
}
