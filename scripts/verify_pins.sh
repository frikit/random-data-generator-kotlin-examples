#!/usr/bin/env bash
# Fails when a showcase's build names other random-data-generator versions than the pins in gradle.properties, or
# when its build.gradle.kts names a family version any other way than by reading its own gradle.properties. Each
# showcase names its versions in its own build, as a consumer project does; this keeps them on the pins that the
# install scripts build.
#
# Usage: scripts/verify_pins.sh
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
property() {
  sed -n "s/^$1=//p" "$2"
}
core_version="$(property coreVersion "$repo_root/gradle.properties")"
kotlin_version="$(property kotlinVersion "$repo_root/gradle.properties")"
showcases=(kotest-domain ktor-service)
failures=0

expect() {
  local where="$1" name="$2" actual="$3" expected="$4"
  if [[ "$actual" != "$expected" ]]; then
    echo "$where: $name is '$actual', but gradle.properties pins $expected." >&2
    failures=$((failures + 1))
  fi
}

for showcase in "${showcases[@]}"; do
  properties="$repo_root/$showcase/gradle.properties"
  expect "$showcase/gradle.properties" rdgCoreVersion "$(property rdgCoreVersion "$properties")" "$core_version"
  expect "$showcase/gradle.properties" rdgKotlinVersion "$(property rdgKotlinVersion "$properties")" "$kotlin_version"

  # The build reads both versions from those properties, and every line that names a random-data-generator module
  # uses them: $rdgCoreVersion for core, $rdgKotlinVersion for kotlin-dsl and kotest-extensions. No line spells a
  # development version out.
  build="$repo_root/$showcase/build.gradle.kts"
  for name in rdgCoreVersion rdgKotlinVersion; do
    if ! grep -qxF "val $name = providers.gradleProperty(\"$name\").get()" "$build"; then
      echo "$showcase/build.gradle.kts must read $name with: val $name = providers.gradleProperty(\"$name\").get()" >&2
      failures=$((failures + 1))
    fi
  done
  while IFS= read -r line; do
    case "$line" in
      *'random-data-generator-core:$rdgCoreVersion"'*) ;;
      *'random-data-generator-kotlin-dsl:$rdgKotlinVersion"'* | *'random-data-generator-kotest-extensions:$rdgKotlinVersion"'*) ;;
      *)
        echo "$showcase/build.gradle.kts names a random-data-generator module without its pin property: $line" >&2
        failures=$((failures + 1))
        ;;
    esac
  done < <(grep -E 'random-data-generator-' "$build" || true)
  if grep -nE '[0-9]+\.[0-9]+\.[0-9]+-dev\.' "$build" >&2; then
    echo "$showcase/build.gradle.kts spells a development version out; read it from gradle.properties." >&2
    failures=$((failures + 1))
  fi
done

if [[ $failures -gt 0 ]]; then
  exit 1
fi
echo "Every showcase names core $core_version and kotlin $kotlin_version."
