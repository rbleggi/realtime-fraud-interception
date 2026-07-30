# Real-Time Fraud Interception

A technical architecture for moving fraud detection from after a transaction is approved to inside the moment of approval itself.

---

## Overview

The defining idea of this project is a single structural change: the fraud check moves from after a transaction is approved to inside the moment of approval itself. Because the check runs before the decision is committed, a risky transaction is declined before any money moves, rather than being flagged hours or days later once the loss has already occurred.

This document covers the project end to end: the problem it solves, the methodology, the software components, the request sequence, deployment, resilience, integration guidance, design decisions, and how the same pattern applies to essentially any financial institution that processes card transactions.

---

## The Problem

Most financial institutions outside the largest banks rely on retrospective detection: transactions are approved instantly and only later, in a batch review that may run hours or days afterward, are they examined for fraud. By the time fraud is identified, the money has already moved. The institution must absorb the loss or open a dispute that takes weeks, and the customer has already been harmed.

Real-time alternatives exist, but the enterprise platforms that provide them are priced and built for the largest banks (FICO Falcon, Featurespace, NICE Actimize: roughly $500,000 to $5 million per year). The result is a structural gap: thousands of mid-market institutions process transactions in real time yet still defend against fraud after the fact.

The unprotected layer is the mid-market: approximately 4,287 federally insured credit unions (NCUA Q4 2025), Community Development Financial Institutions designated to serve economically underserved communities, and community banks with under $2 billion in assets. In 2024, American consumers reported losing over $12.5 billion to fraud (FTC Consumer Sentinel Network Data Book, 2024). These institutions serve the customers most exposed to those losses.

---

## The Approach

The architecture introduces a thin layer inside the authorization path. When a transaction arrives, it is held for a few milliseconds - imperceptible to the customer - while a fraud evaluation runs. If the transaction is clean, it is approved and the money moves as normal. If it is suspicious, it is declined before any money moves.

```mermaid
flowchart LR
    subgraph TODAY ["Today - Retrospective"]
        A1[Transaction arrives] --> B1[Approved instantly]
        B1 --> C1[Fraud check runs later]
        C1 --> D1[Loss already occurred]
    end

    subgraph NEW ["This architecture - Inline"]
        A2[Transaction arrives] --> B2[Fraud check runs now]
        B2 -->|Clean| C2[Approved]
        B2 -->|Suspicious| D2[Declined]
    end
```

The change is structural, not cosmetic. Moving the check inside the authorization window removes the entire category of loss that retrospective detection creates, because the opportunity for the loss never opens.

Operationally, the difference is timing:

| | Retrospective (today) | Inline (this architecture) |
|---|---|---|
| When fraud is evaluated | After transaction approved | Before transaction approved |
| When fraud can be stopped | Cannot stop the transaction | Declines before approval |
| When losses occur | Immediately, at approval | Prevented at authorization |
| Cardholder experience | Normal approval, then dispute | Decline at point of sale |

---

## Software Architecture

### System Context

At the highest level, the system sits inside the issuer authorization path. A cardholder initiates a payment through the issuer authorization platform, which calls the interception system in line. The system evaluates each transaction against the institution's existing fraud rules engine, returns an approve or decline before the transaction completes, posts approved transactions to the core banking ledger, and emits metrics and logs to an observability platform.

Critically, the system does not replace the institution's existing systems - the fraud rules engine and the core ledger remain in place. It inserts a real-time decision point into a path the institution already operates.

### Components

```mermaid
graph TB
    subgraph EXTERNAL ["External Systems"]
        NET[Card Network]
        RULES[Fraud Rules Engine]
        ML[ML Scoring Service<br/>optional]
        CORE[Core Banking Ledger]
        OBS[Observability Platform]
    end

    subgraph SYSTEM ["Fraud Interception Layer"]
        AI[Authorization Interceptor]
        ER[Event Router<br/>Kafka / Azure Event Hub]
        FE[Fraud Evaluation]
        IA[Integration Adapter]
        FC[Feature Cache<br/>Redis]
        DL[(Decision Log<br/>fraud.decisions)]
    end

    NET -->|Auth request| AI
    AI -->|TransactionEvent| ER
    AI -.->|DecisionEvent async| DL
    ER -->|Route| FE
    FE -->|Cache lookup| FC
    FE -->|Evaluate| IA
    IA -->|Score request| RULES
    RULES -->|Score| IA
    IA -.->|Optional| ML
    FE -->|ScoreEvent| ER
    ER -->|Score| AI
    AI -->|If approved| CORE
    FE -.->|Metrics and logs| OBS

    style SYSTEM fill:#f0f4ff,stroke:#4a6fa5
    style EXTERNAL fill:#f8f9fa,stroke:#6c757d
```

