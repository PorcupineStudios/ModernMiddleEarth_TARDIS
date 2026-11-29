#!/usr/bin/env bash
# images.sh ISSUE: download the issue's images (body and comments) into .claude-attachments/, so Claude can open them
# with Read; its sandbox can't download (issue 110, 2026-11-29). https only, images only, 10 files of 10 MB at most.
set -u
mkdir -p .claude-attachments
gh issue view "$1" --json body,comments --jq '.body, .comments[].body' \
  | grep -oE '!\[[^]]*\]\(https://[^) ]+\)|<img [^>]*src="https://[^"]+"' \
  | grep -oE 'https://[^)" ]+' | awk '!seen[$0]++' | head -n 10 > .claude-attachments/urls.txt
i=0
while read -r url; do
  i=$((i + 1)); out=.claude-attachments/image-$i
  if curl -sfL --proto '=https' --max-filesize 10485760 --max-time 30 -o "$out" "$url" \
      && file --mime-type -b "$out" | grep -q '^image/'; then
    ext=$(file --mime-type -b "$out" | cut -d/ -f2); mv "$out" "$out.$ext"; echo "$out.$ext  <- $url"
  else
    rm -f "$out"; echo "could not download $url"
  fi
done < .claude-attachments/urls.txt
rm -f .claude-attachments/urls.txt
