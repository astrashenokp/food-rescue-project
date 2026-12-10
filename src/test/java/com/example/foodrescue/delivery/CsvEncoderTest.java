package com.example.foodrescue.delivery;

import com.example.foodrescue.delivery.internal.report.DeliveryReportServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class CsvEncoderTest {
    @ParameterizedTest
    @ValueSource(
            strings = {"=1+1", "+SUM(A1:A2)", "-1+1", "@SUM(A1:A2)", "  =2", "\t=2", "\r=2", "\n=2"})
    void spreadsheetExpressionsAreNeutralized(String input) {
        assertThat(DeliveryReportServiceImpl.csvCell(input)).startsWith("\"'");
    }

    @Test
    void delimitersQuotesAndNewlinesAreEscaped() {
        assertThat(DeliveryReportServiceImpl.csvCell("a,\"b\"\nc")).isEqualTo("\"a,\"\"b\"\"\nc\"");
    }

    @Test
    void nullIsAnEmptyCell() {
        assertThat(DeliveryReportServiceImpl.csvCell(null)).isEqualTo("\"\"");
    }
}
