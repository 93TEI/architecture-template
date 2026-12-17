// Declarative pipeline (AGENTS.md section 4): Jenkins pulls the source,
// builds the WAR with Maven, then deploys it to each Naver Cloud WAS node
// directly over SSH — one node at a time, so nginx's passive health check
// (deploy/nginx/architecture-template.conf) keeps serving traffic from the
// other node while the current one restarts.
pipeline {
    agent any

    parameters {
        // Comma-separated WAS node hostnames/IPs, e.g. "was-1.internal,was-2.internal".
        // Never hardcode real hosts here — pass them as a Jenkins job parameter
        // or override this default via Jenkins configuration.
        string(name: 'WAS_HOSTS', defaultValue: '', description: 'Comma-separated WAS node addresses, deployed to in order')
        string(name: 'SSH_USER', defaultValue: 'app', description: 'SSH user on the WAS nodes')
    }

    environment {
        // Credential of type "SSH Username with private key" registered in
        // Jenkins — the private key material itself never appears in this file.
        DEPLOY_SSH_CREDENTIALS_ID = 'architecture-template-was-ssh-key'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Test') {
            steps {
                // Runs unit tests and the MariaDB Testcontainers integration
                // tests; the Jenkins agent needs Docker available for the latter.
                sh './mvnw -B test'
            }
            post {
                always {
                    junit 'target/surefire-reports/*.xml'
                }
            }
        }

        stage('Package') {
            steps {
                // Tests already ran and passed above; skip re-running them here.
                sh './mvnw -B package -DskipTests'
            }
        }

        stage('Deploy') {
            steps {
                script {
                    def hosts = params.WAS_HOSTS.split(',').collect { it.trim() }.findAll { it }
                    if (hosts.isEmpty()) {
                        error 'WAS_HOSTS parameter is empty — provide at least one WAS node address.'
                    }

                    sshagent(credentials: [env.DEPLOY_SSH_CREDENTIALS_ID]) {
                        hosts.each { host ->
                            echo "Deploying to ${host}"
                            sh """
                                set -e
                                scp -o StrictHostKeyChecking=accept-new \
                                    target/architecture-template.war \
                                    ${params.SSH_USER}@${host}:/tmp/architecture-template.war

                                scp -o StrictHostKeyChecking=accept-new \
                                    deploy/scripts/remote-deploy.sh \
                                    ${params.SSH_USER}@${host}:/tmp/remote-deploy.sh

                                ssh -o StrictHostKeyChecking=accept-new ${params.SSH_USER}@${host} \
                                    'bash /tmp/remote-deploy.sh /tmp/architecture-template.war'
                            """
                        }
                    }
                }
            }
        }
    }
}
