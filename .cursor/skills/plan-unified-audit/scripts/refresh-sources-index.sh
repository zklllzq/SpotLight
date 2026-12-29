#!/usr/bin/env bash
# 从 gstack 源 skill 提取章节索引，供 plan-unified-audit 按需加载，减少重复读全文。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${0}")" && pwd)"
SKILL_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
MANIFEST="${SKILL_DIR}/manifest.json"
OUT="${SKILL_DIR}/SOURCES.md"
CHECKSUMS="${SKILL_DIR}/.source-checksums"
CHECKSUMS_NEW="${SKILL_DIR}/.source-checksums.new"

MONOREPO_ROOT="$(cd "${SKILL_DIR}/../../.." && pwd)"
if [[ ! -d "${MONOREPO_ROOT}/.agents/vendor/gstack" ]]; then
  _START="$(git rev-parse --show-toplevel 2>/dev/null || pwd)"
  _RR="$(cd "${_START}" && pwd)"
  while [[ "${_RR}" != "/" ]]; do
    if [[ -d "${_RR}/.agents/vendor/gstack" ]] && \
       { [[ -f "${_RR}/.agents/vendor/req-to-deliver/SKILL.source.md" ]] || \
         [[ -d "${_RR}/.cursor/skills/plan-unified-audit" ]]; }; then
      MONOREPO_ROOT="${_RR}"
      break
    fi
    _RR="$(dirname "${_RR}")"
  done
fi
if [[ -z "${MONOREPO_ROOT}" ]] || [[ ! -d "${MONOREPO_ROOT}/.agents/vendor/gstack" ]]; then
  echo "ERROR: 找不到 monorepo 根（.agents/vendor/gstack）" >&2
  exit 1
fi
SKILLS_ROOT="${MONOREPO_ROOT}/.cursor/skills"
GSTACK_PKG="${MONOREPO_ROOT}/.agents/vendor/gstack"

resolve_source() {
  local id="$1"
  python3 - "${id}" "${MANIFEST}" "${SKILLS_ROOT}" <<'PY'
import json, sys, os
skill_id, manifest_path, skills_root = sys.argv[1:4]
data = json.load(open(manifest_path))
for s in data["sources"]:
    if s["id"] != skill_id:
        continue
    for rel in s["paths"]:
        path = os.path.join(skills_root, rel)
        if os.path.isfile(path):
            print(path)
            sys.exit(0)
sys.exit(1)
PY
}

sha256_file() {
  shasum -a 256 "$1" | awk '{print $1}'
}

{
  echo "# SOURCES 索引（自动生成）"
  echo ""
  echo "> 由 \`scripts/refresh-sources-index.sh\` 生成。源 skill 更新后请重跑本脚本。"
  echo "> 生成时间: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "> Skills 根: ${SKILLS_ROOT}"
  echo "> Monorepo 根: ${MONOREPO_ROOT}"
  echo "> gstack 包: ${GSTACK_PKG}"
  echo ""
} > "${OUT}"

CHANGED=0
: > "${CHECKSUMS_NEW}"

while IFS= read -r id; do
  [[ -n "${id}" ]] || continue
  if ! src="$(resolve_source "${id}" 2>/dev/null)"; then
    {
      echo "## ${id}"
      echo ""
      echo "- **状态**: 未找到源文件"
      echo ""
    } >> "${OUT}"
    continue
  fi
  sum="$(sha256_file "${src}")"
  echo "${id}=${sum}" >> "${CHECKSUMS_NEW}"
  old_sum=""
  if [[ -f "${CHECKSUMS}" ]]; then
    old_sum="$(grep "^${id}=" "${CHECKSUMS}" 2>/dev/null | cut -d= -f2- || true)"
  fi
  if [[ -n "${old_sum}" && "${old_sum}" != "${sum}" ]]; then
    CHANGED=1
    echo "UPDATED: ${id}"
  fi

  {
    echo "## ${id}"
    echo ""
    echo "- **路径**: \`${src}\`"
    echo "- **sha256**: \`${sum}\`"
    echo "- **章节**（按需 Read offset/limit，勿一次读全文）:"
    echo ""
    grep -n '^## ' "${src}" | head -80 | while IFS= read -r line; do
      echo "  - ${line}"
    done
    echo ""
  } >> "${OUT}"
done < <(python3 -c "import json; [print(s['id']) for s in json.load(open('${MANIFEST}'))['sources']]")

mv "${CHECKSUMS_NEW}" "${CHECKSUMS}"

if [[ "${CHANGED}" -eq 1 ]]; then
  echo "SOURCES_INDEX: refreshed with upstream changes"
else
  echo "SOURCES_INDEX: up to date"
fi
echo "Wrote ${OUT}"
