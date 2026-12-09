package com.restaurant.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards React Router SPA paths to /index.html when frontend static files
 * are bundled inside the Spring Boot JAR for single-folder deployment.
 */
@Controller
public class SpaController {

    @GetMapping(value = {
            "/",
            "/menu",
            "/login",
            "/register",
            "/checkout",
            "/my-orders",
            "/order-success/{orderNumber}",
            "/admin",
            "/admin/{page}"
    })
    public String forwardToSpa() {
        return "forward:/index.html";
    }
}
