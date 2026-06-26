# Contributing

This repository documents a pattern for real-time fraud interception in mid-market financial institutions. Contributions that improve the architecture, correct errors, or document implementation experience from real deployments are welcome.

---

## What to Contribute

**Architecture improvements**
If you have implemented inline fraud interception and found a better approach to any of the four components, open a pull request with the proposed change and the reasoning. Architecture Decision Records (in the [Design Decisions](README.md#design-decisions) section of the README) document why decisions were made - a proposal to change a decision should engage with the existing reasoning.

**Integration experience**
If you have implemented this architecture (or a variation of it) at a community bank, credit union, or digital lender, documenting what worked differently from the guide is more valuable than correcting the guide to match a single institution's specifics. Consider opening an issue describing what you found.

**Corrections**
Factual errors in the documentation - incorrect latency estimates, incorrect regulatory citations, outdated specification references - can be corrected via pull request. Include a source or reasoning in the pull request description.

**Schema extensions**
If your fraud evaluator requires fields not in the transaction event schema, and those fields would be useful to other institutions, open a pull request extending the schema. Mark new fields as optional. Do not remove or rename existing required fields in a pull request - that is a breaking schema change and requires a version bump.

---

## What Not to Contribute

- Proprietary code from any specific institution, including internal system names, credentials, or institution-specific configurations
- Client data, transaction data, or any real cardholder information
- Metrics or performance claims that cannot be independently verified
- Features specific to one institution's environment that would not generalize

---

## How to Adapt This for Your Institution

This architecture is a starting point, not a blueprint. Expect to adapt:

- The event schema to match your fraud evaluator's input format
- The fallback behavior to match your institution's risk policy
- The threshold values to match your fraud and false-positive targets, calibrated on your own transaction data
- The deployment configuration to match your existing cloud or on-premises infrastructure

Do not deploy without adjusting the threshold to your institution's data. A threshold calibrated on a different institution's transaction mix will produce unpredictable results.

---

## Contact

Questions about the architecture or implementation: open a GitHub issue.

For consulting engagements or implementation assistance: contact Roger Bleggi via [LinkedIn](https://www.linkedin.com/in/roger-bleggi-6b16a242/).
