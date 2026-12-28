pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        skipDefaultCheckout(true)
    }

    environment {
        AWS_REGION = "ap-south-1"
        AWS_ACCOUNT_ID = "115172115155"
        ECR_REGISTRY = "115172115155.dkr.ecr.ap-south-1.amazonaws.com"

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
                    docker build \
                      -t ${BACKEND_IMAGE}:${BUILD_NUMBER} \
                      ./backend

                    docker build \
                      -t ${FRONTEND_IMAGE}:${BUILD_NUMBER} \
                      ./frontend
                '''
            }
        }

        stage('Push Images to AWS ECR') {
            steps {
                withCredentials([
                    usernamePassword(
                        credentialsId: 'aws-ecr-credentials',
                        usernameVariable: 'AWS_ACCESS_KEY_ID',
                        passwordVariable: 'AWS_SECRET_ACCESS_KEY'
                    )
                ]) {
                    sh '''
                        set +x

                        DOCKER_CONFIG=$(mktemp -d)
                        export DOCKER_CONFIG

                        trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                        docker run --rm \
                          -e AWS_ACCESS_KEY_ID \
                          -e AWS_SECRET_ACCESS_KEY \
                          amazon/aws-cli:latest \
                          ecr get-login-password \
                          --region "$AWS_REGION" \
                        | docker login \
                          --username AWS \
                          --password-stdin "$ECR_REGISTRY"

                        docker tag \
                          ${BACKEND_IMAGE}:${BUILD_NUMBER} \
                          ${ECR_REGISTRY}/${BACKEND_IMAGE}:${BUILD_NUMBER}

                        docker tag \
                          ${FRONTEND_IMAGE}:${BUILD_NUMBER} \
                          ${ECR_REGISTRY}/${FRONTEND_IMAGE}:${BUILD_NUMBER}

                        docker push \
                          ${ECR_REGISTRY}/${BACKEND_IMAGE}:${BUILD_NUMBER}

                        docker push \
                          ${ECR_REGISTRY}/${FRONTEND_IMAGE}:${BUILD_NUMBER}

                        echo "Both ShopHub images pushed successfully to AWS ECR."
                    '''
                }
            }
        }
    }

    post {
        success {
            echo 'ShopHub Jenkins CI/CD pipeline completed successfully!'
        }

        failure {
            echo 'ShopHub Jenkins CI/CD pipeline failed. Check the stage logs.'
        }
    }
}
