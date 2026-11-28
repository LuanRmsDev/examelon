# Built by CI for linux/arm64 (the VM is Ampere ARM) with the jar from the build job in this folder.
# Stage 1 compiles whisper.cpp (speech recognition) and downloads its model.
FROM ubuntu:24.04 AS whisper
ARG WHISPER_VERSION=v1.7.4
ARG WHISPER_MODEL=ggml-base.en.bin
RUN apt-get update && apt-get install -y --no-install-recommends build-essential cmake git curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*
RUN git clone --depth 1 --branch ${WHISPER_VERSION} https://github.com/ggml-org/whisper.cpp /src
WORKDIR /src
# No -mcpu=native: under QEMU (CI) it detects an emulated CPU the compiler rejects. Fix the target to the Ampere A1
# of the Oracle VM (Neoverse N1: ARMv8.2 with dot product) instead.
RUN cmake -B build -DBUILD_SHARED_LIBS=OFF -DWHISPER_BUILD_TESTS=OFF -DWHISPER_BUILD_EXAMPLES=ON \
        -DGGML_NATIVE=OFF -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod \
    && cmake --build build -j"$(nproc)" --config Release --target whisper-cli
RUN mkdir /model && curl -fL -o /model/${WHISPER_MODEL} https://huggingface.co/ggerganov/whisper.cpp/resolve/main/${WHISPER_MODEL}

# Stage 2: the runtime.
FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --no-create-home examelon
COPY --from=whisper /src/build/bin/whisper-cli /usr/local/bin/whisper-cli
COPY --from=whisper /model /opt/whisper
COPY examelon-server.jar /app/examelon-server.jar
ARG GIT_SHA=dev
ENV WHISPER_CLI=/usr/local/bin/whisper-cli \
    WHISPER_MODEL=/opt/whisper/ggml-base.en.bin \
    PORT=8080 \
    GIT_SHA=${GIT_SHA} \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+ExitOnOutOfMemoryError"
USER examelon
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/examelon-server.jar"]
