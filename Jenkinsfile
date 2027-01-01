pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
    }

    environment {
        ANDROID_AVD_NAME = 'Pixel_10'
        MAESTRO_OUTPUT_DIR = "${WORKSPACE}/clients/build/reports/maestro"
        BACKEND_LOG_FILE = "${WORKSPACE}/backend/build/e2e-backend.log"
        BACKEND_PID_FILE = "${WORKSPACE}/backend/build/e2e-backend.pid"
        STORAGE_ROOT_PATH = "${WORKSPACE}/backend/build/e2e-storage"
        EMULATOR_PID_FILE = "${WORKSPACE}/clients/build/e2e-emulator.pid"
    }

    stages {
        stage('Backend Check') {
            steps {
                dir('backend') {
                    sh './gradlew check bootJar --no-daemon --stacktrace'
                }
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'backend/build/test-results/test/TEST-*.xml'
                }
            }
        }

        stage('KMP Unit & CommonTest') {
            steps {
                dir('clients') {
                    sh '''
                        ./gradlew \
                          :shared:compileCommonMainKotlinMetadata \
                          :shared:compileKotlinWasmJs \
                          :shared:compileKotlinJs \
                          :shared:testAndroidHostTest \
                          --no-daemon --stacktrace
                    '''
                }
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'clients/shared/build/test-results/testAndroidHostTest/TEST-*.xml'
                }
            }
        }

        stage('Compose UI & Roborazzi Visual Gate') {
            steps {
                dir('clients') {
                    sh './gradlew :androidApp:testDebugUnitTest :androidApp:verifyRoborazziDebug --no-daemon --stacktrace'
                }
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'clients/androidApp/build/test-results/testDebugUnitTest/TEST-*.xml'
                }
                failure {
                    archiveArtifacts allowEmptyArchive: true, artifacts: 'clients/androidApp/build/outputs/roborazzi/**'
                }
            }
        }

        stage('Android Emulator + Maestro E2E') {
            steps {
                sh '''#!/usr/bin/env bash
                    set -euo pipefail
                    if ! command -v maestro >/dev/null 2>&1; then
                      echo "Error: maestro CLI is required on the Jenkins Android agent." >&2
                      exit 1
                    fi

                    SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
                    if [ -z "${SDK_ROOT}" ]; then
                      echo "Error: ANDROID_HOME or ANDROID_SDK_ROOT must be set." >&2
                      exit 1
                    fi
                    EMULATOR_BIN="${SDK_ROOT}/emulator/emulator"
                    ADB_BIN="${SDK_ROOT}/platform-tools/adb"
                    if [ ! -x "${EMULATOR_BIN}" ]; then
                      echo "Error: Android emulator binary not found at ${EMULATOR_BIN}." >&2
                      exit 1
                    fi
                    if [ ! -x "${ADB_BIN}" ]; then
                      echo "Error: adb binary not found at ${ADB_BIN}." >&2
                      exit 1
                    fi
                    export PATH="${SDK_ROOT}/platform-tools:${PATH}"

                    POSTGRES_PASSWORD="$(openssl rand -hex 16)"
                    JWT_SECRET="$(openssl rand -hex 32)"
                    export POSTGRES_DB=justdoneit
                    export POSTGRES_USER=justdoneit
                    export POSTGRES_PASSWORD
                    export DB_URL="jdbc:postgresql://localhost:5432/${POSTGRES_DB}"
                    export DB_USERNAME="${POSTGRES_USER}"
                    export DB_PASSWORD="${POSTGRES_PASSWORD}"
                    export JWT_SECRET
                    export SPRING_PROFILES_ACTIVE=dev
                    export STORAGE_ROOT_PATH

                    rm -rf "${STORAGE_ROOT_PATH}"
                    mkdir -p "${STORAGE_ROOT_PATH}" backend/build clients/build
                    (cd backend && docker compose down -v >/dev/null 2>&1 || true && docker compose up -d)

                    for i in $(seq 1 30); do
                      if (cd backend && docker compose exec -T postgres pg_isready -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" >/dev/null 2>&1); then
                        break
                      fi
                      sleep 2
                    done
                    (cd backend && docker compose exec -T postgres pg_isready -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" >/dev/null)

                    JARS=( $(find backend/build/libs -maxdepth 1 -type f -name 'justdoneit-backend-*.jar' ! -name '*-plain.jar' | sort) )
                    if [ "${#JARS[@]}" -ne 1 ]; then
                      echo "Error: expected exactly 1 executable backend bootJar, found ${#JARS[@]}" >&2
                      exit 1
                    fi
                    BOOT_JAR="${JARS[0]}"
                    BACKEND_JAVA_BIN="${JAVA_25_HOME:+${JAVA_25_HOME}/bin/}java"
                    if ! command -v "${BACKEND_JAVA_BIN}" >/dev/null 2>&1; then
                      echo "Error: Java runtime not found at ${BACKEND_JAVA_BIN}." >&2
                      exit 1
                    fi
                    nohup "${BACKEND_JAVA_BIN}" -jar "${BOOT_JAR}" < /dev/null > "${BACKEND_LOG_FILE}" 2>&1 &
                    echo $! > "${BACKEND_PID_FILE}"

                    for i in $(seq 1 45); do
                      if curl -sf http://localhost:8080/actuator/health >/dev/null 2>&1; then
                        break
                      fi
                      sleep 2
                    done
                    curl -sf http://localhost:8080/actuator/health >/dev/null

                    nohup "${EMULATOR_BIN}" -avd "${ANDROID_AVD_NAME}" -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect \
                      < /dev/null > clients/build/e2e-emulator.log 2>&1 &
                    echo $! > "${EMULATOR_PID_FILE}"
                    "${ADB_BIN}" wait-for-device
                    for i in $(seq 1 90); do
                      if [ "$("${ADB_BIN}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
                        break
                      fi
                      sleep 2
                    done
                    [ "$("${ADB_BIN}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]
                    "${ADB_BIN}" shell settings put global window_animation_scale 0
                    "${ADB_BIN}" shell settings put global transition_animation_scale 0
                    "${ADB_BIN}" shell settings put global animator_duration_scale 0

                    (cd clients && ./gradlew :androidApp:installDebug --no-daemon --no-configuration-cache --no-build-cache -Pjustdoneit.debugApiBaseUrl=http://10.0.2.2:8080/api/v1)
                    ./clients/e2e/maestro/run_android_e2e.sh
                '''
            }
            post {
                failure {
                    archiveArtifacts allowEmptyArchive: true, artifacts: 'clients/build/reports/maestro/**,backend/build/e2e-backend.log,clients/build/e2e-emulator.log'
                }
                always {
                    junit allowEmptyResults: true, testResults: 'clients/build/reports/maestro/maestro-junit.xml'
                    sh '''#!/usr/bin/env bash
                        set +e
                        if [ -f "${BACKEND_PID_FILE}" ]; then
                          kill "$(cat "${BACKEND_PID_FILE}")" 2>/dev/null || true
                          rm -f "${BACKEND_PID_FILE}"
                        fi
                        SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
                        ADB_BIN="${SDK_ROOT:+${SDK_ROOT}/platform-tools/}adb"
                        if command -v "${ADB_BIN}" >/dev/null 2>&1; then
                          "${ADB_BIN}" emu kill >/dev/null 2>&1 || true
                        fi
                        if [ -f "${EMULATOR_PID_FILE}" ]; then
                          kill "$(cat "${EMULATOR_PID_FILE}")" 2>/dev/null || true
                          rm -f "${EMULATOR_PID_FILE}"
                        fi
                        rm -rf "${STORAGE_ROOT_PATH}"
                        (cd backend && POSTGRES_PASSWORD=teardown-only docker compose down -v)
                    '''
                }
            }
        }

        stage('Release R8 Assemble & Artifact Gate') {
            steps {
                dir('clients') {
                    sh './gradlew :androidApp:assembleRelease --no-daemon --stacktrace'
                }
                sh 'ls -lh clients/androidApp/build/outputs/apk/release/*.apk'
            }
            post {
                success {
                    archiveArtifacts artifacts: 'clients/androidApp/build/outputs/apk/release/*.apk', fingerprint: true
                }
            }
        }
    }
}
