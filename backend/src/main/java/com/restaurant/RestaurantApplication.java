package com.restaurant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.URI;

@SpringBootApplication
@EnableScheduling
public class RestaurantApplication {

    public static void main(String[] args) {
        normalizeDatabaseUrl();
        SpringApplication.run(RestaurantApplication.class, args);
    }

    /**
     * Converts standard cloud Postgres URLs (postgres:// or postgresql://user:pass@host:port/db)
     * from Vercel / Neon / Supabase / Railway into JDBC format before Spring Boot initializes HikariCP.
     */
    private static void normalizeDatabaseUrl() {
        String rawUrl = System.getenv("DATABASE_URL");
        if (rawUrl == null || rawUrl.isBlank()) {
            rawUrl = System.getenv("POSTGRES_URL");
        }
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.startsWith("jdbc:")) {
            return;
        }

        if (rawUrl.startsWith("postgres://") || rawUrl.startsWith("postgresql://")) {
            try {
                URI uri = new URI(rawUrl);
                String host = uri.getHost();
                int port = uri.getPort() > 0 ? uri.getPort() : 5432;
                String path = uri.getPath();
                String query = uri.getQuery();

                StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://")
                        .append(host).append(":").append(port).append(path);
                if (query != null && !query.isBlank()) {
                    jdbcUrl.append("?").append(query);
                } else {
                    jdbcUrl.append("?sslmode=require");
                }
                System.setProperty("spring.datasource.url", jdbcUrl.toString());

                String userInfo = uri.getUserInfo();
                if (userInfo != null && userInfo.contains(":")) {
                    String[] parts = userInfo.split(":", 2);
                    if (System.getenv("DB_USER") == null) {
                        System.setProperty("spring.datasource.username", parts[0]);
                    }
                    if (System.getenv("DB_PASSWORD") == null) {
                        System.setProperty("spring.datasource.password", parts[1]);
                    }
                }
            } catch (Exception ignored) {
                // Fall back to Spring configuration properties
            }
        }
    }
}
