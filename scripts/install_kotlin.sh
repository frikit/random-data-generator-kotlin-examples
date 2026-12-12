#!/usr/bin/env bash
# A released kotlinVersion (gradle.properties) comes from Maven Central, and this script does nothing. Only a
# development build is built from its revision: it installs the random-data-generator-kotlin modules (kotlin-dsl,
# kotest-extensions) at kotlinRevision to Maven local as kotlinVersion, the development version
# <X.Y.Z>-dev.<first 12 characters of kotlinRevision>, with X.Y.Z kotlin's next release (for example
# 0.2.0-dev.<sha12>), for the showcases. It builds a fresh clone of that commit: the sibling checkout
# ${RDG_KOTLIN_DIR:-../random-data-generator-kotlin} when it has the commit, else GitHub. The checkout itself is never
# touched. The kotlin repository's own build and verification metadata produce the jars.
#
# The kotlin modules depend on the core commit that the kotlin repository pins, and a showcase cannot take two core
# versions, so the kotlin commit must pin the same coreRevision as this repository: core moves first, then kotlin,
# then this repository. Core is installed first, by scripts/install_core.sh, because the kotlin build resolves it from
# Maven local.
#
# It records the commit and each jar's SHA-256 next to the jar, and installs again when either differs; the
# showcases' settings refuse a jar whose record does not match, so a jar installed some other way is never used.
#
# Usage: scripts/install_kotlin.sh        (does nothing when the installed jars already match)
#        RDG_KOTLIN_REINSTALL=1 scripts/install_kotlin.sh
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
property() {
  sed -n "s/^$1=//p" "$2"
}
kotlin_version="$(property kotlinVersion "$repo_root/gradle.properties")"
kotlin_revision="$(property kotlinRevision "$repo_root/gradle.properties")"
core_revision="$(property coreRevision "$repo_root/gradle.properties")"
core_version="$(property coreVersion "$repo_root/gradle.properties")"
modules=(kotlin-dsl kotest-extensions)

if [[ "$kotlin_version" != *-dev.* ]]; then
  echo "kotlinVersion $kotlin_version is a release from Maven Central; nothing to install."
  exit 0
fi
if [[ ! "$kotlin_revision" =~ ^[0-9a-f]{40}$ ]]; then
  echo "kotlinRevision in gradle.properties must be a full 40-character commit SHA, not '$kotlin_revision'." >&2
  exit 1
fi
if [[ ! "$kotlin_version" =~ ^[0-9]+\.[0-9]+\.[0-9]+-dev\.${kotlin_revision:0:12}$ ]]; then
  echo "kotlinVersion $kotlin_version must be <X.Y.Z>-dev.${kotlin_revision:0:12}, with X.Y.Z kotlin's next release" >&2
  echo "and the first 12 characters of kotlinRevision after -dev." >&2
  exit 1
fi

sha256() {
  shasum -a 256 "$1" | cut -d' ' -f1
}
module_dir() {
  echo "${HOME}/.m2/repository/io/github/frikit/random-data-generator-$1/${kotlin_version}"
}
module_jar() {
  echo "$(module_dir "$1")/random-data-generator-$1-${kotlin_version}.jar"
}
installed() {
  local module jar marker
  for module in "${modules[@]}"; do
    jar="$(module_jar "$module")"
    marker="$(module_dir "$module")/rdg-kotlin-revision.txt"
    [[ -f "$jar" && -f "$marker" && "$(cat "$marker")" == "$kotlin_revision $(sha256 "$jar")" ]] || return 1
  done
}

if [[ "${RDG_KOTLIN_REINSTALL:-}" != 1 ]] && installed; then
  echo "random-data-generator-kotlin $kotlin_version from $kotlin_revision is already in Maven local."
  exit 0
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
kotlin_dir="${RDG_KOTLIN_DIR:-$repo_root/../random-data-generator-kotlin}"
if [[ -d "$kotlin_dir/.git" ]] && git -C "$kotlin_dir" cat-file -e "${kotlin_revision}^{commit}" 2>/dev/null; then
  echo "Building random-data-generator-kotlin $kotlin_revision from a clone of $kotlin_dir"
  git clone --quiet --no-checkout "$kotlin_dir" "$work/kotlin"
else
  echo "Building random-data-generator-kotlin $kotlin_revision from a clone of GitHub"
  git clone --quiet --no-checkout https://github.com/frikit/random-data-generator-kotlin.git "$work/kotlin"
fi
# A pin names a commit on kotlin's main, never a branch commit that a later force-push or branch deletion could lose.
if ! git -C "$work/kotlin" merge-base --is-ancestor "$kotlin_revision" origin/main; then
  echo "kotlinRevision $kotlin_revision is not on the main branch of random-data-generator-kotlin." >&2
  exit 1
fi
git -C "$work/kotlin" -c advice.detachedHead=false checkout --quiet "$kotlin_revision"

# Both the core version and, when core is a development build, the core commit must match: for a released core,
# neither repository sets coreRevision, and the version alone names the core.
kotlin_core_version="$(property coreVersion "$work/kotlin/gradle.properties")"
kotlin_core_revision="$(property coreRevision "$work/kotlin/gradle.properties")"
if [[ "$kotlin_core_version" != "$core_version" || "$kotlin_core_revision" != "$core_revision" ]]; then
  echo "random-data-generator-kotlin $kotlin_revision pins core $kotlin_core_version ($kotlin_core_revision), and" >&2
  echo "this repository pins $core_version ($core_revision): move both to the same core (core first, then kotlin," >&2
  echo "then this repository)." >&2
  exit 1
fi

# The kotlin build takes core from Maven local and refuses a core jar without the record that install_core.sh
# writes; this repository's script installs that same commit.
"$repo_root/scripts/install_core.sh"

publish_tasks=()
for module in "${modules[@]}"; do
  publish_tasks+=(":${module}:publishToMavenLocal")
done
(cd "$work/kotlin" && ./gradlew --no-daemon --quiet "${publish_tasks[@]}" -PreleaseVersion="$kotlin_version")

for module in "${modules[@]}"; do
  jar="$(module_jar "$module")"
  test -f "$jar" || {
    echo "The kotlin repository's publishToMavenLocal left no $jar. The showcases need the default Maven local" >&2
    echo "repository, ~/.m2/repository: remove a -Dmaven.repo.local option or a <localRepository> in ~/.m2/settings.xml." >&2
    exit 1
  }
  echo "$kotlin_revision $(sha256 "$jar")" >"$(module_dir "$module")/rdg-kotlin-revision.txt"
done
echo "Installed random-data-generator-kotlin $kotlin_version from $kotlin_revision to Maven local."
