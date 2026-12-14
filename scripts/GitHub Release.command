#!/bin/zsh
set -eu
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
cd "${0:A:h}/.."
if ! command -v gh >/dev/null; then
    echo "Установите GitHub CLI командой brew install gh"
    exit 1
fi
if ! gh auth status --hostname github.com >/dev/null 2>&1; then
    echo "Войдите в GitHub для создания черновика релиза."
    gh auth login --hostname github.com --web --git-protocol https --skip-ssh-key
fi
folder=$(osascript - "$PWD/outputs" <<'APPLESCRIPT'
on run argv
    set startFolder to POSIX file (item 1 of argv) as alias
    set selection to choose folder with prompt "Выберите папку с подписанными APK и лицензиями" default location startFolder
    return POSIX path of selection
end run
APPLESCRIPT
) || exit 0
suggested=$(sed -n '1s/^# //p' RELEASE_NOTES.md)
title=$(osascript - "$suggested" <<'APPLESCRIPT'
on run argv
    set answer to display dialog "Название черновика для nixxxxen/poweramp-remote-control" default answer (item 1 of argv) with title "GitHub Release" buttons {"Отмена", "Загрузить черновик"} default button 2 cancel button 1
    return text returned of answer
end run
APPLESCRIPT
) || exit 0
exec python3 scripts/draft_release.py "$folder" --title "$title" --open
