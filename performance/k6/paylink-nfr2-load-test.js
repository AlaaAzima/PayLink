import http from 'k6/http';
import { check } from 'k6';
import { Counter, Rate } from 'k6/metrics';
import exec from 'k6/execution';

/**
 * PayLink NFR-2 Sustained Load Test
 * Target: 100 payments/sec continuously for 60 seconds (6,000 total payment requests)
 * against the running PayLink backend and ElectroCo v2 mock biller.
 *
 * Strategy to honor Fraud Velocity (<= 5 attempts per 60s per customer) and Basic Daily
 * Limit (5,000.00 EGP/day): setup() provisions a pool of 1,500 customers (default) and
 * tops up each wallet via /api/wallets/customer/{id}/top-up/card so each customer sends
 * at most 4 payments of 10.00 EGP principal (+ 2.50 EGP ElectroCo fee = 12.50 EGP).
 */

const BASE_URL = __ENV.PAYLINK_BASE_URL || 'http://localhost:8080';
const RATE = Number(__ENV.TARGET_RPS || 100);
const DURATION = __ENV.TEST_DURATION || '60s';
const POOL_SIZE = Number(__ENV.CUSTOMER_POOL_SIZE || 1500);
const RUN_ID = `${Date.now()}`;

const completedPayments = new Counter('paylink_completed_payments');
const nonCompletedPayments = new Counter('paylink_non_completed_payments');
const paymentErrorRate = new Rate('paylink_payment_error_rate');

export const options = {
  setupTimeout: '300s',
  scenarios: {
    sustained_payments: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: DURATION,
      preAllocatedVUs: 200,
      maxVUs: 600,
    },
  },
  thresholds: {
    dropped_iterations: ['count==0'],
    http_req_failed: ['rate<0.01'],
    paylink_payment_error_rate: ['rate<0.01'],
    http_req_duration: ['avg<2000', 'p(95)<2000', 'p(99)<5000'],
    'http_req_duration{phase:payment}': ['avg<2000', 'p(95)<2000', 'p(99)<5000'],
  },
};

export function setup() {
  const healthRes = http.get(`${BASE_URL}/actuator/health`);
  check(healthRes, {
    'health endpoint is UP': (r) => r.status === 200 && r.body.includes('"status":"UP"'),
  });

  const customerIds = [];
  const batchSize = 50;

  for (let offset = 0; offset < POOL_SIZE; offset += batchSize) {
    const end = Math.min(offset + batchSize, POOL_SIZE);
    const registerReqs = [];
    for (let i = offset; i < end; i++) {
      registerReqs.push({
        method: 'POST',
        url: `${BASE_URL}/api/customers`,
        body: JSON.stringify({ identifier: `perf-${RUN_ID}-${i}@paylink.local` }),
        params: { headers: { 'Content-Type': 'application/json' }, tags: { phase: 'setup_register' } },
      });
    }
    const regResponses = http.batch(registerReqs);
    const topUpReqs = [];
    for (let j = 0; j < regResponses.length; j++) {
      const res = regResponses[j];
      if (res.status === 201) {
        const cust = res.json();
        customerIds.push(cust.customerId);
        topUpReqs.push({
          method: 'POST',
          url: `${BASE_URL}/api/wallets/customer/${cust.customerId}/top-up/card`,
          body: JSON.stringify({
            amount: 500.00,
            currency: 'EGP',
            idempotencyKey: `topup-${RUN_ID}-${cust.customerId}`,
            cardToken: 'tok_perf_ok',
            cardLastFour: '4242',
            simulateDecline: false,
          }),
          params: {
            headers: {
              'Content-Type': 'application/json',
              'X-Customer-Id': cust.customerId,
            },
            tags: { phase: 'setup_topup' },
          },
        });
      }
    }
    if (topUpReqs.length > 0) {
      const topUpResponses = http.batch(topUpReqs);
      for (let k = 0; k < topUpResponses.length; k++) {
        if (topUpResponses[k].status < 200 || topUpResponses[k].status >= 300) {
          throw new Error(`Setup top-up failed with status ${topUpResponses[k].status}: ${topUpResponses[k].body}`);
        }
      }
    }
  }

  if (customerIds.length === 0) {
    throw new Error(`Setup failed: 0 test customers registered against ${BASE_URL}`);
  }
  return { customerIds };
}

export default function (data) {
  const iter = exec.scenario.iterationInTest;
  const customerId = data.customerIds[iter % data.customerIds.length];
  const meterDigits = String(100000 + (iter % 900000));

  const payload = JSON.stringify({
    customerId,
    billerId: 'ELECTROCO',
    billerServiceId: 'ELECTRICITY_BILL',
    principalAmount: 10.00,
    currency: 'EGP',
    idempotencyKey: `nfr2-${RUN_ID}-${iter}`,
    customerInputs: {
      meterNumber: `PERF-${meterDigits}`,
    },
  });

  const res = http.post(`${BASE_URL}/api/payments`, payload, {
    headers: { 'Content-Type': 'application/json' },
    tags: { phase: 'payment', name: 'POST /api/payments' },
  });

  let isCompleted = false;
  if (res.status === 201) {
    try {
      const body = res.json();
      isCompleted = body && body.status === 'COMPLETED';
    } catch (_) {
      isCompleted = false;
    }
  }

  const ok = check(res, {
    'payment status is 201': (r) => r.status === 201,
    'payment completed cleanly': () => isCompleted,
  });

  if (ok) {
    completedPayments.add(1);
    paymentErrorRate.add(false);
  } else {
    nonCompletedPayments.add(1);
    paymentErrorRate.add(true);
  }
}
