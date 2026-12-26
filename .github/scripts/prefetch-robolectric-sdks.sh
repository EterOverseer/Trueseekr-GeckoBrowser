#!/usr/bin/env bash
set -euo pipefail

# Prefetch and SHA-512 verify all Robolectric android-all-instrumented artifacts
# required by this repository (compatible with Robolectric 4.16.1).
#
# Both .github/workflows/ci.yml and .github/workflows/release.yml invoke this script.
# Optional env overrides (for testing):
#   ROBOLECTRIC_M2_REPO  - Maven local repo root (default: ~/.m2/repository)
#   ROBOLECTRIC_MIRRORS  - Whitespace-separated Maven mirror base URLs
#   ROBOLECTRIC_MAX_ATTEMPTS - Attempts per mirror (default: 3)
#   ROBOLECTRIC_RETRY_DELAY  - Base backoff seconds between attempts (default: 5)
#   ROBOLECTRIC_SKIP_SCAN    - Set to 1 to skip scanning test sources for unmapped SDKs

M2_REPO="${ROBOLECTRIC_M2_REPO:-${HOME}/.m2/repository}"
MAX_ATTEMPTS="${ROBOLECTRIC_MAX_ATTEMPTS:-3}"
RETRY_DELAY="${ROBOLECTRIC_RETRY_DELAY:-5}"
CONNECT_TIMEOUT=30
MAX_TIME=300
DEFAULT_MIRRORS=(
  "https://repo1.maven.org/maven2"
  "https://repo.maven.apache.org/maven2"
  "https://maven-central.storage-download.googleapis.com/maven2"
)

if [ -n "${ROBOLECTRIC_MIRRORS:-}" ]; then
  read -r -a MIRRORS <<< "${ROBOLECTRIC_MIRRORS}"
else
  MIRRORS=("${DEFAULT_MIRRORS[@]}")
fi

# Exact coordinates verified from Robolectric 4.16.1 local Maven cache:
#   SDK 34 -> org.robolectric:android-all-instrumented:14-robolectric-10818077-i7
#   SDK 36 -> org.robolectric:android-all-instrumented:16-robolectric-13921718-i7
declare -A SDK_ARTIFACTS=(
  ["34"]="14-robolectric-10818077-i7"
  ["36"]="16-robolectric-13921718-i7"
)
REQUIRED_SDKS=("34" "36")

# Detect any SDK referenced in robolectric.properties or @Config(sdk = [...])
# so CI fails early instead of downloading unverified SDKs during tests.
scan_required_sdks() {
  local props_file="app/src/test/resources/robolectric.properties"
  local test_dir="app/src/test"
  local -A discovered=()

  if [ -f "$props_file" ]; then
    local line val
    while IFS= read -r line; do
      val="$(printf '%s' "$line" | sed -nE 's/^[[:space:]]*sdk[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p')"
      if [ -n "$val" ]; then
        discovered["$val"]=1
      fi
    done < "$props_file"
  fi

  if [ -d "$test_dir" ]; then
    local match num
    while IFS= read -r match; do
      for num in $(printf '%s' "$match" | grep -oE '[0-9]+' || true); do
        discovered["$num"]=1
      done
    done < <(grep -rhE '@Config\([^)]*sdk[[:space:]]*=[[:space:]]*\[[0-9,[:space:]]+\]' "$test_dir" 2>/dev/null || true)
  fi

  local unmapped=()
  local sdk
  for sdk in "${!discovered[@]}"; do
    if [ -z "${SDK_ARTIFACTS[$sdk]+x}" ]; then
      unmapped+=("$sdk")
    fi
  done

  if [ "${#unmapped[@]}" -gt 0 ]; then
    echo "ERROR: Unmapped Robolectric SDK version(s) found in tests: ${unmapped[*]}" >&2
    echo "Add their exact Robolectric android-all-instrumented coordinates to .github/scripts/prefetch-robolectric-sdks.sh and update the cache key." >&2
    exit 1
  fi
}

verify_file_sha512() {
  local file="$1"
  local sha_file="$2"
  local label="$3"

  if [ ! -s "$file" ]; then
    echo "  Verify failed (${label}): missing or empty file ${file}" >&2
    return 1
  fi
  if [ ! -s "$sha_file" ]; then
    echo "  Verify failed (${label}): missing or empty checksum file ${sha_file}" >&2
    return 1
  fi

  local expected actual
  expected="$(tr -d '[:space:]' < "$sha_file" | tr 'A-F' 'a-f')"
  if ! [[ "$expected" =~ ^[0-9a-f]{128}$ ]]; then
    echo "  Verify failed (${label}): invalid SHA-512 checksum format in ${sha_file}" >&2
    return 1
  fi

  actual="$(sha512sum "$file" | awk '{print $1}')"
  if [ "$expected" != "$actual" ]; then
    echo "  Verify failed (${label}): SHA-512 mismatch expected=${expected} actual=${actual}" >&2
    return 1
  fi
  return 0
}

verify_artifact_dir() {
  local dir="$1"
  local art_name="$2"
  local ext
  for ext in pom jar; do
    if ! verify_file_sha512 "${dir}/${art_name}.${ext}" "${dir}/${art_name}.${ext}.sha512" "${art_name}.${ext}"; then
      return 1
    fi
  done
  return 0
}

