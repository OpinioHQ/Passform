# 배포용 백엔드 이미지. 로컬 개발에는 쓰지 않는다(deploy/README.md).
# 테스트는 CI가 돌리므로 여기서는 실행 가능한 jar만 만든다.
FROM eclipse-temurin:17-jdk-noble AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# 의존성만 먼저 받는다. 빌드 파일이 그대로면 소스만 바꿔도 이 레이어를 다시 쓴다.
# `gradlew dependencies`는 목록만 풀고 jar를 받지 않아, 컴파일·실행 클래스패스를 직접 푼다.
RUN chmod +x gradlew \
	&& printf '%s\n' \
		'rootProject { afterEvaluate {' \
		'	def classpaths = configurations.matching { it.name in ["compileClasspath", "runtimeClasspath", "annotationProcessor"] }' \
		'	tasks.register("resolveDependencies") { doLast { classpaths.each { it.files } } }' \
		'} }' > /tmp/resolve-dependencies.gradle \
	&& ./gradlew --no-daemon -q -I /tmp/resolve-dependencies.gradle resolveDependencies
# processResources가 src/ 아래 스키마·프롬프트와 config/rag.yaml을 클래스패스에 넣는다.
COPY src src
COPY config config
RUN ./gradlew --no-daemon bootJar

FROM eclipse-temurin:17-jre-noble
RUN groupadd --system passform && useradd --system --gid passform --no-create-home passform
WORKDIR /app
# 추적 기록 폴더. compose의 이름 있는 볼륨(trace_data)이 여기 붙는다. 빈 볼륨은 처음 붙을 때 이 폴더의 소유자를 따르므로
# 런타임 사용자 passform이 쓸 수 있게 미리 만든다.
RUN mkdir -p /app/logs && chown passform:passform /app/logs
COPY --from=build /src/build/libs/passform-*.jar app.jar
# 이미지에는 .git이 없으므로 추적 기록의 커밋은 빌드 인자로 받는다(deploy/README.md 7절). 없으면 unknown이다.
ARG GIT_COMMIT=unknown
ENV TRACE_COMMIT=${GIT_COMMIT}
USER passform
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
