#!/bin/sh
# Starts sshd (for Ansible), then the Docker engine in the foreground.
set -eu

# Fixed host key, so Ansible can verify it is talking to this host (copied: sshd rejects loose permissions)
install -m 600 /run/secrets/docker_host_key /etc/ssh/ssh_host_ed25519_key

# Only the deploy key may log in, as user "deploy"
install -d -m 700 -o deploy -g deploy /home/deploy/.ssh
install -m 600 -o deploy -g deploy /run/secrets/deploy_key.pub /home/deploy/.ssh/authorized_keys

/usr/sbin/sshd -e

# dockerd creates its socket owned by group "docker", which deploy belongs to
exec dockerd-entrypoint.sh dockerd --group docker
