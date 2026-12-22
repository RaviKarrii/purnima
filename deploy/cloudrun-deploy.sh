#!/usr/bin/env bash
#
# Deploy Purnima to Google Cloud Run.
#
# Cost profile for 5-10 users (measured footprint: ~150 MB RSS, 0.1-0.4 s per API call):
#   * min-instances=0  -> scale to zero, no charge while idle
#   * max-instances=3  -> hard ceiling, so a flood cannot turn into a surprise bill
#   * 512Mi / 1 vCPU   -> 2x what the app needs, still inside Cloud Run's monthly free tier
# Region defaults to asia-south1 (Mumbai), which is Cloud Run Tier 1 pricing and closest to
# Indian users.
#
# Usage:
#   PROJECT=my-gcp-project ./deploy/cloudrun-deploy.sh
#   PROJECT=my-gcp-project SKIP_BUILD=1 IMAGE=... ./deploy/cloudrun-deploy.sh
#
# Optional environment:
#   PURNIMA_API_KEY     -> turns on API-key protection for /api/**
#   PURNIMA_EPHE_PATH   -> path inside the image holding .se1 files (needs a custom image)
#
set -euo pipefail

: "${PROJECT:?set PROJECT to your GCP project id}"

REGION="${REGION:-asia-south1}"
SERVICE="${SERVICE:-purnima}"
IMAGE="${IMAGE:-gcr.io/${PROJECT}/${SERVICE}:$(git rev-parse --short HEAD 2>/dev/null || echo latest)}"
MAX_INSTANCES="${MAX_INSTANCES:-3}"
MIN_INSTANCES="${MIN_INSTANCES:-0}"
MEMORY="${MEMORY:-512Mi}"
CPU="${CPU:-1}"
CONCURRENCY="${CONCURRENCY:-8}"
REQUEST_TIMEOUT="${REQUEST_TIMEOUT:-60}"

if [ "${SKIP_BUILD:-0}" != "1" ]; then
    echo "==> Building ${IMAGE} with Cloud Build"
    gcloud builds submit --project "${PROJECT}" --tag "${IMAGE}" .
fi

ENV_VARS=("PURNIMA_LOG_FILE=/tmp/purnima.log")
if [ -n "${PURNIMA_API_KEY:-}" ]; then
    ENV_VARS+=("PURNIMA_API_KEY=${PURNIMA_API_KEY}")
fi
if [ -n "${PURNIMA_EPHE_PATH:-}" ]; then
    ENV_VARS+=("PURNIMA_EPHE_PATH=${PURNIMA_EPHE_PATH}")
fi
ENV_JOINED=$(IFS=,; echo "${ENV_VARS[*]}")

echo "==> Deploying ${SERVICE} to ${REGION} (min=${MIN_INSTANCES} max=${MAX_INSTANCES} ${MEMORY}/${CPU})"
gcloud run deploy "${SERVICE}" \
    --project "${PROJECT}" \
    --region "${REGION}" \
    --image "${IMAGE}" \
    --platform managed \
    --port 8080 \
    --memory "${MEMORY}" \
    --cpu "${CPU}" \
    --concurrency "${CONCURRENCY}" \
    --min-instances "${MIN_INSTANCES}" \
    --max-instances "${MAX_INSTANCES}" \
    --timeout "${REQUEST_TIMEOUT}" \
    --startup-probe "httpGet.path=/actuator/health/readiness,httpGet.port=8080,initialDelaySeconds=5,periodSeconds=5,timeoutSeconds=3,failureThreshold=12" \
    --set-env-vars "${ENV_JOINED}" \
    --allow-unauthenticated

URL=$(gcloud run services describe "${SERVICE}" --project "${PROJECT}" --region "${REGION}" \
    --format 'value(status.url)')

echo "==> Deployed: ${URL}"
echo "    health : ${URL}/actuator/health"
echo "    info   : ${URL}/actuator/info"
echo "    sample : ${URL}/api/panchang?date=2026-01-01&latitude=17.385&longitude=78.4867&placeName=Hyderabad&timezone=Asia/Kolkata"
if [ -n "${PURNIMA_API_KEY:-}" ]; then
    echo "    note   : API key protection is ON; send the X-API-Key header."
fi
