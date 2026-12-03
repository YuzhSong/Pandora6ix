package com.pandora6ix.backend;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CrmCustomerMigrationTests {
    @TempDir Path directory;

    @Test
    void upgradesVersion17AndEnforcesCustomerIdentityPerEnterpriseAndSource() throws Exception {
        String url = "jdbc:h2:file:" + directory.resolve("crm").toAbsolutePath() + ";DB_CLOSE_ON_EXIT=FALSE";
        Flyway.configure().locations("classpath:db/migration", "classpath:db/app").dataSource(url, "sa", "").target("17").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO enterprise(id,login_domain,name) VALUES ('one','crm-one','Existing company'),('two','crm-two','Other company')");
            sql.executeUpdate("INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name) VALUES ('user','one','existing','fixture','Existing employee')");
        }

        Flyway crm = Flyway.configure().locations("classpath:db/migration", "classpath:db/app").dataSource(url, "sa", "").target("18").load();
        assertEquals(1, crm.migrate().migrationsExecuted);
        assertEquals(0, crm.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            try (var user = sql.executeQuery("SELECT display_name FROM app_user WHERE id='user' AND enterprise_id='one'")) {
                assertTrue(user.next());
                assertEquals("Existing employee", user.getString("display_name"));
            }

            String insert = "INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id) VALUES ";
            assertEquals(3, sql.executeUpdate(insert + "('a','one','First','PERSONAL','MALL','C-01'),"
                    + "('b','two','Second','ENTERPRISE','MALL','C-01'),('c','one','Third','PERSONAL','OFFLINE','C-01')"));
            var duplicate = assertThrows(SQLException.class,
                    () -> sql.executeUpdate(insert + "('d','one','Duplicate','PERSONAL','MALL','C-01')"));
            assertEquals("23505", duplicate.getSQLState());
        }

        Flyway app = Flyway.configure().locations("classpath:db/migration", "classpath:db/app").dataSource(url, "sa", "").target("19").load();
        assertEquals(1, app.migrate().migrationsExecuted);
        assertEquals(0, app.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            try (var customer = sql.executeQuery("SELECT name,version FROM crm_customer WHERE id='a'")) {
                assertTrue(customer.next());
                assertEquals("First", customer.getString("name"));
                assertEquals(0, customer.getLong("version"));
            }
            assertThrows(SQLException.class, () -> sql.executeUpdate(
                    "INSERT INTO crm_customer_activity(id,enterprise_id,customer_id,activity_type,title,occurred_on) VALUES ('activity','two','a','VISIT','Incorrect company',CURRENT_DATE)"));
        }
        Flyway details = Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/migration", "classpath:db/app").target("20").load();
        assertEquals(1, details.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement();
             var customer = sql.executeQuery("SELECT name,contact_name,membership_number FROM crm_customer WHERE id='a'")) {
            assertTrue(customer.next());
            assertEquals("First", customer.getString("name"));
            assertNull(customer.getString("contact_name"));
            assertNull(customer.getString("membership_number"));
        }
        Flyway departments = Flyway.configure().dataSource(url, "sa", "").locations("classpath:db/migration", "classpath:db/app").target("21").load();
        assertEquals(1, departments.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            try (var customer = sql.executeQuery("SELECT department_id FROM crm_customer WHERE id='a'")) {
                assertTrue(customer.next());
                assertNull(customer.getString("department_id"));
            }
            sql.executeUpdate("INSERT INTO org_unit(id,enterprise_id,name,kind) VALUES ('dept','one','Department','DEPARTMENT')");
            sql.executeUpdate("UPDATE crm_customer SET department_id='dept' WHERE id='a'");
            sql.executeUpdate("DELETE FROM org_unit WHERE id='dept'");
            try (var customer = sql.executeQuery("SELECT name,department_id FROM crm_customer WHERE id='a'")) {
                assertTrue(customer.next());
                assertEquals("First", customer.getString("name"));
                assertNull(customer.getString("department_id"));
            }
        }
    }
}
