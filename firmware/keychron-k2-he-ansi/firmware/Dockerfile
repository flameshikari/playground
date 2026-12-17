FROM ubuntu:24.04 AS builder
ENV DEBIAN_FRONTEND=noninteractive
RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates dfu-util gcc-arm-none-eabi git libnewlib-arm-none-eabi \
    libstdc++-arm-none-eabi-dev make python3-venv \
    && rm -rf /var/lib/apt/lists/*
ENV PATH="/opt/qmk/bin:${PATH}"
COPY vendor/qmk/requirements.txt /tmp/qmk-requirements.txt
RUN python3 -m venv /opt/qmk && pip install --no-cache-dir qmk==1.2.0 -r /tmp/qmk-requirements.txt
WORKDIR /src/qmk
COPY vendor/qmk/ ./
COPY firmware/patches/ /tmp/patches/
RUN git apply /tmp/patches/*.patch
COPY firmware/keymap/ keyboards/keychron/k2_he/ansi/keymaps/radio/
ARG JOBS=8
RUN make SKIP_GIT=yes -j"$JOBS" keychron/k2_he/ansi:radio
COPY firmware/update.py /tmp/update.py
RUN python3 /tmp/update.py --check keychron_k2_he_ansi_radio.bin

FROM scratch AS firmware
COPY --chmod=0644 --from=builder /src/qmk/keychron_k2_he_ansi_radio.bin /
