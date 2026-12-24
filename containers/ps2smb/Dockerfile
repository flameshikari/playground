FROM alpine:3.25 AS ghfs
ARG TARGETARCH
RUN set -eu; apk add --no-cache curl tar; \
    case "$TARGETARCH" in \
      amd64) sha=fcf956f1b96af71cf94401806224d7cd882df4b04dc34d116808bf4be668106f ;; \
      arm64) sha=65b4926be907b004d0937ac414b7ec7c7329c48cd7e2c08202a2a868f7746c2e ;; \
      arm) sha=c90a47fb25a27d9024de8d9f81291a2540d29e1d54eed591012dfe1e5d38637c ;; \
      *) exit 1 ;; \
    esac; \
    curl -fsSL "https://github.com/mjpclab/go-http-file-server/releases/download/v1.23.2/ghfs-1.23.2-linux-$TARGETARCH.tar.gz" -o /tmp/ghfs.tgz; \
    echo "$sha  /tmp/ghfs.tgz" | sha256sum -c -; \
    tar -C /tmp -xzf /tmp/ghfs.tgz

FROM alpine:3.25
RUN apk add --no-cache samba-common-tools samba-server su-exec && \
    adduser -H -D -s /sbin/nologin -u 2000 opl && mkdir -p /run/samba /mnt/opl
COPY smb.conf /etc/samba/smb.conf
COPY --from=ghfs /tmp/ghfs /bin/ghfs
COPY --chmod=755 entrypoint.sh /entrypoint.sh
EXPOSE 1139 1445 8080
WORKDIR /mnt/opl
ENTRYPOINT ["/entrypoint.sh"]
