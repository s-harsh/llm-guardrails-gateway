package com.harshvardhan.gateway.routing;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Not exposed in production traffic paths — used by the chaos test to flip a
 * mock provider into a simulated outage mid-load-test and observe the
 * router's fallback/circuit-breaker behavior, per the spec's "kill a
 * dependency mid-load-test" requirement. Guard this behind network policy /
 * an internal-only route in a real deployment; it ships open here because
 * this is a demo/benchmark environment, not a production one.
 */
@RestController
@RequestMapping("/admin/chaos")
public class ChaosController {

    private final List<ModelProvider> providers;

    public ChaosController(List<ModelProvider> providers) {
        this.providers = providers;
    }

    @PostMapping("/{providerId}/fail")
    public Map<String, Object> fail(@PathVariable String providerId, @RequestParam(defaultValue = "true") boolean failing) {
        MockModelProvider mock = findMock(providerId);
        mock.setFailing(failing);
        return Map.of("providerId", providerId, "failing", mock.isFailing());
    }

    @GetMapping("/status")
    public Map<String, Boolean> status() {
        Map<String, Boolean> status = new java.util.LinkedHashMap<>();
        for (ModelProvider provider : providers) {
            if (provider instanceof MockModelProvider mock) {
                status.put(mock.id(), mock.isFailing());
            }
        }
        return status;
    }

    private MockModelProvider findMock(String providerId) {
        return providers.stream()
                .filter(p -> p.id().equals(providerId))
                .filter(MockModelProvider.class::isInstance)
                .map(MockModelProvider.class::cast)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No mock provider with id " + providerId));
    }
}
