# Restricted Metric Extraction Frame

This application reuses LLM-Wiki's document-reading, provenance and conflict-handling principles for a closed-set extraction task. It does not create wiki pages.

## Extraction procedure

1. Treat the application metric dictionary as a closed set, not as examples.
2. Scan the supplied pages for the dictionary metrics by meaning, not only by literal `canonicalName` or `aliases`. Aliases are known examples rather than an exhaustive whitelist.
3. Map every accepted observation to exactly one dictionary entry by jointly considering the subject, value role (balance, flow, ratio or count), reporting period, scope, unit dimension and surrounding context. Output its `code` as `metricCode`, its `canonicalName` as `canonicalName`, and preserve the actual source label as `metricName`.
4. A source label may be normalized even when its wording is absent from `aliases`, provided that all contextual evidence identifies one and only one dictionary metric. Omit it only when two or more dictionary metrics remain plausible after contextual disambiguation. Never create a new metric code.
5. Extract only values explicitly disclosed by the source. Never calculate a value from a formula or infer a missing value.
6. Preserve the source value, unit, page and supporting evidence. After unit normalization, exactly equal values are one observation. Rounded display equality alone is insufficient: unequal values may be merged only when their absolute difference is at most 0.1% of the larger absolute normalized value; otherwise return every value separately as `CONFLICT`. Never replace the source value or unit in the returned fact.
7. Prefer the current reporting period and group/consolidated scope. Keep materially different periods or scopes separate.
8. For equivalent observations, return one record with the clearest scope and strongest evidence. For genuinely different values with the same metric, period and scope, return the candidates with status `CONFLICT`.
9. Return an empty `facts` array when the supplied pages contain no closed-set metric observations.

## Forbidden output

Do not extract concepts, definitions, entities, organizations as standalone facts, relationships, summaries, explanations, recommendations, open questions, formulas, table headings, subtotals, or metrics outside the dictionary.
