# FreeSail APK ingest worker.
# Google publishes the Linux build tools for x86-64 only, so the image is
# amd64. On Apple Silicon, Docker Desktop runs it through emulation.
FROM --platform=linux/amd64 node:24-bookworm-slim

# Java runtime for apksigner; unzip for reading icons out of APKs.
RUN apt-get update \
 && apt-get install -y --no-install-recommends openjdk-17-jre-headless unzip curl ca-certificates \
 && rm -rf /var/lib/apt/lists/*

# Android SDK Build-Tools 37.0.0 (aapt2, apksigner), pinned by checksum: a
# changed download fails the build instead of slipping in. Google lists SHA-1
# 70954e99f4c3d9d46ee70fa32624672fe7cd6ebe for this file; the SHA-256 below
# was computed from that verified download. Use is under the Android SDK
# License Agreement (https://developer.android.com/studio/terms), the same
# terms as Android Studio's SDK.
ARG BUILD_TOOLS_URL=https://dl.google.com/android/repository/build-tools_r37_linux.zip
ARG BUILD_TOOLS_SHA256=01af179347cbcd9c208b7f8171f7b21f6dd1d2f85bcd15e88caa51d5d7b86060
RUN curl -fsSL -o /tmp/build-tools.zip "$BUILD_TOOLS_URL" \
 && echo "$BUILD_TOOLS_SHA256  /tmp/build-tools.zip" | sha256sum -c - \
 && mkdir -p /opt/android \
 && unzip -q /tmp/build-tools.zip -d /opt/android \
 && mv /opt/android/android-37.0 /opt/android/build-tools \
 && rm /tmp/build-tools.zip \
 && apt-get purge -y curl && apt-get autoremove -y
ENV PATH=/opt/android/build-tools:$PATH

WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --omit=dev --no-fund --no-audit
COPY src ./src

# Not root: a compromised tool process gets as little as possible.
USER node
ENV PORT=8080 NODE_ENV=production
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s CMD node -e "fetch('http://127.0.0.1:'+process.env.PORT+'/healthz').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"
CMD ["node", "src/server.ts"]
