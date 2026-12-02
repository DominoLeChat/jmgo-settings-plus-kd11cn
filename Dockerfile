# Build/installer image. Contains NO proprietary file: you mount your own inputs at run time.
FROM debian:bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends openjdk-17-jdk-headless zipalign apksigner aapt zip unzip git curl python3 openssl adb ca-certificates && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY . /app
RUN ./setup.sh
# keys/ and out/ live in volumes so your signing key survives container restarts
VOLUME ["/app/keys","/app/out"]
EXPOSE 8080
CMD ["python3","web/server.py","--bind","0.0.0.0","--port","8080"]
