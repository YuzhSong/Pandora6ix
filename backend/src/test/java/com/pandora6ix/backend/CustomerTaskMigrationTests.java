package com.pandora6ix.backend;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CustomerTaskMigrationTests {
    @Test void addsCustomerTaskColumnAndMissingTagsWithoutOverwritingExistingTag() {
        var source=new DriverManagerDataSource("jdbc:h2:mem:customer-task-"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
        Flyway.configure().dataSource(source).locations("classpath:db/migration","classpath:db/app").target("28").load().migrate();
        var jdbc=new JdbcTemplate(source);
        jdbc.update("INSERT INTO enterprise(id,login_domain,name) VALUES('e','migration-test','Existing')");
        jdbc.update("INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name) VALUES('u','e','user','unused','User')");
        jdbc.update("INSERT INTO enterprise_tag(id,enterprise_id,name,color_hex,creator_user_id) VALUES('old','e','与客户开会','#123456','u')");
        var flyway=Flyway.configure().dataSource(source).locations("classpath:db/migration","classpath:db/app").target("29").load();
        assertEquals(1,flyway.migrate().migrationsExecuted);
        assertEquals(0,flyway.migrate().migrationsExecuted);
        assertEquals("#123456",jdbc.queryForObject("SELECT color_hex FROM enterprise_tag WHERE id='old'",String.class));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM enterprise_tag WHERE enterprise_id='e'",Integer.class));
        assertEquals("#69AFA3",jdbc.queryForObject("SELECT color_hex FROM enterprise_tag WHERE name='拜访客户'",String.class));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME='TASK' AND COLUMN_NAME='CUSTOMER_ID'",Integer.class));
    }
}
