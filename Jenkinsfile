// Doc-u-lab CI: builds and tests every Maven service in parallel with the shared library.
// Setup and requirements: ci/README.md.
@Library('jenkins-shared-library') _

// Services are built only if their directory has a pom.xml, so new services join automatically.
def SERVICES = ['user-service', 'document-service', 'comment-service', 'collaboration-service', 'notification-service', 'audit-service']

pipeline {
    agent any

    options {
        timeout(time: 45, unit: 'MINUTES')
        disableConcurrentBuilds(abortPrevious: true)
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    parameters {
        booleanParam(name: 'RUN_TRIVY', defaultValue: false, description: 'Also run a Trivy filesystem scan (needs trivy on the agent)')
    }

    stages {
        // Shared libraries first: services depend on them through the local Maven repository.
        stage('Shared libraries') {
            when { expression { fileExists('libs/doculab-events/pom.xml') } }
            steps {
                maven_build(dir: 'libs/doculab-events', goals: 'install')
            }
        }

        stage('Build and test') {
            steps {
                script {
                    def builds = [:]
                    SERVICES.findAll { fileExists("${it}/pom.xml") }.each { svc ->
                        builds[svc] = {
                            // Unit tests (surefire) + Testcontainers integration tests (failsafe), then the jar.
                            maven_build(dir: svc, goals: 'verify', archive: 'target/*.jar')
                        }
                    }
                    if (fileExists('frontend/package.json')) {
                        builds['frontend'] = {
                            // Type-check, Vitest unit tests, production build. Needs Node >= 20.19 on the agent.
                            node_ci(dir: 'frontend', scripts: ['typecheck', 'test', 'build'], archive: 'dist/**')
                        }
                    }
                    if (builds.isEmpty()) {
                        error 'No Maven services found'
                    }
                    parallel builds
                }
            }
        }

        stage('Trivy scan') {
            when { expression { params.RUN_TRIVY } }
            steps {
                trivy_scan()
            }
        }
    }

    post {
        always {
            generate_reports(projectName: 'doc-u-lab', imageName: 'n/a', imageTag: env.GIT_COMMIT?.take(7) ?: 'local')
        }
        cleanup {
            clean_ws()
        }
    }
}
