package com.pandora6ix.backend;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CustomerMembershipMigrationTests {
    @Test void historicalIdentityAndGrantsMigrateOnce() {
        var source=new DriverManagerDataSource("jdbc:h2:mem:membership-"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
        Flyway.configure().dataSource(source).locations("classpath:db/migration","classpath:db/app").target("30").load().migrate();
        var db=new JdbcTemplate(source);
        db.update("INSERT INTO enterprise(id,login_domain,name) VALUES('e','membership-test','Existing')");
        for (String id : java.util.List.of("tier", "empty", "expiry"))
            db.update("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id) VALUES(?,'e',?,'PERSONAL','OTHER',?)",id,id,id);
        db.update("UPDATE crm_customer SET membership_tier='Gold',granted_fields='membershipTier,membershipStatus' WHERE id='tier'");
        db.update("UPDATE crm_customer SET membership_expires_on=DATE '2020-01-01' WHERE id='expiry'");
        var flyway=Flyway.configure().dataSource(source).locations("classpath:db/migration","classpath:db/app").target("31").load();
        assertEquals(1,flyway.migrate().migrationsExecuted);
        assertEquals(true,db.queryForObject("SELECT is_member FROM crm_customer WHERE id='tier'",Boolean.class));
        assertEquals(true,db.queryForObject("SELECT is_member FROM crm_customer WHERE id='expiry'",Boolean.class));
        assertEquals(false,db.queryForObject("SELECT is_member FROM crm_customer WHERE id='empty'",Boolean.class));
        assertFalse(db.queryForObject("SELECT granted_fields FROM crm_customer WHERE id='tier'",String.class).contains("membershipTier"));
        assertEquals(0,flyway.migrate().migrationsExecuted);
    }
}
