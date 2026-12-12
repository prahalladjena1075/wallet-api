#!/bin/sh
set -e
mkdir -p out && javac -d out src/wallet/*.java test/wallet/*.java
java -cp out wallet.WalletServiceTest
