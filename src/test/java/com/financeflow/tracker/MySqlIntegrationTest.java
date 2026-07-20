package com.financeflow.tracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.audit.domain.SecurityAuditEventRepository;
import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.web.EmailNormalizer;
import com.financeflow.tracker.expense.api.ExpenseDtos.CreateExpenseRequest;
import com.financeflow.tracker.expense.api.ExpenseDtos.ExpenseResponse;
import com.financeflow.tracker.expense.api.ExpenseDtos.UpdateExpenseRequest;
import com.financeflow.tracker.expense.application.ExpenseService;
import com.financeflow.tracker.expense.domain.ExpenseRepository;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsResponse;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.financial.domain.FinancialSettings;
import com.financeflow.tracker.financial.domain.FinancialSettingsRepository;
import com.financeflow.tracker.notification.application.EmailOutboxService;
import com.financeflow.tracker.notification.application.OutboxProcessor;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import com.financeflow.tracker.notification.domain.OutboxStatus;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import com.financeflow.tracker.reporting.api.ReportDtos.MonthlyReportResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.WeeklyReportResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.YearlyCalendarResponse;
import com.financeflow.tracker.reporting.application.ReportService;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository;
import com.financeflow.tracker.security.AppUserPrincipal;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "app.demo.enabled=false",
        "app.outbox.fixed-delay-ms=3600000",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.locations=classpath:db/migration/mysql",
        "spring.session.jdbc.initialize-schema=never",
        "spring.session.jdbc.table-name=SPRING_SESSION"
})
class MySqlIntegrationTest {
    private static final String PASSWORD = "ExpenseFlow9!";

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
            .withDatabaseName("finance_flow")
            .withUsername("finance_owner")
            .withPassword("finance_owner_dev")
            .withCopyFileToContainer(
                    MountableFile.forClasspathResource("db/test/mysql/00-test-users.sql"),
                    "/docker-entrypoint-initdb.d/00-test-users.sql")
            .withCommand(
                    "--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_0900_ai_ci",
                    "--default-time-zone=+00:00",
                    "--sql-mode=STRICT_TRANS_TABLES,ONLY_FULL_GROUP_BY,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION"
            );

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MySqlIntegrationTest::jdbcUrl);
        registry.add("spring.datasource.username", () -> "finance_app");
        registry.add("spring.datasource.password", () -> "finance_app_dev");
        registry.add("spring.flyway.user", () -> "finance_owner");
        registry.add("spring.flyway.password", () -> "finance_owner_dev");
    }

    private static String jdbcUrl() {
        String url = MYSQL.getJdbcUrl();
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + "allowPublicKeyRetrieval=true&serverTimezone=UTC";
    }

    @Autowired ApplicationContext applicationContext;
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired NamedParameterJdbcTemplate namedJdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AppUserRepository users;
    @Autowired FinancialSettingsRepository settingsRepository;
    @Autowired FinancialPlanService financialPlans;
    @Autowired ExpenseCategoryRepository categories;
    @Autowired PaymentMethodRepository paymentMethods;
    @Autowired ExpenseRepository expenses;
    @Autowired ExpenseService expenseService;
    @Autowired ReportService reports;
    @Autowired ReportQueryRepository reportQueries;
    @Autowired SecurityAuditService audit;
    @Autowired SecurityAuditEventRepository auditEvents;
    @Autowired EmailOutboxService outbox;
    @Autowired OutboxProcessor outboxProcessor;
    @Autowired OutboxEventRepository outboxEvents;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void contextStartsMigrationsCompleteAndExpectedTablesExist() {
        assertThat(applicationContext).isNotNull();
        Integer successfulMigrations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1", Integer.class);
        assertThat(successfulMigrations).isEqualTo(4);

        List<String> tables = jdbcTemplate.queryForList("SHOW TABLES", String.class);
        assertThat(tables).containsAll(Set.of(
                "app_user",
                "user_role",
                "user_token",
                "user_financial_setting",
                "annual_financial_plan",
                "expense_category",
                "payment_method",
                "expense",
                "security_audit_event",
                "outbox_event",
                "user_notification_preference",
                "notification_delivery",
                "SPRING_SESSION",
                "SPRING_SESSION_ATTRIBUTES",
                "statement_import_batch",
                "statement_import_row",
                "imported_transaction",
                "merchant_category_rule",
                "flyway_schema_history"
        ));
    }

    @Test
    void uuidValuesPersistAndLoadThroughJpaAndNamedJdbcTemplate() {
        UserBundle bundle = createUserBundle("uuid");

        ExpenseCategory reloaded = categories.findByIdAndUserId(bundle.category().getId(), bundle.user().getId())
                .orElseThrow();
        assertThat(reloaded.getId()).isEqualTo(bundle.category().getId());

        String storedId = namedJdbc.queryForObject(
                "SELECT id FROM expense_category WHERE id = :id",
                new MapSqlParameterSource("id", bundle.category().getId().toString()),
                String.class
        );
        assertThat(UUID.fromString(storedId)).isEqualTo(bundle.category().getId());
    }

    @Test
    void registrationCreatesUserDefaultSetupAuditAndOutbox() throws Exception {
        String email = email("register");

        mockMvc.perform(post("/api/v1/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "displayName": "Registered User",
                                  "password": "%s"
                                }
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isAccepted());

        AppUser user = users.findByEmailNormalized(EmailNormalizer.normalize(email)).orElseThrow();
        assertThat(settingsRepository.findById(user.getId())).isPresent();
        assertThat(categories.countByUserId(user.getId())).isEqualTo(5);
        assertThat(paymentMethods.countByUserId(user.getId())).isEqualTo(5);
        assertThat(auditEvents.findAllByActorUserIdOrderByCreatedAtDesc(
                user.getId(), org.springframework.data.domain.PageRequest.of(0, 10))).isNotEmpty();
        assertThat(outboxEvents.findAll()).anyMatch(event -> event.getEventType().equals(EmailOutboxService.VERIFICATION));
    }

    @Test
    void loginCreatesSessionAttributesAndLogoutInvalidatesSession() throws Exception {
        UserBundle bundle = createUserBundle("session");

        MvcResult login = login(bundle.user().getEmail());
        String sessionId = login.getRequest().getSession(false).getId();

        Integer sessionCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION WHERE SESSION_ID = ?", Integer.class, sessionId);
        Integer attributeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION_ATTRIBUTES", Integer.class);
        assertThat(sessionCount).isEqualTo(1);
        assertThat(attributeCount).isPositive();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .with(csrf())
                        .session((org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false)))
                .andExpect(status().isNoContent());

        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION WHERE SESSION_ID = ?", Integer.class, sessionId);
        assertThat(remaining).isZero();
    }

    @Test
    void bankStatementPreviewCommitDedupAndReportingWork() throws Exception {
        UserBundle bundle = createUserBundle("statement-import");
        MvcResult login = login(bundle.user().getEmail());
        org.springframework.mock.web.MockHttpSession session =
                (org.springframework.mock.web.MockHttpSession) login.getRequest().getSession(false);

        MvcResult previewResult = mockMvc.perform(multipart("/api/v1/imports/bank-statements/preview")
                        .file(statementFile("valid_statement.csv"))
                        .file(mappingPart())
                        .param("accountLabel", "Primary HDFC")
                        .with(csrf())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalRows").value(5))
                .andExpect(jsonPath("$.summary.selectedRows").value(3))
                .andReturn();
        JsonNode preview = objectMapper.readTree(previewResult.getResponse().getContentAsString());
        String importId = preview.get("importId").asText();

        assertThat(expenses.findAllByUserIdAndDeletedAtIsNullOrderByExpenseDateDescCreatedAtDesc(bundle.user().getId()))
                .isEmpty();

        mockMvc.perform(post("/api/v1/imports/{importId}/commit", importId)
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "createMerchantRules": true }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canonicalTransactionsCreated").value(3))
                .andExpect(jsonPath("$.createdExpenses").value(3));

        authenticate(bundle.user());
        assertThat(reports.monthly(2026, 7).totalOutflow()).isEqualByComparingTo("1329.00");

        MvcResult duplicatePreview = mockMvc.perform(multipart("/api/v1/imports/bank-statements/preview")
                        .file(statementFile("valid_statement.csv"))
                        .file(mappingPart())
                        .param("accountLabel", "Primary HDFC")
                        .with(csrf())
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.duplicateRows").value(3))
                .andReturn();
        String duplicateImportId = objectMapper.readTree(duplicatePreview.getResponse().getContentAsString())
                .get("importId").asText();
        mockMvc.perform(post("/api/v1/imports/{importId}/commit", duplicateImportId)
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdExpenses").value(0));
    }

    @Test
    void bankStatementImportAccessAndReferenceOwnershipAreScoped() throws Exception {
        UserBundle userA = createUserBundle("import-a");
        UserBundle userB = createUserBundle("import-b");
        MvcResult aLogin = login(userA.user().getEmail());
        MvcResult bLogin = login(userB.user().getEmail());
        org.springframework.mock.web.MockHttpSession aSession =
                (org.springframework.mock.web.MockHttpSession) aLogin.getRequest().getSession(false);
        org.springframework.mock.web.MockHttpSession bSession =
                (org.springframework.mock.web.MockHttpSession) bLogin.getRequest().getSession(false);

        mockMvc.perform(multipart("/api/v1/imports/bank-statements/inspect")
                        .file(statementFile("valid_statement.csv"))
                        .with(csrf()))
                .andExpect(status().isUnauthorized());

        MvcResult bPreviewResult = mockMvc.perform(multipart("/api/v1/imports/bank-statements/preview")
                        .file(statementFile("valid_statement.csv"))
                        .file(mappingPart())
                        .param("accountLabel", "B Account")
                        .with(csrf())
                        .session(bSession))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode bPreview = objectMapper.readTree(bPreviewResult.getResponse().getContentAsString());
        String importId = bPreview.get("importId").asText();
        String rowId = bPreview.at("/rows/content/0/id").asText();
        long rowVersion = bPreview.at("/rows/content/0/version").asLong();

        mockMvc.perform(get("/api/v1/imports/{importId}", importId).session(aSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/imports/{importId}/rows", importId).session(aSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/imports/{importId}/commit", importId)
                        .with(csrf())
                        .session(aSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/imports/{importId}/rows/{rowId}", importId, rowId)
                        .with(csrf())
                        .session(bSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "includeInCommit": true,
                                  "confirmedCategoryId": "%s",
                                  "confirmedPaymentMethodId": "%s",
                                  "version": %d
                                }
                                """.formatted(userA.category().getId(), userB.paymentMethod().getId(), rowVersion)))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/imports/{importId}/rows/{rowId}", importId, rowId)
                        .with(csrf())
                        .session(bSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "includeInCommit": true,
                                  "confirmedCategoryId": "%s",
                                  "confirmedPaymentMethodId": "%s",
                                  "version": %d
                                }
                                """.formatted(userB.category().getId(), userA.paymentMethod().getId(), rowVersion)))
                .andExpect(status().isNotFound());
    }

    @Test
    void expenseCrudOptimisticLockingAndIdempotencyWork() {
        UserBundle bundle = createUserBundle("crud");
        authenticate(bundle.user());

        CreateExpenseRequest request = createExpenseRequest(bundle, "Groceries", "25.50");
        ExpenseResponse created = expenseService.create(request, "same-request");
        ExpenseResponse duplicate = expenseService.create(request, "same-request");
        assertThat(duplicate.id()).isEqualTo(created.id());
        assertThat(countExpensesWithKey(bundle.user().getId(), "same-request")).isEqualTo(1);

        ExpenseResponse loaded = expenseService.get(created.id());
        assertThat(loaded.description()).isEqualTo("Groceries");

        ExpenseResponse updated = expenseService.update(created.id(), new UpdateExpenseRequest(
                LocalDate.of(2026, 6, 2),
                "Groceries updated",
                bundle.category().getId(),
                bundle.paymentMethod().getId(),
                new BigDecimal("30.00"),
                "updated",
                loaded.version()
        ));
        assertThat(updated.version()).isGreaterThan(loaded.version());

        assertThatThrownBy(() -> expenseService.update(created.id(), new UpdateExpenseRequest(
                LocalDate.of(2026, 6, 3),
                "Stale update",
                bundle.category().getId(),
                bundle.paymentMethod().getId(),
                new BigDecimal("31.00"),
                null,
                loaded.version()
        ))).isInstanceOf(ApiException.class)
                .hasMessageContaining("changed");

        expenseService.delete(created.id());
        assertThatThrownBy(() -> expenseService.get(created.id()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Expense was not found");
    }

    @Test
    void compositeTenantForeignKeysRejectCrossUserReferences() {
        UserBundle userA = createUserBundle("fk-a");
        UserBundle userB = createUserBundle("fk-b");

        assertThatThrownBy(() -> insertExpenseDirectly(
                userA.user().getId(), userB.category().getId(), userA.paymentMethod().getId(), "bad-category"))
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> insertExpenseDirectly(
                userA.user().getId(), userA.category().getId(), userB.paymentMethod().getId(), "bad-payment"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void crossUserExpenseAccessAndAssignmentsAreDenied() {
        UserBundle userA = createUserBundle("isolation-a");
        UserBundle userB = createUserBundle("isolation-b");
        authenticate(userB.user());
        ExpenseResponse bExpense = expenseService.create(createExpenseRequest(userB, "B expense", "10.00"), null);

        authenticate(userA.user());
        assertThatThrownBy(() -> expenseService.get(bExpense.id()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Expense was not found");
        assertThatThrownBy(() -> expenseService.update(bExpense.id(), new UpdateExpenseRequest(
                LocalDate.of(2026, 6, 2),
                "Cross update",
                userA.category().getId(),
                userA.paymentMethod().getId(),
                new BigDecimal("12.00"),
                null,
                bExpense.version()
        ))).isInstanceOf(ApiException.class)
                .hasMessageContaining("Expense was not found");
        assertThatThrownBy(() -> expenseService.delete(bExpense.id()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Expense was not found");
        assertThatThrownBy(() -> expenseService.create(new CreateExpenseRequest(
                LocalDate.of(2026, 6, 4),
                "Cross category",
                userB.category().getId(),
                userA.paymentMethod().getId(),
                new BigDecimal("15.00"),
                null
        ), null)).isInstanceOf(ApiException.class)
                .hasMessageContaining("Category was not found");
        assertThatThrownBy(() -> expenseService.create(new CreateExpenseRequest(
                LocalDate.of(2026, 6, 4),
                "Cross payment",
                userA.category().getId(),
                userB.paymentMethod().getId(),
                new BigDecimal("15.00"),
                null
        ), null)).isInstanceOf(ApiException.class)
                .hasMessageContaining("Payment method was not found");
    }

    @Test
    void crossUserFinancialSettingsSessionsAndAuditAreScoped() throws Exception {
        UserBundle userA = createUserBundle("scope-a");
        UserBundle userB = createUserBundle("scope-b");
        FinancialSettings bSettings = settingsRepository.findById(userB.user().getId()).orElseThrow();
        bSettings.update(2026, new BigDecimal("99999.00"), BigDecimal.TEN,
                new BigDecimal("50"), new BigDecimal("30"), new BigDecimal("20"),
                new BigDecimal("2000.00"), "INR", "Asia/Kolkata");
        settingsRepository.saveAndFlush(bSettings);

        authenticate(userA.user());
        FinancialSettingsResponse aSettings = financialPlans.getSettings();
        assertThat(aSettings.baseMonthlyIncome()).isNotEqualByComparingTo("99999.00");

        MvcResult aLogin = login(userA.user().getEmail());
        MvcResult bLogin = login(userB.user().getEmail());
        String bSessionId = bLogin.getRequest().getSession(false).getId();
        mockMvc.perform(delete("/api/v1/auth/sessions/{sessionId}", bSessionId)
                        .with(csrf())
                        .session((org.springframework.mock.web.MockHttpSession) aLogin.getRequest().getSession(false)))
                .andExpect(status().isNotFound());

        audit.record(userB.user().getId(), "B_ONLY_EVENT", AuditResult.SUCCESS, null,
                "USER", userB.user().getId().toString(), Map.of());
        mockMvc.perform(get("/api/v1/security/events")
                        .session((org.springframework.mock.web.MockHttpSession) aLogin.getRequest().getSession(false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.eventType == 'B_ONLY_EVENT')]").isEmpty());
    }

    @Test
    void reportingMethodsUseMysqlSqlAndPreserveWorkbookBaseline() {
        UserBundle bundle = createUserBundle("reporting");
        authenticate(bundle.user());
        expenseService.create(createExpenseRequest(bundle, "Provision store", "28.00"), "demo-provision");
        expenseService.create(createExpenseRequest(bundle, "Water", "10.00"), "demo-water");
        expenseService.create(createExpenseRequest(bundle, "Ankur transfer", "1000.00"), "demo-transfer");

        MonthlyReportResponse monthly = reports.monthly(2026, 6);
        assertThat(monthly.monthlyIncome()).isEqualByComparingTo("45800.00");
        assertThat(monthly.totalOutflow()).isEqualByComparingTo("1038.00");
        assertThat(monthly.remaining()).isEqualByComparingTo("44762.00");
        assertThat(monthly.transactionCount()).isEqualTo(3);
        assertThat(monthly.budget())
                .anySatisfy(line -> {
                    assertThat(line.bucket()).isEqualTo(BudgetBucket.NEED);
                    assertThat(line.budget()).isEqualByComparingTo("22900.00");
                })
                .anySatisfy(line -> {
                    assertThat(line.bucket()).isEqualTo(BudgetBucket.WANT);
                    assertThat(line.budget()).isEqualByComparingTo("13740.00");
                })
                .anySatisfy(line -> {
                    assertThat(line.bucket()).isEqualTo(BudgetBucket.SAVING);
                    assertThat(line.budget()).isEqualByComparingTo("9160.00");
                });

        WeeklyReportResponse weekly = reports.weekly(
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 7, 1), null, null);
        assertThat(weekly.weeks().getFirst().weekStart()).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(weekly.weeks().getFirst().spent()).isEqualByComparingTo("1038.00");
        assertThat(weekly.weeks().getFirst().ratioPercent().setScale(0, RoundingMode.HALF_UP))
                .isEqualByComparingTo("52");

        YearlyCalendarResponse calendar = reports.yearlyCalendar(2026);
        assertThat(calendar.days()).hasSize(365);
        assertThat(calendar.days()).anySatisfy(day -> {
            assertThat(day.date()).isEqualTo(LocalDate.of(2026, 6, 1));
            assertThat(day.spent()).isEqualByComparingTo("1038.00");
            assertThat(day.saved()).isEqualByComparingTo("0.00");
            assertThat(day.transactionCount()).isEqualTo(3);
        });

        assertThat(reports.dashboard(2026, 6).categories()).isNotEmpty();
        assertThat(reports.categorySummary(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 7, 1)).categories())
                .anySatisfy(category -> assertThat(category.amount()).isEqualByComparingTo("1038.00"));
        assertThat(reportQueries.recent(bundle.user().getId(), LocalDate.of(2026, 6, 1),
                LocalDate.of(2026, 7, 1), 5)).hasSize(3);
    }

    @Test
    void auditEventsAndOutboxEventsAreStoredAndOutboxCanProcess() {
        UserBundle bundle = createUserBundle("audit-outbox");

        audit.record(bundle.user().getId(), "TEST_EVENT", AuditResult.SUCCESS, null,
                "USER", bundle.user().getId().toString(), Map.of("ok", true));
        assertThat(auditEvents.findAllByActorUserIdOrderByCreatedAtDesc(
                bundle.user().getId(), org.springframework.data.domain.PageRequest.of(0, 10)))
                .anySatisfy(event -> assertThat(event.getEventType()).isEqualTo("TEST_EVENT"));

        String email = email("outbox");
        outbox.enqueueVerification(email, "Outbox User", "https://example.test/verify");
        outboxProcessor.process();

        assertThat(outboxEvents.findAll()).anySatisfy(event -> {
            assertThat(event.getPayloadJson()).contains(email);
            assertThat(event.getStatus()).isEqualTo(OutboxStatus.SENT);
            assertThat(event.getProcessedAt()).isNotNull();
        });
    }

    @Test
    void runtimeUserCanPerformDmlButCannotCreateTables() {
        UserBundle bundle = createUserBundle("privilege");
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_user WHERE id = ?", Integer.class, bundle.user().getId().toString());
        assertThat(count).isEqualTo(1);

        assertThatThrownBy(() -> jdbcTemplate.execute("CREATE TABLE runtime_privilege_probe (id INT PRIMARY KEY)"))
                .isInstanceOf(DataAccessException.class);
    }

    private MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private UserBundle createUserBundle(String prefix) {
        AppUser user = createActiveUser(email(prefix));
        financialPlans.createWorkbookDefaults(user.getId());
        ExpenseCategory category = categories.saveAndFlush(ExpenseCategory.create(
                user.getId(), "Life Infrastructure", BudgetBucket.NEED, "#5CA786", "home", 10));
        PaymentMethod paymentMethod = paymentMethods.saveAndFlush(PaymentMethod.create(
                user.getId(), "UPI", PaymentMethodType.UPI, 10));
        return new UserBundle(user, category, paymentMethod);
    }

    private AppUser createActiveUser(String email) {
        AppUser user = AppUser.pending(email, EmailNormalizer.normalize(email),
                passwordEncoder.encode(PASSWORD), "Test User");
        user.verifyEmail();
        return users.saveAndFlush(user);
    }

    private void authenticate(AppUser user) {
        AppUserPrincipal principal = AppUserPrincipal.from(user);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities()));
    }

    private CreateExpenseRequest createExpenseRequest(UserBundle bundle, String description, String amount) {
        return new CreateExpenseRequest(
                LocalDate.of(2026, 6, 1),
                description,
                bundle.category().getId(),
                bundle.paymentMethod().getId(),
                new BigDecimal(amount),
                null
        );
    }

    private int countExpensesWithKey(UUID userId, String key) {
        return namedJdbc.queryForObject(
                "SELECT COUNT(*) FROM expense WHERE user_id = :userId AND client_request_id = :clientRequestId",
                new MapSqlParameterSource()
                        .addValue("userId", userId.toString())
                        .addValue("clientRequestId", key),
                Integer.class
        );
    }

    private MockMultipartFile statementFile(String name) throws Exception {
        return new MockMultipartFile("file", name, "text/csv",
                new ClassPathResource("statement-import/" + name).getContentAsByteArray());
    }

    private MockMultipartFile mappingPart() {
        return new MockMultipartFile("mapping", "mapping.json", MediaType.APPLICATION_JSON_VALUE,
                """
                {
                  "transactionDateColumn": "Transaction Date",
                  "narrationColumn": "Narration",
                  "referenceNumberColumn": "Reference No",
                  "debitAmountColumn": "Debit",
                  "creditAmountColumn": "Credit",
                  "balanceColumn": "Balance",
                  "accountLabel": "Primary HDFC",
                  "currencyCode": "INR",
                  "decimalSeparator": ".",
                  "thousandsSeparator": ",",
                  "negativeAmountMeansDebit": false
                }
                """.getBytes(StandardCharsets.UTF_8));
    }

    private void insertExpenseDirectly(UUID userId, UUID categoryId, UUID paymentMethodId, String requestId) {
        namedJdbc.update("""
                INSERT INTO expense (
                    id, user_id, expense_date, description, category_id, payment_method_id,
                    bucket_snapshot, amount, currency_code, source, client_request_id,
                    created_at, updated_at, version
                ) VALUES (
                    :id, :userId, :expenseDate, :description, :categoryId, :paymentMethodId,
                    'NEED', 10.00, 'INR', 'WEB', :clientRequestId,
                    CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6), 0
                )
                """,
                new MapSqlParameterSource()
                        .addValue("id", UUID.randomUUID().toString())
                        .addValue("userId", userId.toString())
                        .addValue("expenseDate", LocalDate.of(2026, 6, 1))
                        .addValue("description", "Cross user direct insert")
                        .addValue("categoryId", categoryId.toString())
                        .addValue("paymentMethodId", paymentMethodId.toString())
                        .addValue("clientRequestId", requestId));
    }

    private String email(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.test";
    }

    private record UserBundle(AppUser user, ExpenseCategory category, PaymentMethod paymentMethod) {}

    @TestConfiguration
    static class MailTestConfiguration {
        @Bean
        @Primary
        JavaMailSender javaMailSender() {
            return Mockito.mock(JavaMailSender.class);
        }
    }
}
