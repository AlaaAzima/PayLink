### FR-15: Multi-Biller Integration & Protocol Adapter Support

* **Priority:** Must
* **User Story:** As a System Architect, I want PayLink to integrate with at least three utility billers using distinct communication protocols and data formats (ElectroCo via synchronous REST/JSON, AquaCo via SOAP/XML, TopUpNet via asynchronous REST/JSON, and optionally NetCo via CSV), so that customers can pay all supported utilities through a unified backend interface.
* **Acceptance Criteria:**
* **Given** a customer initiates a bill payment for ElectroCo or AquaCo, **When** PayLink dispatches the request to the biller, **Then** the system translates the internal payload into synchronous REST/JSON for ElectroCo and SOAP/XML for AquaCo and parses their respective responses.
* **Given** a customer initiates a mobile recharge via TopUpNet, **When** PayLink sends the asynchronous REST/JSON request, **Then** the payment transitions to `SentToBiller` (and `Unknown` if a timeout occurs) while awaiting the final asynchronous callback from TopUpNet.
* **Given** NetCo integration is enabled, **When** batch bill processing runs, **Then** PayLink parses and generates payment records adhering strictly to the NetCo CSV schema.



---

### FR-16: Dynamic Service Fee Calculation & Promotional Waivers

* **Priority:** Must
* **User Story:** As a Finance Manager, I want PayLink to accurately calculate service fees per biller category using exact decimal arithmetic and apply zero-fee waivers during active biller promotions, so that revenue is captured without rounding errors or promotional discrepancies.
* **Acceptance Criteria:**
* **Given** no active promotion exists for the selected biller, **When** a user initiates a payment for Electricity or Water, **Then** the system adds a fixed fee of `2.50 EGP` using an exact decimal data type.
* **Given** no active promotion exists, **When** a user initiates a Mobile top-up of `50.00 EGP` (where 1.5% is `0.75 EGP`) versus `200.00 EGP` (where 1.5% is `3.00 EGP`), **Then** the system charges the minimum fee of `1.00 EGP` for the `50.00 EGP` top-up and `3.00 EGP` for the `200.00 EGP` top-up.
* **Given** no active promotion exists for an Internet biller, **When** a user pays `200.00 EGP` versus `200.01 EGP`, **Then** the system applies a `2.00 EGP` fee for amounts up to `200.00 EGP` and a `4.00 EGP` fee for amounts strictly above `200.00 EGP`.
* **Given** an active promotion is configured for a specific biller, **When** a user initiates a payment for that biller, **Then** the calculated service fee is set to `0.00 EGP` for the transaction.



---

### FR-17: Agent Assisted Payments & Commission Payout

* **Priority:** Should
* **User Story:** As a Retail Agent, I want to pay utility bills on behalf of customers and automatically earn 40% of the collected service fee credited directly to my Agent wallet via a ledger entry upon payment completion, so that I am compensated accurately for facilitating transactions.
* **Acceptance Criteria:**
* **Given** an authenticated Agent initiates a bill payment on behalf of a customer with a `2.50 EGP` service fee, **When** the payment reaches the `Completed` state, **Then** the system credits `1.00 EGP` (40% of `2.50 EGP`) in exact decimal format directly to the Agent's wallet via a dedicated ledger entry.
* **Given** an Agent initiates a payment during an active `0.00 EGP` promotion or the payment transitions to `Failed`, **When** the transaction finalizes, **Then** `0.00 EGP` commission is credited to the Agent's wallet.



---

### FR-18: Single-Transaction & Tiered Daily Payment Limits

* **Priority:** Must
* **User Story:** As a Compliance Officer, I want PayLink to enforce minimum and maximum single-payment thresholds as well as KYC-tier daily cumulative limits, so that the platform complies with financial regulations and mitigates fraud exposure.
* **Acceptance Criteria:**
* **Given** any user initiates a bill payment, **When** the principal payment amount is less than `5.00 EGP` or greater than `10,000.00 EGP` per transaction, **Then** PayLink rejects the transaction before dispatching to the biller and returns a limit-exceeded validation error.
* **Given** a `Basic` tier user has already completed `4,500.00 EGP` in payments within the current calendar day, **When** they attempt a new payment of `500.01 EGP` today, **Then** PayLink blocks the transaction for exceeding the `5,000.00 EGP` daily limit.
* **Given** a `Verified` tier user has completed `25,000.00 EGP` in payments today, **When** they initiate a valid `5,000.00 EGP` payment, **Then** PayLink permits the transaction up to the `30,000.00 EGP` daily ceiling.



