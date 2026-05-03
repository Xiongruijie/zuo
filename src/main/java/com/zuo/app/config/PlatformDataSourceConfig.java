package com.zuo.app.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;

@Configuration
public class PlatformDataSourceConfig {

    @Bean(name = "legacyJdbcTemplate")
    @Primary
    public JdbcTemplate legacyJdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean(name = "platformJdbcTemplate")
    public JdbcTemplate platformJdbcTemplate(
            Environment env,
            @Qualifier("legacyJdbcTemplate") JdbcTemplate legacyJdbcTemplate
    ) {
        String url = env.getProperty("app.platform.datasource.url");
        if (!StringUtils.hasText(url)) {
            return legacyJdbcTemplate;
        }

        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(env.getProperty("app.platform.datasource.driver-class-name", "com.mysql.cj.jdbc.Driver"));
        ds.setUrl(url.trim());
        ds.setUsername(env.getProperty("app.platform.datasource.username", ""));
        ds.setPassword(env.getProperty("app.platform.datasource.password", ""));
        return new JdbcTemplate(ds);
    }
}
