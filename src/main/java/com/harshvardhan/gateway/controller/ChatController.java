package com.harshvardhan.gateway.controller;

import com.harshvardhan.gateway.auth.AuthContext;
import com.harshvardhan.gateway.dto.ChatRequest;
import com.harshvardhan.gateway.dto.ChatResponse;
import com.harshvardhan.gateway.service.GatewayOrchestrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1")
@Tag(name = "Gateway")
public class ChatController {

    private final GatewayOrchestrationService orchestrationService;

    public ChatController(GatewayOrchestrationService orchestrationService) {
        this.orchestrationService = orchestrationService;
    }

    @Operation(summary = "Send a chat completion request through the guardrails gateway")
    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return orchestrationService.handle(AuthContext.get(), request);
    }
}
