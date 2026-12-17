#!/bin/sh
set -eu
: "${OPL_PASSWORD:?Set OPL_PASSWORD before starting the server}"
printf '%s\n%s\n' "$OPL_PASSWORD" "$OPL_PASSWORD" | smbpasswd -a -s opl
su-exec opl ghfs --hostname OPL -l 0.0.0.0:8080 -r /mnt/opl \
    --global-upload --global-mkdir --global-delete --global-auth --user "opl:$OPL_PASSWORD" &
unset OPL_PASSWORD
exec smbd --foreground --no-process-group
