# Bank annual-report MCP parser

This service is called only by the knowledge-document upload pipeline. User questions continue through the normal intent, planning and ReAct pipeline.

## Run locally

```powershell
docker compose -f docker-compose.annual-report.yml up -d --build
```

When the parser runs in Docker and Java runs on the host, set:

```text
ANNUAL_REPORT_MCP_BASE_URL=http://localhost:8088
ANNUAL_REPORT_MCP_DOCUMENT_ROOT=file:///data/knowledge
```

Both processes then see the same `data/knowledge/{userId}/{documentId}.pdf` hierarchy. The container mount is read-only.

The image pins Python 3.12 and installs Poppler plus Tesseract Chinese/English OCR. Production deployments should set `ANNUAL_REPORT_MCP_TOKEN`, restrict port 8088 to the application network, and tune concurrency/page limits from environment variables.

Health check: `GET /health`. Tool discovery: `GET /mcp/tools`. Extraction: `POST /mcp/tools/annual_report.extract_metrics`.