---

### FR-19: Payment Velocity Rate-Limiting & Temporary Account Lock

* **Priority:** Should
* **User Story:** As a Fraud Analyst, I want PayLink to automatically block any account that submits more than 5 payment attempts within a rolling 60-second window for 10 minutes, so that automated abuse and rapid card/wallet draining are halted immediately.
* **Acceptance Criteria:**
* **Given** an account has submitted 5 payment requests within the last 60 seconds, **When** a 6th payment request is submitted before 60 seconds have elapsed since the 1st request, **Then** PayLink rejects the request and sets the account status to temporarily blocked for 10 minutes.
* **Given** an account is under a velocity block, **When** the user attempts any payment at minute 9, **Then** the request is rejected; **When** 10 minutes have elapsed, **Then** the temporary velocity block expires automatically.



---

### FR-20: Payment Reference Search & Full State History View

* **Priority:** Must
* **User Story:** As a Customer Support Agent, I want to search for any payment using its unique reference ID and inspect its complete chronological state transition history, so that I can troubleshoot failed or pending transactions accurately.
* **Acceptance Criteria:**
* **Given** a valid payment reference exists in PayLink, **When** a Support Agent queries that reference, **Then** the system returns the payment summary along with every state transition (e.g., `Initiated`, `FundsHeld`, `SentToBiller`, `Completed`, `Failed`, `Unknown`, `Refunded`) and corresponding timestamps.
* **Given** a Support Agent searches for a non-existent payment reference, **When** the query executes, **Then** the system returns a clear "Payment reference not found" response without throwing an unhandled error.



---

### FR-21: Manual Account Block & Unblock Management

* **Priority:** Should
* **User Story:** As a Customer Support Agent, I want to manually block or unblock a user account, so that I can freeze compromised accounts or restore access after customer verification.
* **Acceptance Criteria:**
* **Given** an active user account, **When** a Support Agent executes a block action with a mandatory reason, **Then** the account status updates to `BLOCKED` and all subsequent payment initiations from that account are rejected.
* **Given** a manually `BLOCKED` user account, **When** a Support Agent executes an unblock action with a reason, **Then** the account status returns to `ACTIVE` and the user can resume initiating payments.



---

### FR-22: Dual-Channel Payment Status Notifications (SMS & Push)

* **Priority:** Must
* **User Story:** As a Customer, I want to receive both an SMS and a push notification whenever my bill payment completes or fails, so that I have immediate confirmation of my transaction outcome.
* **Acceptance Criteria:**
* **Given** a customer's bill payment transitions to `Completed`, **When** the state change commits, **Then** PayLink dispatches both an SMS and a push notification containing the payment reference, biller, and amount to the customer.
* **Given** a customer's bill payment transitions to `Failed`, **When** the failure is recorded, **Then** PayLink dispatches both an SMS and a push notification informing the customer of the failed transaction.



---

### FR-23: Notification Delivery Retry & Undelivered Fallback

* **Priority:** Should
* **User Story:** As a System Operator, I want failed SMS or push notifications to automatically retry up to 3 times before being marked as undelivered, so that transient gateway outages do not cause silent notification loss.
* **Acceptance Criteria:**
* **Given** an initial SMS or push notification dispatch fails due to a provider error or timeout, **When** the retry worker processes the failure, **Then** PayLink retries delivery up to 3 additional attempts.
* **Given** a notification fails on its initial send and all 3 subsequent retry attempts, **When** the 3rd retry fails, **Then** PayLink stops retrying and updates the notification record status to `UNDELIVERED`.



---

### FR-24: Runtime Fee & Limit Configuration Management

* **Priority:** Should
* **User Story:** As a System Administrator, I want to update service fee rules, promotional zero-fee toggles, and transaction limits at runtime without redeploying the application, so that business and regulatory changes take effect immediately with zero downtime.
* **Acceptance Criteria:**
* **Given** an authenticated Admin updates a biller's fee configuration, promotional flag, or single/daily transaction limit via the admin interface, **When** the configuration change is saved, **Then** subsequent payment requests immediately enforce the updated values without restarting or redeploying backend services.
* **Given** an Admin submits an invalid configuration (e.g., negative fee amount or minimum limit greater than maximum limit), **When** attempting to save, **Then** PayLink rejects the update and preserves the existing valid configuration.



