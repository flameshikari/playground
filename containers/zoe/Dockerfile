FROM alpine:3.24 AS ui
ARG TARGETPLATFORM
RUN set -eu; apk add --no-cache curl tar; \
    case "$TARGETPLATFORM" in \
      linux/amd64) arch=x86_64; abi=musl; sha=2210ae9d577e2b4b3533a7bbb54cc0907b92ea996b5c917a51076f5074cb1e94 ;; \
      linux/arm64*) arch=aarch64; abi=musl; sha=23c0faac3b0aad8d482650ce481e3e2d3d414d07f0a7682a3fb1398f636dbe10 ;; \
      linux/arm/v6) arch=arm; abi=musleabi; sha=f7fa22b8a9249add39d62918cd3539bb66cecc4292240689d222b4336a8829e6 ;; \
      linux/arm/v7) arch=arm; abi=musleabihf; sha=13b08d6e169df26381ee870c34bff15bfe0b4f0911bea4a6df038fc1c89a73e1 ;; \
      *) exit 1 ;; \
    esac; \
    curl -fsSL "https://github.com/mokeyish/zerotier-edge/releases/download/v0.2.5/zerotier-edge-$arch-unknown-linux-$abi-v0.2.5.tar.gz" -o /tmp/ui.tgz; \
    echo "$sha  /tmp/ui.tgz" | sha256sum -c -; \
    tar -C /tmp -xzf /tmp/ui.tgz --strip-components=1 --wildcards '*/zerotier-edge'

FROM zyclonite/zerotier:1.16.2
COPY --from=ui /tmp/zerotier-edge /usr/sbin/zerotier-edge
CMD ["/bin/sh", "-ec", "zerotier-one -U -d; sleep 2; exec zerotier-edge -H 0.0.0.0 -P 9994"]
