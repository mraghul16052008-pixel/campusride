package com.campusride.database;
import com.campusride.local.LocalDemoSafety;
import java.util.Set;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
/** Fail closed on accidental request-datasource ownership; explicit local setup exits after provisioning. */
@Component
@DependsOnDatabaseInitialization
public class DatabaseIdentityPolicy implements InitializingBean {
 private final JdbcTemplate jdbc;private final Environment env;private final ApplicationArguments args;private boolean setup;
 public DatabaseIdentityPolicy(JdbcTemplate jdbc,Environment env,ApplicationArguments args){this.jdbc=jdbc;this.env=env;this.args=args;}
 @Override public void afterPropertiesSet(){
  Set<String> flags=Set.of("campusride.provision","campusride.provision-transport","campusride.provision-schedule","campusride.provision-staff","campusride.provision-notice","campusride.provision-fee-status","campusride.provision-complaint-event","campusride.provision-lost-status");
  boolean provisioning=args.getOptionNames().stream().anyMatch(flags::contains);
  setup=provisioning&&env.getProperty("CAMPUSRIDE_TRUSTED_SETUP",Boolean.class,false);
  if(provisioning&&!setup)throw new IllegalStateException("Fictional provisioning requires explicit trusted setup mode");
  if(setup){
   LocalDemoSafety.requireLocal(env);LocalDemoSafety.requireDatabase(jdbc);
   if(!"0".equals(env.getProperty("server.port"))||!"campusride_migrator".equals(jdbc.queryForObject("select current_user",String.class)))throw new IllegalStateException("Trusted setup requires migration identity and ephemeral loopback port");
   return;
  }
  Boolean safe=jdbc.queryForObject("""
   SELECT current_user='campusride_runtime' AND NOT r.rolsuper AND NOT r.rolcreaterole AND NOT r.rolcreatedb AND NOT r.rolbypassrls
    AND NOT has_schema_privilege(current_user,'public','CREATE')
    AND NOT pg_has_role(current_user,'campusride_lifecycle_writer','MEMBER')
    AND NOT pg_has_role(current_user,'campusride_schedule_writer','MEMBER')
    AND NOT pg_has_role(current_user,'campusride_trip_writer','MEMBER')
    AND NOT EXISTS(SELECT 1 FROM (VALUES ('transport_personnel'),('transport_personnel_events'),('transport_personnel_requests'),('transport_trip_resources'),('transport_trips'),('transport_trip_stops'),('transport_trip_resource_reservations'),('transport_trip_events'),('transport_trip_requests')) t(name)
     WHERE has_any_column_privilege(current_user,'public.'||name,'INSERT') OR has_any_column_privilege(current_user,'public.'||name,'UPDATE') OR has_table_privilege(current_user,'public.'||name,'DELETE') OR has_table_privilege(current_user,'public.'||name,'TRUNCATE'))
    AND NOT EXISTS(SELECT FROM pg_class c WHERE c.relnamespace='public'::regnamespace AND c.relowner=(SELECT oid FROM pg_roles WHERE rolname=current_user))
    AND EXISTS(SELECT FROM pg_roles WHERE rolname='campusride_trip_writer' AND NOT rolcanlogin AND NOT rolinherit AND NOT rolsuper AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
    AND NOT has_schema_privilege('campusride_trip_writer','public','CREATE')
    AND NOT EXISTS(SELECT FROM pg_class WHERE relowner='campusride_trip_writer'::regrole)
    AND NOT EXISTS(SELECT FROM pg_namespace WHERE nspowner='campusride_trip_writer'::regrole)
    AND (SELECT count(*) FROM pg_proc WHERE proowner='campusride_trip_writer'::regrole)=3
    AND NOT EXISTS(SELECT FROM pg_proc WHERE oid IN('public.manage_transport_trip(uuid,uuid,bigint,uuid,text,uuid,jsonb)'::regprocedure,'public.manage_transport_personnel(uuid,uuid,bigint,uuid,text,uuid,jsonb)'::regprocedure,'public.inspect_transport_trip_occurrence(uuid,uuid,bigint,uuid,text,date)'::regprocedure) AND proowner<>'campusride_trip_writer'::regrole)
    AND NOT EXISTS(SELECT 1 FROM (VALUES ('transport_schedules'),('transport_schedule_days'),('transport_schedule_stop_times'),('schedule_management_events'),('schedule_management_requests')) t(name)
     WHERE has_table_privilege(current_user,'public.'||name,'INSERT') OR has_any_column_privilege(current_user,'public.'||name,'UPDATE') OR has_table_privilege(current_user,'public.'||name,'DELETE'))
    AND NOT has_table_privilege(current_user,'public.student_bus_assignments','UPDATE')
    AND NOT has_table_privilege(current_user,'public.student_bus_assignments','DELETE')
    AND NOT has_any_column_privilege(current_user,'public.student_bus_assignments','UPDATE')
    AND NOT has_table_privilege(current_user,'public.assignment_lifecycle_events','INSERT')
    AND NOT has_table_privilege(current_user,'public.assignment_lifecycle_events','UPDATE')
    AND NOT has_table_privilege(current_user,'public.assignment_lifecycle_events','DELETE')
   FROM pg_roles r WHERE r.rolname=current_user
   """,Boolean.class);
  if(!Boolean.TRUE.equals(safe))throw new IllegalStateException("Restricted CampusRide request database identity required; use the guarded setup procedure separately");
 }
 @EventListener public void stopTrustedSetup(ApplicationReadyEvent event){if(setup)event.getApplicationContext().close();}
}
