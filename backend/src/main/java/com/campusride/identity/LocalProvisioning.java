package com.campusride.identity;

import com.campusride.local.LocalDemoSafety;
import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("local")
public class LocalProvisioning implements ApplicationRunner {
    private final JdbcTemplate jdbc; private final TokenService tokens; private final TransactionTemplate transactions; private final Environment env;
    public LocalProvisioning(JdbcTemplate jdbc, TokenService tokens, TransactionTemplate transactions, Environment env, LocalOutbox guarded) { this.jdbc=jdbc;this.tokens=tokens;this.transactions=transactions;this.env=env; }
    @Override public void run(ApplicationArguments args) {
        if (!args.containsOption("campusride.provision")) return;
        String email=required("CAMPUSRIDE_DEMO_EMAIL").strip().toLowerCase(Locale.ROOT);
        String code=required("CAMPUSRIDE_DEMO_COLLEGE_CODE"); String name=required("CAMPUSRIDE_DEMO_NAME");
        String number=required("CAMPUSRIDE_DEMO_STUDENT_NUMBER"); String collegeName=required("CAMPUSRIDE_DEMO_COLLEGE_NAME");
        if (!code.startsWith("FICTIONAL") || email.length()>254 || !LocalDemoSafety.fictionalEmail(email) || code.length()>64 || number.length()>80 || name.length()>200 || collegeName.length()>200) throw new IllegalArgumentException("Use fictional .test email and valid local demonstration values");
        transactions.executeWithoutResult(tx -> {
            LocalDemoSafety.requireDatabase(jdbc);
            var existing=jdbc.query("SELECT id FROM colleges WHERE code=?",(rs,n)->rs.getObject(1,UUID.class),code);
            if(!existing.isEmpty()) LocalDemoSafety.requireCollege(jdbc,existing.getFirst());
            UUID college=existing.isEmpty()?UUID.randomUUID():existing.getFirst(), user=UUID.randomUUID();
            if(existing.isEmpty()) jdbc.update("INSERT INTO colleges(id,code,name,status) VALUES(?,?,?,'ACTIVE')",college,code,collegeName);
            jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",user,college,email);
            jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),college,user,number,name);
            jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
            try { tokens.issueActivation(user,email); } catch (java.io.IOException e) { throw new IllegalStateException("Local delivery failed",e); }
        });
    }
    private String required(String name) { String value=env.getProperty(name); if(value==null || value.isBlank()) throw new IllegalArgumentException("Missing "+name); return value; }
}
