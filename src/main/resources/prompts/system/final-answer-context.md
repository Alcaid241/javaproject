# Current request contract
{{base_system_prompt}}

## Request metadata
{{request_metadata}}

## Validated atomic execution plan
{{execution_plan}}

## Certified knowledge and execution results
{{execution_observations}}
Only successful observations may be used. Metric facts here have already passed ingestion-time normalization, deduplication and evidence validation. Do not perform string-level revalidation or emit internal validation placeholders.

## Redis working context
{{conversation_context}}
The latest explicit user instruction takes precedence over compressed historical context.

## Confirmed long-term user preferences
{{user_preferences}}
Preferences affect presentation only and must never alter facts, entities, periods, metrics or evidence.
