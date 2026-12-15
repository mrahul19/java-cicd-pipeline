#!/usr/bin/env bash
# One-time setup for the local Jenkins: SSH keys for controller->agent, and jenkins/.env.
# Safe to run again: existing keys and .env are kept.
set -euo pipefail
cd "$(dirname "$0")"

mkdir -p secrets

# Key pair the controller uses to log in to the agent
if [[ ! -f secrets/agent_key ]]; then
  ssh-keygen -q -t ed25519 -N '' -C 'jenkins-controller' -f secrets/agent_key
  echo "Created controller->agent SSH key"
fi

# The agent's own SSH host key, so the controller can verify the agent's identity
if [[ ! -f secrets/agent_host_key ]]; then
  ssh-keygen -q -t ed25519 -N '' -C '' -f secrets/agent_host_key
  echo "Created agent host key"
fi
# Jenkins wants "<type> <key>" with no comment or trailing newline
printf '%s' "$(cut -d' ' -f1,2 secrets/agent_host_key.pub)" > secrets/agent_host_key.pubkey

# Key Ansible uses to log in to the Docker host as "deploy"
if [[ ! -f secrets/deploy_key ]]; then
  ssh-keygen -q -t ed25519 -N '' -C 'ansible-deploy' -f secrets/deploy_key
  echo "Created Ansible deploy key"
fi

# The Docker host's own SSH host key, pinned in a known_hosts file Ansible checks against
if [[ ! -f secrets/docker_host_key ]]; then
  ssh-keygen -q -t ed25519 -N '' -C '' -f secrets/docker_host_key
  echo "Created Docker host key"
fi
echo "docker-host $(cut -d' ' -f1,2 secrets/docker_host_key.pub)" > secrets/known_hosts

if [[ ! -f .env ]]; then
  cp .env.example .env
  password="$(openssl rand -hex 16)"
  sed -i "s/^JENKINS_ADMIN_PASSWORD=.*/JENKINS_ADMIN_PASSWORD=${password}/" .env
  echo "Created jenkins/.env with a random admin password (user: admin)"
fi

echo "Done. Next: docker compose up -d --build, then open http://localhost:8080"