**Authorization Interceptor** sits in line on the approval path. It holds each transaction the instant it arrives, publishes it as an event to the router, waits for the fraud evaluation to return, and applies the final approve or decline. If evaluation is too slow or unavailable, it applies a pre-defined fallback policy so the approval path never stalls. After every decision, it publishes a `DecisionEvent` to the Decision Log asynchronously.

**Event Router** carries the transaction to evaluation and the answer back, fast enough to beat the approval deadline. Implementation: Apache Kafka or Azure Event Hub (a high-speed messaging layer that moves data between services in milliseconds at high volume).

**Fraud Evaluation** is the orchestrating service. It reads pre-computed velocity signals from the Feature Cache, delegates scoring to the Integration Adapter, optionally combines with an ML scoring service, applies the decline threshold, and produces a `ScoreEvent`. It does not translate formats - it orchestrates.

**Integration Adapter** translates between the transaction event and the institution's existing fraud rules engine, so the rules are reused rather than rebuilt. An optional ML scoring service can be added alongside the rules. Protected by a circuit breaker: if the rules engine is unavailable or slow, the circuit opens and a safe fallback score is returned so the evaluation cycle completes without stalling.

**Feature Cache** stores pre-computed velocity signals per account (transaction counts and amounts over 1-hour, 24-hour, and 7-day windows). Fraud Evaluation reads from the cache before scoring to enrich the payload. Cache misses are handled gracefully - evaluation proceeds with the fields available in the transaction event.

**Decision Log** is a Kafka topic (`fraud.decisions`) receiving a record of every authorization decision, published asynchronously after the decision is issued. Risk and operations analysts review flagged cases through this log without touching the live authorization path.

### Request Sequence

```mermaid
sequenceDiagram
    participant C as Cardholder
    participant AI as Authorization Interceptor
    participant ER as Event Router
    participant FE as Fraud Evaluation
    participant FC as Feature Cache
    participant IA as Integration Adapter
    participant RULES as Rules Engine
    participant CORE as Core Ledger

    C->>AI: Transaction request (t=0ms)
    AI->>ER: Publish TransactionEvent (t=5ms)
    ER->>FE: Deliver event (t=10ms)
    FE->>FC: Get features for accountToken (t=12ms)
    FC-->>FE: Cached features (t=15ms)
    FE->>IA: Evaluation request + features (t=16ms)
    IA->>RULES: Scoring request (t=20ms)
    RULES-->>IA: Score (t=180ms)
    IA-->>FE: Normalized score (t=185ms)
    FE->>ER: Publish ScoreEvent (t=190ms)
    ER->>AI: Deliver score (t=195ms)

    alt Score acceptable
        AI->>CORE: Post transaction (t=200ms)
        AI->>C: Approved (t=350ms)
    else Score above threshold
        AI->>C: Declined (t=200ms)
    end

    AI-->>ER: DecisionEvent async
```

### Resilience and Fallback

Because the evaluation sits in the critical approval path, its behavior under failure is defined explicitly. Each call carries a timeout. If a response arrives in time, its decision is applied. If the call is too slow or errors, a circuit breaker trips and a pre-agreed policy decides the outcome:

- **Fail-open:** approve the transaction and flag it for asynchronous review via the Decision Log
- **Fail-closed:** decline the transaction

Either way, the channel receives a timely answer and every outcome is logged. The fallback policy is a risk decision for each institution and is configurable without a code change.

| Component | Failure | Effect | Handled by |
|---|---|---|---|
| Event Router | Unavailable | Cannot publish event | Fallback applied directly in Interceptor |
| Feature Cache | Unavailable | Features missing | Evaluation proceeds without enrichment |
| Rules Engine | Unavailable or slow | Circuit breaker opens | Fallback score (0) returned by Integration Adapter |
| Fraud Evaluation | Unavailable | No score arrives | Interceptor timeout triggers; fallback applied |

The circuit breaker on the rules engine call opens after 50% failure rate over a 10-call sliding window, waits 10 seconds before attempting recovery, and allows 3 probe calls in half-open state. These values are configurable in `application.yml`.

### Deployment

