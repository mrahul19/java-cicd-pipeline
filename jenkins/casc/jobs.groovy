// Job DSL: every Jenkins job, as code. Loaded by Configuration as Code (jenkins.yaml).
//
// Per service (folder abc-retail/ and xyz-admin/), the three jobs the brief asks for:
//   1-compile   compile the source
//   2-test      run unit tests, publish results and coverage
//   3-package   build the WAR and the Docker image (Tomcat + WAR)
//   4-deploy    Ansible builds the image on the Docker host from the WAR and runs the container
//   ci-chain    a pipeline that runs 1 -> 2 -> 3 -> 4 in order and stops at the first failure
//
// Plus the full delivery pipeline, java-cicd-pipeline, defined by the Jenkinsfile in the repo.

def repo = 'https://github.com/mrahul19/java-cicd-pipeline.git'
def services = [
    'abc-retail': 'ABC Technologies retail module (Project 1)',
    'xyz-admin' : 'XYZ Technologies admin module (Project 2)',
]

services.each { app, title ->
    def module = "apps/${app}"

    folder(app) {
        displayName(app)
        description("${title}: compile, test and package jobs, chained by ci-chain.")
    }

    freeStyleJob("${app}/1-compile") {
        description("Compiles ${module}.")
        label('maven')
        logRotator { numToKeep(15) }
        scm { git { remote { url(repo) }; branch('*/main') } }
        steps {
            shell("./mvnw -B -ntp -pl ${module} clean compile")
        }
    }

    freeStyleJob("${app}/2-test") {
        description("Runs the unit tests of ${module} and enforces the 80% line-coverage gate.")
        label('maven')
        logRotator { numToKeep(15) }
        scm { git { remote { url(repo) }; branch('*/main') } }
        steps {
            shell("./mvnw -B -ntp -pl ${module} clean test jacoco:check@coverage-check")
        }
        publishers {
            archiveJunit("${module}/target/surefire-reports/*.xml")
            archiveArtifacts {
                pattern("${module}/target/site/jacoco/**")
                allowEmpty(true)
            }
        }
    }

    freeStyleJob("${app}/3-package") {
        description("Packages ${module} as a WAR, then builds the Docker image that puts the WAR on Tomcat 9.")
        label('docker')
        logRotator { numToKeep(15) }
        scm { git { remote { url(repo) }; branch('*/main') } }
        steps {
            shell("""\
                set -eu
                ./mvnw -B -ntp -pl ${module} clean package -DskipTests
                ns="\${DOCKERHUB_USER:-local}"
                version="1.0.\${BUILD_NUMBER}-package"
                docker build --pull \\
                  --build-arg APP_VERSION="\$version" \\
                  -t "\$ns/${app}:\$version" \\
                  ${module}
                docker image ls "\$ns/${app}"
                """.stripIndent())
        }
        publishers {
            archiveArtifacts("${module}/target/${app}.war")
        }
    }

    pipelineJob("${app}/4-deploy") {
        description("Ansible: copies the WAR to the Docker host, builds the image there and (re)starts the container.")
        logRotator { numToKeep(15) }
        definition {
            cps {
                sandbox(true)
                script("""\
                    pipeline {
                        agent { label 'docker' }
                        options { timestamps() }
                        stages {
                            stage('Checkout') {
                                steps { git url: '${repo}', branch: 'main' }
                            }
                            stage('Package WAR') {
                                steps { sh './mvnw -B -ntp -pl ${module} clean package -DskipTests' }
                            }
                            stage('Ansible deploy') {
                                steps {
                                    withCredentials([sshUserPrivateKey(credentialsId: 'docker-host-ssh', keyFileVariable: 'DEPLOY_KEY')]) {
                                        dir('ansible') {
                                            sh '''
                                                ansible-playbook deploy-docker.yml --private-key "\$DEPLOY_KEY" \\\\
                                                  -e app=${app} -e version="1.0.\$BUILD_NUMBER-ansible" -e image_source=build
                                            '''
                                        }
                                    }
                                }
                            }
                        }
                    }
                    """.stripIndent())
            }
        }
    }

    pipelineJob("${app}/ci-chain") {
        description("Runs 1-compile, 2-test, 3-package and 4-deploy in order (the brief's 'pipeline to execute the jobs').")
        logRotator { numToKeep(15) }
        definition {
            cps {
                sandbox(true)
                script('''\
                    pipeline {
                        agent none
                        options { timestamps() }
                        stages {
                            stage('Compile') { steps { build job: '1-compile' } }
                            stage('Test')    { steps { build job: '2-test' } }
                            stage('Package') { steps { build job: '3-package' } }
                            stage('Deploy')  { steps { build job: '4-deploy' } }
                        }
                    }
                    '''.stripIndent())
            }
        }
    }
}

pipelineJob('java-cicd-pipeline') {
    displayName('java-cicd-pipeline (full delivery)')
    description('Full pipeline from the repo Jenkinsfile: compile, test, package, Docker image, scan, smoke test, push, then Ansible deploys to the Docker host and to Kubernetes.')
    logRotator { numToKeep(25) }
    parameters {
        choiceParam('APP', ['all', 'abc-retail', 'xyz-admin'], 'Which service(s) to build')
    }
    properties {
        pipelineTriggers {
            triggers {
                // Local Jenkins is not reachable from GitHub, so poll instead of a webhook.
                pollSCM { scmpoll_spec('H/5 * * * *') }
            }
        }
    }
    definition {
        cpsScm {
            scm { git { remote { url(repo) }; branch('*/main') } }
            scriptPath('Jenkinsfile')
            lightweight(true)
        }
    }
}
