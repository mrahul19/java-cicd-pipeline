#!/usr/bin/env bash
# Creates the local kind cluster and a least-privilege kubeconfig for Jenkins.
# Needs: docker, kind, kubectl. Run from anywhere; safe to run again.
#
#   k8s/cluster/create-cluster.sh
#   (then restart the Jenkins lab so the agent joins the cluster's network:
#    cd jenkins && docker compose up -d)
set -euo pipefail
cd "$(dirname "$0")"

CLUSTER=java-cicd
OUT=../../jenkins/secrets/kubeconfig

if kind get clusters | grep -qx "$CLUSTER"; then
  echo "Cluster $CLUSTER already exists"
else
  kind create cluster --config kind-cluster.yaml --wait 120s
fi
kubectl() { command kubectl --context "kind-$CLUSTER" "$@"; }

# Namespace, deployer service account, its role and token
kubectl apply -f namespace-and-rbac.yaml

echo "Waiting for the deployer token..."
for _ in $(seq 1 30); do
  token="$(kubectl -n java-cicd get secret deployer-token -o jsonpath='{.data.token}' 2>/dev/null || true)"
  [[ -n "$token" ]] && break
  sleep 1
done
[[ -n "$token" ]] || { echo "Token was not created" >&2; exit 1; }
ca="$(kubectl -n java-cicd get secret deployer-token -o jsonpath='{.data.ca\.crt}')"

# Jenkins reaches the API server over the "kind" Docker network, by container name
mkdir -p "$(dirname "$OUT")"
umask 077
cat > "$OUT" <<EOF
apiVersion: v1
kind: Config
clusters:
  - name: $CLUSTER
    cluster:
      server: https://$CLUSTER-control-plane:6443
      certificate-authority-data: $ca
users:
  - name: deployer
    user:
      token: $(printf '%s' "$token" | base64 -d)
contexts:
  - name: deployer@$CLUSTER
    context:
      cluster: $CLUSTER
      namespace: java-cicd
      user: deployer
current-context: deployer@$CLUSTER
EOF
echo "Wrote $OUT (service account java-cicd/deployer; git-ignored)"
kubectl get nodes -o wide
