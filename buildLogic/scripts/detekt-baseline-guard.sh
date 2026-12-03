#!/usr/bin/env bash
#
# Copyright 2026 The Collect One Authors.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Keeps the detekt baselines from growing. Counts the findings (`<ID>` entries) in every
# detekt-baseline.xml and compares them with the committed counts in
# buildLogic/detekt-baseline-counts.txt. A baseline with more findings than its committed count, or
# a baseline that is not listed there, fails the check: fix the new findings instead of adding
# them to a baseline.
#
# The check compares counts, not entries, so it does not notice one finding being swapped for
# another; `./gradlew detekt` and code review cover that.
#
# Usage:
#   buildLogic/scripts/detekt-baseline-guard.sh                          # Check only; exits non-zero if a baseline grew.
#   buildLogic/scripts/detekt-baseline-guard.sh --check                  # Same as above.
#   buildLogic/scripts/detekt-baseline-guard.sh --update                 # Rewrite the counts file; refuses to raise a count or list a new baseline.
#   buildLogic/scripts/detekt-baseline-guard.sh --update --allow-growth  # Rewrite the counts file, accepting growth (deliberately accepted debt).

set -euo pipefail

usage() {
  echo "Usage: $0 [--check|--update [--allow-growth]]" >&2
  exit 2
}

mode="check"
allow_growth="false"
for arg in "$@"; do
  case "${arg}" in
    --check) mode="check" ;;
    --update) mode="update" ;;
    --allow-growth) allow_growth="true" ;;
    *) usage ;;
  esac
done
if [[ "${allow_growth}" == "true" && "${mode}" != "update" ]]; then
  usage
fi

# The same order on every machine, whatever its locale.
export LC_ALL=C

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "${repo_root}"

# Overridable so the script can be exercised against a scratch copy of the counts file.
counts_file="${DETEKT_BASELINE_COUNTS_FILE:-buildLogic/detekt-baseline-counts.txt}"

# Prints "<path> <count>" for every baseline in the repository, sorted by path.
current_counts() {
  local file count
  while IFS= read -r -d '' file; do
    count="$( (grep -o '<ID>' "${file}" || true) | wc -l | tr -d '[:space:]')"
    echo "${file#./} ${count}"
  done < <(
    find . \
      \( -name .git -o -name .worktrees -o -name build -o -name .gradle -o -name .kotlin -o -name node_modules -o -name kotlin-js-store -o -name .nx -o -name dist -o -name .cache \) -prune \
      -o -type f -name 'detekt-baseline.xml' -print0 | sort -z
  )
}

# Prints the "<path> <count>" lines of the counts file, without comments and blank lines.
committed_counts() {
  if [[ -f "${counts_file}" ]]; then
    grep -Ev '^[[:space:]]*(#|$)' "${counts_file}" || true
  fi
}

# Compares current with committed counts. Prints one line per difference:
#   GREW <path> <committed> <current>      more findings than committed
#   NEW <path> <current>                   baseline not listed in the counts file
#   SHRANK <path> <committed> <current>    fewer findings than committed
#   GONE <path> <committed>                listed baseline no longer exists
compare() {
  {
    committed_counts | sed 's/^/committed /'
    current_counts | sed 's/^/current /'
  } | awk '
    $1 == "committed" { committed[$2] = $3; next }
    {
      current[$2] = $3
      if (!($2 in committed)) print "NEW", $2, $3
      else if ($3 > committed[$2]) print "GREW", $2, committed[$2], $3
      else if ($3 < committed[$2]) print "SHRANK", $2, committed[$2], $3
    }
    END { for (path in committed) if (!(path in current)) print "GONE", path, committed[path] }
  ' | sort
}

differences="$(compare)"
growth="$(grep -E '^(GREW|NEW) ' <<< "${differences}" || true)"
shrinkage="$(grep -E '^(SHRANK|GONE) ' <<< "${differences}" || true)"

describe() {
  while read -r kind path first second; do
    case "${kind}" in
      GREW) echo "  ${path}: ${first} -> ${second} findings" ;;
      NEW) echo "  ${path}: new baseline with ${first} findings (not in ${counts_file})" ;;
      SHRANK) echo "  ${path}: ${first} -> ${second} findings" ;;
      GONE) echo "  ${path}: removed (was ${first} findings)" ;;
    esac
  done
}

if [[ "${mode}" == "update" ]]; then
  if [[ -n "${growth}" && "${allow_growth}" != "true" ]]; then
    echo "Refusing to raise detekt baseline counts:" >&2
    describe <<< "${growth}" >&2
    echo "Fix the new findings, or pass --update --allow-growth to accept them deliberately." >&2
    exit 1
  fi
  {
    echo "# Findings (<ID> entries) per detekt-baseline.xml. Checked by"
    echo "# buildLogic/scripts/detekt-baseline-guard.sh, which fails when a baseline has more findings"
    echo "# than listed here. Lower the counts with \`buildLogic/scripts/detekt-baseline-guard.sh --update\`"
    echo "# after fixing findings; do not edit by hand."
    current_counts
  } > "${counts_file}"
  echo "Updated ${counts_file}." >&2
  exit 0
fi

if [[ ! -f "${counts_file}" ]]; then
  echo "error: ${counts_file} does not exist. Run $0 --update --allow-growth to create it." >&2
  exit 1
fi

if [[ -n "${growth}" ]]; then
  echo "detekt baselines grew:" >&2
  describe <<< "${growth}" >&2
  echo "Fix the new findings instead of adding them to a baseline. To accept them deliberately," >&2
  echo "run: buildLogic/scripts/detekt-baseline-guard.sh --update --allow-growth" >&2
  exit 1
fi

if [[ -n "${shrinkage}" ]]; then
  echo "detekt baselines shrank; run buildLogic/scripts/detekt-baseline-guard.sh --update to lock in:" >&2
  describe <<< "${shrinkage}" >&2
fi

total="$(current_counts | awk '{ sum += $2 } END { print sum + 0 }')"
echo "No detekt baseline grew (${total} baselined findings in total)." >&2
