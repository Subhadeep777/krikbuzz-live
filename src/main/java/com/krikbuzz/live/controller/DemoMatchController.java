package com.krikbuzz.live.controller;

import com.krikbuzz.live.service.DemoMatchService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/demo")
public class DemoMatchController {

    private final DemoMatchService demoMatchService;

    public DemoMatchController(
            DemoMatchService demoMatchService) {

        this.demoMatchService = demoMatchService;
    }

    @PostMapping("/create")
    @ResponseStatus(HttpStatus.CREATED)
    public DemoMatchService.DemoMatchResponse createDemoMatch() {

        return demoMatchService.createDemoMatch();
    }
}