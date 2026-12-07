package io.github.listerstellar.fundraising.controller;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Hidden
@Controller
public class SpaForwardController {

    @GetMapping({
            "/campaigns",
            "/campaigns/{id}",
            "/donations",
            "/favourites",
            "/profile",
            "/admin",
            "/login",
            "/register"
    })
    public String forwardToIndex() {
        return "forward:/index.html";
    }
}