---

### FR-25: Comprehensive Financial & Administrative Audit Logging

* **Priority:** Must
* **User Story:** As an Internal Auditor, I want every money movement and administrative/support state-changing action to be recorded in an immutable audit log capturing who performed it, when it occurred, and why, so that full financial traceability and accountability are maintained.
* **Acceptance Criteria:**
* **Given** any money movement occurs (wallet debit, biller settlement, agent commission credit, or refund) or an Admin/Support user performs a privileged action (account block/unblock, fee/limit edit, refund approval), **When** the operation executes, **Then** PayLink writes an audit record containing the actor ID/role, exact UTC timestamp, action type, affected entity/amount, and reason/justification.
* **Given** an audit log entry has been persisted, **When** any user or service attempts to modify or delete the entry, **Then** the system denies the mutation to preserve log integrity.



---

### FR-26: Automated Daily Biller Settlement Reconciliation

* **Priority:** Should
* **User Story:** As a Finance Reconciliation Specialist, I want PayLink to generate a daily reconciliation report by comparing internal payment records against each biller's settlement file and flagging any discrepancies, so that missing settlements or amount mismatches can be resolved promptly.
* **Acceptance Criteria:**
* **Given** a biller's daily settlement file is ingested into PayLink, **When** the daily reconciliation job runs, **Then** it matches records by payment reference and generates a report summarizing matched transactions, total settled amounts, and any discrepancies.
* **Given** a transaction exists in PayLink as `Completed` but is missing from the biller's settlement file, exists in the settlement file but is `Failed`/missing in PayLink, or has a mismatched monetary amount, **When** the reconciliation job evaluates the record, **Then** the report explicitly flags the transaction with the specific discrepancy type.



---

### FR-27: Customer Refund Request & Support Approval Workflow

* **Priority:** Could
* **User Story:** As a Customer, I want to submit a refund request for a completed payment that requires Support approval before funds are returned, so that erroneous or disputed charges can be formally reviewed and credited back to my wallet.
* **Acceptance Criteria:**
* **Given** a payment is in the `Completed` state and has no existing open or approved refund request, **When** the customer submits a refund request with a reason, **Then** PayLink creates a refund record in `PENDING_APPROVAL` status without altering the wallet balance yet.
* **Given** a refund request is in `PENDING_APPROVAL` status, **When** a Support Agent approves the request, **Then** PayLink credits the refunded amount back to the customer's wallet, transitions the payment to `Refunded` (and updates the refund status to `APPROVED`), and records the approval in the audit log.
* **Given** a payment is in `Failed`, `SentToBiller`, or `Unknown` status, **When** a customer attempts to request a refund, **Then** PayLink rejects the request because only `Completed` payments are eligible for refunds.



---

### FR-28: Daily Operational & Financial Summary Dashboard

* **Priority:** Could
* **User Story:** As a System Administrator, I want to view daily aggregated totals for payment volume, service fees earned, agent commissions paid, and failure counts broken down per biller, so that I can monitor platform revenue and biller health at a glance.
* **Acceptance Criteria:**
* **Given** transactions have occurred on a selected date, **When** an Admin views the daily summary report, **Then** PayLink displays exact decimal totals for completed payment volume, service fees earned, agent commissions paid, and total failed payment counts grouped individually by ElectroCo, AquaCo, TopUpNet, and NetCo (if active).
* **Given** a biller had zero transactions on the selected date, **When** the Admin views the daily summary, **Then** that biller is displayed with `0` counts and `0.00 EGP` monetary totals rather than being omitted.
* ---------------------------------------------------------------------------

* ### NFR-1: Correctness & Financial Consistency

* **Requirement Statement:** The system must guarantee strict transactional integrity and idempotency across all wallet and payment operations, ensuring that concurrent payment executions and duplicate request retries never result in double charges or negative wallet balances.
* **Target Metric:** `0` double charges and `0` negative wallet balance occurrences (`< 0.00 EGP`) under concurrent execution and duplicate submission scenarios.
* **Verification Method:** Automated integration and concurrency test suite executing simultaneous payment requests against a single wallet and replaying duplicate idempotency keys, asserting final wallet balance accuracy and single-charge ledger entries.

