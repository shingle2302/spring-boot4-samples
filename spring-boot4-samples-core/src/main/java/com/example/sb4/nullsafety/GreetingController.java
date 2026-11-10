package com.example.sb4.nullsafety;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * curl 'http://localhost:8080/nullsafety/greet?name=micro'
 * curl 'http://localhost:8080/nullsafety/greet?name=micro&nickname=.shingle2302'
 */
@RestController
public class GreetingController {

    private final GreetingService greetingService;

    public GreetingController(GreetingService greetingService) {
        this.greetingService = greetingService;
    }

    @GetMapping("/nullsafety/greet")
    public Map<String, Object> greet(@RequestParam String name,
            @RequestParam(required = false) String nickname) {
        return Map.of(
                "feature", "JSpecify @NullMarked 包级空安全",
                "result", greetingService.greet(name, nickname));
    }
}
