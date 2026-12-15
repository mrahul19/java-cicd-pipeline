# Jenkins build agent ("slave"): the controller connects to it over SSH and runs every build here.
# Has JDK 21 (builds the Java 17 apps), git, and the Docker CLI talking to the host's Docker engine.
FROM jenkins/ssh-agent:9.10.0-jdk21

SHELL ["/bin/bash", "-o", "pipefail", "-c"]

# Docker CLI + buildx from Docker's own apt repository (the engine itself stays on the host)
# hadolint ignore=DL3008,SC1091
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl gnupg git \
 && install -m 0755 -d /etc/apt/keyrings \
 && curl -fsSL https://download.docker.com/linux/debian/gpg -o /etc/apt/keyrings/docker.asc \
 && echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/debian $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
      > /etc/apt/sources.list.d/docker.list \
 && apt-get update \
 && apt-get install -y --no-install-recommends docker-ce-cli docker-buildx-plugin \
 && rm -rf /var/lib/apt/lists/*

# Ansible (deploys to the Docker host over SSH, and to Kubernetes), with pinned collections
ARG COMMUNITY_DOCKER_VERSION=5.4.2
ARG KUBERNETES_CORE_VERSION=7.0.0
# hadolint ignore=DL3008
RUN apt-get update \
 && apt-get install -y --no-install-recommends ansible-core python3-kubernetes python3-jsonpatch \
 && rm -rf /var/lib/apt/lists/* \
 && ansible-galaxy collection install --collections-path /usr/share/ansible/collections \
      "community.docker:==${COMMUNITY_DOCKER_VERSION}" "kubernetes.core:==${KUBERNETES_CORE_VERSION}"

# Maven's download cache lives on a volume; create it owned by the build user
RUN mkdir -p /home/jenkins/.m2 /home/jenkins/agent && chown -R jenkins:jenkins /home/jenkins/.m2 /home/jenkins/agent

COPY entrypoint.sh /usr/local/bin/agent-entrypoint.sh
RUN chmod 0755 /usr/local/bin/agent-entrypoint.sh

ENTRYPOINT ["/usr/local/bin/agent-entrypoint.sh"]
