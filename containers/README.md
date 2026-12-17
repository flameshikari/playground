# Container builds

[HTML demos](htmlol/), [PlayStation 2 file server](ps2smb/) and [ZeroTier UI](zoe/) each contain a Dockerfile and a Compose file. Run `make build` in a project directory to build locally. Read its README before starting services with `docker compose up -d`.

The container workflow publishes images on matching pushes to master. Local builds do not publish images.
