import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.util.*;

/** Offline only. Never opens the source database through JDBC or replaces it. */
public class PersonalCustomers {
    record Step(String table, String where) {
        Step(String table) { this(table, "customer_id=?"); }
    }

    // Remove the guest link, never a company-wide event. Keep tasks and their history.
    static final List<Step> APP = List.of(
        new Step("crm_mall_order"), new Step("crm_mall_membership_period"),
        new Step("crm_customer_order_index"), new Step("crm_customer_index_version"),
        new Step("crm_customer_contact"), new Step("crm_customer_contact_plan"),
        new Step("crm_customer_followup"), new Step("crm_customer_service_use"),
        new Step("crm_customer_activity"), new Step("crm_customer_entitlement"),
        new Step("crm_member_award"), new Step("crm_internal_event_guest"), new Step("task"),
        new Step("crm_customer", "id=? AND customer_type='ENTERPRISE'"));

    static final String MEMBERS = "membership_id IN (SELECT id FROM crm_membership WHERE enterprise_id=? AND customer_id=?)";
    static final List<Step> DEV2 = List.of(
        new Step("crm_participant","business_id IN (SELECT id FROM crm_business WHERE enterprise_id=? AND customer_id=?)"),
        new Step("crm_business"),
        new Step("crm_benefit_use","benefit_id IN (SELECT id FROM crm_benefit WHERE enterprise_id=? AND "+MEMBERS+")"),
        new Step("crm_benefit",MEMBERS), new Step("crm_membership"),
        new Step("crm_customer","id=? AND kind='COMPANY'"));

    static String digest(Path file) throws Exception {
        var hash = MessageDigest.getInstance("SHA-256");
        try (var in = new DigestInputStream(Files.newInputStream(file), hash)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    static void process(Path db, boolean prepare) throws Exception {
        String path = db.toAbsolutePath().toString();
        if (!path.endsWith(".mv.db") || path.contains(";")) throw new IllegalArgumentException("Invalid H2 path");
        String url = "jdbc:h2:file:" + path.substring(0,path.length()-6) + ";IFEXISTS=TRUE"
                + (prepare ? "" : ";ACCESS_MODE_DATA=r");
        try (var conn = DriverManager.getConnection(url, System.getenv().getOrDefault("PANDORA_DB_USER","sa"),
                System.getenv().getOrDefault("PANDORA_DB_PASSWORD",""))) {
            conn.setAutoCommit(false);
            try (var query = conn.createStatement()) {
                boolean app;
                try (var columns = query.executeQuery("SELECT * FROM crm_customer WHERE 1=0")) {
                    var names = new HashSet<String>();
                    for (int i=1; i<=columns.getMetaData().getColumnCount(); i++)
                        names.add(columns.getMetaData().getColumnName(i));
                    app = names.contains("CUSTOMER_TYPE");
                    if (app == names.contains("KIND")) throw new SQLException("Unrecognized customer schema");
                }
                String retired = app ? "customer_type='ENTERPRISE'" : "kind='COMPANY'";
                String extra = app ? ", CASE WHEN mall_records IS NULL OR mall_records='[]' THEN 0 ELSE 1 END" : ", 0";
                try (var rows = query.executeQuery("SELECT enterprise_id,id,name"+extra+
                        " FROM crm_customer WHERE "+retired+" ORDER BY enterprise_id,id")) {
                    while (rows.next()) {
                        String tenant = rows.getString(1), customer = rows.getString(2);
                        System.out.printf("tenant=%s customer=%s name=%s embeddedMallData=%d%n",
                                tenant, customer, rows.getString(3).replaceAll("[\\p{Cntrl}]"," "), rows.getInt(4));
                        for (Step step : app ? APP : DEV2) {
                            boolean task = step.table.equals("task");
                            String verb = !prepare ? "SELECT COUNT(*) FROM " + step.table
                                    : task ? "UPDATE task SET customer_id=NULL" : "DELETE FROM " + step.table;
                            String sql = verb + " WHERE enterprise_id=? AND " + step.where;
                            try (var command = conn.prepareStatement(sql)) {
                                int last = command.getParameterMetaData().getParameterCount();
                                for (int i=1; i<last; i++) command.setString(i, tenant);
                                command.setString(last, customer);
                                int count;
                                if (prepare) count = command.executeUpdate();
                                else try (var result = command.executeQuery()) {
                                    result.next();
                                    count = result.getInt(1);
                                }
                                System.out.printf("  %s %s %d%n",task ? "detach" : "delete",step.table,count);
                            }
                        }
                    }
                }
                if (prepare) {
                    try (var remaining = query.executeQuery("SELECT COUNT(*) FROM crm_customer WHERE "+retired)) {
                        remaining.next();
                        if (remaining.getInt(1)!=0) throw new SQLException("Incomplete cleanup");
                    }
                    conn.commit();
                }
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        boolean prepare = args.length==4 && args[0].equals("prepare");
        if (!prepare && !(args.length==3 && args[0].equals("preview")))
            throw new IllegalArgumentException("preview SOURCE.mv.db NEW_BACKUP.mv.db | prepare BACKUP.mv.db NEW_OUTPUT.mv.db APPROVED_SHA256");
        Path input = Path.of(args[1]).toRealPath(), output = Path.of(args[2]).toAbsolutePath();
        if (!output.toString().endsWith(".mv.db")) throw new IllegalArgumentException("Expected .mv.db");
        // CREATE_NEW via Files.copy. An existing file, including the original, cannot be overwritten.
        try (var file = FileChannel.open(input, StandardOpenOption.READ);
             var lock = file.tryLock(0, Long.MAX_VALUE, true)) {
            if (lock==null) throw new IOException("Stop all writers before taking a backup");
            String sha = digest(input);
            if (prepare && !sha.equals(args[3])) throw new IOException("Backup differs from approved preview");
            Files.copy(input, output);
            if (!sha.equals(digest(output))) throw new IOException("Backup verification failed");
            process(output,prepare);
            System.out.println(prepare ? "PREPARED COPY ONLY" : "PREVIEW SHA256="+sha);
        }
    }
}