The system runs on standard cloud infrastructure inside a single virtual private network. Identical, auto-scaling copies of every service run across two availability zones behind a highly available load balancer, so a single failure never takes the approval path down. The message broker, cache, and decision log are managed, multi-zone data services.

```mermaid
graph TB
    subgraph AZURE ["Cloud - Fraud Interception Layer"]
        subgraph AKS ["Kubernetes - 2 Availability Zones"]
            AI2["Authorization Interceptor<br/>2+ replicas"]
            FE2["Fraud Evaluation +<br/>Integration Adapter<br/>2+ replicas"]
        end
        EH["Event Router<br/>Kafka / Azure Event Hub<br/>Multi-zone"]
        REDIS["Feature Cache<br/>Redis - Multi-zone"]
        KV["Secrets Manager"]
    end

    subgraph EXISTING ["Existing Institution Infrastructure"]
        AUTH2["Authorization Engine"]
        RULES2["Fraud Rules Engine"]
        CORE2["Core Banking System"]
    end

    NET2[Card Network] <-->|TLS| AI2
    AI2 <-->|TLS| EH
    EH <-->|TLS| FE2
    FE2 <-->|TLS| REDIS
    FE2 <-->|TLS| RULES2
    AI2 <-->|TLS| AUTH2
    AUTH2 <-->|existing| CORE2
    AKS -.->|secrets| KV

    style AZURE fill:#e8f0fe,stroke:#1a73e8
    style EXISTING fill:#f8f9fa,stroke:#6c757d
```

Equivalent AWS services: Amazon EKS, Amazon MSK, ElastiCache, AWS Secrets Manager. The application components are container images that run identically on any Kubernetes cluster.

---

## Key Design Properties

**Low latency.** The evaluation must answer within the approval window. The path is engineered for millisecond responses end to end.

**High availability.** No single point of failure in the approval path. Redundant, multi-zone services. A failure in one component does not cascade to the others.

**Defined fallback.** An explicit fail-open or fail-closed policy for when the check cannot answer in time. The approval path never stalls waiting for an answer that will not arrive.

**Compatibility.** Works with the institution's existing fraud rules engine and core systems. Nothing is replaced. The architecture inserts a decision point; it does not rewrite what is already there.

**Observability.** Full metrics, logs, and a decision record for every authorization. Latency is measurable at each step of the pipeline. The Decision Log supports threshold tuning, false-positive review, and audit.

**Modularity.** Components are independent and can be adopted one at a time on standard cloud infrastructure. Start with the Event Router in shadow mode before the Authorization Interceptor touches any live decision.

---

## Trade-offs

**Strengths.** The architecture stops fraud before money moves. It works with existing rules without a rip-and-replace. It is modular and affordable relative to enterprise platforms. It runs on standard cloud infrastructure. It is reusable across products and institutions.

**Considerations.** It adds a component to the critical approval path, so that component must be fast and highly available. It requires a deliberate fallback policy. Its accuracy depends on the quality of the existing fraud rules it calls. It needs low-latency engineering, monitoring, and ongoing threshold tuning. It is not a silver bullet - it cannot catch fraud the underlying rules cannot detect.

---

## Alternatives Considered

**Keeping retrospective detection.** Cheapest and simplest. Accepts losses after the fact. No change to the authorization path. Does not address the structural gap.

**Buying an enterprise platform** (FICO Falcon, NICE Actimize, Featurespace). Powerful and vendor-supported, but costs roughly $500,000 to $5 million per year and often replaces existing systems. Priced out of reach for most mid-market institutions.

**Building a full in-house machine-learning platform.** Fully tailored, but very costly and slow to build, and requires a large specialized team. Not realistic for institutions with lean engineering organizations.

This architecture targets the gap these options leave: institutions that need real-time defense but cannot absorb enterprise cost or rebuild from scratch.

---

## Applying to Any Fintech

The design depends only on three conditions that every transaction-processing business shares:

1. A moment of authorization where an approve or decline decision is made
2. Some existing risk logic that can evaluate a transaction
3. Software in that path that can be observed and intercepted

Because it relies on these universal properties rather than on any one company's systems, the same pattern applies wherever those conditions exist: neobanks and card issuers, payment processors, digital lenders, credit unions, wallets and peer-to-peer transfers, and crypto on/off-ramps. Only the name of the authorization moment changes.

---

## Integration Guide

### Before You Start

Answer these questions before beginning integration work.

**1. Where does your card authorization run?** The Authorization Interceptor integrates into the card authorization path. If your authorization is handled by a core banking processor (FIS, Fiserv, Jack Henry), the interceptor may integrate at the host-to-host message level. Identify your authorization entry point before any other work.