download_file_with_retries() {
  local sdk="$1"
  local coords="$2"
  local repo="$3"
  local url="$4"
  local out_file="$5"
  local ext="$6"

  local attempt=1
  local err_file="${out_file}.curlerr"
  while [ "$attempt" -le "$MAX_ATTEMPTS" ]; do
    rm -f "$out_file" "$err_file"
    local http_code="000"
    local curl_rc=0
    http_code="$(curl \
      --location \
      --silent \
      --show-error \
      --connect-timeout "$CONNECT_TIMEOUT" \
      --max-time "$MAX_TIME" \
      --output "$out_file" \
      --write-out '%{http_code}' \
      "$url" 2>"$err_file")" || curl_rc=$?

    local err_msg=""
    if [ -s "$err_file" ]; then
      err_msg="$(tr '\n' ' ' < "$err_file" | sed -E 's/[[:space:]]+/ /g; s/^ | $//g')"
    fi
    rm -f "$err_file"

    if [ "$curl_rc" -eq 0 ] && [[ "$http_code" =~ ^2[0-9][0-9]$ ]] && [ -s "$out_file" ]; then
      echo "  [SDK ${sdk}] Downloaded ${ext} (HTTP ${http_code}, attempt ${attempt}/${MAX_ATTEMPTS}) from ${repo}"
      return 0
    fi

    echo "  [SDK ${sdk}] Download FAILED coords=${coords} file=${ext} mirror=${repo} http_status=${http_code} curl_rc=${curl_rc} attempt=${attempt}/${MAX_ATTEMPTS} recovered_from_cache=false error=\"${err_msg:-none}\"" >&2
    rm -f "$out_file"

    if [ "$attempt" -lt "$MAX_ATTEMPTS" ]; then
      local sleep_secs=$((RETRY_DELAY * attempt))
      sleep "$sleep_secs"
    fi
    attempt=$((attempt + 1))
  done
  return 1
}

fetch_and_verify_sdk() {
  local sdk="$1"
  local version="${SDK_ARTIFACTS[$sdk]}"
  local coords="org.robolectric:android-all-instrumented:${version}"
  local art_dir="org/robolectric/android-all-instrumented/${version}"
  local art_name="android-all-instrumented-${version}"
  local dest="${M2_REPO}/${art_dir}"

  echo "=== Checking Robolectric SDK ${sdk} (${coords}) ==="

  if verify_artifact_dir "$dest" "$art_name"; then
    echo "[SDK ${sdk}] VERIFIED coords=${coords} recovered_from_cache=true path=${dest}"
    SUMMARY_LINES+=("SDK ${sdk} | ${coords} | cache | SHA-512 VERIFIED")
    return 0
  fi

  echo "[SDK ${sdk}] Cache miss or incomplete/corrupted artifact at ${dest}; fetching from Maven mirrors..."

  local tmp_dir
  tmp_dir="$(mktemp -d)"
  # Ensure temporary files are removed even on failure
  local downloaded=0
  local repo
  for repo in "${MIRRORS[@]}"; do
    echo "[SDK ${sdk}] Trying mirror ${repo} for ${coords}"
    local stage="${tmp_dir}/stage"
    rm -rf "$stage"
    mkdir -p "$stage"

    local ok=1
    local ext
    for ext in pom.sha512 pom jar.sha512 jar; do
      local url="${repo}/${art_dir}/${art_name}.${ext}"
      if ! download_file_with_retries "$sdk" "$coords" "$repo" "$url" "${stage}/${art_name}.${ext}" "$ext"; then
        ok=0
        break
      fi
    done

    if [ "$ok" -eq 1 ]; then
      if verify_artifact_dir "$stage" "$art_name"; then
        mkdir -p "$dest"
        # Clean any stale/corrupted files before promoting verified artifacts
        rm -f \
          "${dest}/${art_name}.pom.sha512" \
          "${dest}/${art_name}.pom" \
          "${dest}/${art_name}.jar.sha512" \
          "${dest}/${art_name}.jar"
        for ext in pom.sha512 pom jar.sha512 jar; do
          mv -f "${stage}/${art_name}.${ext}" "${dest}/${art_name}.${ext}"
        done
        downloaded=1
        echo "[SDK ${sdk}] VERIFIED coords=${coords} recovered_from_cache=false mirror=${repo} path=${dest}"
        SUMMARY_LINES+=("SDK ${sdk} | ${coords} | ${repo} | SHA-512 VERIFIED")
        break
      else
        echo "[SDK ${sdk}] SHA-512 verification FAILED coords=${coords} mirror=${repo} recovered_from_cache=false; rejecting unverified download" >&2
      fi
    fi
  done

  rm -rf "$tmp_dir"

  if [ "$downloaded" -ne 1 ]; then
    echo "ERROR: [SDK ${sdk}] Failed to fetch and verify ${coords} from all mirrors (${MIRRORS[*]}) after ${MAX_ATTEMPTS} attempt(s) each. recovered_from_cache=false" >&2
    return 1
  fi
  return 0
}

main() {
  if [ "${ROBOLECTRIC_SKIP_SCAN:-0}" != "1" ]; then
    scan_required_sdks
  fi

  SUMMARY_LINES=()
  local sdk
  for sdk in "${REQUIRED_SDKS[@]}"; do
    fetch_and_verify_sdk "$sdk"
  done

  echo ""
  echo "=== Robolectric SDK Prefetch Summary ==="
  local line
  for line in "${SUMMARY_LINES[@]}"; do
    echo "  ${line}"
  done
}

main "$@"