---

### NFR-2: Performance & Sustained Throughput

* **Requirement Statement:** The payment processing pipeline must handle high-volume burst traffic without request drops, deadlocks, or queuing degradation when communicating with downstream utility billers.
* **Target Metric:** Sustain `100` transactions per second (`TPS`) continuously for `60` consecutive seconds (`6,000` total payments) against mock biller endpoints.
* **Verification Method:** Automated load test (e.g., using k6, JMeter, or Gatling) simulating `100 TPS` across supported billers for `1` full minute against mock biller services, verifying sustained throughput and clean completion of all payment state transitions.

---

### NFR-3: Resilience & Biller Fault Isolation

* **Requirement Statement:** Failures, high latency, or complete unavailability of an individual external biller integration must be isolated so that payment processing and responsiveness for all other operational billers remain unaffected.
* **Target Metric:** `0%` degradation or blocking of payment requests routed to healthy billers when `1` or more active billers experience timeouts or outages.
* **Verification Method:** Fault-injection integration tests simulating HTTP timeouts and connection failures on a single biller adapter (e.g., AquaCo or TopUpNet) while concurrently submitting payments to healthy billers (e.g., ElectroCo), verifying uninterrupted processing on active billers.

---

### NFR-4: Modifiability & Biller Adapter Extensibility

* **Requirement Statement:** Onboarding a new utility biller into PayLink must be fully encapsulated within the Biller Integration module and externalized configuration files, requiring zero modifications to core wallet, ledger, fee, limit, or orchestration modules.
* **Target Metric:** `0` lines of code modified in core domain and orchestration modules when adding a new utility biller.
* **Verification Method:** Codebase pull-request and static dependency inspection during onboarding of a new biller adapter (e.g., adding NetCo), confirming all code changes are strictly isolated to the Biller Integration package and configuration files.

---

### NFR-5: Auditability & Immutable Traceability

* **Requirement Statement:** Every financial movement (wallet debits, credits, holds, releases, refunds, and agent commissions) and every administrative or support state-changing action must generate an immutable audit trail entry capturing the acting identity, exact timestamp, and justification.
* **Target Metric:** `100%` audit coverage across all money movements and administrative/support actions (`who`, `when`, and `why` populated on every entry) with `0` permitted updates or deletions to persisted audit records.
* **Verification Method:** Automated end-to-end integration tests verifying a 1:1 correspondence between ledger/admin mutations and audit log entries with required metadata fields, paired with database permission/constraint tests confirming `UPDATE` and `DELETE` operations on the audit table are rejected.

---

### NFR-6: Testability & Domain Logic Code Coverage

* **Requirement Statement:** Core business and domain logic (covering fee rules, limit validation, velocity checks, state machine transitions, and ledger calculations) must be designed for isolated unit testing and automatically verified on every build.
* **Target Metric:** At least `70%` (`>= 70%`) line coverage on domain logic modules.
* **Verification Method:** Automated code coverage instrumentation (e.g., JaCoCo, Coverage.py, or Jest/Istanbul) integrated into the CI pipeline that measures domain layer line coverage and fails the build if coverage drops below `70%`.
* --------------------------------------------------------------

