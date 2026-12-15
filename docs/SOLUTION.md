# Solution document

How each task of the two capstone briefs (Project 1: ABC Technologies retail, Project 2: XYZ Technologies admin)
was solved, with the evidence. Both briefs ask for the same five tasks; here one pipeline delivers both services.

All screenshots were taken on 15 Dec 2026 from the running lab (Jenkins build #12, version `1.0.12-8fc4324`).
Ansible and Kubernetes have no web UI, so their screenshots are real command output rendered as a terminal.

| Task | Marked in the briefs as (P1 / P2 marks) | Where |
|---|---|---|
| [1. Build the code with Maven](#task-1-build-the-code-with-maven) | (not marked separately) | [`apps/`](../apps), [`pom.xml`](../pom.xml) |
| [2. CI pipeline in Jenkins, master/slave](#task-2-ci-pipeline-in-jenkins-with-a-master-and-an-agent) | CI pipeline in Jenkins: 20 / 20 | [`jenkins/`](../jenkins), [`Jenkinsfile`](../Jenkinsfile) |
| [3. Dockerfile: WAR onto Tomcat](#task-3-dockerfile-war-onto-tomcat) | Dockerfile + Ansible integration: 30 / 35 | [`apps/*/Dockerfile`](../apps/abc-retail/Dockerfile) |
| [4. Ansible, Docker host and Kubernetes](#task-4-ansible-docker-host-and-kubernetes) | (Ansible, above) + deploy to Kubernetes: 35 / 35 | [`ansible/`](../ansible), [`k8s/`](../k8s) |
| [5. Prometheus, node exporter, Grafana](#task-5-monitoring-with-prometheus-node-exporter-and-grafana) | Prometheus monitoring: 15 / 10 | [`monitoring/`](../monitoring) |

---

## Task 1: Build the code with Maven

**Asked.** Take the sample Maven projects and build them. Project 1 needs servlets to add and display products
and an HTML page to add one; Project 2 needs an admin module to view, add and delete users.

**Built.**
- The two sample projects became one Maven multi-module build: a parent [`pom.xml`](../pom.xml) with shared versions and
  plugin settings, and `apps/abc-retail` and `apps/xyz-admin` as WAR modules.
- **abc-retail:** `addProduct.html` form → `AddProductServlet` (validates, saves, redirects) and `DisplayProductServlet`
  (all products, or one by id). **xyz-admin:** `addUser.html` → `AddUserServlet`; `ViewUsersServlet` with a delete button per
  user → `DeleteUserServlet` (POST only). Both have `/health` for probes.
- The original course classes (`RetailModule`, `AdminModule`, their DAOs) are kept and hardened: thread-safe stores,
  duplicate checks, unique emails.
- 62 JUnit 5 + Mockito tests (data layer and every servlet), about 90% line coverage, and a JaCoCo gate that fails the
  build under 80%. All user input is HTML-escaped; a test proves `<script>` in a product name is shown as text.
- Maven wrapper (`./mvnw`), so build machines need only Java.

**Verified.** `./mvnw verify` passes locally, in Jenkins and in GitHub Actions. Raising the coverage bar to 95% makes the
build fail ("lines covered ratio is 0.89, but expected minimum is 0.95"), so the gate is real.

| Tests in Jenkins (62, all passing) | Coverage in Jenkins |
|---|---|
| ![Test results](screenshots/07-jenkins-test-results.png) | ![Coverage](screenshots/08-jenkins-coverage.png) |

---

## Task 2: CI pipeline in Jenkins with a master and an agent

**Asked.** Push the code to GitHub; in Jenkins create three jobs (compile, test, package), a pipeline that runs them,
and a master/slave setup that distributes the work.

**Built.**
- Jenkins LTS in Docker, **configured entirely as code**: [`jenkins.yaml`](../jenkins/casc/jenkins.yaml) (Configuration as Code:
  security, the agent, credentials) and [`jobs.groovy`](../jenkins/casc/jobs.groovy) (Job DSL: every job). No setup wizard,
  nothing clicked.
- **Master/slave:** the controller has **0 executors** and only schedules. All builds run on `build-agent`, a separate
  container the controller starts over **SSH**, verifying the agent's host key.
- Per service: **`1-compile`**, **`2-test`** (JUnit results, coverage gate) and **`3-package`** (WAR, then Docker image),
  plus **`ci-chain`**, which runs them in order and stops at the first failure (later extended with `4-deploy`).
- The full delivery pipeline [`Jenkinsfile`](../Jenkinsfile): compile → test → package → Docker image → Trivy scan →
  smoke test → push to Docker Hub → Ansible deploy to the Docker host → Ansible deploy to Kubernetes.
  It polls GitHub every 5 minutes (a laptop is not reachable by a GitHub webhook).

| Controller schedules only; builds run on the SSH agent | The three jobs per service, plus the chain |
|---|---|
| ![Dashboard](screenshots/01-jenkins-dashboard.png) | ![Service jobs](screenshots/03-jenkins-service-jobs.png) |
| ![Nodes](screenshots/02-jenkins-controller-and-agent.png) | ![ci-chain](screenshots/04-jenkins-ci-chain.png) |

The full pipeline, build #12, every stage green:

![Pipeline graph](screenshots/06-jenkins-pipeline-graph.png)

![Stage view](screenshots/05-jenkins-pipeline-stage-view.png)

---

## Task 3: Dockerfile: WAR onto Tomcat

**Asked.** Write a Dockerfile that puts the WAR on Tomcat; build the image and run a container; extend the package job to
build the image.

**Built.** One [Dockerfile](../apps/abc-retail/Dockerfile) per service, copying the WAR that Maven built into
`tomcat:9.0.125-jre17-temurin-noble` as `ROOT.war`. Hardened: runs as a non-root user (UID 10001); Tomcat's shutdown
port disabled; `HEALTHCHECK` on `/health`; JVM heap sized from the container's memory limit; `.dockerignore` sends only the
WAR; OCI labels; the build version passed in as `APP_VERSION` and shown in `/health` and the page footer.
`3-package` builds the image; the pipeline also scans it with Trivy, starts it and checks it, then pushes it to Docker Hub.

**Verified.** Hadolint reports nothing. Trivy: 0 high or critical vulnerabilities, none in Java libraries. Containers are
`healthy` about 9 s after start; the pipeline's smoke test checks `/health` reports the exact version it just built.

| Images on Docker Hub ([abc-retail](https://hub.docker.com/r/mrahul22/abc-retail), [xyz-admin](https://hub.docker.com/r/mrahul22/xyz-admin)) |
|---|
| ![Docker Hub](screenshots/09-dockerhub-images.png) |

| abc-retail (served from Kubernetes) | xyz-admin (served from the Docker host) |
|---|---|
| ![abc-retail](screenshots/10-app-abc-retail-kubernetes.png) | ![xyz-admin](screenshots/11-app-xyz-admin-docker-host.png) |

---

## Task 4: Ansible, Docker host and Kubernetes

**Asked.** Integrate a Docker host with Ansible and Jenkins; a playbook that creates the image and the container; write pod,
service and deployment manifests; integrate Kubernetes with Ansible and deploy with a playbook.

**Built: Docker host.**
- A separate Docker host (the brief's EC2 instance; locally a Docker-in-Docker container) reachable **only over SSH** as user
  `deploy`, key-only login, host key pinned so Ansible refuses an imposter.
- [`deploy-docker.yml`](../ansible/deploy-docker.yml) either **pulls the exact image Jenkins pushed** (build once, deploy the
  same bits) or **builds the image on the host from the WAR** (the brief's "create image and create container"), then
  restarts the container and **waits until `/health` reports the new version**. Run twice, it changes nothing.
- Jenkins passes the SSH key from its credential store; the per-service `4-deploy` job and a pipeline stage run it.

![Ansible deploys to the Docker host](screenshots/12-ansible-deploy-docker-host.png)

**Built: Kubernetes.**
- A local cluster ([kind](https://kind.sigs.k8s.io/), Kubernetes 1.37, control plane + worker).
- Manifests per service: [`deployment.yaml`](../k8s/abc-retail/deployment.yaml) (2 replicas, zero-downtime rolling update,
  startup / readiness / liveness probes, resource limits, non-root, no capabilities),
  [`service.yaml`](../k8s/abc-retail/service.yaml) (NodePort), and [`pod.yaml`](../k8s/abc-retail/pod.yaml), a smoke-test pod
  that calls the Service through cluster DNS and checks the expected version.
- [`deploy-k8s.yml`](../ansible/deploy-k8s.yml) applies the Service and Deployment with the image pinned to the release,
  waits for the rollout, runs the smoke-test pod, and **fails the deploy if the pod fails**, even when the rollout itself
  succeeded. Tested on purpose with a mismatched version: the deploy failed as it should.
- **Least privilege:** Jenkins uses a `deployer` service account limited to deployments, services and pods in one
  namespace. The namespace enforces the `restricted` Pod Security Standard.

![Ansible deploys to Kubernetes](screenshots/13-ansible-deploy-kubernetes.png)

![Kubernetes resources](screenshots/14-kubernetes-resources.png)

![Least privilege](screenshots/15-kubernetes-least-privilege.png)

---

## Task 5: Monitoring with Prometheus, node exporter and Grafana

**Asked.** Monitor CPU (total, per core, breakdown), memory and network of the instance with Prometheus and node exporter;
show it in a Grafana dashboard.

**Built.**
- **node-exporter** on the machine's own network and PID namespace, so it sees the real 12 cores and network interfaces.
- **Blackbox probes** of every service's `/health` on both platforms, plus Jenkins; a probe passes only on 200 **and**
  `"status":"UP"`.
- **Prometheus** with [7 alert rules](../monitoring/prometheus/alerts.yml): service down or slow, Jenkins down, host CPU,
  memory, disk, missing host metrics.
- **Grafana** with the data source and dashboard provisioned from files; the dashboard is generated by
  [`build_dashboard.py`](../monitoring/grafana/build_dashboard.py), and CI fails if the JSON drifts from the generator.

**Verified by breaking it.** Stopping `abc-retail` on the Docker host: 3 / 4 healthy on the dashboard, `ServiceDown`
pending at 30 s and firing at 86 s; after a restart the service was healthy in 23 s and the alert cleared. The red block in
the Services row below (about 20:48) is that test.

![Grafana dashboard](screenshots/16-grafana-dashboard.png)

| Every target up | Alert rules |
|---|---|
| ![Targets](screenshots/17-prometheus-targets.png) | ![Alerts](screenshots/18-prometheus-alert-rules.png) |

---

## Beyond the brief

- **GitHub Actions** ([`ci.yml`](../.github/workflows/ci.yml)) checks every push even when the lab is off: build and test,
  Hadolint, image build, Trivy, a smoke test per image, plus kubeconform (strict), promtool, Ansible syntax, ShellCheck and a
  dashboard drift check.

  ![GitHub Actions](screenshots/19-github-actions.png)

- **No secrets in git.** Admin passwords, SSH keys, the Docker Hub token and the kubeconfig are generated or entered
  locally into git-ignored files and handed to Jenkins as credentials. A secret scan (gitleaks) runs before every commit,
  and the build logs were checked for token and key material: none.

## Problems solved along the way

Real issues hit while building this, and their fixes:

| Symptom | Cause | Fix |
|---|---|---|
| The earlier version of this repo didn't compile | Code imported `javax.servlet`, the POM pulled in `jakarta.servlet`; Tomcat 10 needs `jakarta` | Rewrote on Servlet 4 (`javax`) for Tomcat 9, consistently |
| `kind create cluster` failed in `kubeadm init` | Docker Desktop on an older WSL2 kernel runs cgroup v1; Kubernetes 1.35+ kubelets refuse it by default | `failCgroupV1: false` in the kind config; lasting fix documented (cgroup v2 in WSL) |
| Every Grafana panel errored | Grafana 13 runs data-source plugins as separate processes; at 256 MB the plugin was killed | Measured it, raised the limit to 768 MB |
| Disk panel showed "No data" | On Docker Desktop, Docker's data disk is `/mnt/docker-desktop-disk`, not `/` | Panel and alert accept either mount point |
| Docker Hub pulls failed with 429 "too many failed login attempts" | An expired Docker Desktop sign-in kept retrying | Pulled through the agent (separate client) to keep going; re-signed in |
| `setup.sh` exited with code 141 | `tr \| head` under `pipefail` raises SIGPIPE | Generate passwords with `openssl rand` |
| Pipeline build #5 red | Docker Hub lockout during the push stage | Left in the history: the pipeline stopped at the failing stage, as it should |
