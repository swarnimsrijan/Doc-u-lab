// Doc-u-lab CI: builds and tests every Maven service in parallel with the shared library.
// Setup and requirements: ci/README.md.
@Library('jenkins-shared-library') _

// Services are built only if their directory has a pom.xml, so new services join automatically.
def SERVICES = ['user-service', 'document-service', 'comment-service', 'collaboration-service']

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