* | ID | Ambiguity / Open Question | Team Decision | Impacted FRs / Modules |
| --- | --- | --- | --- |
| **OQ-01** | **Daily Limit Calculation & Reset Boundary:** Does the `5,000.00 EGP` (Basic) / `30,000.00 EGP` (Verified) daily limit include the service fee or evaluate strictly the principal bill amount, and does the daily counter reset at `00:00 UTC` or `00:00` Cairo local time (`Africa/Cairo`)? | Daily limits are evaluated strictly against the **principal bill amount** (excluding service fees) to align with the `5.00 EGP`–`10,000.00 EGP` single-payment principal limits. The daily cumulative counter resets at **`00:00` Cairo local time (`Africa/Cairo`)**, matching Egyptian banking/wallet settlement days (timestamps remain stored in UTC). | FR-16, FR-18, Limit Validation Engine |
| **OQ-02** | **Held Funds & In-Flight States vs. Daily Limit:** When a payment is in an active non-terminal state (`FundsHeld`, `SentToBiller`, or `Unknown`), does its principal amount count toward the user's daily limit? | **Yes.** Any payment in `FundsHeld`, `SentToBiller`, `Unknown`, or `Completed` status counts toward the daily limit to prevent users from bypassing limits by firing parallel asynchronous requests. If a payment transitions to `Failed` (or is refunded), its reserved daily limit quota is immediately released back to the user. | FR-15, FR-18, NFR-1, Limit & State Machine Modules |
| **OQ-03** | **Velocity Rule Scope & Agent Exemption:** Does the `> 5` payments in `60` seconds rule count all initiated payment attempts or only `Completed` payments, and does it apply to Retail Agents paying on behalf of multiple distinct customers? | The sliding `60`-second window counts **all initiated payment requests** (from `Initiated` onward, including failed/rejected attempts) to stop rapid-fire card/wallet testing. For **Customers**, the limit applies per account (`> 5` requests triggers a `10`-minute block). For **Agents**, the limit is scoped per `(agent_id, customer_account_number)` pair rather than globally across the Agent's account, allowing legitimate high-footfall retail counter operations without blocking the Agent. | FR-17, FR-19, Fraud / Rate-Limiting Middleware |
| **OQ-04** | **Agent Commission Rounding & Refund Clawback:** How are fractional piasters rounded when calculating the `40%` Agent commission (e.g., `40%` of a `1.00 EGP` mobile top-up fee is `0.40 EGP`, while `40%` of `1.01 EGP` is `0.404 EGP`), and what happens to the commission if a `Completed` payment is subsequently `Refunded`? | Commission calculations use exact decimal arithmetic (`DECIMAL(19,4)` intermediate precision) rounded to `2` decimal places (`0.01 EGP`) using **`HALF_EVEN` (Banker's Rounding)** when crediting the Agent's wallet. When a `Completed` payment transitions to `Refunded` via FR-27, the system executes an automatic **commission clawback debit ledger entry** against the Agent's wallet (allowing the Agent's commission sub-balance to go negative if already withdrawn, rather than blocking the customer refund). | FR-16, FR-17, FR-25, FR-27, Ledger & Wallet Service |
| **OQ-05** | **Nightly Reconciliation & `Unknown` State Resolution:** If an asynchronous or timed-out payment remains in `Unknown` after status-poll retries, how does the daily biller settlement file resolve it to `Completed` or `Failed`? | During the nightly reconciliation job, any internal payment in `Unknown` is matched by payment reference against the biller's settlement file: **(1)** if present as settled in the biller file, it transitions `Unknown -> Completed` (finalizing the wallet debit, triggering Agent commission if applicable, and sending the completion notification); **(2)** if explicitly marked failed or absent from a finalized biller settlement file after the biller's settlement cutoff window, it follows the two-step lifecycle by first transitioning `Unknown -> Failed` and then `Failed -> Refunded` when the held customer funds are released back to the available wallet balance, triggering the failure notification. All state transitions are logged in the audit trail. | FR-15, FR-17, FR-22, FR-25, FR-26, Reconciliation Worker |
| **OQ-06** | **Promotion Overlap Rule:** FR-16 specifies `0.00 EGP` fee during an active promotion for "a chosen biller." If an Admin activates a promotion on a second biller while another biller already has an active promotion, should the request be rejected or replace the existing promotion? | Only **one biller promotion may be active at a time** across the platform. If an Admin attempts to activate a promotion on Biller B while Biller A's promotion is active, the API **rejects the request (`409 Conflict`)** with an explicit message identifying the currently active promotion, requiring the Admin to explicitly deactivate Biller A's promotion first (ensuring deliberate financial sign-off and distinct audit records for both actions). | FR-16, FR-24, FR-25, Admin Configuration Service |
| **OQ-07** | **Partial vs. Exact Bill Amount Payments:** When paying utility bills (such as ElectroCo, AquaCo, or NetCo), can a customer pay an arbitrary partial amount less than the inquired bill balance, or must they pay the exact inquired amount? | Customers must pay the **exact inquired bill amount** for postpaid utility billers (ElectroCo, AquaCo, NetCo) and cannot submit partial or overpayment amounts; the backend validates that the submitted principal matches the cached bill inquiry amount (within `0.00 EGP` tolerance). Custom user-entered principal amounts (subject to `5.00 EGP`–`10,000.00 EGP` limits) are permitted **only** for prepaid top-up billers (`TopUpNet`). | FR-15, FR-18, Biller Integration & Validation Engine |
