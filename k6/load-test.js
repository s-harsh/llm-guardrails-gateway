import http from "k6/http";
import { check, sleep } from "k6";
import { Rate, Trend } from "k6/metrics";

// Run as: k6 run -e INSTANCES=1 load-test.js
// Each "instance" here is simulated as a VU tier, since a single-machine demo
// can't actually run 5 separate gateway containers behind a load balancer;
// see the README benchmark section for what that does and doesn't tell you.
const INSTANCES = __ENV.INSTANCES || "1";
const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";

const cacheHitRate = new Rate("cache_hit_rate");
const fallbackRate = new Rate("fallback_rate");
const errorRate = new Rate("error_rate");
const requestLatency = new Trend("gateway_request_latency", true);

const VUS_BY_INSTANCES = { "1": 20, "3": 60, "5": 100 };

export const options = {
  scenarios: {
    steady_load: {
      executor: "constant-vus",
      vus: VUS_BY_INSTANCES[INSTANCES] || 20,
      duration: "60s",
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.05"],
  },
};

const PROMPTS = [
  "Summarize the quarterly revenue report in three bullet points.",
  "Explain what a circuit breaker does in a distributed system.",
  "Write a short product description for a wireless mouse.",
  "What are the tradeoffs between REST and gRPC?",
  "Draft a polite follow-up email after a job interview.",
];

export default function () {
  const prompt = PROMPTS[Math.floor(Math.random() * PROMPTS.length)];

  // One API key per VU (not one shared key for all VUs) — this benchmarks
  // gateway/router/cache throughput, not the per-key rate limiter, which is
  // a separate, deliberately-scoped-down guardrail test (see the rate-limit
  // note in the README benchmark section for what happens with one shared key).
  const keyIndex = __VU % 50;
  const res = http.post(
    `${BASE_URL}/v1/chat`,
    JSON.stringify({ model: "mock-model", prompt, maxTokens: 200 }),
    {
      headers: {
        "Content-Type": "application/json",
        "X-Api-Key-Id": `loadtest-${keyIndex}`,
        "X-Api-Key-Secret": `secret${keyIndex}`,
      },
    }
  );

  const ok = check(res, { "status is 200": (r) => r.status === 200 });
  errorRate.add(!ok);

  if (ok) {
    const body = JSON.parse(res.body);
    cacheHitRate.add(body.cacheHit === true);
    fallbackRate.add(body.fallbackUsed === true);
    requestLatency.add(res.timings.duration);
  }

  sleep(0.2);
}
