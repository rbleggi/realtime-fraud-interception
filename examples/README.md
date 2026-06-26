# Examples

This directory contains illustrative examples for implementing the real-time fraud interception architecture.

These examples are reference implementations - they are not production code from any specific institution and are not intended to be deployed without review and adaptation.

---

## event-schema/

**[transaction-event.json](event-schema/transaction-event.json)** - JSON Schema definition for the transaction event published by the Authorization Interceptor to the Event Router.

This schema defines:
- Required fields for fraud evaluation (amount, merchant, account tokens, channel type)
- Optional fields that improve evaluator accuracy when available (velocity signals, device fingerprint, geolocation)
- Tokenization requirements for account and card identifiers
- Metadata fields for routing and versioning

Use this schema as the starting point for your institution's event definition. Extend it with fields your fraud evaluator can consume and that are available at the authorization point in your system.

---

## Using These Examples

1. Review the schema against your fraud evaluator's documented input format.
2. Identify which optional fields your evaluator can use and which data sources in your authorization path can provide them.
3. Identify any required fields your evaluator needs that are not in the base schema, and extend the schema before implementation.
4. Validate that tokenized account and card identifiers are used throughout - never raw PANs (primary account numbers) in the event payload.

See the [Integration Guide](../README.md#integration-guide) section in the main README for the full integration sequence.
