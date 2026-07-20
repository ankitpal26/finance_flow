package com.financeflow.tracker.statementimport;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.merchantrule.application.MerchantRuleEngine;
import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchField;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchType;
import com.financeflow.tracker.merchantrule.infrastructure.MerchantCategoryRuleRepository;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import com.financeflow.tracker.statementimport.api.StatementColumnMappingRequest;
import com.financeflow.tracker.statementimport.application.PaymentChannelDetectionService;
import com.financeflow.tracker.statementimport.application.TransactionClassificationService;
import com.financeflow.tracker.statementimport.application.TransactionDeduplicationService;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import com.financeflow.tracker.statementimport.parser.CsvStatementFileParser;
import com.financeflow.tracker.statementimport.parser.ExcelStatementFileParser;
import com.financeflow.tracker.statementimport.parser.HeaderDetectionService;
import com.financeflow.tracker.statementimport.parser.NormalizedStatementRow;
import com.financeflow.tracker.statementimport.parser.ParsedStatementFile;
import com.financeflow.tracker.statementimport.parser.StatementRowNormalizer;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class StatementImportUnitTest {
    private final CsvStatementFileParser csvParser = new CsvStatementFileParser();
    private final ExcelStatementFileParser excelParser = new ExcelStatementFileParser();
    private final HeaderDetectionService headerDetection = new HeaderDetectionService();
    private final StatementRowNormalizer normalizer = new StatementRowNormalizer();
    private final PaymentChannelDetectionService channelDetection = new PaymentChannelDetectionService();
    private final TransactionClassificationService classification = new TransactionClassificationService();
    private final TransactionDeduplicationService deduplication = new TransactionDeduplicationService();

    @Test
    void csvParserSupportsBomDelimitersAndQuotedValues() throws Exception {
        ParsedStatementFile valid = csv("valid_statement.csv");
        assertThat(valid.headers()).contains("Transaction Date", "Narration", "Debit", "Credit");
        assertThat(valid.rows()).hasSize(5);

        assertThat(csv("semicolon_statement.csv").rows()).hasSize(1);
        assertThat(csv("tab_statement.csv").rows()).hasSize(1);

        byte[] bom = ("\uFEFFTransaction Date,Narration,Reference No,Debit,Credit\n"
                + "18/07/2026,\"UPI-SWIGGY, STORE\",000001,450.00,\n").getBytes(StandardCharsets.UTF_8);
        ParsedStatementFile parsed = csvParser.parse("CSV", bom, 100, 20, 0);
        assertThat(parsed.headers().getFirst()).isEqualTo("Transaction Date");
        assertThat(parsed.rows().getFirst().value("Narration")).isEqualTo("UPI-SWIGGY, STORE");
    }

    @Test
    void headerDetectionFlagsAmbiguityAndFindsCommonAliases() throws Exception {
        ParsedStatementFile upi = csv("upi_statement.csv");
        var detection = headerDetection.detect(upi.headers());
        assertThat(detection.mapping().transactionDateColumn()).isEqualTo("Txn Date");
        assertThat(detection.mapping().referenceNumberColumn()).isEqualTo("UPI Ref No");

        var ambiguous = headerDetection.detect(csv("ambiguous_headers.csv").headers());
        assertThat(ambiguous.warnings()).isNotEmpty();
        assertThat(ambiguous.overallConfidence()).isLessThan(0.98);
    }

    @Test
    void normalizerParsesDatesAmountsDirectionsAndPreservesReferences() throws Exception {
        ParsedStatementFile parsed = csv("upi_statement.csv");
        NormalizedStatementRow row = normalizer.normalize(parsed.rows().getFirst(), mapping("Txn Date",
                "Transaction Details", "UPI Ref No", "Withdrawal Amount", "Deposit Amount", "Closing Balance"));
        assertThat(row.valid()).isTrue();
        assertThat(row.transactionDate()).hasToString("2026-07-18");
        assertThat(row.direction()).isEqualTo(TransactionDirection.DEBIT);
        assertThat(row.amount()).isEqualByComparingTo("450.00");
        assertThat(row.referenceNumber()).isEqualTo("000123456789");

        NormalizedStatementRow invalidDate = normalizer.normalize(csv("invalid_date_statement.csv").rows().getFirst(), defaultMapping());
        NormalizedStatementRow invalidAmount = normalizer.normalize(csv("invalid_amount_statement.csv").rows().getFirst(), defaultMapping());
        assertThat(invalidDate.valid()).isFalse();
        assertThat(invalidAmount.valid()).isFalse();
    }

    @Test
    void excelParserSupportsXlsXlsxDateCellsAndRejectsMappedFormulaCells() throws Exception {
        ParsedStatementFile xlsx = excelParser.parse("XLSX", workbookBytes(new XSSFWorkbook(), false), 100, 20, 0);
        ParsedStatementFile xls = excelParser.parse("XLS", workbookBytes(new HSSFWorkbook(), false), 100, 20, 0);
        assertThat(xlsx.rows()).hasSize(1);
        assertThat(xls.rows()).hasSize(1);
        assertThat(normalizer.normalize(xlsx.rows().getFirst(), defaultMapping()).valid()).isTrue();

        ParsedStatementFile formula = excelParser.parse("XLSX", workbookBytes(new XSSFWorkbook(), true), 100, 20, 0);
        NormalizedStatementRow row = normalizer.normalize(formula.rows().getFirst(), defaultMapping());
        assertThat(row.valid()).isFalse();
        assertThat(row.validationError()).contains("Formula cells");
    }

    @Test
    void channelVpaMerchantAndPaymentMethodDetectionWork() {
        String narration = "UPI-SWIGGY-abc@upi";
        assertThat(channelDetection.detect(null, narration)).isEqualTo(PaymentChannel.UPI);
        assertThat(channelDetection.extractVpa(narration)).contains("abc@upi");
        assertThat(channelDetection.extractMerchant(null, narration, PaymentChannel.UPI)).isEqualTo("SWIGGY");

        UUID userId = UUID.randomUUID();
        PaymentMethod upi = PaymentMethod.create(userId, "UPI", PaymentMethodType.UPI, 20);
        PaymentMethod bank = PaymentMethod.create(userId, "Bank Transfer", PaymentMethodType.BANK_TRANSFER, 10);
        assertThat(channelDetection.suggestPaymentMethod(PaymentChannel.UPI, List.of(bank, upi))).contains(upi);
        assertThat(channelDetection.detect(null, "ATM CASH WDL")).isEqualTo(PaymentChannel.ATM);
        assertThat(channelDetection.detect(null, "POS VISA STORE")).isEqualTo(PaymentChannel.CARD);
    }

    @Test
    void classificationDeduplicationAndMerchantRulePriorityAreStable() {
        UUID userId = UUID.randomUUID();
        ExpenseCategory category = ExpenseCategory.create(userId, "Lifestyle Enjoyment", BudgetBucket.WANT, "#112233", null, 1);
        var suggestion = classification.classify(TransactionDirection.DEBIT, PaymentChannel.UPI,
                "UPI-SWIGGY-abc@upi", "SWIGGY", List.of(category));
        assertThat(suggestion.classification()).isEqualTo(TransactionClassification.EXPENSE);
        assertThat(suggestion.category()).isEqualTo(category);

        NormalizedStatementRow first = new NormalizedStatementRow(2, true, null,
                java.time.LocalDate.of(2026, 7, 18), null, null, TransactionDirection.DEBIT,
                new java.math.BigDecimal("450.00"), "INR", "UPI-SWIGGY-abc@upi", "123", "SWIGGY", "abc@upi", null);
        NormalizedStatementRow second = new NormalizedStatementRow(3, true, null,
                java.time.LocalDate.of(2026, 7, 18), null, null, TransactionDirection.DEBIT,
                new java.math.BigDecimal("450.00"), "INR", "UPI-UBER-xyz@upi", "124", "UBER", "xyz@upi", null);
        assertThat(deduplication.fingerprint(userId, "HDFC", first).hash())
                .isNotEqualTo(deduplication.fingerprint(userId, "HDFC", second).hash());
        assertThat(deduplication.fingerprint(userId, "HDFC", first).hash())
                .isEqualTo(deduplication.fingerprint(userId, "HDFC", first).hash());

        MerchantCategoryRule contains = MerchantCategoryRule.create(userId, "Swiggy contains",
                MerchantRuleMatchField.NARRATION, MerchantRuleMatchType.CONTAINS, "SWIGGY",
                TransactionClassification.EXPENSE, category.getId(), null, PaymentChannel.UPI, 100);
        MerchantCategoryRule exact = MerchantCategoryRule.create(userId, "Swiggy exact",
                MerchantRuleMatchField.MERCHANT_NAME, MerchantRuleMatchType.EXACT, "SWIGGY",
                TransactionClassification.EXPENSE, category.getId(), null, PaymentChannel.UPI, 100);
        MerchantRuleEngine engine = new MerchantRuleEngine(Mockito.mock(MerchantCategoryRuleRepository.class));
        assertThat(engine.match(List.of(contains, exact), "SWIGGY", "UPI-SWIGGY-abc@upi", "abc@upi", "123", PaymentChannel.UPI))
                .contains(exact);
    }

    private ParsedStatementFile csv(String name) throws IOException {
        byte[] content = new ClassPathResource("statement-import/" + name).getContentAsByteArray();
        return csvParser.parse("CSV", content, 100, 20, 0);
    }

    private StatementColumnMappingRequest defaultMapping() {
        return mapping("Transaction Date", "Narration", "Reference No", "Debit", "Credit", "Balance");
    }

    private StatementColumnMappingRequest mapping(String date, String narration, String reference,
                                                  String debit, String credit, String balance) {
        return new StatementColumnMappingRequest(date, null, null, null, narration, reference,
                debit, credit, null, null, balance, null, null, null, "Primary", "INR",
                null, ".", ",", false);
    }

    private byte[] workbookBytes(Workbook workbook, boolean formulaDebit) throws IOException {
        var sheet = workbook.createSheet("Statement");
        Row header = sheet.createRow(0);
        header.createCell(0).setCellValue("Transaction Date");
        header.createCell(1).setCellValue("Narration");
        header.createCell(2).setCellValue("Reference No");
        header.createCell(3).setCellValue("Debit");
        header.createCell(4).setCellValue("Credit");
        header.createCell(5).setCellValue("Balance");
        Row row = sheet.createRow(1);
        var dateStyle = workbook.createCellStyle();
        dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/MM/yyyy"));
        var dateCell = row.createCell(0);
        dateCell.setCellValue(java.sql.Date.valueOf("2026-07-18"));
        dateCell.setCellStyle(dateStyle);
        row.createCell(1).setCellValue("UPI-SWIGGY-abc@upi");
        row.createCell(2).setCellValue("000123456789");
        if (formulaDebit) {
            row.createCell(3).setCellFormula("400+50");
        } else {
            row.createCell(3).setCellValue(450.00);
        }
        row.createCell(5).setCellValue(12550.00);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        workbook.write(output);
        workbook.close();
        return output.toByteArray();
    }
}
