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
        Flyway.configure().dataSource(url, "sa", "").target("17").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", ""); var sql = connection.createStatement()) {
            sql.executeUpdate("INSERT INTO enterprise(id,login_domain,name) VALUES ('one','crm-one','Existing company'),('two','crm-two','Other company')");
            sql.executeUpdate("INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name) VALUES ('user','one','existing','fixture','Existing employee')");
        }

        Flyway crm = Flyway.configure().dataSource(url, "sa", "").target("18").load();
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
    }
}
