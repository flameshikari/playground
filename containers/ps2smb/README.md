# PlayStation 2 file server

Share an Open PS2 Loader library over Samba and manage files through a browser. This container enables legacy SMB1 and NTLM for older consoles. Use it only on an isolated, trusted network.

## Build and run

Run `make build` with Docker Compose. Create an `opl/` directory writable by UID 2000, or set `OPL_DIR` to an existing library. Set `OPL_PASSWORD` in your environment or a local ignored `.env` before running `docker compose up -d`. Existing deployments must also set this password.

Use the `opl` share and username on the console. The default SMB host port is 445. The web file manager listens on http://127.0.0.1:8080 and uses the same credentials. Both interfaces permit writes and deletion.
