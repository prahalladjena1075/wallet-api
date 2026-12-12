#!/bin/sh
# Starts the API on port 8080 (or pass another port: ./run.sh 9000)
set -e
mkdir -p out && javac -d out src/wallet/*.java
java -cp out wallet.Main "$@"
