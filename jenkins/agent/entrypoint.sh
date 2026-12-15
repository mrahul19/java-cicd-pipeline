#!/usr/bin/env bash
# Prepares the agent, then hands over to the base image's sshd launcher.
set -euo pipefail

# 1. Fixed SSH host key, so the controller can verify it is talking to this agent.
#    (Copied, not mounted, because sshd refuses host keys with loose file permissions.)
if [[ -f /run/secrets/agent_host_key ]]; then
  install -m 600 /run/secrets/agent_host_key /etc/ssh/ssh_host_ed25519_key
fi

# 2. The controller's public key: only it may log in as the jenkins user.
if [[ -f /run/secrets/agent_key.pub ]]; then
  JENKINS_AGENT_SSH_PUBKEY="$(cat /run/secrets/agent_key.pub)"
  export JENKINS_AGENT_SSH_PUBKEY
fi

# 3. Let the jenkins user use the host's Docker engine through the mounted socket.
if [[ -S /var/run/docker.sock ]]; then
  sock_gid="$(stat -c %g /var/run/docker.sock)"
  if [[ "$sock_gid" == "0" ]]; then
    # Docker Desktop mounts the socket as root:root; give it a dedicated group instead of adding jenkins to root.
    groupadd -f docker-host
    chgrp docker-host /var/run/docker.sock
    chmod g+rw /var/run/docker.sock
  else
    getent group "$sock_gid" >/dev/null || groupadd -g "$sock_gid" docker-host
  fi
  usermod -aG "$(stat -c %G /var/run/docker.sock)" jenkins
fi

exec setup-sshd "$@"
