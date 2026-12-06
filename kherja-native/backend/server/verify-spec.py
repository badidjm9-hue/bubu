#!/usr/bin/env python3
"""Verify backend/openapi.yaml matches backend/server/server.js exactly.
Compares (method, path) pairs: server route() calls vs spec paths.
Path params: server ':id' -> spec '{id}'. Exit 0 only on 0 diffs.
Usage: python3 verify-spec.py [server.js] [openapi.yaml]
"""
import re, sys
import yaml

server_path = sys.argv[1] if len(sys.argv) > 1 else 'server.js'
spec_path = sys.argv[2] if len(sys.argv) > 2 else '../openapi.yaml'

import os
srv = open(server_path).read()
# BUBU AI modules (sched.js, ai.js) register routes with the same route() helper (indented inside install()).
for extra in ('sched.js', 'ai.js'):
    ep = os.path.join(os.path.dirname(server_path) or '.', extra)
    if os.path.exists(ep):
        srv += '\n' + re.sub(r'^\s+route\(', 'route(', open(ep).read(), flags=re.M)
server_ops = set()
for m, pat in re.findall(r"^route\('([A-Z]+)',\s*'([^']+)'", srv, re.M):
    spec_pat = re.sub(r':([^/]+)', r'{\1}', pat)
    server_ops.add((m, spec_pat))

spec = yaml.safe_load(open(spec_path))
spec_ops = set()
for path, methods in spec['paths'].items():
    for method in methods:
        spec_ops.add((method.upper(), path))

only_server = sorted(server_ops - spec_ops)
only_spec = sorted(spec_ops - server_ops)
print(f"server routes: {len(server_ops)} ({len({p for _, p in server_ops})} paths)")
print(f"spec operations: {len(spec_ops)} ({len(spec['paths'])} paths)")
if only_server:
    print("IN SERVER BUT NOT SPEC:")
    for op in only_server:
        print("  ", op)
if only_spec:
    print("IN SPEC BUT NOT SERVER:")
    for op in only_spec:
        print("  ", op)
if not only_server and not only_spec:
    print("SPEC <-> SERVER: 0 diffs")
    sys.exit(0)
sys.exit(1)
