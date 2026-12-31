#!/bin/sh
set -e
here="$(cd "$(dirname "$0")" && pwd)"
data="${XDG_DATA_HOME:-$HOME/.local/share}"
sizes="16 24 32 48 64 128 256"

if [ "$1" = remove ]; then
  for s in $sizes; do
    rm -f "$data/icons/hicolor/${s}x${s}/apps/rqsl-editor.png" "$data/icons/hicolor/${s}x${s}/mimetypes/text-x-rqsl.png"
  done
  rm -f "$data/icons/hicolor/scalable/apps/rqsl-editor.svg" "$data/icons/hicolor/scalable/mimetypes/text-x-rqsl.svg"
  rm -f "$data/applications/rqsl-editor.desktop" "$data/mime/packages/rqsl.xml"
else
  for s in $sizes; do
    for d in apps mimetypes; do mkdir -p "$data/icons/hicolor/${s}x${s}/$d"; done
    cp "$here/icons/rqsl-$s.png" "$data/icons/hicolor/${s}x${s}/apps/rqsl-editor.png"
    cp "$here/icons/rqsl-$s.png" "$data/icons/hicolor/${s}x${s}/mimetypes/text-x-rqsl.png"
  done
  for d in apps mimetypes; do mkdir -p "$data/icons/hicolor/scalable/$d"; done
  cp "$here/icons/rqsl.svg" "$data/icons/hicolor/scalable/apps/rqsl-editor.svg"
  cp "$here/icons/rqsl.svg" "$data/icons/hicolor/scalable/mimetypes/text-x-rqsl.svg"

  mkdir -p "$data/mime/packages"
  cat > "$data/mime/packages/rqsl.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<mime-info xmlns="http://www.freedesktop.org/standards/shared-mime-info">
  <mime-type type="text/x-rqsl">
    <comment>RQSL program</comment>
    <sub-class-of type="text/plain"/>
    <icon name="text-x-rqsl"/>
    <glob pattern="*.rqsl"/>
  </mime-type>
</mime-info>
XML

  mkdir -p "$data/applications"
  cat > "$data/applications/rqsl-editor.desktop" <<DESKTOP
[Desktop Entry]
Type=Application
Name=RQSL Editor
Comment=Write and run RQSL programs
Exec="$here/rqsl-editor" %f
Icon=rqsl-editor
Terminal=false
Categories=Development;Education;Math;
MimeType=text/x-rqsl;
StartupWMClass=RQSL Editor
DESKTOP
fi

command -v update-mime-database >/dev/null && update-mime-database "$data/mime" || true
command -v update-desktop-database >/dev/null && update-desktop-database "$data/applications" || true
command -v gtk-update-icon-cache >/dev/null && gtk-update-icon-cache -f -t "$data/icons/hicolor" >/dev/null 2>&1 || true
if [ "$1" = remove ]; then echo "removed the RQSL Editor's menu entry, icon and file type"
else echo "installed: the RQSL Editor is in the applications menu, and .rqsl files open in it"; fi
