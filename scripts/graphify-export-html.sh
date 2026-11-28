#!/usr/bin/env bash
# Generate graphify-out/graph.html from existing graph.json.
# graphify update skips HTML when nodes >5000; export html uses community aggregation.
# LightSpot has ~97k nodes / ~5.3k communities — raise viz limit for aggregated meta-graph.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${ROOT}/graphify-out"
GRAPH="${OUT}/graph.json"

if [[ ! -f "${GRAPH}" ]]; then
  echo "error: ${GRAPH} not found. Run graphify update first." >&2
  exit 1
fi

export GRAPHIFY_VIZ_NODE_LIMIT="${GRAPHIFY_VIZ_NODE_LIMIT:-10000}"

if command -v graphify >/dev/null 2>&1; then
  graphify export html --graph "${GRAPH}"
  exit $?
fi

PYTHON="${GRAPHIFY_PYTHON:-}"
if [[ -z "${PYTHON}" ]]; then
  for candidate in \
    "${HOME}/.local/share/uv/tools/graphifyy/bin/python" \
    "$(command -v python3)"; do
    if [[ -n "${candidate}" && -x "${candidate}" ]] \
      && "${candidate}" -c "import graphify" >/dev/null 2>&1; then
      PYTHON="${candidate}"
      break
    fi
  done
fi

if [[ -z "${PYTHON}" ]]; then
  echo "error: graphify CLI and graphify Python module both unavailable." >&2
  exit 1
fi

exec "${PYTHON}" - "${OUT}" <<'PY'
import json
import sys
from pathlib import Path
from networkx.readwrite import json_graph as jg
from graphify.export import to_html

root = Path(sys.argv[1])
graph_path = root / "graph.json"
labels_path = root / ".graphify_labels.json"

_raw = json.loads(graph_path.read_text(encoding="utf-8"))
if "links" not in _raw and "edges" in _raw:
    _raw = dict(_raw, links=_raw["edges"])
try:
    G = jg.node_link_graph(_raw, edges="links")
except TypeError:
    G = jg.node_link_graph(_raw)

communities: dict[int, list[str]] = {}
analysis_path = root / ".graphify_analysis.json"
if analysis_path.exists():
    _an = json.loads(analysis_path.read_text(encoding="utf-8"))
    communities = {int(k): v for k, v in _an.get("communities", {}).items()}

if not communities:
    reconstructed: dict[int, list[str]] = {}
    for node_id, data in G.nodes(data=True):
        cid_raw = data.get("community")
        if cid_raw is None:
            continue
        try:
            cid = int(cid_raw)
        except (TypeError, ValueError):
            continue
        reconstructed.setdefault(cid, []).append(str(node_id))
    communities = reconstructed

labels: dict[int, str] = {}
if labels_path.exists():
    labels = {int(k): v for k, v in json.loads(labels_path.read_text(encoding="utf-8")).items()}

to_html(G, communities, str(root / "graph.html"), community_labels=labels or None, node_limit=5000)
print(f"graph.html written under {root}/")
PY
