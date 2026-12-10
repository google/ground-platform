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

REPO="google/ground-platform"
RUN_ID=""
TAG=""
OUTPUT_DIR="${IOS_DIR}/build/outputs/ipa"
ARTIFACT_NAME="collect-one-ios-device-unsigned-ipa"
WATCH=1

usage() {
  cat <<EOF
Usage: $(basename "$0") [run-id] [options]

Watch a GitHub Actions "iOS Device IPA (Unsigned)" run and download the
resulting .ipa artifact once ready.

Arguments:
  run-id                 Optional GitHub Actions run ID (defaults to the latest
                         ios-device-* run, or the run matching --tag)

Options:
  --run-id <id>          Explicit GitHub Actions run ID
  --tag <name>           Find the run triggered by a specific ios-device-* tag
  --repo <owner/id>      GitHub repository (default: google/ground-platform)
  --output-dir <dir>     Download directory (default: iosApp/build/outputs/ipa)
  --artifact <name>      Artifact name (default: collect-one-ios-device-unsigned-ipa)
  --no-watch             Do not wait for an in-progress run; fail instead
  -h, --help             Show this help message
EOF
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --run-id)
      RUN_ID="$2"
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
    --output-dir)
      OUTPUT_DIR="$2"
      shift 2
      ;;
    --artifact)
      ARTIFACT_NAME="$2"
      shift 2
      ;;
    --no-watch)
      WATCH=0
      shift
      ;;
    -h|--help)
      usage
      ;;
    -*)
      echo "Unknown option: $1" >&2
      usage
      ;;
    *)
      if [[ -z "${RUN_ID}" ]]; then
        RUN_ID="$1"
        shift
      else
        echo "Unexpected argument: $1" >&2
        usage
      fi
      ;;
  esac
done

if ! command -v gh >/dev/null 2>&1; then
  echo "Error: 'gh' CLI is required." >&2
  exit 1
fi

if [[ -z "${RUN_ID}" ]]; then
  if [[ -n "${TAG}" ]]; then
    RUN_ID="$(gh run list --repo "${REPO}" --limit 20 --json databaseId,headBranch \
      --jq ".[] | select(.headBranch == \"${TAG}\") | .databaseId" | head -n 1 || true)"
    if [[ -z "${RUN_ID}" ]]; then
      echo "Error: no workflow run found for tag '${TAG}' in ${REPO}." >&2
      exit 1
    fi
  else
    RUN_ID="$(gh run list --repo "${REPO}" --limit 20 --json databaseId,headBranch,workflowName \
      --jq '.[] | select(.workflowName == "iOS Device IPA (Unsigned)" or (.headBranch | startswith("ios-device-"))) | .databaseId' \
      | head -n 1 || true)"
    if [[ -z "${RUN_ID}" ]]; then
      echo "Error: no iOS Device IPA workflow runs found in ${REPO}." >&2
      exit 1
    fi
  fi
fi

RUN_INFO="$(gh run view "${RUN_ID}" --repo "${REPO}" --json status,conclusion,url,headBranch \
  --jq '"\(.status) \(.conclusion // "none") \(.headBranch) \(.url)"')"
RUN_STATUS="${RUN_INFO%% *}"
REST="${RUN_INFO#* }"
RUN_CONCLUSION="${REST%% *}"
REST="${REST#* }"
RUN_BRANCH="${REST%% *}"
RUN_URL="${REST#* }"

echo "==> Run ${RUN_ID} (${RUN_BRANCH}): status=${RUN_STATUS}, conclusion=${RUN_CONCLUSION}"
echo "==> ${RUN_URL}"

if [[ "${RUN_STATUS}" != "completed" ]]; then
  if [[ "${WATCH}" -eq 0 ]]; then
    echo "Run ${RUN_ID} is still ${RUN_STATUS} (re-run without --no-watch to wait)." >&2
    exit 1
  fi
  echo "==> Watching run ${RUN_ID} until completion..."
  gh run watch "${RUN_ID}" --repo "${REPO}" --exit-status
else
  if [[ "${RUN_CONCLUSION}" != "success" ]]; then
    echo "Error: run ${RUN_ID} completed with conclusion '${RUN_CONCLUSION}'." >&2
    exit 1
  fi
fi

mkdir -p "${OUTPUT_DIR}"
echo "==> Downloading '${ARTIFACT_NAME}' to ${OUTPUT_DIR}..."
gh run download "${RUN_ID}" --repo "${REPO}" --name "${ARTIFACT_NAME}" --dir "${OUTPUT_DIR}"

echo "==> Downloaded files:"
ls -lh "${OUTPUT_DIR}"
if [[ -f "${OUTPUT_DIR}/build-info.txt" ]]; then
  echo "==> build-info.txt:"
  cat "${OUTPUT_DIR}/build-info.txt"
fi
