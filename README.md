# Java CI/CD pipeline: Jenkins → Docker → Ansible → Kubernetes → Prometheus/Grafana

[![CI](https://github.com/mrahul19/java-cicd-pipeline/actions/workflows/ci.yml/badge.svg)](https://github.com/mrahul19/java-cicd-pipeline/actions/workflows/ci.yml)
[![Docker Hub](https://img.shields.io/badge/Docker%20Hub-mrahul22-2496ED?logo=docker&logoColor=white)](https://hub.docker.com/r/mrahul22/abc-retail)

An end-to-end delivery pipeline for two Java web services, from `git push` to running on a Docker host
and in Kubernetes, monitored by Prometheus and Grafana. Built from two DevOps capstone briefs and rebuilt to
production habits: tested code, everything as code, least privilege, no secrets in git, and every claim verified
(including by breaking things on purpose).

**[Solution document with screenshots for every task →](docs/SOLUTION.md)**

![Pipeline: every stage green, from compile to Kubernetes](docs/screenshots/06-jenkins-pipeline-graph.png)

| Service | Brief | What it does |
|---|---|---|
| [`apps/abc-retail`](apps/abc-retail) | **ABC Technologies**, an online retailer moving off a manual build-and-deploy process | Servlets to add a product (HTML form) and display product details |
| [`apps/xyz-admin`](apps/xyz-admin) | **XYZ Technologies**, an online course platform | Admin module to add, view and delete users |

Both services share one pipeline, one set of Ansible playbooks and one monitoring stack.

## What it demonstrates

- **CI/CD:** Jenkins controller + SSH build agent (controller runs no builds), fully defined as code (Configuration as Code + Job DSL);
  an 11-stage pipeline from commit to Kubernetes; GitHub Actions on every push.
- **Quality gates:** 62 unit tests with an 80% coverage gate; Hadolint; Trivy fails the build on fixable critical CVEs;
  every image is smoke-tested before it is pushed; every deploy is verified before it counts.
- **Containers:** small, pinned, non-root Tomcat images with health checks, published to Docker Hub with traceable version tags.
- **Configuration management:** idempotent Ansible playbooks deploying over SSH (pinned host key) and to Kubernetes.
- **Kubernetes:** zero-downtime rolling updates, probes, resource limits, restricted Pod Security, a least-privilege deploy account,
  and an in-cluster smoke test that fails the deploy.
- **Observability:** node-exporter, blackbox probes, 7 alert rules and a provisioned Grafana dashboard; an outage test fired the alert in 86 s.
- **Security hygiene:** secrets only in git-ignored files and Jenkins credentials, gitleaks before every commit, build logs checked for leaks.

## Architecture

```mermaid
flowchart LR
    dev[Developer] -->|git push| gh[GitHub]
    gh -->|every push| gha[GitHub Actions: build, test, scan, lint]
    gh -->|polled every 5 min| jc[Jenkins controller]
    jc -->|SSH| ja[Jenkins agent]
    ja -->|compile / test / package| war[(WAR + test and coverage reports)]
    ja -->|build, scan, smoke test, push| hub[(Docker Hub)]
    ja -->|ansible-playbook| ans[Ansible]
    ans -->|SSH: pull + run container| dh[Docker host: Tomcat 9]
    ans -->|deployment + service + smoke-test pod| k8s[Kubernetes cluster]
    hub -.->|image pull| dh
    hub -.->|image pull| k8s
    ne[node-exporter: host CPU, memory, network] --> prom[Prometheus + alert rules] --> graf[Grafana dashboard]
    bb[blackbox probes] -.->|/health| dh
    bb -.->|/health| k8s
    bb --> prom
```

## Run it

Everything runs on one laptop with Docker Desktop (about 5 GB of Docker memory), no cloud account needed.
Needs Docker, Java 17, [kind](https://kind.sigs.k8s.io/) and kubectl; scripts are Bash (Git Bash or WSL on Windows).

```bash
./mvnw verify                                   # build and test both services
k8s/cluster/create-cluster.sh                   # Kubernetes cluster + Jenkins' least-privilege kubeconfig
(cd jenkins && ./setup.sh && docker compose up -d --build)       # Jenkins, build agent, Docker host
(cd monitoring && ./setup.sh && docker compose up -d)           # Prometheus, Grafana
```

| What | Where |
|---|---|
| Jenkins | http://localhost:8080 (user `admin`, password in `jenkins/.env`); run `java-cicd-pipeline` |
| Apps on the Docker host | http://localhost:9081 (abc-retail), http://localhost:9082 (xyz-admin) |
| Apps in Kubernetes | http://localhost:30081, http://localhost:30082 |
| Grafana / Prometheus | http://localhost:3001 / http://localhost:9091 |

To push images, put your Docker Hub user and a read/write token in `jenkins/.env`; without them, images stay local
and Ansible builds them on the Docker host instead.

## The services

Both are plain Java Servlet apps (no framework), packaged as WAR files for Tomcat 9.

**abc-retail**

| URL | Does |
|---|---|
| `/` | Portal home |
| `/addProduct.html` | Form to add a product (name, description, price) |
| `POST /addProduct` | Validates and saves, then redirects to the new product |
| `/displayProduct` | All products as a table |
| `/displayProduct?id=N` | One product |
| `/health` | `{"status":"UP","service":"abc-retail","version":"..."}` for Docker and Kubernetes probes |

**xyz-admin**

| URL | Does |
|---|---|
| `/` | Admin home |
| `/addUser.html` | Form to add a user (name, email, age) |
| `POST /addUser` | Validates (email format, unique email, age 13 to 120) and saves |
| `/viewUsers` | All users, each with a Delete button |
| `/viewUsers?id=N` | One user |
| `POST /deleteUser` | Deletes a user (POST only; a plain link cannot delete) |
| `/health` | Health JSON, as above |

Data is held in memory, as the briefs specify no database. Each app starts with three sample records.

**Quality built in**

- 62 unit tests (data layer and every servlet, using mocked requests), about 90% line coverage.
- The build fails if line coverage drops below 80% (JaCoCo `check`).
- All user input is HTML-escaped on output; tests prove that `<script>` in a product name is shown as text, not run.
- Input validation with clear 400 / 404 / 409 responses; Post/Redirect/Get so a browser refresh never submits twice.
- Thread-safe stores (Tomcat serves requests on many threads); a concurrency test adds 200 products in parallel.
- The pipeline passes the image tag in as `APP_VERSION`, shown in the page footer and `/health`, so you can see which build is live.

## Build and test locally

Needs Java 17. The Maven wrapper downloads Maven itself.

```bash
./mvnw verify                          # both apps: compile, test, coverage check, package
./mvnw -pl apps/abc-retail verify      # one app
```

Outputs: `apps/<app>/target/<app>.war`, test reports in `target/surefire-reports/`,
coverage report in `target/site/jacoco/index.html`.

## Run in Docker

Each app has a [Dockerfile](apps/abc-retail/Dockerfile) that copies the WAR built by Maven onto Tomcat 9,
the brief's "move the war file to the Tomcat server" step:

```bash
./mvnw verify
docker compose up -d --build
#   ABC retail  http://localhost:8081
#   XYZ admin   http://localhost:8082
docker compose down
```

**Container hardening**

| What | How |
|---|---|
| Small, pinned base | `tomcat:9.0.125-jre17-temurin-noble`: a JRE, not a JDK, so no compiler ships to production (128 MB) |
| Not root | Runs as UID 10001, which owns only `logs`, `temp`, `work` and `webapps` |
| No shutdown port | Tomcat's port 8005 is disabled, so nothing can stop Tomcat by sending a string to it |
| Self-checking | `HEALTHCHECK` calls `/health`; containers report `healthy` about 9 s after start |
| Memory-aware JVM | `-XX:MaxRAMPercentage=75` sizes the heap from the container's memory limit |
| Minimal build context | `.dockerignore` sends only the WAR to the Docker daemon |
| Traceable | OCI labels, and the image tag passed in as `APP_VERSION`, shown in `/health` and the page footer |
| Checked | [Hadolint](https://github.com/hadolint/hadolint): no warnings. [Trivy](https://github.com/aquasecurity/trivy) (15 Dec 2026): 0 high or critical vulnerabilities, none in Java libraries |

## Jenkins (CI)

Jenkins runs in Docker and is defined entirely as code: no setup wizard, no clicking.

```bash
k8s/cluster/create-cluster.sh   # once: the Kubernetes cluster (see below); the agent joins its network
cd jenkins
./setup.sh                      # once: SSH keys + .env with a random admin password (both git-ignored)
docker compose up -d --build    # http://localhost:8080, user admin, password in jenkins/.env
```

**Controller and agent (the brief's master/slave).** The controller has **0 executors**: it only schedules.
Every build runs on `build-agent`, a separate container the controller starts over **SSH**,
with the agent's host key checked (no blind trust-on-first-use). The agent has JDK 21, git and the Docker CLI.

| File | Defines |
|---|---|
| [`jenkins/casc/jenkins.yaml`](jenkins/casc/jenkins.yaml) | Configuration as Code: security, the agent node, credentials |
| [`jenkins/casc/jobs.groovy`](jenkins/casc/jobs.groovy) | Job DSL: every job below |
| [`Jenkinsfile`](Jenkinsfile) | The full delivery pipeline |
| [`jenkins/controller/plugins.txt`](jenkins/controller/plugins.txt) | Plugins baked into the controller image |

**Jobs**

| Job | Does |
|---|---|
| `<service>/1-compile` | `mvnw compile` |
| `<service>/2-test` | Unit tests, JUnit results, coverage gate (fails under 80%) |
| `<service>/3-package` | WAR, then the Docker image with the WAR on Tomcat |
| `<service>/4-deploy` | Ansible copies the WAR to the Docker host, builds the image there and runs the container |
| `<service>/ci-chain` | Runs 1 → 2 → 3 → 4 in order, stopping at the first failure |
| `java-cicd-pipeline` | The full pipeline from the Jenkinsfile, for one or both services; polls GitHub every 5 minutes |

**Full pipeline** (both services, build #9 on 15 Dec 2026: every stage green, from commit to running on the Docker host and in Kubernetes)

| Stage | Time | What |
|---|---|---|
| Compile | 4 s | `mvnw clean compile` |
| Test | 23 s | 62 tests; JUnit trend and JaCoCo coverage published; build fails if coverage < 80% |
| Package | 9 s | WARs archived and fingerprinted |
| Docker image | 9 s | Tagged `1.0.<build>-<git sha>` and `latest` |
| Image scan | 22 s | Trivy: reports HIGH and CRITICAL, **fails the build on any fixable CRITICAL** |
| Smoke test | 18 s | Runs each new image, waits for `healthy`, checks `/health` reports this exact version |
| Push | 29 s | To Docker Hub, only when `DOCKERHUB_USER` is set in `jenkins/.env` |
| Deploy to Docker host | 40 s | Ansible deploys that exact version to the Docker host and waits until it is healthy |
| Deploy to Kubernetes | 71 s | Ansible rolls it out to the cluster (2 replicas each) and runs an in-cluster smoke-test pod |

Published images: [`mrahul22/abc-retail`](https://hub.docker.com/r/mrahul22/abc-retail) and
[`mrahul22/xyz-admin`](https://hub.docker.com/r/mrahul22/xyz-admin) (each tagged with the version and `latest`).

The token never appears in logs: it's bound from Jenkins credentials and piped to `docker login --password-stdin`.
GitHub can't reach a laptop, so the pipeline polls instead of using a webhook; on a public server, a webhook replaces polling.

> The agent uses the host's Docker engine through its socket. That is effectively root on the Docker host:
> fine for a single-user local lab, but a shared server would use rootless Docker, Kaniko or a dedicated build VM instead.

## Ansible (deploy to a Docker host)

The brief deploys to a separate Docker host (an EC2 instance) with Ansible. Locally, `docker-host` plays that machine:
its own Docker engine, reachable **only over SSH**, as user `deploy`, with key-only login and a pinned host key.
Apps deployed there answer on http://localhost:9081 (abc-retail) and http://localhost:9082 (xyz-admin).

[`ansible/deploy-docker.yml`](ansible/deploy-docker.yml) deploys one service, in one of two modes:

| `image_source` | How the image gets there | Used by |
|---|---|---|
| `registry` (default) | Pulls the exact image Jenkins built, scanned and pushed: build once, deploy the same bits | `java-cicd-pipeline` when Docker Hub is configured |
| `build` | Copies the WAR and Dockerfile to the host and builds the image there (the brief's "create image and container") | `<service>/4-deploy`; the pipeline when Docker Hub is not configured |

Then it (re)starts the container and **waits until `/health` reports the new version**, so a deploy
that starts but serves the old version, or never becomes healthy, fails the build.
Run twice with the same version, it changes nothing (idempotent).

```bash
# run from the Jenkins agent, where Ansible, the inventory's network and the pinned host key live
cd ansible
ansible-playbook deploy-docker.yml --private-key <deploy key> -e app=abc-retail -e version=1.0.7-154e67b -e image_ns=mrahul22
```

Jenkins passes the SSH key from its credential store (`docker-host-ssh`), so it never sits in the workspace.
On real infrastructure only [`inventory/lab.ini`](ansible/inventory/lab.ini) changes, to point at the real host.

## Kubernetes

A local cluster in Docker ([kind](https://kind.sigs.k8s.io/)): one control-plane node and one worker, Kubernetes 1.37.

```bash
k8s/cluster/create-cluster.sh     # cluster + namespace + Jenkins' kubeconfig (git-ignored)
cd jenkins && docker compose up -d # (re)start the lab so the agent joins the cluster's network
#   ABC retail  http://localhost:30081
#   XYZ admin   http://localhost:30082
```

**Manifests** (the brief's pod, service and deployment files), per service in `k8s/<service>/`:

| File | What |
|---|---|
| [`deployment.yaml`](k8s/abc-retail/deployment.yaml) | 2 replicas; rolling update with `maxUnavailable: 0` (zero downtime); startup, readiness and liveness probes on `/health`; CPU/memory requests and limits; non-root, no Linux capabilities, seccomp |
| [`service.yaml`](k8s/abc-retail/service.yaml) | Load-balances across the pods; NodePort 30081 / 30082 |
| [`pod.yaml`](k8s/abc-retail/pod.yaml) | Smoke-test pod: calls the Service through cluster DNS and checks the expected version is live |

They work as-is with `kubectl apply -f k8s/abc-retail/` (image `:latest`).

**Deploying with Ansible.** [`ansible/deploy-k8s.yml`](ansible/deploy-k8s.yml) applies the Service and the Deployment with
the image pinned to the release being shipped, waits for the rollout, then runs the smoke-test pod.
**If the pod fails, the deploy fails**, even though the rollout itself succeeded. Tested on purpose: deploying `:latest`
while expecting version `latest` fails with "rolled out but failed its in-cluster smoke test".
Every rollout is recorded with its version (`kubectl rollout history deploy/abc-retail -n java-cicd`).

**Least privilege.** Jenkins doesn't hold cluster-admin. [`namespace-and-rbac.yaml`](k8s/cluster/namespace-and-rbac.yaml)
creates a `deployer` service account that can manage deployments, services and pods **in the `java-cicd` namespace only**:
no secrets, no other namespaces, no nodes, no RBAC. The namespace enforces the `restricted`
[Pod Security Standard](https://kubernetes.io/docs/concepts/security/pod-security-standards/), so a pod running as root is rejected.

**Lab notes**
- kind keeps app pods off the control-plane node, so both replicas run on the one worker. The
  `topologySpreadConstraints` in the Deployment spread them as soon as a second worker exists.
- Docker Desktop on an older WSL2 kernel (5.15) runs cgroup v1, which Kubernetes 1.35+ refuses by default.
  [`kind-cluster.yaml`](k8s/cluster/kind-cluster.yaml) sets `failCgroupV1: false` so the lab still runs; the lasting fix is
  cgroup v2 in WSL (`kernelCommandLine = cgroup_no_v1=all` in `%UserProfile%\.wslconfig`).

## Monitoring

Prometheus, node-exporter, blackbox probes and Grafana, all provisioned as code: no clicking in Grafana.

```bash
cd monitoring
./setup.sh                  # once: .env with a random Grafana admin password (git-ignored)
docker compose up -d        # after the Jenkins lab and the cluster, whose networks it joins
#   Grafana     http://localhost:3001   (opens on the dashboard; read-only without login)
#   Prometheus  http://localhost:9091   (Status > Targets, Alerts)
```

| Part | Watches |
|---|---|
| **node-exporter** | The machine itself: CPU, memory, disk, network. It runs on the **host's network and PID namespace**, so it sees the machine's real interfaces and all 12 cores, not one container's. Prometheus scrapes it through the monitoring network's fixed gateway. |
| **blackbox exporter** | Each service's `/health` from outside, on both the Docker host and Kubernetes, plus the Jenkins login page. A probe passes only if the response is 200 **and** says `"status":"UP"`. |
| **Prometheus** | Scrapes every 15 s; 7 [alert rules](monitoring/prometheus/alerts.yml): service down or slow, Jenkins down, host CPU / memory / disk, missing host metrics. |
| **Grafana** | Data source and dashboard provisioned from files; the dashboard is generated by [`build_dashboard.py`](monitoring/grafana/build_dashboard.py) (dashboard as code). |

**Dashboard "Java CI/CD: node and services"** (the brief's Task 5)

| Row | Panels |
|---|---|
| Overview | CPU %, memory %, disk %, cores, uptime, services healthy (x / 4) |
| CPU | **Total usage**, **usage per core**, **usage breakdown** by mode (user, system, iowait, irq, softirq, steal) |
| Memory | Used + available (= total), cache and buffers; used % and swap % |
| Network | Traffic per interface (receive up, transmit down), packets and errors |
| Services | Health timeline (UP / DOWN) per service and platform; health-check response time |

**Tested by breaking it.** Stopping `abc-retail` on the Docker host: the dashboard showed 3 / 4 healthy and the
service's row turned red; `ServiceDown` went pending at 30 s and **fired at 86 s** (it waits 1 minute to ignore blips).
After a restart the app was healthy again in 23 s and the alert cleared on its own.

**Lab notes**
- Grafana 13 runs data-source plugins as separate processes: at 256 MB they crashed (every panel errored), at 512 MB they
  ran at 90%, so the limit is 768 MB.
- On Docker Desktop, Docker's data disk is `/mnt/docker-desktop-disk` rather than `/`; the disk panel and alert accept both.

## Repository layout

```
apps/abc-retail/      Project 1 service (Maven WAR module + Dockerfile)
apps/xyz-admin/       Project 2 service (Maven WAR module + Dockerfile)
docker-compose.yml    run both containers locally
Jenkinsfile           full delivery pipeline
jenkins/              lab compose (controller, agent, Docker host), Configuration as Code, Job DSL, setup script
ansible/              deploy playbooks (Docker host, Kubernetes), inventory, and the Docker host image
k8s/                  kind cluster, namespace + RBAC, per-service deployment / service / smoke-test pod
monitoring/           Prometheus (config, alert rules), node-exporter, blackbox, Grafana (provisioning, dashboard)
.github/workflows/    GitHub Actions CI
docs/                 solution document and screenshots
pom.xml               parent build: shared versions, test and coverage settings
mvnw, mvnw.cmd        Maven wrapper
```

## How it was built

In seven steps, each committed only once it worked (see the commit history): the apps and tests; Dockerfiles; Jenkins
controller, agent, jobs and pipeline; Ansible to a Docker host; Kubernetes; monitoring; then CI and this write-up.
The problems hit along the way, and their fixes, are in [the solution document](docs/SOLUTION.md#problems-solved-along-the-way).

## Tech

Java 17 · Servlet 4.0 · Tomcat 9 · Maven · JUnit 5 · Mockito · JaCoCo · Jenkins (Configuration as Code, Job DSL) · Docker ·
Docker Hub · Trivy · Hadolint · Ansible · Kubernetes (kind) · Prometheus (alerting rules) · blackbox exporter ·
node-exporter · Grafana · GitHub Actions.

## Cost

Everything runs on a laptop with Docker Desktop and a local kind cluster: no cloud bill. On AWS, as in the briefs, only the
inventory, the kubeconfig and the Docker host change.
