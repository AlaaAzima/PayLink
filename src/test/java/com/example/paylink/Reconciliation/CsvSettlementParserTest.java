package com.example.paylink.Reconciliation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvSettlementParserTest {

    private static final String HEADER = "billerReference,amount,status,date";

    private CsvSettlementParser parser;

    @BeforeEach
    void setUp() {
        parser = new CsvSettlementParser();
    }

    // ---- helper ----

    private static InputStream file(String... lines) {
        return new ByteArrayInputStream(
                String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
    }

    // ---- 1: valid file ----

    @Test
    void parse_validFileWithThreeLines_returnsThreeRecords() {
        List<SettlementRecord> records = parser.parse(file(
                HEADER,
                "B-1,350.00,PAID,2026-12-15",
                "B-2,100.50,FAILED,2026-12-15",
                "B-3,5.00,PAID,2026-12-14"));

        assertThat(records).hasSize(3);

        assertThat(records.get(0).billerReference()).isEqualTo("B-1");
        assertThat(records.get(0).amount()).isEqualByComparingTo(new BigDecimal("350.00"));
        assertThat(records.get(0).status()).isEqualTo(SettlementStatus.PAID);
        assertThat(records.get(0).settlementDate()).isEqualTo(LocalDate.of(2026, 12, 15));

        assertThat(records.get(1).billerReference()).isEqualTo("B-2");
        assertThat(records.get(1).amount()).isEqualByComparingTo(new BigDecimal("100.50"));
        assertThat(records.get(1).status()).isEqualTo(SettlementStatus.FAILED);
        assertThat(records.get(1).settlementDate()).isEqualTo(LocalDate.of(2026, 12, 15));

        assertThat(records.get(2).billerReference()).isEqualTo("B-3");
        assertThat(records.get(2).amount()).isEqualByComparingTo(new BigDecimal("5.00"));
        assertThat(records.get(2).status()).isEqualTo(SettlementStatus.PAID);
        assertThat(records.get(2).settlementDate()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void parse_amountKeepsItsExactDecimals() {
        List<SettlementRecord> records = parser.parse(file(
                HEADER,
                "B-1,350.10,PAID,2026-12-15"));

        // exact decimal: new BigDecimal("350.10"), never a double
        assertThat(records.get(0).amount()).isEqualTo(new BigDecimal("350.10"));
    }

    @ParameterizedTest(name = "status \"{0}\" is accepted")
    @ValueSource(strings = {"paid", "Paid", "PAID", "failed", "Failed"})
    void parse_statusIsCaseInsensitive(String status) {
        List<SettlementRecord> records = parser.parse(file(
                HEADER,
                "B-1,10.00," + status + ",2026-12-15"));

        SettlementStatus expected = status.equalsIgnoreCase("PAID")
                ? SettlementStatus.PAID : SettlementStatus.FAILED;
        assertThat(records).hasSize(1);
        assertThat(records.get(0).status()).isEqualTo(expected);
    }

    @Test
    void parse_windowsLineEndings_areAccepted() {
        InputStream stream = new ByteArrayInputStream(
                (HEADER + "\r\nB-1,10.00,PAID,2026-12-15\r\n").getBytes(StandardCharsets.UTF_8));

        assertThat(parser.parse(stream)).hasSize(1);
    }

    // ---- 2: header only or empty ----

    @Test
    void parse_headerOnly_returnsEmptyList() {
        assertThat(parser.parse(file(HEADER))).isEmpty();
    }

    @Test
    void parse_emptyFile_returnsEmptyList() {
        assertThat(parser.parse(new ByteArrayInputStream(new byte[0]))).isEmpty();
    }

    // ---- 3: blank lines ----

    @Test
    void parse_blankLines_areSkipped() {
        List<SettlementRecord> records = parser.parse(file(
                HEADER,
                "",
                "B-1,350.00,PAID,2026-12-15",
                "   ",
                "B-2,100.50,FAILED,2026-12-15",
                ""));

        assertThat(records).extracting(SettlementRecord::billerReference)
                .containsExactly("B-1", "B-2");
    }

    @Test
    void parse_errorAfterBlankLine_reportsTheRealLineNumber() {
        // line 1 header, line 2 blank, line 3 valid, line 4 bad
        assertThatThrownBy(() -> parser.parse(file(
                HEADER,
                "",
                "B-1,350.00,PAID,2026-12-15",
                "B-2,abc,PAID,2026-12-15")))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("4");
    }

    // ---- 4: wrong header ----

    @ParameterizedTest(name = "header \"{0}\" is rejected")
    @ValueSource(strings = {
            "reference,amount,status,date",
            "billerReference,amount,status",
            "billerReference;amount;status;date",
            "B-1,350.00,PAID,2026-12-15"   // a data line where the header should be
    })
    void parse_wrongHeader_throwsInvalidSettlementFileException(String header) {
        assertThatThrownBy(() -> parser.parse(file(header, "B-1,350.00,PAID,2026-12-15")))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("1");
    }

    // ---- 5: bad amount ----

    @ParameterizedTest(name = "amount \"{0}\" is rejected")
    @ValueSource(strings = {"abc", "-5.00", "12,50", ""})
    void parse_invalidAmount_throwsWithLineNumber(String amount) {
        assertThatThrownBy(() -> parser.parse(file(
                HEADER,
                "B-1,350.00,PAID,2026-12-15",
                "B-2," + amount + ",PAID,2026-12-15")))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("3");
    }

    // ---- 6: unknown status ----

    @ParameterizedTest(name = "status \"{0}\" is rejected")
    @ValueSource(strings = {"PENDING", "", "PAID "})
    void parse_unknownStatus_throwsWithLineNumber(String status) {
        assertThatThrownBy(() -> parser.parse(file(
                HEADER,
                "B-1,350.00," + status + ",2026-12-15")))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("2");
    }

    // ---- 7: bad date ----

    @ParameterizedTest(name = "date \"{0}\" is rejected")
    @ValueSource(strings = {"15/12/2026", "2026-13-01", "2026-02-30", "not-a-date", ""})
    void parse_invalidDate_throwsWithLineNumber(String date) {
        assertThatThrownBy(() -> parser.parse(file(
                HEADER,
                "B-1,350.00,PAID,2026-12-15",
                "B-2,10.00,PAID," + date)))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("3");
    }

    // ---- wrong number of columns ----

    @ParameterizedTest(name = "line \"{0}\" has the wrong number of columns")
    @ValueSource(strings = {
            "B-1,350.00,PAID",
            "B-1,350.00,PAID,2026-12-15,extra"
    })
    void parse_wrongNumberOfColumns_throwsWithLineNumber(String line) {
        assertThatThrownBy(() -> parser.parse(file(HEADER, line)))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("2");
    }

    @Test
    void parse_emptyBillerReference_throwsWithLineNumber() {
        assertThatThrownBy(() -> parser.parse(file(HEADER, ",350.00,PAID,2026-12-15")))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("2");
    }

    // ---- 8: duplicate reference ----

    @Test
    void parse_duplicateBillerReference_throwsWithLineNumberOfTheDuplicate() {
        assertThatThrownBy(() -> parser.parse(file(
                HEADER,
                "B-1,350.00,PAID,2026-12-15",
                "B-2,10.00,PAID,2026-12-15",
                "B-1,350.00,PAID,2026-12-15")))
                .isInstanceOf(InvalidSettlementFileException.class)
                .hasMessageContaining("4")
                .hasMessageContaining("B-1");
    }

    // ---- 9: null stream ----

    @Test
    void parse_nullStream_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> parser.parse(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- the exception is unchecked ----

    @Test
    void invalidSettlementFileException_isUnchecked() {
        assertThat(new InvalidSettlementFileException("line 2: bad"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("line 2: bad");
    }
}