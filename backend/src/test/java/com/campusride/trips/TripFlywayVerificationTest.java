package com.campusride.trips;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import java.sql.*;
import static org.assertj.core.api.Assertions.*;

/** Explicitly isolated, actual Flyway verification. Never cleans or drops a database. */
class TripFlywayVerificationTest {
 static String env(String key){String v=System.getenv(key);if(v==null)throw new IllegalStateException("Missing "+key);return v;}
 static String url(){String u=env("CAMPUSRIDE_DB_URL");if(!u.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/campusride_demo_223_b_fresh"))throw new IllegalStateException("Dedicated fresh verification database required");return u;}
 static Connection migration(String u)throws SQLException{return DriverManager.getConnection(u,env("CAMPUSRIDE_MIGRATION_USER"),env("CAMPUSRIDE_MIGRATION_PASSWORD"));}
 static Flyway flyway(String u,String target){return Flyway.configure().dataSource(u,env("CAMPUSRIDE_MIGRATION_USER"),env("CAMPUSRIDE_MIGRATION_PASSWORD")).locations("classpath:db/migration").target(target).load();}
 static String scalar(Connection c,String sql)throws SQLException{try(var s=c.createStatement();var r=s.executeQuery(sql)){r.next();return r.getString(1);}}
 static void sql(Connection c,String sql)throws SQLException{try(var s=c.createStatement()){s.execute(sql);}}
 @Test void actualFreshAndPopulatedUpgradePreserveAcceptedHistory()throws Exception{
  String fresh=url(),upgrade=fresh.replace("_fresh","_upgrade");
  assertThat(env("CAMPUSRIDE_MIGRATION_USER")).isEqualTo("campusride_migrator");
  flyway(fresh,"22").migrate();flyway(fresh,"22").validate();
  try(var c=migration(fresh)){assertThat(scalar(c,"select count(*) from flyway_schema_history where success and version is not null")).isEqualTo("22");assertThat(scalar(c,"select rolsuper from pg_roles where rolname=current_user")).isEqualTo("f");}
  flyway(upgrade,"21").migrate();
  try(var c=migration(upgrade)){
   // Persisted V21 fixture: assignment, managed publication, SPECIAL and immutable audit.
   TripTestFixture.seedUpgrade(c,upgrade);
   String history=scalar(c,"select md5(string_agg(to_jsonb(h)::text,'|' order by installed_rank)) from flyway_schema_history h where version::integer<=21");
   String data=TripTestFixture.existingData(c);
   flyway(upgrade,"22").migrate();flyway(upgrade,"22").validate();
   assertThat(scalar(c,"select md5(string_agg(to_jsonb(h)::text,'|' order by installed_rank)) from flyway_schema_history h where version::integer<=21")).isEqualTo(history);
   assertThat(TripTestFixture.existingData(c)).isEqualTo(data);
   assertThat(scalar(c,"select count(*) from transport_trips")).isEqualTo("0");
  }
 }
}