**2. What fraud evaluation system do you currently operate?** The Integration Adapter connects to your existing fraud rules engine. Document the input format your evaluator accepts and the output format it returns before any integration work begins.

**3. What is your authorization latency budget?** Typical end-to-end authorization windows are 1.5 to 2.5 seconds. Measure your current latency baseline before adding the fraud evaluation step.

**4. What is your fallback policy?** Define whether the system fails open (approve on evaluator timeout) or fails closed (decline). This is a risk policy decision, not a default. Document it before deployment.

### Phase 1 - Instrument and Measure (Weeks 1-2)

Add logging to your existing authorization path: request timestamp, decision timestamp, and latency distribution (p50, p95, p99). Also measure your fraud evaluator's current average response time. This is your baseline. Every subsequent phase is measured against it.

### Phase 2 - Deploy the Event Router in Shadow Mode (Weeks 3-5)

Deploy Kafka or Azure Event Hub. Route a copy of each authorization event to the fraud evaluator. Discard the score - do not affect any live decision. Shadow mode validates that the router handles production volume, the evaluator responds within the latency budget, and the event schema matches the evaluator's expected input.

Do not proceed to Phase 3 until you have run at least one full business day in shadow mode with no latency degradation and no data format errors.

### Phase 3 - Deploy the Integration Adapter (Weeks 6-8)

The Integration Adapter translates the transaction event into the evaluator's format. Define fallback behavior before deployment: what happens when the evaluator does not respond within the timeout. Configure the circuit breaker thresholds in `application.yml`.

### Phase 4 - Deploy the Authorization Interceptor in Staged Rollout (Weeks 9-12)

1% of traffic first. Monitor decline rates, latency, and false-positive rate. If within expected ranges, expand to 10%, 25%, 50%, then 100%. At each stage, compare authorization approval rates against the Phase 1 baseline. A sudden drop in approval rates indicates a threshold calibration problem.

Deploy with a bypass route. The interceptor must be removable from the authorization path without a full deployment cycle if a critical issue is found in production.

### Phase 5 - Calibrate and Operate

The first 30 days after full deployment are a calibration period. Monitor false-positive rate (legitimate transactions declined), false-negative rate (fraudulent transactions approved), latency distribution against baseline, and circuit breaker trigger rate. Threshold adjustment is iterative - do not lock thresholds after initial calibration.

---

## Design Decisions

### ADR-001 - Event-Driven Architecture

**Decision:** Route transaction data through a messaging layer (Kafka or Azure Event Hub) rather than via synchronous HTTP calls between the Authorization Interceptor and Fraud Evaluation.

**Reasons:** Decoupling - a slow or unavailable evaluator does not stall the interceptor; the fallback policy is enforced by timeout without the interceptor knowing why the evaluator did not respond. Latency observability - per-event timestamps at each stage make latency measurable where synchronous calls give only end-to-end figures. Replay and audit - events are retained for a configurable window, enabling replay against updated rules without re-processing live transactions.

**Trade-off:** Requires messaging infrastructure and adds response correlation complexity. For institutions starting without Kafka, synchronous HTTP with a circuit breaker and aggressive timeout is a valid starting point. The event-driven pattern is the recommended production architecture.

### ADR-002 - Separated Deployable Units

**Decision:** Two independently deployable Spring Boot applications (`authorization-interceptor` and `integration-adapter`) backed by managed infrastructure services (Kafka, Redis), rather than a single monolithic application.

**Reasons:** Failure isolation - a failure in the integration-adapter is contained; the authorization-interceptor continues and applies its fallback. Independent deployment - the integration-adapter (field mappings, thresholds, evaluator integrations) changes most frequently and can be updated and redeployed without touching the authorization-interceptor. Independent scaling - if the evaluator is slow, additional integration-adapter instances can be added to drain the Kafka queue faster without scaling the authorization-interceptor.

**Trade-off:** Two services and two infrastructure dependencies to deploy and monitor instead of one. Mitigated by a shared correlation ID on every log line across both services and a single Docker Compose or Helm chart that brings up the full stack together.

### ADR-003 - Inline Interception over Post-Transaction Detection

**Decision:** Fraud evaluation runs before the authorization decision, not after.

