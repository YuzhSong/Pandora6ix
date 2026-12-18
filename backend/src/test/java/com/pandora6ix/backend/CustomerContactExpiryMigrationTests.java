package com.pandora6ix.backend;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CustomerContactExpiryMigrationTests {
    @Test void existingUnlimitedAllocationsAreRevokedOnceWithoutDeletingCustomers() {
        var source=new DriverManagerDataSource("jdbc:h2:mem:contact-expiry-"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
        Flyway.configure().dataSource(source).locations("classpath:db/migration","classpath:db/app").target("29").load().migrate();
        var db=new JdbcTemplate(source);
        db.update("INSERT INTO enterprise(id,login_domain,name) VALUES('e','expiry-test','Existing')");
        db.update("INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name) VALUES('u','e','user','unused','User')");
        db.update("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id,owner_user_id,granted_fields,service_instruction) VALUES('c','e','Customer','PERSONAL','OTHER','legacy','u','phone','Old')");
        var flyway=Flyway.configure().dataSource(source).locations("classpath:db/migration","classpath:db/app").target("30").load();
        assertEquals(1,flyway.migrate().migrationsExecuted);
        var row=db.queryForMap("SELECT * FROM crm_customer WHERE id='c'");
        assertNull(row.get("OWNER_USER_ID"));assertNull(row.get("OWNER_EXPIRES_AT"));assertNull(row.get("GRANTED_FIELDS"));
        assertEquals(1L,((Number)row.get("VERSION")).longValue());
        assertEquals(0,flyway.migrate().migrationsExecuted);
    }
}
