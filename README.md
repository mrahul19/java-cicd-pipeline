# Java CI/CD pipeline: Jenkins → Docker → Ansible → Kubernetes → Prometheus/Grafana

An end-to-end delivery pipeline for two Java web services, built from two DevOps capstone briefs
and rebuilt to production habits: tested code, reproducible builds, no secrets in the repo,
and every step scripted.

| Service | Brief | What it does |
|---|---|---|
| [`apps/abc-retail`](apps/abc-retail) | **ABC Technologies**, an online retailer moving off a manual build-and-deploy process | Servlets to add a product (HTML form) and display product details |
| [`apps/xyz-admin`](apps/xyz-admin) | **XYZ Technologies**, an online course platform | Admin module to add, view and delete users |

Both services share one pipeline, one set of Ansible playbooks and one monitoring stack.

## Target architecture

```mermaid
flowchart LR
    dev[Developer] -->|git push| gh[GitHub]
    gh -->|webhook| jc[Jenkins controller]
    jc -->|runs jobs on| ja[Jenkins agent]
    ja -->|compile / test / package| war[(WAR + test and coverage reports)]
    ja -->|docker build + push| hub[(Docker Hub)]
    ja -->|ansible-playbook| ans[Ansible]
    ans -->|run container| dh[Docker host: Tomcat 9]
    ans -->|deployment + service| k8s[Kubernetes cluster]
    hub -.->|image pull| dh
    hub -.->|image pull| k8s
    ne[node-exporter] --> prom[Prometheus] --> graf[Grafana dashboards]
```

## Progress

Built in small steps; each one is committed only when it works.

| Step | What | Status |
|---|---|---|
| 1 | Both apps rebuilt: Servlet 4 on Tomcat 9, JUnit 5 + Mockito tests, JaCoCo coverage gate, Maven wrapper | Done |
| 2 | Dockerfiles: WAR onto Tomcat 9, health checks, non-root, Hadolint-clean, Trivy-scanned | Done |
| 3 | Jenkins controller + agent, compile / test / package jobs, full pipeline, push to Docker Hub | Done |
| 4 | Ansible: build image and run container on the Docker host; deploy to Kubernetes; called from Jenkins | Next |
| 5 | Kubernetes: pod, deployment and service manifests on a local kind cluster | To do |
| 6 | Prometheus + node-exporter + Grafana dashboard (CPU total / per core / breakdown, memory, network) | To do |
| 7 | GitHub Actions mirror, write-up with screenshots per task | To do |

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
| `<service>/ci-chain` | Runs 1 → 2 → 3 in order, stopping at the first failure |
| `java-cicd-pipeline` | The full pipeline from the Jenkinsfile, for one or both services; polls GitHub every 5 minutes |

**Full pipeline** (both services, run of 15 Dec 2026: 159 s including the push)

| Stage | Time | What |
|---|---|---|
| Compile | 4 s | `mvnw clean compile` |
| Test | 33 s | 62 tests; JUnit trend and JaCoCo coverage published; build fails if coverage < 80% |
| Package | 5 s | WARs archived and fingerprinted |
| Docker image | 14 s | Tagged `1.0.<build>-<git sha>` and `latest` |
| Image scan | 37 s | Trivy: reports HIGH and CRITICAL, **fails the build on any fixable CRITICAL** |
| Smoke test | 19 s | Runs each new image, waits for `healthy`, checks `/health` reports this exact version |
| Push | 28 s | To Docker Hub, only when `DOCKERHUB_USER` is set in `jenkins/.env` |

Published images: [`mrahul22/abc-retail`](https://hub.docker.com/r/mrahul22/abc-retail) and
[`mrahul22/xyz-admin`](https://hub.docker.com/r/mrahul22/xyz-admin) (each tagged with the version and `latest`).

The token never appears in logs: it's bound from Jenkins credentials and piped to `docker login --password-stdin`.
GitHub can't reach a laptop, so the pipeline polls instead of using a webhook; on a public server, a webhook replaces polling.

> The agent uses the host's Docker engine through its socket. That is effectively root on the Docker host:
> fine for a single-user local lab, but a shared server would use rootless Docker, Kaniko or a dedicated build VM instead.

## Repository layout

```
apps/abc-retail/      Project 1 service (Maven WAR module + Dockerfile)
apps/xyz-admin/       Project 2 service (Maven WAR module + Dockerfile)
docker-compose.yml    run both containers locally
Jenkinsfile           full delivery pipeline
jenkins/              controller + agent images, Configuration as Code, Job DSL, setup script
pom.xml               parent build: shared versions, test and coverage settings
mvnw, mvnw.cmd        Maven wrapper
```

More folders (`ansible/`, `k8s/`, `monitoring/`, `docs/`) arrive with the steps above.

## Tech

Java 17 · Servlet 4.0 · Tomcat 9 · Maven · JUnit 5 · Mockito · JaCoCo, then Jenkins · Docker · Docker Hub · Ansible · Kubernetes · Prometheus · Grafana · GitHub Actions.

## Cost

Everything runs on a laptop with Docker Desktop and a local kind cluster: no cloud bill.