**Reasons:** Loss timing - post-transaction detection identifies fraud after funds have moved; inline interception prevents the loss at authorization. Chargeback volume - completed fraudulent transactions generate chargebacks with per-incident fees and network dispute ratio penalties. Account takeover dynamics - ATO sequences that trigger the evaluator on the first or second transaction are stopped before the full sequence completes.

**Trade-off:** False positives result in immediate declines of legitimate transactions at the point of sale. Managed by starting with a conservative (permissive) threshold and tightening based on production data. Post-transaction monitoring should be retained as a secondary layer for fraud types not detectable at authorization time.

---

## Glossary

**Account takeover (ATO).** Fraud where an attacker gains access to a legitimate cardholder's account and initiates transactions. The costliest individual fraud type in the United States: over $15 billion in losses and 6 million consumers affected in 2025 (Javelin Strategy & Research, 2026).

**Apache Kafka.** An open-source software system for moving data between applications at high speed and high volume. Used as the Event Router in this architecture.

**Authorization window.** The time limit within which a card authorization must complete. Card networks impose end-to-end limits - typically under 2 to 3 seconds. All inline fraud evaluation must complete within this window.

**Azure Event Hub.** Microsoft Azure's cloud-hosted messaging service, functionally equivalent to Apache Kafka. Used as an alternative when the institution runs on Azure.

**Circuit breaker.** A software pattern that monitors calls to a dependency and, when failures exceed a threshold, stops making calls temporarily and falls back to a default behavior. Used in the Integration Adapter to protect the authorization path from rules engine outages.

**CDFI.** Community Development Financial Institution. A federally designated institution certified by the U.S. Treasury's CDFI Fund to serve economically underserved communities.

**Chargeback.** A transaction reversal initiated by the cardholder's bank when a fraudulent or disputed transaction is identified after the fact. Each chargeback carries per-incident fees and counts against the institution's dispute ratio with card networks.

**Decision Log.** The `fraud.decisions` Kafka topic that receives a record of every authorization decision asynchronously. Used by risk and operations teams for review, threshold tuning, and audit.

**Fail-open / Fail-closed.** The fallback behavior when the fraud evaluator does not respond within the timeout. Fail-open approves the transaction and flags it for asynchronous review. Fail-closed declines it. Which to use is a risk policy decision for each institution.

**False negative.** A fraudulent transaction scored below the threshold and allowed through. Results in fraud losses.

**False positive.** A legitimate transaction scored above the threshold and declined. Results in cardholder friction.

**Feature Cache.** The Redis cache that stores pre-computed velocity signals per account. Fraud Evaluation reads from it before scoring to enrich the evaluation payload.

**Inline interception.** Fraud evaluation that occurs before the authorization decision is made. Contrast with retrospective detection.

**Integration Adapter.** The component that translates between the transaction event schema and the institution's existing fraud rules engine. The component most likely to change between institutions.

**Merchant Category Code (MCC).** A four-digit code that classifies the type of merchant. Used as a risk signal by fraud evaluators.

**PAN.** Primary Account Number. The card number. Must never appear in event payloads or logs. This architecture uses tokenized identifiers throughout.

**Retrospective detection.** Fraud evaluation that occurs after authorization is complete - in batch or in a streaming feed of completed transactions. Contrast with inline interception.

**Threshold.** The risk score above which a transaction is declined. Calibrated based on the institution's production data. Requires active management over time.

**Velocity signal.** A measure of how many transactions (or how much total amount) an account has had in a recent time window. Stored in the Feature Cache.

---

## Repository Structure

```
README.md                         This document
CONTRIBUTING.md                   How to contribute and adapt
examples/
  event-schema/
    transaction-event.json        JSON Schema for the transaction event
src/                              Reference implementation (Java 17 / Spring Boot 3)
  pom.xml                         Maven parent (multi-module)
  common/                         Shared event types (TransactionEvent, ScoreEvent, DecisionEvent)
  authorization-interceptor/      HTTP endpoint, Kafka producer, decision log publisher
  integration-adapter/            Fraud Evaluation service + Integration Adapter + Feature Cache
```

---

## Author

Roger Bleggi - software engineer specializing in event-driven microservices for regulated financial institutions.

- GitHub: [github.com/rbleggi](https://github.com/rbleggi)
- LinkedIn: [linkedin.com/in/roger-bleggi-6b16a242](https://www.linkedin.com/in/roger-bleggi-6b16a242/)

---

## License

Licensed under the [Apache License 2.0](LICENSE): free to use, adapt, and deploy at your institution, including commercially. See [CONTRIBUTING.md](CONTRIBUTING.md) for how to contribute improvements.
