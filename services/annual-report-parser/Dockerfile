FROM python:3.12-slim-bookworm

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    ANNUAL_REPORT_HOST=0.0.0.0 \
    ANNUAL_REPORT_PORT=8088 \
    ANNUAL_REPORT_ALLOWED_ROOTS=/data/knowledge \
    OCR_LANGUAGE=chi_sim+eng

RUN apt-get update \
    && apt-get install -y --no-install-recommends poppler-utils tesseract-ocr tesseract-ocr-chi-sim tesseract-ocr-eng \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY annual_report_parser ./annual_report_parser

USER 65532:65532
EXPOSE 8088
CMD ["python", "-m", "annual_report_parser.server"]
