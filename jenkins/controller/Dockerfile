# Jenkins controller: LTS core, plugins baked in, configured entirely as code (no setup wizard).
FROM jenkins/jenkins:2.580.3-lts-jdk21

# Configuration as Code reads every YAML file in this folder (mounted from jenkins/casc)
ENV CASC_JENKINS_CONFIG=/var/jenkins_conf \
    JAVA_OPTS="-Djenkins.install.runSetupWizard=false -Xmx768m"

COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
