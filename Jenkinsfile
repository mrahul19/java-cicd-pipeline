// Full delivery pipeline for both services.
// Runs on the SSH build agent (label 'docker'), never on the controller.
//
// Compile -> Test (+ coverage gate) -> Package (WAR) -> Docker image -> Image scan -> Smoke test -> Push
//   -> Deploy to the Docker host with Ansible -> Deploy to Kubernetes with Ansible
// Push runs only when DOCKERHUB_USER is set (jenkins/.env); otherwise images stay local
// and Ansible builds the image on the Docker host from the WAR instead.

def APPS = []

pipeline {
    agent { label 'docker' }

    parameters {
        choice(name: 'APP', choices: ['all', 'abc-retail', 'xyz-admin'], description: 'Which service(s) to build')
    }

    options {
        timestamps()
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '25'))
    }

    environment {
        TRIVY_IMAGE = 'aquasec/trivy:0.77.0'
        SMOKE_NETWORK = 'cicd-jenkins'
    }

    stages {
        stage('Prepare') {
            steps {
                script {
                    APPS = (params.APP == null || params.APP == 'all') ? ['abc-retail', 'xyz-admin'] : [params.APP]
                    env.MODULES = APPS.collect { "apps/${it}" }.join(',')
                    env.GIT_SHORT = sh(script: 'git rev-parse --short HEAD', returnStdout: true).trim()
                    env.VERSION = "1.0.${env.BUILD_NUMBER}-${env.GIT_SHORT}"
                    env.IMAGE_NS = env.DOCKERHUB_USER?.trim() ? env.DOCKERHUB_USER.trim() : 'local'
                    currentBuild.displayName = "#${env.BUILD_NUMBER} ${env.VERSION}"
                    currentBuild.description = "Services: ${APPS.join(', ')}"
                }
                echo "Building ${env.MODULES} as version ${env.VERSION}, images under ${env.IMAGE_NS}/"
            }
        }

        stage('Compile') {
            steps {
                sh './mvnw -B -ntp -pl "$MODULES" clean compile'
            }
        }

        stage('Test') {
            steps {
                // Unit tests, then fail the build if line coverage is under 80%
                sh './mvnw -B -ntp -pl "$MODULES" test jacoco:check@coverage-check'
            }
            post {
                always {
                    junit testResults: 'apps/*/target/surefire-reports/*.xml', allowEmptyResults: true
                    recordCoverage(tools: [[parser: 'JACOCO', pattern: 'apps/*/target/site/jacoco/jacoco.xml']],
                                   sourceDirectories: [[path: 'apps/abc-retail/src/main/java'], [path: 'apps/xyz-admin/src/main/java']])
                }
            }
        }

        stage('Package') {
            steps {
                sh './mvnw -B -ntp -pl "$MODULES" package -DskipTests'
                archiveArtifacts artifacts: 'apps/*/target/*.war', fingerprint: true
            }
        }

        stage('Docker image') {
            steps {
                script {
                    APPS.each { app ->
                        sh """
                            docker build --pull \\
                              --build-arg APP_VERSION="\$VERSION" \\
                              --label org.opencontainers.image.revision="\$GIT_SHORT" \\
                              -t "\$IMAGE_NS/${app}:\$VERSION" \\
                              -t "\$IMAGE_NS/${app}:latest" \\
                              apps/${app}
                        """
                    }
                }
            }
        }

        stage('Image scan') {
            steps {
                script {
                    APPS.each { app ->
                        // Fail on CRITICAL vulnerabilities that have a fix available
                        sh """
                            docker run --rm \\
                              -v /var/run/docker.sock:/var/run/docker.sock \\
                              -v trivy-cache:/root/.cache \\
                              "\$TRIVY_IMAGE" image --timeout 15m --quiet --scanners vuln \\
                              --severity HIGH,CRITICAL --ignore-unfixed \\
                              "\$IMAGE_NS/${app}:\$VERSION"
                            docker run --rm \\
                              -v /var/run/docker.sock:/var/run/docker.sock \\
                              -v trivy-cache:/root/.cache \\
                              "\$TRIVY_IMAGE" image --timeout 15m --quiet --scanners vuln \\
                              --severity CRITICAL --ignore-unfixed --exit-code 1 \\
                              "\$IMAGE_NS/${app}:\$VERSION"
                        """
                    }
                }
            }
        }

        stage('Smoke test') {
            steps {
                script {
                    APPS.each { app ->
                        def name = "smoke-${app}-${env.BUILD_NUMBER}"
                        // Start the new image next to the agent, wait for it to be healthy, then hit real pages
                        sh """
                            docker rm -f ${name} >/dev/null 2>&1 || true
                            docker run -d --name ${name} --network "\$SMOKE_NETWORK" "\$IMAGE_NS/${app}:\$VERSION"
                            for i in \$(seq 1 30); do
                              status=\$(docker inspect -f '{{.State.Health.Status}}' ${name})
                              [ "\$status" = healthy ] && break
                              sleep 2
                            done
                            echo "${app} container is \$status"
                            [ "\$status" = healthy ]
                            curl -fsS http://${name}:8080/health | tee /dev/stderr | grep -q "\\"version\\":\\"\$VERSION\\""
                            curl -fsS -o /dev/null http://${name}:8080/
                        """
                    }
                }
            }
            post {
                always {
                    script {
                        APPS.each { app -> sh "docker rm -f smoke-${app}-${env.BUILD_NUMBER} >/dev/null 2>&1 || true" }
                    }
                }
            }
        }

        stage('Push to Docker Hub') {
            when { expression { env.DOCKERHUB_USER?.trim() } }
            steps {
                withCredentials([string(credentialsId: 'dockerhub-token', variable: 'DOCKERHUB_TOKEN')]) {
                    // Single quotes: the token is expanded by the shell, never by Groovy, so it never lands in the log
                    sh 'echo "$DOCKERHUB_TOKEN" | docker login -u "$DOCKERHUB_USER" --password-stdin'
                }
                script {
                    try {
                        APPS.each { app ->
                            sh "docker push \"\$IMAGE_NS/${app}:\$VERSION\" && docker push \"\$IMAGE_NS/${app}:latest\""
                        }
                    } finally {
                        sh 'docker logout'
                    }
                }
            }
        }

        stage('Deploy to Docker host (Ansible)') {
            steps {
                script {
                    // Pushed images are pulled by the host (build once, deploy the same bits);
                    // without Docker Hub, Ansible builds the image on the host from the WAR instead.
                    env.IMAGE_SOURCE = env.DOCKERHUB_USER?.trim() ? 'registry' : 'build'
                    withCredentials([sshUserPrivateKey(credentialsId: 'docker-host-ssh', keyFileVariable: 'DEPLOY_KEY')]) {
                        dir('ansible') {
                            APPS.each { app ->
                                sh """
                                    ansible-playbook deploy-docker.yml --private-key "\$DEPLOY_KEY" \\
                                      -e app=${app} -e version="\$VERSION" \\
                                      -e image_ns="\$IMAGE_NS" -e image_source="\$IMAGE_SOURCE"
                                """
                            }
                        }
                    }
                }
            }
        }

        stage('Deploy to Kubernetes (Ansible)') {
            // The cluster pulls images from Docker Hub, so this needs the push
            when { expression { env.DOCKERHUB_USER?.trim() } }
            steps {
                // kubeconfig of the "deployer" service account: this one namespace only
                withCredentials([file(credentialsId: 'kubeconfig-deployer', variable: 'KUBECONFIG')]) {
                    dir('ansible') {
                        script {
                            APPS.each { app ->
                                sh """
                                    ansible-playbook deploy-k8s.yml \\
                                      -e app=${app} -e version="\$VERSION" -e image_ns="\$IMAGE_NS"
                                """
                            }
                        }
                    }
                }
            }
        }
    }

    post {
        success {
            echo "Delivered ${env.IMAGE_NS}/{${APPS.join(',')}}:${env.VERSION}: Docker host (ports 9081 / 9082) and Kubernetes (NodePorts 30081 / 30082)"
        }
    }
}
