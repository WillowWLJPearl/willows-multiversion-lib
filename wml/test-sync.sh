#!/usr/bin/env bash
set -eu
export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.org GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.org
d=$(mktemp -d)
trap 'rm -rf -- "$d"' EXIT
for i in upstream mod; do
  git init -q -b main "$d/$i"
  cp -r wml "$d/$i"
  touch "$d/$i/$i"
  git -C "$d/$i" add .
  git -C "$d/$i" commit -qm init
done
cd "$d/mod"
bash wml/sync.sh ../upstream
echo test > ../upstream/wml/new
rm ../upstream/wml/fabric.gradle
git -C ../upstream add .
git -C ../upstream commit -qm update
bash wml/sync.sh ../upstream
test -f mod && test -f wml/new && test ! -f wml/fabric.gradle
git commit -qm sync -- wml
bash wml/sync.sh ../upstream
echo changed > wml/new
if bash wml/sync.sh ../upstream; then exit 1; fi
git commit -qam edit
if bash wml/sync.sh ../upstream; then exit 1; fi
grep changed wml/new
echo PASS
