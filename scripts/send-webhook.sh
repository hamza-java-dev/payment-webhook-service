#!/usr/bin/env bash
# Usage: scripts/send-webhook.sh <payment-reference> <status> [event-id]
set -euo pipefail

REFERENCE="${1:?payment reference required}"
STATUS="${2:?status required: COMPLETED | FAILED | REFUNDED}"
EVENT_ID="${3:-evt-$(date +%s%N)}"
SECRET="${ACME_PAY_WEBHOOK_SECRET:-dev-only-secret-change-me}"
URL="${WEBHOOK_URL:-http://localhost:8080/webhooks/acme-pay}"

BODY=$(printf '{"eventId":"%s","paymentReference":"%s","status":"%s","occurredAt":"%s"}' \
  "$EVENT_ID" "$REFERENCE" "$STATUS" "$(date -u +%Y-%m-%dT%H:%M:%SZ)")
TIMESTAMP=$(date +%s)
SIGNATURE=$(printf '%s.%s' "$TIMESTAMP" "$BODY" | openssl dgst -sha256 -hmac "$SECRET" | sed 's/^.* //')

curl -sS -X POST "$URL" \
  -H "Content-Type: application/json" \
  -H "Webhook-Timestamp: $TIMESTAMP" \
  -H "Webhook-Signature: $SIGNATURE" \
  -d "$BODY"
echo
