package com.financeflow.tracker.reporting.infrastructure;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.reporting.api.ReportDtos.CalendarDay;
import com.financeflow.tracker.reporting.api.ReportDtos.CategorySpend;
import com.financeflow.tracker.reporting.api.ReportDtos.DailySpend;
import com.financeflow.tracker.reporting.api.ReportDtos.RecentExpense;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public class ReportQueryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ReportQueryRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Totals totals(UUID userId, LocalDate from, LocalDate toExclusive) {
        String sql = """
                SELECT
                    COALESCE(SUM(CASE WHEN bucket_snapshot = 'NEED' THEN amount ELSE 0 END), 0) AS need_total,
                    COALESCE(SUM(CASE WHEN bucket_snapshot = 'WANT' THEN amount ELSE 0 END), 0) AS want_total,
                    COALESCE(SUM(CASE WHEN bucket_snapshot = 'SAVING' THEN amount ELSE 0 END), 0) AS saving_total,
                    COUNT(*) AS transaction_count
                FROM expense
                WHERE user_id = :userId
                  AND deleted_at IS NULL
                  AND expense_date >= :from
                  AND expense_date < :to
                """;
        return jdbc.queryForObject(sql, rangeParams(userId, from, toExclusive), (rs, rowNum) -> new Totals(
                rs.getBigDecimal("need_total"), rs.getBigDecimal("want_total"),
                rs.getBigDecimal("saving_total"), rs.getLong("transaction_count")));
    }

    public List<CategorySpend> categorySpend(UUID userId, LocalDate from, LocalDate toExclusive) {
        String sql = """
                SELECT c.id, c.name, c.color, c.budget_bucket,
                       COALESCE(SUM(e.amount), 0) AS total
                FROM expense_category c
                LEFT JOIN expense e
                  ON e.user_id = c.user_id
                 AND e.category_id = c.id
                 AND e.deleted_at IS NULL
                 AND e.expense_date >= :from
                 AND e.expense_date < :to
                WHERE c.user_id = :userId
                  AND (c.active = true OR e.id IS NOT NULL)
                GROUP BY c.id, c.name, c.color, c.budget_bucket, c.sort_order
                ORDER BY c.sort_order, c.name
                """;
        return jdbc.query(sql, rangeParams(userId, from, toExclusive), (rs, rowNum) -> new CategorySpend(
                uuid(rs.getString("id")), rs.getString("name"), rs.getString("color"),
                BudgetBucket.valueOf(rs.getString("budget_bucket")), rs.getBigDecimal("total")));
    }

    public List<RecentExpense> recent(UUID userId, LocalDate from, LocalDate toExclusive, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        String sql = """
                SELECT e.id, e.expense_date, e.description, e.amount, e.currency_code, e.bucket_snapshot,
                       c.name AS category_name, c.color AS category_color,
                       p.name AS payment_name
                FROM expense e
                JOIN expense_category c ON c.user_id = e.user_id AND c.id = e.category_id
                JOIN payment_method p ON p.user_id = e.user_id AND p.id = e.payment_method_id
                WHERE e.user_id = :userId
                  AND e.deleted_at IS NULL
                  AND e.expense_date >= :from
                  AND e.expense_date < :to
                ORDER BY e.expense_date DESC, e.created_at DESC
                LIMIT :limit
                """;
        MapSqlParameterSource params = rangeParams(userId, from, toExclusive).addValue("limit", safeLimit);
        return jdbc.query(sql, params, (rs, rowNum) -> new RecentExpense(
                uuid(rs.getString("id")), rs.getObject("expense_date", LocalDate.class),
                rs.getString("description"), rs.getString("category_name"), rs.getString("category_color"),
                rs.getString("payment_name"), BudgetBucket.valueOf(rs.getString("bucket_snapshot")),
                rs.getBigDecimal("amount"), rs.getString("currency_code")));
    }

    public List<DailySpend> daily(UUID userId, LocalDate from, LocalDate toExclusive) {
        String sql = """
                SELECT expense_date, COALESCE(SUM(amount), 0) AS total
                FROM expense
                WHERE user_id = :userId
                  AND deleted_at IS NULL
                  AND expense_date >= :from
                  AND expense_date < :to
                GROUP BY expense_date
                ORDER BY expense_date
                """;
        return jdbc.query(sql, rangeParams(userId, from, toExclusive), (rs, rowNum) ->
                new DailySpend(rs.getObject("expense_date", LocalDate.class), rs.getBigDecimal("total")));
    }

    public List<WeeklyRow> weekly(UUID userId, LocalDate from, LocalDate toExclusive,
                                  UUID categoryId, UUID paymentMethodId) {
        StringBuilder sql = new StringBuilder("""
                SELECT DATE(DATE_SUB(expense_date, INTERVAL WEEKDAY(expense_date) DAY)) AS week_start,
                       COALESCE(SUM(amount), 0) AS total
                FROM expense
                WHERE user_id = :userId
                  AND deleted_at IS NULL
                  AND expense_date >= :from
                  AND expense_date < :to
                """);
        MapSqlParameterSource params = rangeParams(userId, from, toExclusive);
        if (categoryId != null) {
            sql.append(" AND category_id = :categoryId\n");
            params.addValue("categoryId", categoryId.toString());
        }
        if (paymentMethodId != null) {
            sql.append(" AND payment_method_id = :paymentMethodId\n");
            params.addValue("paymentMethodId", paymentMethodId.toString());
        }
        sql.append(" GROUP BY DATE(DATE_SUB(expense_date, INTERVAL WEEKDAY(expense_date) DAY)) ORDER BY week_start");
        return jdbc.query(sql.toString(), params, (rs, rowNum) -> new WeeklyRow(
                rs.getObject("week_start", LocalDate.class), rs.getBigDecimal("total")));
    }

    public List<CalendarDay> calendar(UUID userId, LocalDate from, LocalDate toExclusive) {
        String sql = """
                SELECT expense_date,
                       COALESCE(SUM(CASE WHEN bucket_snapshot <> 'SAVING' THEN amount ELSE 0 END), 0) AS spent,
                       COALESCE(SUM(CASE WHEN bucket_snapshot = 'SAVING' THEN amount ELSE 0 END), 0) AS saved,
                       COUNT(*) AS transaction_count
                FROM expense
                WHERE user_id = :userId
                  AND deleted_at IS NULL
                  AND expense_date >= :from
                  AND expense_date < :to
                GROUP BY expense_date
                ORDER BY expense_date
                """;
        return jdbc.query(sql, rangeParams(userId, from, toExclusive), (rs, rowNum) -> new CalendarDay(
                rs.getObject("expense_date", LocalDate.class), rs.getBigDecimal("spent"),
                rs.getBigDecimal("saved"), rs.getLong("transaction_count")));
    }

    private MapSqlParameterSource rangeParams(UUID userId, LocalDate from, LocalDate toExclusive) {
        return new MapSqlParameterSource()
                .addValue("userId", userId.toString())
                .addValue("from", from)
                .addValue("to", toExclusive);
    }

    private UUID uuid(String value) {
        return UUID.fromString(value);
    }

    public record Totals(BigDecimal need, BigDecimal want, BigDecimal saving, long transactionCount) {
        public BigDecimal outflow() { return need.add(want).add(saving); }
        public BigDecimal spent() { return need.add(want); }
    }

    public record WeeklyRow(LocalDate weekStart, BigDecimal total) {}
}
