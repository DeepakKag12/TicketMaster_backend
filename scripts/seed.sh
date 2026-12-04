#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

cd "${ROOT_DIR}"

ARGS="--server.port=0 --showpass.seed.exit-after-run=true"

echo "Running ShowPass idempotent catalog seeder (profile=dev,seed)..."
if [[ -f "./mvnw.cmd" && ( "${OSTYPE:-}" == msys* || "${OSTYPE:-}" == cygwin* ) ]]; then
  cmd //c mvnw.cmd -B spring-boot:run \
    "-Dspring-boot.run.profiles=dev,seed" \
    "-Dspring-boot.run.arguments=${ARGS}"
elif [[ -f "./mvnw" ]]; then
  ./mvnw -B spring-boot:run \
    -Dspring-boot.run.profiles=dev,seed \
    -Dspring-boot.run.arguments="${ARGS}"
else
  mvn -B spring-boot:run \
    -Dspring-boot.run.profiles=dev,seed \
    -Dspring-boot.run.arguments="${ARGS}"
fi
echo "Seeding finished."
