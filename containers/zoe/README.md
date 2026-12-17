# ZeroTier with a web UI

Run [ZeroTier One](https://github.com/zyclonite/zerotier-docker) with the [ZeroTier Edge](https://github.com/mokeyish/zerotier-edge) management UI. The host must provide `/dev/net/tun` and the networking capabilities listed in the Compose file.

Run `make build` with Docker Compose and start it with `docker compose up -d`. Open http://127.0.0.1:9994 on the host. The local `data/` directory contains the node identity. Keep it private and preserve it across upgrades.
