# ABC Technologies retail module on Tomcat 9.
#
# The WAR is built first (by Maven, in Jenkins or locally), then copied in here:
#   ./mvnw -pl apps/abc-retail verify
#   docker build -t abc-retail:dev --build-arg APP_VERSION=dev apps/abc-retail

# Pinned Tomcat 9 + Java 17 runtime (JRE only: smaller, no compiler in production)
FROM tomcat:9.0.125-jre17-temurin-noble

ARG APP_VERSION=dev

# Already the base image's default; stated so every relative path below is unambiguous
WORKDIR /usr/local/tomcat

LABEL org.opencontainers.image.title="abc-retail" \
      org.opencontainers.image.description="ABC Technologies retail module (add and display products)" \
      org.opencontainers.image.source="https://github.com/mrahul19/java-cicd-pipeline" \
      org.opencontainers.image.version="${APP_VERSION}"

# Disable Tomcat's shutdown port (8005): nothing should stop Tomcat by sending a string to a socket.
# Run as a dedicated non-root user that owns only what Tomcat writes to.
RUN sed -i 's/<Server port="8005"/<Server port="-1"/' conf/server.xml \
 && groupadd --system --gid 10001 tomcat \
 && useradd --system --uid 10001 --gid tomcat --no-create-home --shell /usr/sbin/nologin tomcat \
 && chown -R tomcat:tomcat logs temp work webapps

# Deploy as ROOT so the app answers at "/" (and /health for probes)
COPY --chown=tomcat:tomcat target/abc-retail.war webapps/ROOT.war

ENV APP_VERSION=${APP_VERSION} \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.security.egd=file:/dev/./urandom"

USER 10001
EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=3s --start-period=30s --retries=3 \
    CMD curl -fsS http://localhost:8080/health || exit 1

CMD ["catalina.sh", "run"]
