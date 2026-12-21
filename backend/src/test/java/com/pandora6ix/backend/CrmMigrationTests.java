package com.pandora6ix.backend;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CrmMigrationTests {
    @TempDir Path temp;

    @Test
    void migratesAnExistingV17CopyWithoutChangingLegacyData() {
        var dataSource = new DriverManagerDataSource("jdbc:h2:file:" + temp.resolve("fixture"), "sa", "");
        // Recreate the historical V17 file even when newer base migrations exist.
        var baseline = Flyway.configure().dataSource(dataSource).target("17").load();
        assertEquals(17, baseline.migrate().migrationsExecuted);
        var jdbc = new JdbcTemplate(dataSource);
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME LIKE 'CRM_%'
                """, Integer.class));
        jdbc.update("""
                INSERT INTO enterprise (id,login_domain,name,business_timezone) VALUES
                    ('fixture-company','fixture-domain','Existing company','Asia/Taipei')
                """);
        jdbc.update("""
                INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name)
                VALUES ('fixture-user','fixture-company','employee','unused-fixture','Existing employee')
                """);
        jdbc.update("""
                INSERT INTO enterprise_tag(id,enterprise_id,name,color_hex,creator_user_id)
                VALUES ('fixture-tag','fixture-company','Existing tag','#1177AA','fixture-user')
                """);

        var crm = Flyway.configure().dataSource(dataSource)
                .locations("classpath:db/migration", "classpath:db/crm").load();
        var previous = Flyway.configure().dataSource(dataSource)
                .locations("classpath:db/migration", "classpath:db/crm").target("21").load();
        assertEquals(4, previous.migrate().migrationsExecuted);
        jdbc.update("""
                INSERT INTO crm_employment_contract(id,enterprise_id,employee_user_id,title,start_date,end_date)
                VALUES ('fixture-contract','fixture-company','fixture-user','Existing contract','2026-01-01','2026-12-31')
                """);
        assertEquals(3, crm.migrate().migrationsExecuted);
        assertEquals(0, crm.migrate().migrationsExecuted);
        assertEquals("24", crm.info().current().getVersion().getVersion());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM personal_daily_item", Integer.class));
        assertEquals("fixture-user", jdbc.queryForObject(
                "SELECT employee_user_id FROM crm_employment_contract WHERE id='fixture-contract'", String.class));
        assertEquals("Existing contract", jdbc.queryForObject(
                "SELECT title FROM crm_employment_contract WHERE id='fixture-contract'", String.class));
        assertNull(jdbc.queryForObject(
                "SELECT monthly_salary FROM crm_employment_contract WHERE id='fixture-contract'", java.math.BigDecimal.class));
        var confirmedPay = new java.math.BigDecimal("5000.25");
        jdbc.update("UPDATE crm_employment_contract SET monthly_salary=? WHERE id='fixture-contract'", confirmedPay);
        assertEquals(confirmedPay, jdbc.queryForObject(
                "SELECT monthly_salary FROM crm_employment_contract WHERE id='fixture-contract'", java.math.BigDecimal.class));
        jdbc.update("""
                INSERT INTO crm_employment_contract(id,enterprise_id,signer_name,title,start_date,end_date,duties)
                VALUES ('unlinked-contract','fixture-company','Fixture signer','Signed before account',
                    '2026-01-01','2026-12-31','Prepare reports')
                """);
        assertNull(jdbc.queryForObject(
                "SELECT employee_user_id FROM crm_employment_contract WHERE id='unlinked-contract'", String.class));
        assertEquals("Existing company", jdbc.queryForObject("SELECT name FROM enterprise", String.class));
        assertEquals("Existing employee", jdbc.queryForObject("SELECT display_name FROM app_user", String.class));
        assertEquals("Existing tag", jdbc.queryForObject("SELECT name FROM enterprise_tag", String.class));
        assertEquals(7, jdbc.queryForObject("""
                SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME LIKE 'CRM_%'
                """, Integer.class));
    }
}
