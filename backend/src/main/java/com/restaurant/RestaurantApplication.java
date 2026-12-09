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
        String rawUrl = firstNonBlank(
                System.getenv("DATABASE_URL"),
                System.getenv("POSTGRES_URL"),
                System.getenv("POSTGRES_URL_NON_POOLING"),
                System.getenv("POSTGRES_PRISMA_URL")
        );

        String port = System.getenv("PORT");
        System.out.println("[Startup] PORT=" + (port != null ? port : "default")
                + ", DB_CONFIGURED=" + (rawUrl != null || System.getenv("DB_HOST") != null));

        if (rawUrl == null) {
            return;
        }
        // Clean accidental psql prefix or surrounding quotes from Neon copy-paste
        rawUrl = rawUrl.trim();
        if (rawUrl.startsWith("psql ")) {
            rawUrl = rawUrl.substring(5).trim();
        }
        if ((rawUrl.startsWith("'") && rawUrl.endsWith("'")) || (rawUrl.startsWith("\"") && rawUrl.endsWith("\""))) {
            rawUrl = rawUrl.substring(1, rawUrl.length() - 1).trim();
        }
        if (rawUrl.startsWith("jdbc:")) {
            System.setProperty("spring.datasource.url", rawUrl);
            return;
        }

        if (rawUrl.startsWith("postgres://") || rawUrl.startsWith("postgresql://")) {
            try {
                URI uri = new URI(rawUrl);
                String host = uri.getHost();
                int dbPort = uri.getPort() > 0 ? uri.getPort() : 5432;
                String path = uri.getPath();
                String query = uri.getRawQuery();

                StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://")
                        .append(host).append(":").append(dbPort).append(path);
                if (query != null && !query.isBlank()) {
                    jdbcUrl.append("?").append(query);
                } else {
                    jdbcUrl.append("?sslmode=require");
                }
                System.setProperty("spring.datasource.url", jdbcUrl.toString());

                String userInfo = uri.getUserInfo();
                if (userInfo != null && userInfo.contains(":")) {
                    String[] parts = userInfo.split(":", 2);
                    if (isBlank(System.getenv("DB_USER"))) {
                        System.setProperty("spring.datasource.username", parts[0]);
                    }
                    if (isBlank(System.getenv("DB_PASSWORD"))) {
                        System.setProperty("spring.datasource.password", parts[1]);
                    }
                }
            } catch (Exception e) {
                System.err.println("[Startup] Failed to parse DATABASE_URL: " + e.getMessage());
            }
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (!isBlank(v)) {
                return v.trim();
            }
        }
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
