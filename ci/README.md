# CI (Jenkins)

The root `Jenkinsfile` uses the shared library
[`devops-jenkins-shared-library`](https://github.com/swarnimsrijan/devops-jenkins-shared-library)
(needs its `maven_build` step).

## What it does

1. **Shared libraries**: `libs/doculab-events` is built, tested (it starts Postgres and
   Kafka with Testcontainers) and installed into the agent's local Maven repository, because
   the services depend on it.
2. **Build and test**: for each service directory with a `pom.xml` (`user-service`,
   `document-service`, `comment-service`, `collaboration-service`, `notification-service`, `audit-service`), runs `./mvnw -B -ntp verify` in parallel:
   unit tests (surefire), Testcontainers integration tests (failsafe), then the jar.
   JUnit reports from both are published, and `target/*.jar` is archived.
3. **Trivy scan** (optional, `RUN_TRIVY` parameter): `trivy fs .`, report only.
4. Always archives a short build report and cleans the workspace.

## Jenkins setup

- **Global pipeline library** named `jenkins-shared-library`, pointing at the shared-library repo
  (default version `main`).
- **Plugins**: Pipeline, Git, JUnit, Workspace Cleanup (plus Docker Pipeline / Credentials
  Binding / SSH Agent for the library's other steps).
- **Agent**: JDK 21 and a Docker daemon the build user can reach (Testcontainers starts
  `postgres:17-alpine`). Maven isn't needed (the wrapper downloads it). With Colima, set the agent
  env var `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`.
- **Node >= 20.19** on the agent for the `frontend` branch (`node_ci`: `npm ci`, type-check, Vitest, build).
  It's skipped if `frontend/package.json` doesn't exist.
- **No credentials or secrets** are needed: tests use a throwaway database and a test-only JWT key.

## Lint locally

```sh
# with a throwaway Jenkins on 127.0.0.1:18080 that has the pipeline-model-definition plugin
curl -X POST -H "<crumb header>" -F "jenkinsfile=<Jenkinsfile" http://127.0.0.1:18080/pipeline-model-converter/validate
```
