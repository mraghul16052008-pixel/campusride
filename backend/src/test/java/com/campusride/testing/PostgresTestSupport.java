package com.campusride.testing;
import org.springframework.boot.test.context.TestConfiguration;import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Qualifier;import org.springframework.core.env.Environment;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.jdbc.datasource.*;import org.springframework.transaction.*;import org.springframework.transaction.support.TransactionTemplate;
import javax.sql.DataSource;
/** Privileged fictional fixtures are isolated from the real request datasource. */
@TestConfiguration(proxyBeanMethods=false)
public class PostgresTestSupport {
 @Bean @Primary JdbcTemplate runtimeJdbc(DataSource datasource){return new JdbcTemplate(datasource);}
 @Bean("fixtureJdbc") JdbcTemplate fixtures(Environment env){
  String url=env.getRequiredProperty("spring.datasource.url");
  if(!url.matches("jdbc:postgresql://(127\\.0\\.0\\.1|localhost):[0-9]+/campusride_demo_[a-zA-Z0-9_]+"))throw new IllegalStateException("Dedicated fictional test database required");
  return new JdbcTemplate(new DriverManagerDataSource(url,env.getRequiredProperty("CAMPUSRIDE_MIGRATION_USER"),env.getRequiredProperty("CAMPUSRIDE_MIGRATION_PASSWORD")));
 }
 @Bean @Primary TransactionTemplate runtimeTransactions(PlatformTransactionManager manager){return new TransactionTemplate(manager);}
 @Bean("fixtureTransactions") TransactionTemplate fixtureTransactions(@Qualifier("fixtureJdbc") JdbcTemplate fixtures){return new TransactionTemplate(new DataSourceTransactionManager(fixtures.getDataSource()));}
}
