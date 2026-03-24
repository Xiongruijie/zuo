package com.zuo.app.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.AbstractDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

@Configuration
@ConditionalOnProperty(name = "app.demo-mode", havingValue = "true")
public class DemoDataSourceConfig {

    @Bean
    @Primary
    public DataSource demoDataSource() {
        return new AbstractDataSource() {
            @Override
            public Connection getConnection() throws SQLException {
                throw new SQLException("demo mode datasource does not provide SQL connections");
            }

            @Override
            public Connection getConnection(String username, String password) throws SQLException {
                throw new SQLException("demo mode datasource does not provide SQL connections");
            }
        };
    }
}