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
#

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
IOS_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPO_DIR="$(cd "${IOS_DIR}/.." && pwd)"

REPO="google/ground-platform"
REF="origin/wip/baobab"
TAG=""
DRY_RUN=0

usage() {
  cat <<EOF
Usage: $(basename "$0") [options]

Tag a commit with ios-device-* and push it to GitHub to trigger the
"iOS Device IPA (Unsigned)" workflow (.github/workflows/ios-device-ipa.yml).

Options:
  --ref <git-ref>   Git ref to tag (default: origin/wip/baobab)
  --tag <name>      Explicit tag name (default: ios-device-YYYYMMDD-HHMM in UTC)
  --repo <owner/id> GitHub repository (default: google/ground-platform)
  --dry-run         Print actions without creating/pushing the tag
  -h, --help        Show this help message
EOF
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --ref)
      REF="$2"
      shift 2
      ;;
    --tag)
      TAG="$2"
      shift 2
      ;;
    --repo)
      REPO="$2"
      shift 2
      ;;
    --dry-run)
      DRY_RUN=1
      shift
      ;;
    -h|--help)
      usage
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage
      ;;
  esac
done

if [[ -z "${TAG}" ]]; then
  TAG="ios-device-$(date -u +%Y%m%d-%H%M)"
  if git -C "${REPO_DIR}" rev-parse -q --verify "refs/tags/${TAG}" >/dev/null 2>&1; then
    TAG="ios-device-$(date -u +%Y%m%d-%H%M%S)"
  fi
fi

if [[ "${TAG}" != ios-device-* ]]; then
  echo "Error: tag '${TAG}' must start with 'ios-device-' to trigger ios-device-ipa.yml." >&2
  exit 1
fi

if [[ "${REF}" == origin/* ]]; then
  REMOTE_BRANCH="${REF#origin/}"
  echo "==> Fetching ${REF}..."
  if [[ "${DRY_RUN}" -eq 0 ]]; then
    git -C "${REPO_DIR}" fetch origin "${REMOTE_BRANCH}"
  fi
fi

TARGET_SHA="$(git -C "${REPO_DIR}" rev-parse --verify "${REF}")"
echo "==> Target commit: ${TARGET_SHA} (${REF})"
echo "==> Tag: ${TAG}"

if [[ "${DRY_RUN}" -eq 1 ]]; then
  echo "[dry-run] Would run: git -C \"${REPO_DIR}\" tag \"${TAG}\" \"${TARGET_SHA}\""
  echo "[dry-run] Would run: git -C \"${REPO_DIR}\" push origin \"${TAG}\""
  exit 0
fi

git -C "${REPO_DIR}" tag "${TAG}" "${TARGET_SHA}"
git -C "${REPO_DIR}" push origin "${TAG}"

if ! command -v gh >/dev/null 2>&1; then
  echo "Tag '${TAG}' pushed. Install 'gh' CLI to look up the workflow run."
  exit 0
fi

echo "==> Waiting for GitHub Actions run to register..."
RUN_JSON=""
for _ in $(seq 1 10); do
  RUN_JSON="$(gh run list --repo "${REPO}" --limit 10 --json databaseId,headBranch,url,status \
    --jq ".[] | select(.headBranch == \"${TAG}\") | \"\(.databaseId) \(.status) \(.url)\"" | head -n 1 || true)"
  if [[ -n "${RUN_JSON}" ]]; then
    break
  fi
  sleep 2
done

if [[ -n "${RUN_JSON}" ]]; then
  RUN_ID="${RUN_JSON%% *}"
  REST="${RUN_JSON#* }"
  RUN_STATUS="${REST%% *}"
  RUN_URL="${REST#* }"
  echo "==> Triggered run ${RUN_ID} (${RUN_STATUS}): ${RUN_URL}"
  echo "Watch & download with:"
  echo "  ./iosApp/scripts/download-device-ipa.sh ${RUN_ID}"
else
  echo "==> Tag '${TAG}' pushed, but the workflow run has not appeared yet."
  echo "Check and download with:"
  echo "  ./iosApp/scripts/download-device-ipa.sh --tag ${TAG}"
fi
