pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        skipDefaultCheckout(true)
    }

    environment {
        BACKEND_IMAGE = "shophub-backend"
        FRONTEND_IMAGE = "shophub-frontend"
    }

    stages {
        stage('Checkout') {
            steps {
                echo 'Checking out ShopHub source code'
                checkout scm
            }
        }

        stage('Backend Build and Test') {
            steps {
                sh '''
                    docker run --rm \
                      --memory=1g \
                      --cpus=1.0 \
                      -v shophub_jenkins_data:/var/jenkins_home \
                      -v /var/run/docker.sock:/var/run/docker.sock \
                      -w "$WORKSPACE" \
                      -e DOCKER_HOST=unix:///var/run/docker.sock \
                      -e JWT_SECRET=test-secret-key-for-ci-only \
                      -e MAVEN_OPTS="-Xmx512m" \
                      maven:3.9.6-eclipse-temurin-21 \
                      mvn -f backend/pom.xml clean test -B
                '''
            }
        }

        stage('Frontend Build and Test') {
            steps {
                sh '''
                    docker run --rm \
                      --memory=768m \
                      --cpus=1.0 \
                      -v shophub_jenkins_data:/var/jenkins_home \
                      -w "$WORKSPACE/frontend" \
                      node:20-alpine \
                      sh -c "npm ci && npm run lint && npm test -- --run && npm run build"
                '''
            }
        }

        stage('Build Docker Images') {
            steps {
                sh '''
                    docker build -t ${BACKEND_IMAGE}:${BUILD_NUMBER} ./backend
                    docker build -t ${FRONTEND_IMAGE}:${BUILD_NUMBER} ./frontend
                '''
            }
        }
    }

    post {
        success {
            echo 'ShopHub Jenkins CI pipeline completed successfully!'
        }

        failure {
            echo 'ShopHub Jenkins CI pipeline failed. Check the stage logs.'
        }
    }
}