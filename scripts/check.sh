#!/usr/bin/env bash
# The gate: run it before every commit. It checks the names the docs give (scripts/verify_contributor_docs.py),
# installs the pinned random-data-generator builds, checks that every showcase names them, and builds every showcase
# from clean: formatting (Spotless with ktlint, for the Kotlin sources and the Gradle scripts), compilation and
# tests. Any failure stops it.
#
# Usage: scripts/check.sh
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

step() {
  echo
  echo "==> $*"
}
fail() {
  echo "check failed: $*" >&2
  exit 1
}

scripts/require_java21.sh
# Every name the docs give (paths, classes, commands, links) still exists, and llms.txt indexes every
# document. It takes a moment, so it runs before the builds.
python3 -I scripts/verify_contributor_docs.py . || fail "the docs name something that does not exist"

step "Install the pinned random-data-generator builds"
scripts/install_core.sh
scripts/install_kotlin.sh
scripts/verify_pins.sh || fail "a showcase names other versions than gradle.properties"

# check runs spotlessCheck and test.
step "kotest-domain (Gradle)"
./gradlew --console=plain -p kotest-domain clean check || fail "kotest-domain (see above)"

step "ktor-service (Gradle)"
./gradlew --console=plain -p ktor-service clean check || fail "ktor-service (see above)"

echo
echo "All checks passed."
