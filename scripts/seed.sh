#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

cd "${ROOT_DIR}"

echo "Running ShowPass idempotent catalog seeder (profile=dev,seed)..."
if [[ -f "./mvnw" ]]; then
  ./mvnw -B spring-boot:run \
    -Dspring-boot.run.profiles=dev,seed \
    -Dspring-boot.run.arguments="--showpass.seed.exit-after-run=true"
else
  mvn -B spring-boot:run \
    -Dspring-boot.run.profiles=dev,seed \
    -Dspring-boot.run.arguments="--showpass.seed.exit-after-run=true"
fi
echo "Seeding finished."
