# A stand-in for a separate Docker host (the brief uses an EC2 instance):
# its own Docker engine, reachable only over SSH, managed by Ansible from the Jenkins agent.
#
# Docker-in-Docker needs a privileged container. That is fine for a local lab;
# on real infrastructure this would be a VM, and nothing else in the setup changes.
FROM docker:29.10.2-dind-alpine3.25

# sshd for Ansible; Python + Docker SDK so Ansible's community.docker modules run here.
# adduser -D locks the account and sshd refuses even key logins for locked accounts,
# so the account is unlocked without a password (key-only login).
# hadolint ignore=DL3018
RUN apk add --no-cache openssh-server python3 py3-docker-py py3-requests \
 && adduser -D -s /bin/sh deploy \
 && addgroup deploy docker \
 && sed -i 's/^deploy:!/deploy:*/' /etc/shadow \
 && mkdir -p /opt/deploy && chown deploy:deploy /opt/deploy \
 && printf '%s\n' \
      'PasswordAuthentication no' \
      'KbdInteractiveAuthentication no' \
      'PermitRootLogin no' \
      'AllowUsers deploy' \
      'HostKey /etc/ssh/ssh_host_ed25519_key' \
      > /etc/ssh/sshd_config.d/hardening.conf

COPY entrypoint.sh /usr/local/bin/docker-host-entrypoint.sh
RUN chmod 0755 /usr/local/bin/docker-host-entrypoint.sh

# Only the local Unix socket is used; no TCP port, so no TLS certificates needed
ENV DOCKER_TLS_CERTDIR=""

EXPOSE 22
ENTRYPOINT ["/usr/local/bin/docker-host-entrypoint.sh"]
