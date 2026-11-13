package com.campusride.local;

import java.net.URI;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import com.campusride.identity.LocalOutbox;

/** Guards only explicitly requested fictional provisioning; never grants database privileges. */
@Configuration
public class LocalDemoSafety {
 public static void requireDatabase(JdbcTemplate jdbc) {
  Boolean allowed=jdbc.queryForObject("SELECT current_database() ~ '^campusride_demo_[a-zA-Z0-9_]+$' AND inet_server_addr() IN ('127.0.0.1'::inet, '::1'::inet)",Boolean.class);
  if(!Boolean.TRUE.equals(allowed)) throw new IllegalStateException("Dedicated fictional loopback database required");
 }
 public static void requireCollege(JdbcTemplate jdbc, UUID college) {
  var codes=jdbc.query("SELECT code FROM colleges WHERE id=? AND status='ACTIVE' FOR UPDATE",(rs,n)->rs.getString(1),college);
  if(codes.size()!=1 || !codes.getFirst().startsWith("FICTIONAL")) throw new IllegalStateException("Active fictional college required");
  if(!Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE college_id=? AND (email IS NULL OR lower(email) !~ '^[^@[:space:]]+@[^@[:space:]]+[.]test$'))",Boolean.class,college))) throw new IllegalStateException("Only fictional college accounts are allowed");
  if(!Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM staff_accounts WHERE college_id=? AND (email IS NULL OR lower(email) !~ '^[^@[:space:]]+@[^@[:space:]]+[.]test$'))",Boolean.class,college))) throw new IllegalStateException("Only fictional staff accounts are allowed");
 }
 public static boolean fictionalEmail(String email) { return email!=null && email.matches("[^\\s@]+@[^\\s@]+\\.test"); }
 public static void requireLocal(Environment env) {
  if(!Arrays.equals(env.getActiveProfiles(),new String[]{"local"})) throw new IllegalStateException("Fictional provisioning requires local profile only");
  String address=env.getProperty("server.address","");
  if(!address.equals("127.0.0.1") && !address.equals("::1")) throw new IllegalStateException("Loopback server required");
  String url=env.getProperty("spring.datasource.url",""); String host;
  try { if(!url.startsWith("jdbc:postgresql://")) throw new IllegalArgumentException(); host=URI.create(url.substring(5)).getHost(); }
  catch(RuntimeException e) { throw new IllegalStateException("Loopback database required"); }
  if(!"localhost".equalsIgnoreCase(host) && !"127.0.0.1".equals(host) && !"[::1]".equals(host) && !"::1".equals(host)) throw new IllegalStateException("Loopback database required");
 }
 @Bean FlywayMigrationStrategy fictionalProvisioningPreflight(ApplicationArguments args, Environment env) {
  return flyway -> {
   if(args.containsOption("campusride.provision") || args.containsOption("campusride.provision-transport") || args.containsOption("campusride.provision-schedule") || args.containsOption("campusride.provision-staff")) {
    requireLocal(env);
    try(var connection=flyway.getConfiguration().getDataSource().getConnection();var statement=connection.createStatement();var rows=statement.executeQuery("SELECT current_database() ~ '^campusride_demo_[a-zA-Z0-9_]+$' AND inet_server_addr() IN ('127.0.0.1'::inet, '::1'::inet)")) {
     if(!rows.next() || !rows.getBoolean(1)) throw new IllegalStateException("Dedicated fictional database required");
     LocalOutbox.validateFrontendOrigin(env.getProperty("CAMPUSRIDE_FRONTEND_ORIGIN","http://localhost:5173"));
    } catch(SQLException ex) { throw new IllegalStateException("Cannot verify fictional database",ex); }
    if(flyway.info().pending().length!=0) throw new IllegalStateException("Initialize the dedicated fictional database without a provisioning flag first");
    flyway.validate();
    return;
   }
   flyway.migrate();
  };
 }
}
