package dev.flxnaf.communityshifts.config;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration(proxyBeanMethods = false)
@Profile("hosted-demo")
@EnableJdbcHttpSession
public class HostedDatabaseConfiguration {
    @Bean
    InitializingBean hostedSchema(DataSource dataSource, JdbcTemplate jdbc, TransactionTemplate transactions) {
        return () -> transactions.executeWithoutResult(status -> {
            jdbc.queryForList("SELECT pg_advisory_xact_lock(4172601)");
            var schema = new ResourceDatabasePopulator(new ClassPathResource("schema.sql"));
            Boolean hasSessionSchema = jdbc.queryForObject(
                    "SELECT to_regclass('spring_session') IS NOT NULL", Boolean.class);
            if (!Boolean.TRUE.equals(hasSessionSchema)) {
                schema.addScript(new ClassPathResource("org/springframework/session/jdbc/schema-postgresql.sql"));
            }
            schema.execute(dataSource);
        });
    }

    @Bean
    DefaultCookieSerializer cookieSerializer() {
        var serializer = new DefaultCookieSerializer();
        serializer.setUseSecureCookie(true);
        serializer.setSameSite("Lax");
        return serializer;
    }
}
