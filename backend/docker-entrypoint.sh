#!/bin/sh
# Volumes may be mounted owned by root (Railway does this), which the unprivileged "app" user cannot write to.
# Start as root only to hand the upload directory to "app", then run Java as "app".
set -eu

if [ "$(id -u)" = "0" ]; then
    dir="${UPLOAD_DIR:-/app/uploads}"
    # Refuse to change ownership of anything outside the application directory or a dedicated data directory.
    case "$(realpath -m "$dir" 2>/dev/null || echo "$dir")" in
        /app/?*|/data|/data/*) mkdir -p "$dir" && chown -R app:app "$dir" ;;
        *) echo "UPLOAD_DIR is outside /app and /data: its ownership is left unchanged" >&2 ;;
    esac
    exec su-exec app "$0" "$@"
fi

# shellcheck disable=SC2086  # JAVA_OPTS holds several options
exec java $JAVA_OPTS -jar /app/app.jar
