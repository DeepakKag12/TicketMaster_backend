#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_FILE="${1:-${ROOT_DIR}/.env}"

if [[ -f "${ENV_FILE}" ]]; then
  echo "Loading environment from ${ENV_FILE}"
  while IFS= read -r line || [[ -n "${line}" ]]; do
    line="${line%$'\r'}"
    [[ -z "${line}" || "${line}" =~ ^[[:space:]]*# ]] && continue
    if [[ "${line}" =~ ^([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]]; then
      key="${BASH_REMATCH[1]}"
      val="${BASH_REMATCH[2]}"
      if [[ -z "${!key+x}" ]]; then
        export "${key}=${val}"
      fi
    fi
  done < "${ENV_FILE}"
else
  echo "WARN: ${ENV_FILE} not found; inspecting current shell environment only."
fi

REQUIRED_VARS=(
  SERVER_PORT
  SPRING_PROFILES_ACTIVE
  APP_FRONTEND_BASE_URL
  APP_API_BASE_URL
  LOG_LEVEL
  POSTGRES_HOST
  POSTGRES_PORT
  POSTGRES_DB_NAME
  POSTGRES_USERNAME
  POSTGRES_PASSWORD
  POSTGRES_JDBC_URL
  POSTGRES_DIRECT_JDBC_URL
  REDIS_HOST
  REDIS_PORT
  REDIS_SSL_ENABLED
  JWT_ACCESS_SECRET
  JWT_REFRESH_SECRET
  JWT_ACCESS_EXPIRY_MS
  JWT_REFRESH_EXPIRY_MS
  COOKIE_DOMAIN
  SEAT_LOCK_TTL_SECONDS
  MAX_SEATS_PER_ORDER
  MAX_TICKETS_PER_USER_PER_EVENT
  TICKET_QR_HMAC_SECRET
  QR_TOKEN_TTL_SECONDS
  TRANSFER_EXPIRY_HOURS
  RESALE_MAX_PRICE_PERCENT
  SERVICE_FEE_PERCENT
  FACILITY_CHARGE_FLAT
  ORDER_PROCESSING_FEE_FLAT
  GST_PERCENT
  CURRENCY
  WAITING_ROOM_ADMIT_PER_INTERVAL
  WAITING_ROOM_INTERVAL_SECONDS
  WAITING_ROOM_PURCHASE_WINDOW_MINUTES
  RATE_LIMIT_WINDOW_SECONDS
  RATE_LIMIT_MAX_REQUESTS
  PAYMENT_PROVIDER
  EMAIL_PROVIDER
  MAIL_FROM_ADDRESS
  IMAGE_STORAGE
  DEMO_PASSWORD
)

OPTIONAL_VARS=(
  REDIS_USERNAME
  REDIS_PASSWORD
  GOOGLE_CLIENT_ID
  GOOGLE_CLIENT_SECRET
  GOOGLE_CALLBACK_URL
  STRIPE_API_KEY
  STRIPE_WEBHOOK_SECRET
  MAIL_HOST
  MAIL_PORT
  MAIL_USERNAME
  MAIL_PASSWORD
  TICKETMASTER_API_KEY
  CLOUDINARY_URL
)

missing_count=0
profile="${SPRING_PROFILES_ACTIVE:-dev}"

is_placeholder() {
  local v="$1"
  [[ "${v}" == replace_with_* || "${v}" == *REPLACE_ME* ]]
}

echo ""
echo "=== ShowPass Backend Environment Check (profile=${profile}) ==="
for var in "${REQUIRED_VARS[@]}"; do
  val="${!var:-}"
  if [[ -z "${val}" ]]; then
    printf "  %-36s %s\n" "${var}" "MISSING"
    missing_count=$((missing_count + 1))
  elif [[ "${profile}" == "prod" ]] && is_placeholder "${val}"; then
    printf "  %-36s %s\n" "${var}" "MISSING (placeholder not allowed in prod)"
    missing_count=$((missing_count + 1))
  else
    printf "  %-36s %s\n" "${var}" "OK"
  fi
done

for var in "${OPTIONAL_VARS[@]}"; do
  val="${!var:-}"
  if [[ -z "${val}" ]] || is_placeholder "${val}"; then
    printf "  %-36s %s\n" "${var}" "OPTIONAL-DISABLED"
  else
    printf "  %-36s %s\n" "${var}" "OK"
  fi
done

echo ""
if [[ "${missing_count}" -gt 0 ]]; then
  echo "Environment check FAILED: ${missing_count} required variable(s) missing or invalid."
  exit 1
fi
echo "Environment check PASSED."
