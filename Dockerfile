# Build/installer image. Contains NO proprietary file: you mount your own inputs at run time.
FROM debian:bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends openjdk-17-jdk-headless zipalign apksigner aapt zip unzip git curl python3 openssl adb ca-certificates && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY . /app
# JDK 17 is required (README "Why JDK 17"): setup.sh installs it, sets update-alternatives and stops if java/javac
# are not 17. The stable link /usr/lib/jvm/jdk17 lets JAVA_HOME/PATH be fixed for every process of the image.
RUN ./setup.sh && ln -sfn "$(bash -c '. tools/jdk17.sh && jdk17_find')" /usr/lib/jvm/jdk17 \
 && [ "$(bash -c '. tools/jdk17.sh && jdk_major /usr/lib/jvm/jdk17/bin/javac')" = 17 ]
ENV JAVA_HOME=/usr/lib/jvm/jdk17 PATH=/usr/lib/jvm/jdk17/bin:$PATH LC_ALL=C.UTF-8 LANG=C.UTF-8
# keys/ and out/ live in volumes so your signing key survives container restarts
VOLUME ["/app/keys","/app/out"]
EXPOSE 8080
CMD ["python3","web/server.py","--bind","0.0.0.0","--port","8080"]
