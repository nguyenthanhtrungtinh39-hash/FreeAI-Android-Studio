# PYZ Intelligence Dataset v1 — Starter Card

## Identity

- Name: PYZ Intelligence Dataset v1 (starter)
- Format: JSONL chat conversations
- Intended use: supervised fine-tuning experiments for general reasoning and software engineering
- Current contents: 12 authored training examples, 3 validation examples, and 5 held-out benchmark prompts
- Languages: primarily English in this initial seed; Vietnamese examples should be added in a separately reviewed expansion
- Status: experimental seed only; far too small to establish broad model competence

## Scope

Included topics: algorithmic complexity, debugging, Java/Kotlin, Android, Gradle, testing, software architecture, and elementary mathematics.

Excluded from this dataset's scope: AI safety-policy lessons and safety-policy instruction data. Those are maintained separately by the designated collaborator. This exclusion does not remove runtime protections from the product.

## Provenance and rights

The examples in this starter set were newly authored for this repository. They are not scraped from private conversations, books, websites, or third-party datasets. No external corpus is bundled. Before adding future data, record its source, license, allowed use, collection date, transformations, and removal/contact process. Do not add secrets, personal data, private chats, or copyrighted dumps without a valid basis.

## Quality limitations

- The set is small and hand-authored; it is not representative of broad real-world coding or reasoning tasks.
- Answers have not undergone independent expert review.
- The benchmark is a prompt-and-rubric starter, not a standardized or externally validated benchmark.
- Validation loss alone is not evidence of improved reasoning.
- The initial seed is suitable only for testing the data pipeline and a tiny smoke run, not for claiming a strong PYZ model.

## Required review before expansion

For every new record, reviewers should check correctness, clarity, uniqueness, difficulty, answer completeness, source rights, and whether the answer can be independently verified. Maintain separate train, validation, and benchmark sets; do not train on benchmark prompts or answers.
