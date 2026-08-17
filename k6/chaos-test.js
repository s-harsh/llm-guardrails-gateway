import http from "k6/http";
import { check, sleep } from "k6";
import { Rate } from "k6/metrics";

// Run as: k6 run chaos-test.js
// Kills mock-primary ~20s in, restores it ~20s later, and tracks the
// fallback rate while it's down — this is the "kill a dependency mid-
// load-test" scenario from the spec, using the mock provider's admin
// toggle in place of an actual external outage (see ChaosController).
const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";

const fallbackRate = new Rate("fallback_rate");
const errorRate = new Rate("error_rate");

export const options = {
  scenarios: {
    traffic: {
      executor: "constant-vus",
      vus: 20,
      duration: "60s",
      exec: "sendTraffic",
    },
    killProvider: {
      executor: "shared-iterations",
      vus: 1,
      iterations: 1,
      startTime: "20s",
      exec: "killPrimary",
    },
    restoreProvider: {
      executor: "shared-iterations",
      vus: 1,
      iterations: 1,
      startTime: "40s",
      exec: "restorePrimary",
    },
  },
};

// One key per VU, same reasoning as load-test.js: this benchmarks routing/
// fallback behavior, not the per-key rate limiter.
function headersForVu() {
  const keyIndex = __VU % 50;
  return {
    "Content-Type": "application/json",
    "X-Api-Key-Id": `loadtest-${keyIndex}`,
    "X-Api-Key-Secret": `secret${keyIndex}`,
  };
}

export function sendTraffic() {
  // Note: earlier versions of this script appended Math.random() (a long
  // decimal) directly into the prompt text, which tripped the credit-card
  // PII regex (13-16 consecutive digits) — a real false-positive the
  // guardrail found in testing, not a hypothetical one. Using a short VU/
  // iteration-based token avoids that without weakening the guardrail.
  const token = `${__VU}-${__ITER}`;
  const res = http.post(
    `${BASE_URL}/v1/chat`,
    JSON.stringify({ model: "mock-model", prompt: "Chaos test prompt " + token, maxTokens: 200 }),
    { headers: headersForVu() }
  );
  const ok = check(res, { "status is 200": (r) => r.status === 200 });
  errorRate.add(!ok);
  if (ok) {
    fallbackRate.add(JSON.parse(res.body).fallbackUsed === true);
  }
  sleep(0.2);
}

export function killPrimary() {
  http.post(`${BASE_URL}/admin/chaos/mock-primary/fail?failing=true`);
  console.log("chaos: mock-primary set to failing");
}

export function restorePrimary() {
  http.post(`${BASE_URL}/admin/chaos/mock-primary/fail?failing=false`);
  console.log("chaos: mock-primary restored");
}
