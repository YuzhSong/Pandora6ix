package com.pandora6ix.backend;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PersonalCustomerMigrationTests {
    @TempDir Path dir;

    String url(String db) { return "jdbc:h2:file:" + dir.resolve(db); }

    String run(boolean ok, String... args) throws Exception {
        var jar = Path.of(org.h2.Driver.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                "-cp",jar.toString(),"scripts/PersonalCustomers.java"));
        command.addAll(List.of(args));
        var builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().remove("PANDORA_DB_USER");
        builder.environment().remove("PANDORA_DB_PASSWORD");
        Process proc = builder.start();
        String log = new String(proc.getInputStream().readAllBytes());
        assertEquals(ok,proc.waitFor()==0,log);
        return log;
    }

    @org.junit.jupiter.api.Test
    void historicalContactConflictsBlockMigrationWithoutDeletingPeople() throws Exception {
        var builder = Flyway.configure().locations("classpath:db/migration","classpath:db/app")
                .dataSource(url("contacts"),"sa","");
        builder.target("39").load().migrate();
        try (var db=DriverManager.getConnection(url("contacts"),"sa",""); var s=db.createStatement()) {
            s.execute("INSERT INTO enterprise(id,login_domain,name) VALUES('e','demo','Demo')");
            s.execute("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id,phone,email) VALUES "
                    +"('a','e','Same','PERSONAL','MALL','A','13800000001','a@example.test'),"
                    +"('b','e','Same','PERSONAL','MALL','B','13800000001',' A@example.test ')");
            String sql = Files.readString(Path.of("scripts/customer-contact-conflicts.sql"));
            try (var rows = s.executeQuery(sql)) {
                var hits = new HashSet<String>();
                while (rows.next()) hits.add(rows.getString("field_name")+rows.getString("id"));
                assertEquals(Set.of("phonea","phoneb","emaila","emailb"),hits);
            }
            assertThrows(org.flywaydb.core.api.FlywayException.class, () -> builder.target("40").load().migrate());
            try (var rows = s.executeQuery("SELECT COUNT(*) FROM crm_customer WHERE phone='13800000001' AND email IS NOT NULL")) {
                assertTrue(rows.next());
                assertEquals(2,rows.getInt(1));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings={"app","crm"})
    void offlineCopyPreservesPeopleAndSharedData(String profile) throws Exception {
        boolean app=profile.equals("app");
        String[] locations={"classpath:db/migration","classpath:db/"+profile};
        Flyway.configure().locations(locations).dataSource(url("source"),"sa","")
                .target(app?"38":"24").load().migrate();
        try (var db=DriverManager.getConnection(url("source"),"sa","");var s=db.createStatement()) {
            s.execute("INSERT INTO enterprise(id,login_domain,name) VALUES('e','demo','Demo')");
            s.execute("INSERT INTO org_unit(id,enterprise_id,name,kind) VALUES('co','e','Demo','COMPANY')");
            s.execute("INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name) VALUES('u','e','user','fixture','User')");
            if (app) {
                s.execute("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id) VALUES "
                        +"('x','e','Same','ENTERPRISE','MALL','X'),('p','e','Same','PERSONAL','MALL','P')");
                s.execute("INSERT INTO crm_internal_event VALUES('event','e','Shared',CURRENT_DATE,'Here',NULL)");
                s.execute("INSERT INTO task(id,enterprise_id,creator_user_id,task_kind,title,priority_level,start_date,end_date,time_kind,customer_id) VALUES('t','e','u','PERSONAL','Keep',1,CURRENT_DATE,CURRENT_DATE,'ALL_DAY','x')");
                for (String id : List.of("p","x")) {
                    String key="'"+id+"'";
                    s.execute("INSERT INTO crm_internal_event_guest VALUES('e','event',"+key+")");
                    s.execute("INSERT INTO crm_customer_contact(id,enterprise_id,customer_id,user_id,expires_at) VALUES("+key+",'e',"+key+",'u',CURRENT_TIMESTAMP)");
                    s.execute("INSERT INTO crm_customer_activity(id,enterprise_id,customer_id,activity_type,title,occurred_on) VALUES("+key+",'e',"+key+",'VISIT','Visit',CURRENT_DATE)");
                    s.execute("INSERT INTO crm_customer_followup(id,enterprise_id,customer_id,request_id,fingerprint,occurred_at,method,content,executor_user_id,executor_name,recorder_user_id) VALUES("+key+",'e',"+key+",'r','f',CURRENT_TIMESTAMP,'PHONE','Note','u','User','u')");
                    s.execute("INSERT INTO crm_mall_membership_period VALUES("+key+",'e',"+key+",DATE '2026-01-01',DATE '2027-01-01')");
                    s.execute("INSERT INTO crm_mall_order(id,enterprise_id,customer_id,period_id,order_number,ordered_at,order_amount,counted,product,order_fields,fingerprint) VALUES("+key+",'e',"+key+","+key+","+key+",CURRENT_TIMESTAMP,30,TRUE,'Product','{}','f')");
                }
            } else {
                s.execute("INSERT INTO crm_customer(id,enterprise_id,owner_user_id,name,kind) VALUES('x','e','u','Same','COMPANY'),('p','e','u','Same','PERSON')");
                s.execute("INSERT INTO crm_membership(id,enterprise_id,customer_id,membership_type,start_date,end_date) VALUES('m','e','x','M',CURRENT_DATE,CURRENT_DATE)");
            }
        }
        // Both migrations must reject an unclean database without removing either profile.
        Files.copy(dir.resolve("source.mv.db"), dir.resolve("dirty.mv.db"));
        assertThrows(org.flywaydb.core.api.FlywayException.class, () ->
                Flyway.configure().locations(locations).dataSource(url("dirty"),"sa","").load().migrate());
        try (var dirty=DriverManager.getConnection(url("dirty"),"sa","");var statement=dirty.createStatement()) {
            one(statement,"crm_customer WHERE id='p'");
            one(statement,"crm_customer WHERE id='x'");
        }
        String source=dir.resolve("source.mv.db").toString();
        String backup=dir.resolve("backup.mv.db").toString();
        String output=dir.resolve("clean.mv.db").toString();
        var log=run(true,"preview",source,backup);
        assertTrue(log.contains("customer=x") && !log.contains("customer=p"),log);
        assertEquals(-1,Files.mismatch(Path.of(source),Path.of(backup)));
        run(false,"prepare",backup,output,"different");
        assertFalse(Files.exists(Path.of(output)));
        run(true,"prepare",backup,output,log.split("PREVIEW SHA256=")[1].strip());
        assertEquals(-1,Files.mismatch(Path.of(source),Path.of(backup)));
        Flyway.configure().locations(locations).dataSource(url("clean"),"sa","").load().migrate();
        try (var db=DriverManager.getConnection(url("clean"),"sa","");var s=db.createStatement()) {
            for (String table : List.of("enterprise","org_unit","app_user","crm_customer")) one(s,table);
            one(s,"crm_customer WHERE id='p'");
            assertThrows(SQLException.class,()->s.executeUpdate("UPDATE crm_customer SET "+(app?"customer_type='ENTERPRISE'":"kind='COMPANY'")));
            if (app) {
                one(s,"task WHERE id='t' AND customer_id IS NULL");
                one(s,"crm_internal_event");
                for (String table:List.of("crm_customer_activity","crm_customer_followup","crm_customer_contact",
                        "crm_internal_event_guest","crm_mall_order","crm_mall_membership_period")) {
                    one(s,table);
                    one(s,table+" WHERE customer_id='p'");
                }
            }
        }
    }

    static void one(Statement s,String table) throws SQLException {
        try (var rows=s.executeQuery("SELECT COUNT(*) FROM "+table)) {
            assertTrue(rows.next());
            assertEquals(1,rows.getInt(1),table);
        }
    }
}
